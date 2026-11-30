package net.tfminecraft.simplefactions.objects.handler;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.ProvinceManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.enums.Terrain;

public class ProvinceHandler {
    private Faction f;
    private List<Integer> provinces = new ArrayList<>();

	private int capital = -1;

    public ProvinceHandler(Faction f, int capital, List<Integer> provinces) {
		this.f = f;
        this.capital = capital;
		for(int i : provinces) {
			if(TitleManager.getByProvince(i) != null) continue;
			this.provinces.add(i);
		}
    }

    public ProvinceHandler(Faction f) {
        this.f = f;
        this.capital = -1;
        this.provinces = new ArrayList<>();
    }

    public boolean hasCapital() {
		return capital != -1;
	}

	public int getCapital() {
		return capital;
	}

	public void setCapital(int i, boolean force) {
		setCapital(i, force, true);
	}

	public void setCapital(int i, boolean force, boolean notifySettlement) {
		if (i != -1 && !provinces.contains(i) && !force) {
			return;
		}
		int old = capital;
		if (old == i) {
			return;
		}
		capital = i;
		SimpleFactions.getInstance().getProvinceManager().recalculateForSingleGuild(f.getOrCreateMainGuild(), true);
		if (notifySettlement && old != -1) {
			f.getSettlementHandler().onGuildDepartedCapital(old);
		}
	}

    public boolean hasProvince(int i) {
		return provinces.contains(i);
	}
	
	public void addProvince(int i) {
		if(provinces.contains(i)) return;
		provinces.add(i);
		FactionManager.getMap().enqueue("nation", f.getRGB());
		f.updateTier();
	}

    public void removeProvince(int i, boolean destroyTitles) {
		for(int x = 0; x<provinces.size(); x++) {
			int p = provinces.get(x);
			if(p == i) {
				provinces.remove(x);
                if(destroyTitles) {
                    Title t = TitleLoader.getByProvince(p);
                    if(t != null) {
                        List<Integer> provinces = TitleManager.getProvinces(f);
                        List<Title> titles = TitleManager.getTitles(f);
                        t.destroy(f, provinces, titles);
                    }
                }
				f.getSettlementHandler().onProvinceLost(i);
				f.getInstallationHandler().onProvinceLost(i);
				break;
			}
		}
		FactionManager.getMap().enqueue("nation", f.getRGB());
		f.updateTier();
	}
	public List<Integer> getProvinces(){
		return provinces;
	}

    /** Untitled provinces this faction holds itself, without its vassals' land. */
    public List<Integer> getOwnUntitledProvinces() {
		List<Integer> p = new ArrayList<>();
		for(int i : provinces) {
			if(TitleLoader.getByProvince(i) == null) p.add(i);
		}
		return p;
	}

    /** Untitled provinces across the realm: this faction's own, then its vassals'. */
    public List<Integer> getUntitledProvinces() {
		List<Integer> p = getOwnUntitledProvinces();
		for(Faction subject : RelationManager.getSubjects(f)) {
			for(int i : subject.getProvinces()) {
				if(TitleLoader.getByProvince(i) == null) p.add(i);
			}
		}
		return p;
	}

    public void provinceCap() {
		if (CivilWarBorderLock.isLocked(f)) {
			return;
		}
		if(TitleManager.overProvinceCap(f) && provinces.size() > 0) {
			int toRemove = provinces.get(provinces.size() - 1);
			if(toRemove == capital && provinces.size() > 1) toRemove = provinces.get(provinces.size() - 2);
			if(toRemove == capital) return;
			removeProvince(toRemove, true);
		}
	}

    //claims

	public boolean canClaim(int provinceId, boolean sea) {
		if (provinces.contains(provinceId)) return false;

		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Province target = pm.get(provinceId);
		if (target == null || !target.isValid()) return false;
		if (provinces.isEmpty()) return true;

		return bordersRealm(pm, provinceId) || sea && isSeaAdjacentFromSet(pm, target, seaClaimSources(pm));
	}

