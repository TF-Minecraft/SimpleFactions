package net.tfminecraft.simplefactions.managers.inventory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.diplomacy.coalition.Coalition;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionCodePrompt;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionCost;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionRegistry;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionService;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionWars;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.managers.holder.CoalitionHolder;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.truce.TruceService;

/** {@code /coalition list} and {@code /coalition menu}. Anyone may look; only members act. */
public class CoalitionView {
	static final int PAGE_SIZE = 45;
	static final int PREV_PAGE_SLOT = 45;
	static final int NEXT_PAGE_SLOT = 53;
	static final int BACK_SLOT = 53;
	static final int TARGET_SLOT = 2;
	static final int INFO_SLOT = 4;
	private static final long CONFIRM_MILLIS = 15_000L;

	private record PendingConfirm(String key, long until) {}

	private final InventoryManager inv;
	private final Map<UUID, PendingConfirm> confirms = new HashMap<>();

	public CoalitionView(InventoryManager inv) {
		this.inv = inv;
	}

	// ---- Rendering ----

	public void list(Player player, int page) {
		List<Coalition> coalitions = CoalitionRegistry.all();
		int pages = Math.max(1, (coalitions.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		int shown = Math.max(0, Math.min(page, pages - 1));
		Inventory inventory = SimpleFactions.plugin.getServer().createInventory(
				new CoalitionHolder(CoalitionHolder.Type.LIST, null, shown), 54, MenuText.title("menu.coalition.list-title"));
		int start = shown * PAGE_SIZE;
		for (int index = start; index < Math.min(coalitions.size(), start + PAGE_SIZE); index++) {
			inventory.setItem(index - start, coalitionItem(coalitions.get(index), true));
		}
		if (coalitions.isEmpty()) {
			inventory.setItem(22, item(new ItemStack(Material.PAPER), MenuText.name("menu.coalition.nothing"),
					MenuText.lines("menu.coalition.nothing-lore"), null, null));
		}
		if (shown > 0) inventory.setItem(PREV_PAGE_SLOT, DefaultCreator.createPreviousPageButton());
		if (shown < pages - 1) inventory.setItem(NEXT_PAGE_SLOT, DefaultCreator.createNextPageButton());
		player.openInventory(inventory);
	}

	public void menu(Player player, Coalition coalition) {
		Inventory inventory = SimpleFactions.plugin.getServer().createInventory(
				new CoalitionHolder(CoalitionHolder.Type.MENU, coalition.getId(), 0), 54, MenuText.title("menu.coalition.title"));
		inventory.setItem(INFO_SLOT, coalitionItem(coalition, false));
		Faction target = CoalitionService.target(coalition);
		if (target != null) inventory.setItem(TARGET_SLOT, targetItem(coalition, target));
		Faction viewer = FactionManager.getByMember(Members.key(player));
		if (viewer != null && coalition.isMember(viewer.getId())) {
			inventory.setItem(6, seatItem(viewer));
		}
		int slot = 9;
		for (Faction member : CoalitionService.members(coalition)) {
			if (slot > 26) break;
			inventory.setItem(slot++, memberItem(coalition, member));
		}
		slot = 27;
		for (Map.Entry<War, Faction> entry : coalitionWars(coalition).entrySet()) {
			if (slot > 35) break;
			inventory.setItem(slot++, warItem(entry.getKey(), entry.getValue()));
		}
		addButtons(inventory, player, coalition);
		inventory.setItem(BACK_SLOT, inv.createBackButton(net.tfminecraft.simplefactions.enums.SFGUI.FACTION_VIEW));
		player.openInventory(inventory);
	}

	private void addButtons(Inventory inventory, Player player, Coalition coalition) {
		Faction led = FactionManager.getByLeader(Members.key(player));
		if (led == null || !coalition.isMember(led.getId())) return;
		if (!coalition.isLeader(led.getId())) {
			inventory.setItem(49, item(new ItemStack(Material.OAK_DOOR), MenuText.name("menu.coalition.leave"),
					MenuText.lines("menu.coalition.leave-lore"), "leave", coalition.getId()));
			return;
		}
		inventory.setItem(45, item(new ItemStack(Material.WHITE_BANNER), MenuText.name("menu.coalition.banner"),
				MenuText.lines("menu.coalition.banner-lore"), "banner", coalition.getId()));
		inventory.setItem(46, item(new ItemStack(Material.BRUSH), MenuText.name("menu.coalition.reset-banner"),
				MenuText.lines("menu.coalition.reset-banner-lore"), "reset_banner", coalition.getId()));
		if (!coalition.isOffensive() && !CoalitionService.targetLost(coalition)) {
			inventory.setItem(47, item(new ItemStack(Material.IRON_SWORD), MenuText.name("menu.coalition.make-offensive"),
					MenuText.lines("menu.coalition.make-offensive-lore"), "offensive", coalition.getId()));
		}
		inventory.setItem(48, item(new ItemStack(Material.WRITABLE_BOOK), MenuText.name("menu.coalition.invite"),
				MenuText.lines("menu.coalition.invite-lore"), null, null));
		if (CoalitionService.targetLost(coalition)) {
			inventory.setItem(50, item(new ItemStack(Material.TARGET), MenuText.name("menu.coalition.choose-target"),
					MenuText.lines("menu.coalition.choose-target-lore"), null, null));
		}
		inventory.setItem(49, item(new ItemStack(Material.TNT), MenuText.name("menu.coalition.disband"),
				MenuText.lines("menu.coalition.disband-lore"), "disband", coalition.getId()));
	}

	/** The banner item standing for a coalition, in the list or at the top of its menu. */
	public static ItemStack coalitionItem(Coalition coalition, boolean clickable) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, coalition.isOffensive() ? "menu.coalition.offensive" : "menu.coalition.defensive");
		Faction leader = CoalitionService.leader(coalition);
		Faction target = CoalitionService.target(coalition);
		MenuText.add(lore, "menu.coalition.leader", "faction", leader == null ? "-" : Texts.name(leader.getName()));
		MenuText.add(lore, "menu.coalition.target", "faction", target == null ? coalition.getTargetId() : Texts.name(target.getName()));
		MenuText.add(lore, "menu.coalition.members", "members", coalition.getMembers().size());
		String colour = CoalitionService.colour(coalition);
		MenuText.add(lore, coalition.getRgb() == null ? "menu.coalition.colour-leader" : "menu.coalition.colour",
				"colour", colour == null ? "-" : colour);
		Duration remaining = CoalitionService.targetLossRemaining(coalition);
		if (remaining != null) {
			lore.add(" ");
			MenuText.add(lore, "menu.coalition.target-lost", "time", TruceService.formatRemaining(remaining));
		}
		if (clickable) {
			lore.add(" ");
			MenuText.click(lore, "menu.click.view");
		}
		return item(CoalitionService.banner(coalition), MenuText.name("menu.coalition.name", "coalition",
				Texts.name(CoalitionService.displayName(coalition))), lore,
				clickable ? "open" : null, coalition.getId());
	}

