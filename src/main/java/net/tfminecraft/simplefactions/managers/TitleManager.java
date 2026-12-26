package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;

import org.apache.commons.lang.WordUtils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import net.tfminecraft.simplefactions.SimpleFactions;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.loaders.TierLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.tiers.TitleLand;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.RandomRGB;

public class TitleManager implements Listener{
	private static final long PROMPT_TIMEOUT_TICKS = 20L * 60;
	private static final class PendingTitle {
		final Tier tier;
		PendingTitle(Tier tier) { this.tier = tier; }
	}
	Formatter format = new Formatter();
	public static Map<Player, Tier> isFormingTitle = new ConcurrentHashMap<>();
	private static final Map<Player, PendingTitle> pendingPrompts = new ConcurrentHashMap<>();

	public static void begin(Player player, Tier tier) {
		PendingTitle entry = new PendingTitle(tier);
		pendingPrompts.put(player, entry);
		isFormingTitle.put(player, tier);
		Texts.send(player, "menu.title.ask-name", "tier", MenuText.coloured(tier.getName()));
		new BukkitRunnable() {
			@Override
			public void run() {
				if (pendingPrompts.remove(player, entry)) {
					isFormingTitle.remove(player, tier);
					if (player.isOnline()) {
						Texts.send(player, "title.timed-out");
					}
				}
			}
		}.runTaskLater(SimpleFactions.plugin, PROMPT_TIMEOUT_TICKS);
	}

	public static boolean overProvinceCap(Faction f) {
		return f.getPrestige() <  Math.max(0, f.getProvinces().size()-1)*Cache.provinceCost;
	}
	
	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void formTitle(AsyncPlayerChatEvent e) {
		Player p = e.getPlayer();
		PendingTitle entry = pendingPrompts.get(p);
		Tier pending = entry != null ? entry.tier : isFormingTitle.get(p);
		if (pending == null) return;
		e.setCancelled(true);
		String raw = e.getMessage().trim();
		String message = e.getMessage().replace(" ", "_");
		new BukkitRunnable() {
			@Override
			public void run() {
				if (entry != null) {
					if (!pendingPrompts.remove(p, entry)) return;
					isFormingTitle.remove(p, entry.tier);
				} else if (!isFormingTitle.remove(p, pending)) {
					return;
				}
				if (raw.equalsIgnoreCase("cancel")) {
					if (p.isOnline()) Texts.send(p, "title.cancelled");
					return;
				}
				completeTitle(p, pending, message);
			}
		}.runTask(SimpleFactions.plugin);
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent e) {
		Player p = e.getPlayer();
		pendingPrompts.remove(p);
		isFormingTitle.remove(p);
	}

	private void completeTitle(Player p, Tier pending, String message) {
		if (!p.isOnline()) return;
		Faction f = FactionManager.getByLeader(Members.key(p));
		Tier tier = TierLoader.getByString(pending.getId());
		if (f == null || tier != pending || !tier.canForm()
				|| !f.getGovernment().stateReport().status.canFormTitles()) return;
		Tier required = TierLoader.getByLevel(tier.getTier() - 1);
		boolean county = tier.getId().equalsIgnoreCase("county");
		List<Integer> countyLand = List.of();
		TitleLand.Piece piece = TitleLand.Piece.EMPTY;
		int available;
		if (county) {
			if (f.getTitles(tier).size() >= f.getMembers().size()) return;
			countyLand = CountyLand.countyAt(f, RestServer.getProvince(p));
			if (countyLand.isEmpty()) {
				STAND_IN_COUNTY_LAND.send(p);
				return;
			}
			if (countyLand.size() < tier.getFormCost()) {
				tooSmallForCounty(countyLand.size(), tier).send(p);
				return;
			}
			available = countyLand.size();
		} else {
			if (required == null) return;
			piece = TitleLand.pieceAt(f, required, RestServer.getProvince(p));
			if (piece.titles().isEmpty()) {
				standInTitles(required, tier).send(p);
				return;
			}
			if (piece.titles().size() < tier.getFormCost()) {
				tooFewConnectedTitles(piece.titles().size(), required, tier).send(p);
				return;
			}
			available = piece.titles().size();
		}
		if (available < tier.getFormCost()) return;
		String overlord = RelationManager.getOverlord(f);
		if (overlord != null) {
			Faction liege = FactionManager.getByString(overlord);
			if (liege == null || liege.getTier().getTier() < tier.getTier()) return;
		}

		List<String> titleStringList = new ArrayList<>();
		List<Title> joined = county && required != null ? f.getFreeTitles(required) : piece.titles();
		for(Title title : joined) {
			titleStringList.add(title.getId());
		}
		String id = format.formatId(message);
		if (id.isBlank()) {
			Texts.send(p, "title.bad-name");
			return;
		}
		if(TitleLoader.getById(id) != null) {
			Texts.send(p, "title.id-taken");
			return;
		}
		String name = WordUtils.capitalize(format.formatId(message).replace("_", " "));
		Title newTitle = TitleLoader.createNewTitle(tier, id, name, RandomRGB.similarButDistinct(f.getRGB()), county ? countyLand : piece.provinces(), titleStringList, false);
		if(newTitle == null) {
			return;
		}
		Texts.send(p, "title.formed", "tier", Texts.name(tier.getName()), "title", Texts.name(name));
		f.addTitle(newTitle);
		FactionManager.getMap().enqueue(tier.getId(), newTitle.getRgb());
	}
	