	/**
	 * Whether a sea-mode claim ({@code canClaim(id, true)}) could take any of {@code targets} that
	 * this faction does not already hold. Unlike {@code canClaim}, a faction with no land reaches
	 * nothing. The realm's reach is worked out once for every target.
	 */
	public boolean canClaimAny(java.util.Collection<Integer> targets) {
		if (provinces.isEmpty() || targets == null || targets.isEmpty()) return false;
		SimpleFactions plugin = SimpleFactions.getInstance();
		ProvinceManager pm = plugin == null ? null : plugin.getProvinceManager();
		if (pm == null) return false;

		Set<Integer> capitalCoasts = seaReachableCoasts(pm, capitalLandBlob(pm));
		// Land touching a sea reachable from the sea claim sources: what isSeaAdjacentFromSet accepts.
		Set<Integer> seaSources = seaClaimSources(pm);
		Set<Integer> sailingCoasts = seaReachableCoasts(pm, seaSources);
		Set<Integer> sources = claimSources(pm);
		for (Integer provinceId : targets) {
			if (provinceId == null || provinces.contains(provinceId)) continue;
			Province target = pm.get(provinceId);
			if (target == null || !target.isValid()) continue;
			if (capitalCoasts.contains(provinceId) || sailingCoasts.contains(provinceId)) return true;
			// The coast sets hold only land, so a sea province in the list takes the per-target check.
			if (target.isSea() && isSeaAdjacentFromSet(pm, target, seaSources)) return true;
			for (int ownedId : sources) {
				if (isEffectivelyAdjacent(pm, ownedId, provinceId, capitalCoasts)) return true;
			}
		}
		return false;
	}

	/**
	 * Effective adjacency (land, one water tile, or a sea route from the capital's land blob) to land
	 * this faction holds, or to its vassals' land.
	 */
	private boolean bordersRealm(ProvinceManager pm, int provinceId) {
		Set<Integer> seaCoasts = seaReachableCoasts(pm, capitalLandBlob(pm));
		for (int ownedId : claimSources(pm)) {
			if (isEffectivelyAdjacent(pm, ownedId, provinceId, seaCoasts)) {
				return true;
			}
		}
		return false;
	}

	/** Land a claim may border: everything this faction holds, plus its vassals' land, which anchors the realm. */
	private Set<Integer> claimSources(ProvinceManager pm) {
		Set<Integer> sources = new java.util.LinkedHashSet<>(provinces);
		if (provinces.contains(capital)) {
			sources.addAll(computeLegalProvinces(pm, capital));
		}
		return sources;
	}

	/**
	 * Land held by this faction's vassals and their vassals. It anchors the realm like the capital:
	 * claims may border it and own land joined to it stays claimed, even where it does not touch the
	 * capital. It is never this faction's own.
	 */
	private Set<Integer> vassalLand() {
		Set<Integer> land = new HashSet<>();
		for (Faction subject : allSubjects()) {
			land.addAll(subject.getProvinces());
		}
		land.removeAll(provinces);
		return land;
	}

	/** This faction's vassals and their vassals, each once. */
	private Set<Faction> allSubjects() {
		Set<Faction> seen = new java.util.LinkedHashSet<>();
		collectSubjects(f, seen);
		seen.remove(f);
		return seen;
	}

	private static void collectSubjects(Faction liege, Set<Faction> seen) {
		for (Faction subject : RelationManager.getSubjects(liege)) {
			if (!seen.add(subject)) continue;
			collectSubjects(subject, seen);
		}
	}

	/** This faction's own land and its vassals' land: what the realm's connection runs through. */
	private Set<Integer> realmLand() {
		Set<Integer> land = vassalLand();
		land.addAll(provinces);
		return land;
	}