	private ItemStack targetItem(Coalition coalition, Faction target) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.coalition.is-target");
		MenuText.add(lore, "menu.coalition.realm-prestige", "prestige", Math.round(CoalitionCost.realmPrestige(target)));
		if (CoalitionService.targetLost(coalition)) MenuText.add(lore, "menu.coalition.invalid-target");
		return item(bannerOf(target), MenuText.name("menu.faction.name", "faction", Texts.name(target.getName())), lore, null, null);
	}

	private ItemStack seatItem(Faction viewer) {
		double cost = CoalitionCost.costFor(viewer);
		double free = viewer.getDiplomacyHandler().getAvailableCapacity();
		List<String> lore = new ArrayList<>(MenuText.lines("menu.coalition.seat-used", "capacity", Math.round(cost)));
		MenuText.add(lore, "menu.coalition.seat-left", "capacity", Math.round(free));
		return item(new ItemStack(Material.PAPER), MenuText.name("menu.coalition.seat"), lore, null, null);
	}

	private ItemStack memberItem(Coalition coalition, Faction member) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, coalition.isLeader(member.getId()) ? "menu.coalition.is-leader" : "menu.coalition.is-member");
		MenuText.add(lore, "menu.coalition.realm-prestige", "prestige", Math.round(CoalitionCost.realmPrestige(member)));
		MenuText.add(lore, "menu.coalition.seat-cost", "capacity", Math.round(CoalitionCost.costFor(member)));
		return item(bannerOf(member), MenuText.name("menu.faction.name", "faction", Texts.name(member.getName())), lore, null, null);
	}

	private ItemStack warItem(War war, Faction caller) {
		int callable = CoalitionWars.callableMembers(war, caller).size();
		List<String> lore = new ArrayList<>(MenuText.lines("menu.coalition.called-by", "faction", Texts.name(caller.getName())));
		MenuText.add(lore, "menu.coalition.left-to-call", "members", callable);
		lore.add(" ");
		MenuText.click(lore, "menu.click.view");
		return item(new ItemStack(Material.IRON_SWORD), MenuText.name("menu.coalition.war", "war", Texts.name(war.getName())),
				lore, "war", String.valueOf(war.getId()));
	}

	/** Each running war the coalition can be called into, with the member that can call it. */
	static Map<War, Faction> coalitionWars(Coalition coalition) {
		Map<War, Faction> wars = new LinkedHashMap<>();
		for (War war : WarManager.getActive()) {
			for (Faction member : CoalitionService.members(coalition)) {
				if (CoalitionWars.isCoalitionWar(war, coalition, member)) wars.putIfAbsent(war, member);
			}
		}
		return wars;
	}

	/** The coalition line in a faction's own menu, or null when it has nothing to do with one. */
	public static ItemStack factionItem(Faction faction) {
		Coalition coalition = CoalitionService.of(faction);
		List<Coalition> against = CoalitionService.targeting(faction);
		if (coalition == null && against.isEmpty()) return null;
		Coalition shown = coalition != null ? coalition : against.get(0);
		List<String> lore = new ArrayList<>(coalitionLore(faction));
		lore.add(" ");
		MenuText.click(lore, "menu.click.view");
		return item(CoalitionService.banner(shown), MenuText.name("menu.coalition.of-faction"), lore, "open", shown.getId());
	}

	/** {@code Part of X (Coalition)} and {@code Targeted by Y (Coalition)} lines. */
	public static List<String> coalitionLore(Faction faction) {
		List<String> lore = new ArrayList<>();
		Coalition coalition = CoalitionService.of(faction);
		if (coalition != null) {
			MenuText.add(lore, "menu.coalition.part-of", "coalition", Texts.name(CoalitionService.displayName(coalition)));
		}
		for (Coalition against : CoalitionService.targeting(faction)) {
			MenuText.add(lore, "menu.coalition.targeted-by", "coalition", Texts.name(CoalitionService.displayName(against)));
		}
		return lore;
	}

	// ---- Clicks ----

	public void click(InventoryClickEvent e, Inventory inventory, Player player) {
		e.setCancelled(true);
		CoalitionHolder holder = (CoalitionHolder) inventory.getHolder(false);
		ItemStack clicked = e.getCurrentItem();
		if (holder.getType() == CoalitionHolder.Type.LIST) {
			if (e.getSlot() == PREV_PAGE_SLOT && clicked != null) {
				list(player, holder.getPage() - 1);
				return;
			}
			if (e.getSlot() == NEXT_PAGE_SLOT && clicked != null) {
				list(player, holder.getPage() + 1);
				return;
			}
		} else if (e.getSlot() == BACK_SLOT) {
			list(player, 0);
			return;
		}
		String action = data(clicked, "coalition_action");
		String id = data(clicked, "id");
		if (action == null) return;
		player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		switch (action) {
			case "open" -> {
				Coalition coalition = CoalitionRegistry.get(id);
				if (coalition != null) menu(player, coalition);
			}
			case "war" -> {
				War war = WarManager.getById(Integer.parseInt(id));
				if (war != null) inv.warView(null, player, war, true);
			}
			default -> act(player, action, CoalitionRegistry.get(id));
		}
	}

	private void act(Player player, String action, Coalition coalition) {
		Faction led = FactionManager.getByLeader(Members.key(player));
		if (coalition == null || led == null) return;
		CoalitionService.Result result;
		switch (action) {
			case "banner" -> result = CoalitionService.setBanner(led, player.getInventory().getItemInMainHand());
			case "reset_banner" -> result = CoalitionService.resetBanner(led);
			case "offensive" -> {
				player.closeInventory();
				CoalitionCodePrompt.begin(player, led);
				return;
			}
			case "leave" -> {
				if (!confirmed(player, "leave|" + coalition.getId())) return;
				result = CoalitionService.leave(led);
			}
			default -> {
				if (!confirmed(player, "disband|" + coalition.getId())) return;
				result = CoalitionService.disband(led);
			}
		}
		result.message().send(player);
		if (CoalitionRegistry.get(coalition.getId()) != null && result.ok()) {
			menu(player, coalition);
		} else if (result.ok()) {
			player.closeInventory();
		}
	}

	/** The first click warns; a second click on the same button soon after goes through. */
	private boolean confirmed(Player player, String key) {
		long now = System.currentTimeMillis();
		PendingConfirm pending = confirms.get(player.getUniqueId());
		if (pending != null && pending.key().equals(key) && now < pending.until()) {
			confirms.remove(player.getUniqueId());
			return true;
		}
		confirms.put(player.getUniqueId(), new PendingConfirm(key, now + CONFIRM_MILLIS));
		Texts.send(player, "menu.coalition.click-again");
		return false;
	}

	// ---- Items ----

	// Keep the existing legacy text representation used by every other menu.
	@SuppressWarnings("deprecation")
	private static ItemStack item(ItemStack base, String name, List<String> lore, String action, String id) {
		ItemMeta meta = base.getItemMeta();
		meta.setDisplayName(name);
		meta.setLore(new ArrayList<>(lore));
		meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_ATTRIBUTES);
		if (action != null) {
			meta.getPersistentDataContainer().set(key("coalition_action"), PersistentDataType.STRING, action);
			meta.getPersistentDataContainer().set(key("id"), PersistentDataType.STRING, id);
		}
		base.setItemMeta(meta);
		return base;
	}

	private static ItemStack bannerOf(Faction faction) {
		return faction.getBanner() == null ? new ItemStack(Material.WHITE_BANNER) : new ItemStack(faction.getBanner());
	}

	private static String data(ItemStack item, String key) {
		if (item == null || !item.hasItemMeta()) return null;
		return item.getItemMeta().getPersistentDataContainer().get(key(key), PersistentDataType.STRING);
	}

	private static NamespacedKey key(String name) {
		return new NamespacedKey(SimpleFactions.plugin, name);
	}

}