	public static final Reply STAND_IN_COUNTY_LAND = Reply.of("title.stand-in-county-land");

	public static Reply tooSmallForCounty(int connected, Tier county) {
		return Reply.of("title.too-small", "count", connected, "tier", Texts.name(county.getName()),
				"needed", county.getFormCost());
	}

	public static Reply standInTitles(Tier lower, Tier tier) {
		return Reply.of("title.stand-in-titles", "tier", Texts.name(tier.getName()), "lower", Texts.name(lower.getName()));
	}

	public static Reply tooFewConnectedTitles(int connected, Tier lower, Tier tier) {
		return Reply.of("title.too-few-titles", "count", connected, "lower", Texts.name(lower.getName()),
				"tier", Texts.name(tier.getName()), "needed", tier.getFormCost());
	}

	public static double getClaimCost(Faction f) {
	    return f.getProvinces().size()*Cache.provinceCost;
	}

	
	public static int getRealmSize(Faction f) {
		int added = 0;
		List<Faction> subjects = RelationManager.getSubjects(f);
		if(subjects.size() > 0) {
			for(Faction s : subjects) {
				if (s != null) {
				    added += getRealmSize(s);
				}
			}
		}
		return f.getProvinces().size()+added;
	}

	public static Faction getByProvince(int province) {
		return RecalcLookups.owner(province, TitleManager::findByProvince);
	}

	private static Faction findByProvince(int province) {
		for(Faction f : FactionManager.factions) {
			if(f.hasProvince(province)) return f;
		}
		return null;
	}
	
	public static List<Integer> getProvinces(Faction f) {
	    List<Integer> allProvinces = new ArrayList<>(f.getProvinces());

	    List<Faction> subjects = RelationManager.getSubjects(f);
	    for (Faction s : subjects) {
	        if (s != null) {
	            allProvinces.addAll(getProvinces(s));
	        }
	    }

	    return allProvinces;
	}
	
	public static List<Integer> getAllUntitledProvinces(Faction f){
		List<Integer> provinces = new ArrayList<>();
		for(int p : getProvinces(f)) {
			if(TitleLoader.getByProvince(p) == null) provinces.add(p);
		}
		return provinces;
	}
	
	public static List<Integer> getProvinces(Title t) {
	    List<Integer> allProvinces = new ArrayList<>(t.getProvinces());

	    List<String> titles = t.getTitles();
	    for (String s : titles) {
	        Title lower = TitleLoader.getById(s);
	        if (lower != null) {
	            allProvinces.addAll(getProvinces(lower));
	        }
	    }

	    return allProvinces;
	}
	
	public static List<Title> getTitles(Faction f) {
	    List<Title> all = new ArrayList<>(f.getTitles());

	    List<Faction> subjects = RelationManager.getSubjects(f);
	    for (Faction s : subjects) {
	        if (s != null) {
	            all.addAll(getTitles(s));
	        }
	    }

	    return all;
	}

	public static Faction getOwner(Title title){
		for(Faction f : FactionManager.factions) {
			if(f.getTitles().contains(title)) return f;
		}
		return null;
	}

	public static List<Title> getAllOwnedTitles(){
		List<Title> list = new ArrayList<>();
		for(Title t : TitleLoader.getTitles()){
			if(getOwner(t) != null) list.add(t);
		}
		return list;
	}
	public static List<Title> getAllUnownedTitles(){
		List<Title> list = new ArrayList<>();
		for(Title t : TitleLoader.getTitles()){
			if(getOwner(t) == null) list.add(t);
		}
		return list;
	}
	
	public static List<Title> getGrantableTitles(Faction sender, Faction reciever, Tier tier){
		List<Title> titles = new ArrayList<>();
		for(Title t : sender.getTitles()) {
			if(!t.getTier().getId().equalsIgnoreCase(tier.getId())) continue;
			if(!t.canGrant(sender)) continue;
			if(!t.canBeHeld(reciever)) continue;
			titles.add(t);
		}
		return titles;
	}

	public static boolean titleIsInRealm(Faction f, String title){
		for(Title t : getTitles(f)){
			if(t.getId().equalsIgnoreCase(title)) return true;
		}
		return false;
	}
	
	public static Title getParent(Title t) {
		for(Title c : TitleLoader.getTitles()) {
			for(String s : c.getTitles()) {
				if(t.equals(TitleLoader.getById(s))) return c;
			}
		}
		return null;
	}
}