	/**
	 * Check if a province can be claimed while excluding a guild's capital from legality calculations.
	 * Used for guild relocation logic - checks if a province is claimable without considering
	 * the specified guild's current capital as a valid claim source.
	 * 
	 * @param provinceId The province to check
	 * @param sea Whether sea adjacency is allowed
	 * @param guild The guild whose capital should be excluded from legality checks
	 * @return true if the province can be claimed without relying on the guild's capital
	 */
	public boolean canClaim(int provinceId, boolean sea, Guild guild) {
		if(provinces.contains(provinceId)) return false;

		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Province target = pm.get(provinceId);
		if (target == null || !target.isValid()) return false;
		if (provinces.isEmpty()) return true;

		if(guild.getCapital() == guild.getFaction().getCapital()) {
			// Guild capital is the faction capital - no need to exclude it
			return canClaim(provinceId, sea);
		}

		// Calculate which provinces would still be legal without this guild's capital
		Set<Integer> legalWithoutGuildCapital = calculateLegalProvincesExcludingGuildCapital(pm, guild);

		// Apply the same river/coastal adjacency as normal claims, without the old guild capital.
		Set<Integer> capitalBlob = new HashSet<>();
		if (hasCapital() && capital != guild.getCapital()) {
			capitalBlob.add(capital);
			floodLandExcluding(pm, capital, capitalBlob, guild.getCapital());
			if (provinces.contains(capital)) {
				// Vassal capitals open the sea too, as in capitalLandBlob.
				for (int seat : subjectSeats()) {
					if (seat != guild.getCapital() && !capitalBlob.contains(seat)) {
						floodLandExcluding(pm, seat, capitalBlob, guild.getCapital());
					}
				}
			}
		}
		Set<Integer> seaCoasts = seaReachableCoasts(pm, capitalBlob);
		for (int ownedId : legalWithoutGuildCapital) {
			if (isEffectivelyAdjacent(pm, ownedId, provinceId, seaCoasts)) {
				return true;
			}
		}

		// 2) Sea-adjacency mode (only from legal provinces)
		if (sea) {
			return isSeaAdjacentFromSet(pm, target, legalWithoutGuildCapital);
		}

		return false;
	}

	/**
	 * Calculate which provinces would still be legal if a specific guild's capital was removed.
	 * This determines the "legal claim base" for guild relocation.
	 */
	private Set<Integer> calculateLegalProvincesExcludingGuildCapital(ProvinceManager pm, Guild guild) {
		Set<Integer> legal = new HashSet<>();

		int excludedCapital = guild.hasCapital() ? guild.getCapital() : -1;

		// 1) Flood from faction capital (if exists and is not the excluded capital), and, while it
		// is seated, from vassal land, which anchors the realm the same way
		if (hasCapital() && capital != excludedCapital) {
			legal.add(capital);
			floodLandExcluding(pm, capital, legal, excludedCapital);
			if (provinces.contains(capital)) {
				for (int anchor : vassalLand()) {
					if (legal.contains(anchor) || anchor == excludedCapital) continue;
					floodLandExcluding(pm, anchor, legal, excludedCapital);
				}
			}
		}

		// 2) Flood from other guild capitals (excluding the specified guild's capital)
		for (Guild g : f.getGuildHandler().getGuilds()) {
			if (!g.hasCapital()) continue;
			int guildCap = g.getCapital();
			if (guildCap == excludedCapital) continue;

			legal.add(guildCap);
			floodLandExcluding(pm, guildCap, legal, excludedCapital);
		}

		return legal;
	}

	/**
	 * Flood-fill land provinces while excluding a specific province from traversal.
	 */
	private void floodLandExcluding(ProvinceManager pm, int start, Set<Integer> out, int excludeProvince) {
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		Set<Integer> visited = new HashSet<>();
		Set<Integer> realm = realmLand();

		queue.add(start);
		visited.add(start);

		while (!queue.isEmpty()) {
			int current = queue.poll();
			out.add(current);

			Province p = pm.get(current);
			if (p == null) continue;

			for (int n : p.getNeighbours()) {
				if (visited.contains(n)) continue;
				if (!realm.contains(n)) continue;
				if (n == excludeProvince) continue; // Skip the excluded province

				Province np = pm.get(n);
				if (np == null || np.isSea()) continue;

				visited.add(n);
				queue.add(n);
			}
		}
	}

	/**
	 * Check sea adjacency from a specific set of provinces (used for guild relocation checks).
	 */
	private boolean isSeaAdjacentFromSet(ProvinceManager pm, Province target, Set<Integer> fromProvinces) {
		Set<Integer> visited = new HashSet<>();
		ArrayDeque<Integer> queue = new ArrayDeque<>();

		// Seed the queue with sea provinces adjacent to the legal province set
		for (int ownedId : fromProvinces) {
			Province owned = pm.get(ownedId);
			if (owned == null) continue;

			for (int nId : owned.getNeighbours()) {
				Province n = pm.get(nId);
				if (n == null) continue;

				if (n.isSea()) {
					queue.add(nId);
					visited.add(nId);
				}
			}
		}

		// Flood-fill sea region
		while (!queue.isEmpty()) {
			int currentId = queue.poll();
			Province current = pm.get(currentId);
			if (current == null) continue;

			// If target touches this sea province
			if (current.getNeighbours().contains(target.getId())) {
				return true;
			}

			for (int nId : current.getNeighbours()) {
				if (visited.contains(nId)) continue;

				Province n = pm.get(nId);
				if (n == null || !n.isSea()) continue;

				visited.add(nId);
				queue.add(nId);
			}
		}

		return false;
	}

	private boolean isSeaAdjacent(ProvinceManager pm, Province target) {
		Set<Integer> visited = new HashSet<>();
		ArrayDeque<Integer> queue = new ArrayDeque<>();

		// Seed the queue with sea/water provinces adjacent to owned territory
		for (int ownedId : provinces) {
			Province owned = pm.get(ownedId);
			if (owned == null) continue;

			for (int nId : owned.getNeighbours()) {
				Province n = pm.get(nId);
				if (n == null) continue;

				if (n.isSea()) {
					queue.add(nId);
					visited.add(nId);
				}
			}
		}

		// Flood-fill sea region
		while (!queue.isEmpty()) {
			int currentId = queue.poll();
			Province current = pm.get(currentId);
			if (current == null) continue;

			// If target touches this sea province
			if (current.getNeighbours().contains(target.getId())) {
				return true;
			}

			for (int nId : current.getNeighbours()) {
				if (visited.contains(nId)) continue;

				Province n = pm.get(nId);
				if (n == null || !n.isSea()) continue;

				visited.add(nId);
				queue.add(nId);
			}
		}

		return false;
	}

	public void revalidateClaims() {
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();

		Set<Integer> legalCapitals = legalGuildCapitals(pm, capital, guildCapitals());
		for (Guild g : f.getGuildHandler().getGuilds()) {
			if (!g.hasCapital()) continue;

			if (!legalCapitals.contains(g.getCapital())) {
				g.setCapital(-1);
			}
		}

		Set<Integer> legal = computeLegalProvinces(pm, capital);

		for (int p : new ArrayList<>(provinces)) {
			if (!legal.contains(p)) {
				removeProvince(p, true);
			}
		}
	}

	/** What traces back to the faction capital now: owned provinces and seated guild capitals. */
	public record Connection(Set<Integer> provinces, Set<Integer> capitals) {}

	public Connection connection() {
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Set<Integer> legal = computeLegalProvinces(pm, capital);
		legal.retainAll(provinces);
		return new Connection(legal, legalGuildCapitals(pm, capital, guildCapitals()));
	}

	/**
	 * Drops what was connected in {@code before} and no longer is. Land that was already cut off
	 * is left for {@link #revalidateClaims()}, so a vassal's change only costs what relied on it.
	 */
	public void dropCutOffSince(Connection before) {
		Connection now = connection();
		for (Guild g : f.getGuildHandler().getGuilds()) {
			if (g.hasCapital() && before.capitals().contains(g.getCapital())
					&& !now.capitals().contains(g.getCapital())) {
				g.setCapital(-1);
			}
		}
		for (int p : new ArrayList<>(provinces)) {
			if (before.provinces().contains(p) && !now.provinces().contains(p)) {
				removeProvince(p, true);
			}
		}
	}

	/**
	 * The connection of every liege above {@code vassal}, whose realm may run through its land.
	 * Take it before the vassal's land or vassalage changes, then pass it to {@link #dropCutOff}.
	 */
	public static java.util.Map<Faction, Connection> liegeConnections(Faction vassal) {
		java.util.Map<Faction, Connection> lieges = new java.util.LinkedHashMap<>();
		SimpleFactions plugin = SimpleFactions.getInstance();
		if (vassal == null || plugin == null || plugin.getProvinceManager() == null) {
			return lieges;
		}
		Faction liege = FactionManager.getByString(RelationManager.getOverlord(vassal));
		while (liege != null && !lieges.containsKey(liege) && liege != vassal) {
			lieges.put(liege, liege.getProvinceHandler().connection());
			liege = FactionManager.getByString(RelationManager.getOverlord(liege));
		}
		return lieges;
	}

	/** Lieges keep what still connects; a liege in a civil war keeps its frozen borders. */
	public static void dropCutOff(java.util.Map<Faction, Connection> lieges) {
		for (java.util.Map.Entry<Faction, Connection> entry : lieges.entrySet()) {
			if (CivilWarBorderLock.isLocked(entry.getKey())) continue;
			entry.getKey().getProvinceHandler().dropCutOffSince(entry.getValue());
		}
	}

	public List<Integer> previewProvincesLostIfCapitalMoved(int newCapital) {
		if (!hasCapital() || newCapital == capital) {
			return List.of();
		}
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Set<Integer> legal = computeLegalProvinces(pm, newCapital);
		List<Integer> lost = new ArrayList<>();
		for (int p : provinces) {
			if (!legal.contains(p)) {
				lost.add(p);
			}
		}
		lost.sort(Comparator.naturalOrder());
		return lost;
	}

	private List<Integer> guildCapitals() {
		if (f.getGuildHandler() == null) return List.of();
		return f.getGuildHandler().getGuilds().stream()
				.filter(Guild::hasCapital).map(Guild::getCapital).toList();
	}

	private Set<Integer> computeLegalProvinces(ProvinceManager pm, int factionCapital) {
		return computeLegalProvinces(pm, factionCapital, guildCapitals());
	}

	private Set<Integer> computeLegalProvinces(ProvinceManager pm, int factionCapital, java.util.Collection<Integer> capitals) {
		Set<Integer> capitalBlob = capitalLandBlob(pm, factionCapital);
		Set<Integer> seeds = new HashSet<>(legalGuildCapitals(pm, factionCapital, capitals, capitalBlob));
		if (provinces.contains(factionCapital)) {
			seeds.add(factionCapital);
			seeds.addAll(vassalLand());
		}
		return expandLegal(pm, seeds, capitalBlob);
	}

	/**
	 * Where a sea-mode claim may set sail from: land that traces back to the faction capital.
	 * A realm without a seated capital keeps sailing from anything it owns.
	 */
	private Set<Integer> seaClaimSources(ProvinceManager pm) {
		if (!provinces.contains(capital)) {
			return new HashSet<>(provinces);
		}
		return computeLegalProvinces(pm, capital);
	}

	private Set<Integer> legalGuildCapitals(ProvinceManager pm, int factionCapital, java.util.Collection<Integer> candidates) {
		return legalGuildCapitals(pm, factionCapital, candidates, capitalLandBlob(pm, factionCapital));
	}

	/**
	 * Guild capitals that trace back to the faction capital: over owned land, or by water from
	 * land already traced, so one colony can anchor the next. An enclave cut off from the realm
	 * cannot vouch for itself by touching its own lake.
	 */
	private Set<Integer> legalGuildCapitals(ProvinceManager pm, int factionCapital,
			java.util.Collection<Integer> candidates, Set<Integer> capitalBlob) {
		Set<Integer> legal = new HashSet<>();
		List<Integer> pending = new ArrayList<>();
		for (int cap : candidates) {
			Province site = pm.get(cap);
			if (provinces.contains(cap) && site != null && site.isValid() && !site.isSea()) {
				pending.add(cap);
			}
		}
		if (!provinces.contains(factionCapital)) {
			// Without a seated faction capital there is nothing to trace back to.
			for (int cap : pending) {
				if (isSeaAdjacent(pm, pm.get(cap))) legal.add(cap);
			}
			return legal;
		}

		Set<Integer> seeds = new HashSet<>(Set.of(factionCapital));
		// Vassal land anchors guild capitals as the faction capital does: over land, or by water.
		Set<Integer> anchors = vassalLand();
		seeds.addAll(anchors);
		Set<Integer> anchoredLand = new HashSet<>();
		for (int anchor : anchors) {
			if (!anchoredLand.contains(anchor)) floodLand(pm, anchor, anchoredLand);
		}
		boolean changed = true;
		while (changed) {
			changed = false;
			Set<Integer> reached = expandLegal(pm, seeds, capitalBlob);
			for (java.util.Iterator<Integer> it = pending.iterator(); it.hasNext();) {
				int cap = it.next();
				if (capitalBlob.contains(cap) || anchoredLand.contains(cap)
						|| isSeaAdjacentFromSet(pm, pm.get(cap), reached)) {
					legal.add(cap);
					seeds.add(cap);
					it.remove();
					changed = true;
				}
			}
		}
		return legal;
	}

	private Set<Integer> expandLegal(ProvinceManager pm, Set<Integer> seeds, Set<Integer> capitalBlob) {
		Set<Integer> legal = new HashSet<>(seeds);
		Set<Integer> seaCoasts = seaReachableCoasts(pm, capitalBlob);

		// Follow the same edges that allowed these claims: owned land, WATER
		// bridges, and continuous sea routes from the proposed capital's land blob.
		// Reached overseas holdings may extend inland or over WATER, but do not
		// become new sources for SEA crossings. Vassal land carries the connection
		// like owned land, so the result can include it.
		Set<Integer> realm = realmLand();
		ArrayDeque<Integer> queue = new ArrayDeque<>(legal);
		while (!queue.isEmpty()) {
			int from = queue.poll();
			for (int target : realm) {
				if (legal.contains(target)) continue;
				Province province = pm.get(target);
				if (province == null || !province.isValid() || province.isSea()) continue;
				if (isEffectivelyAdjacent(pm, from, target, seaCoasts)) {
					legal.add(target);
					queue.add(target);
				}
			}
		}

		return legal;
	}

	/** Detached claim calculation for a persisted capital/relocation intent. */
	public record TopologyClaims(List<Integer> provinces, java.util.Map<String, Integer> capitals) {}
	public TopologyClaims previewTopology(int proposedCapital, List<Integer> owned,
			java.util.Map<String, Integer> capitals) {
		ProvinceHandler copy = new ProvinceHandler(f);
		copy.capital = proposedCapital;
		copy.provinces = new ArrayList<>(owned);
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		java.util.Map<String, Integer> after = new java.util.LinkedHashMap<>(capitals);
		Set<Integer> legalCapitals = copy.legalGuildCapitals(pm, proposedCapital,
				after.values().stream().filter(cap -> cap != -1).toList());
		after.replaceAll((id, cap) -> cap != -1 && !legalCapitals.contains(cap) ? -1 : cap);
		int effectiveCapital = after.getOrDefault(f.getId(), proposedCapital);
		copy.capital = effectiveCapital;
		Set<Integer> legal = copy.computeLegalProvinces(pm, effectiveCapital,
				after.values().stream().filter(cap -> cap != -1).toList());
		return new TopologyClaims(owned.stream().filter(legal::contains).toList(), java.util.Map.copyOf(after));
	}

	/**
	 * Provinces {@link #revalidateClaims()} would keep if this realm held exactly {@code owned},
	 * with its current faction and guild capitals. A guild capital that would be unseated is left
	 * out even when the province itself stays claimed, since unseating can dissolve its settlement.
	 */
	public Set<Integer> previewLegalProvinces(java.util.Collection<Integer> owned) {
		ProvinceHandler copy = new ProvinceHandler(f);
		copy.capital = capital;
		copy.provinces = new ArrayList<>(owned);
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Set<Integer> legal = copy.computeLegalProvinces(pm, capital, guildCapitals());
		legal.retainAll(copy.provinces);
		Set<Integer> legalCapitals = copy.legalGuildCapitals(pm, capital, guildCapitals());
		for (int cap : guildCapitals()) {
			if (!legalCapitals.contains(cap)) {
				legal.remove(cap);
			}
		}
		return legal;
	}

	/** Apply the exact saved topology; callers rebuild derived province data after all realms are restored. */
	public void restoreTopology(int restoredCapital, List<Integer> restoredProvinces) {
		capital = restoredCapital;
		provinces.clear();
		provinces.addAll(restoredProvinces);
	}

	private void floodLand(ProvinceManager pm, int start, Set<Integer> out) {
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		Set<Integer> visited = new HashSet<>();
		Set<Integer> realm = realmLand();

		queue.add(start);
		visited.add(start);

		while (!queue.isEmpty()) {
			int current = queue.poll();
			out.add(current);

			Province p = pm.get(current);
			if (p == null) continue;

			for (int n : p.getNeighbours()) {
				if (visited.contains(n)) continue;
				if (!realm.contains(n)) continue;

				Province np = pm.get(n);
				if (np == null || np.isSea()) continue; // 🔴 important

				visited.add(n);
				queue.add(n);
			}
		}
	}

    public String getClaimDeniedReason(int provinceId, boolean sea) {
		ProvinceManager pm = SimpleFactions.getInstance().getProvinceManager();
		Province target = pm.get(provinceId);

		if (target == null || !target.isValid()) {
			return "§cThis location has no province.";
		}

		if (provinces.contains(provinceId)) {
			return "§cThis province is already part of your realm.";
		}
		if (provinces.isEmpty()) return "Success";

		boolean adjacent = bordersRealm(pm, provinceId);

		if (!sea) {
			return adjacent
				? "Success"
				: "§cThis province does not border your realm or your vassals' land.";
		}

		if (adjacent || isSeaAdjacentFromSet(pm, target, seaClaimSources(pm))) {
			return "Success";
		}

		return "§cThis province must be connected to your realm by land or by sea.";
	}

	/**
	 * Realm land reachable without crossing sea from the faction capital, or from a vassal's capital,
	 * since vassals anchor the realm too. A sea crossing is allowed from any province in this blob,
	 * not only the capitals themselves. Empty while the faction capital is not seated.
	 */
	private Set<Integer> capitalLandBlob(ProvinceManager pm) {
		return capitalLandBlob(pm, capital);
	}

	private Set<Integer> capitalLandBlob(ProvinceManager pm, int factionCapital) {
		Set<Integer> blob = new HashSet<>();
		if (factionCapital == -1 || !provinces.contains(factionCapital)) {
			return blob;
		}
		floodLand(pm, factionCapital, blob);
		for (int seat : subjectSeats()) {
			if (!blob.contains(seat)) {
				floodLand(pm, seat, blob);
			}
		}
		return blob;
	}

	/** The capitals this faction's vassals and their vassals hold. */
	private List<Integer> subjectSeats() {
		List<Integer> seats = new ArrayList<>();
		for (Faction subject : allSubjects()) {
			int seat = subject.getCapital();
			if (seat != -1 && subject.getProvinces().contains(seat)) {
				seats.add(seat);
			}
		}
		return seats;
	}

	/** Shores reachable through SEA/WATER, without crossing any intervening land. */
	private Set<Integer> seaReachableCoasts(ProvinceManager pm, Set<Integer> capitalBlob) {
		Set<Integer> coasts = new HashSet<>();
		Set<Integer> visited = new HashSet<>();
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		for (int id : capitalBlob) {
			Province province = pm.get(id);
			if (province == null) continue;
			for (int neighbour : province.getNeighbours()) {
				Province water = pm.get(neighbour);
				if (water != null && water.isSea() && visited.add(neighbour)) queue.add(neighbour);
			}
		}
		while (!queue.isEmpty()) {
			Province water = pm.get(queue.poll());
			for (int neighbour : water.getNeighbours()) {
				Province next = pm.get(neighbour);
				if (next == null) continue;
				if (!next.isSea()) coasts.add(neighbour);
				else if (visited.add(neighbour)) queue.add(neighbour);
			}
		}
		return coasts;
	}

	private boolean isEffectivelyAdjacent(
			ProvinceManager pm,
			int fromId,
			int targetId,
			Set<Integer> seaCoasts) {
		Province from = pm.get(fromId);
		Province target = pm.get(targetId);
		if (from == null || target == null) return false;

		if (from.getNeighbours().contains(targetId)) {
			return true;
		}

		for (int nId : from.getNeighbours()) {
			Province mid = pm.get(nId);
			if (mid == null || mid.getTerrain() != Terrain.WATER) continue;

			if (mid.getNeighbours().contains(targetId)) {
				return true;
			}
		}

		return seaCoasts.contains(targetId);
	}
}
