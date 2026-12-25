package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.army.MilitaryExpansion;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.guild.upgrade.UpgradeExpansion;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.HomeSettlementNames;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public class CompanyCreator {
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCompanyEntryItem(Guild guild) {
		MercenaryCompany company = guild.getCompany();
		ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = item.getItemMeta();
		if (company == null) {
			meta.setDisplayName(MenuText.name("menu.company.found-name"));
			meta.setLore(buildFoundingLore());
		} else if (company.isForming()) {
			meta.setDisplayName(name(company));
			meta.setLore(buildFormingLore(company));
		} else {
			meta.setDisplayName(name(company));
			meta.setLore(buildCompanyLore(guild, company));
		}
		item.setItemMeta(meta);
		return item;
	}

	private static String name(MercenaryCompany company) {
		return MenuText.name("menu.company.name", "company", Texts.name(company.getName()));
	}

	public List<String> buildFoundingLore() {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.cost", "cost", Formatter.formatMoney(Cache.mercenaryFormationCost));
		MenuText.add(lore, "menu.company.charter-time", "time", TimeFormatter.formatTime(Cache.mercenaryFormationSeconds));
		lore.add(" ");
		MenuText.add(lore, "menu.company.found-lore");
		return lore;
	}

	public List<String> buildFormingLore(MercenaryCompany company) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.being-founded");
		MenuText.add(lore, "menu.company.ready-in", "time", TimeFormatter.formatTime(company.getFormationRemaining()));
		MenuText.add(lore, "menu.company.leader", "leader", Texts.name(Members.display(company.getLeader())));
		lore.add(" ");
		MenuText.add(lore, "menu.company.forming-lore", "upkeep", Formatter.formatMoney(Cache.mercenarySlotUpkeep));
		return lore;
	}

	/** Summary shown between the two buttons of the founding confirmation. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createFoundConfirmItem(Guild guild, String companyName) {
		ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.found-confirm-name", "company", Texts.name(companyName)));
		meta.setLore(buildFoundConfirmLore(guild));
		item.setItemMeta(meta);
		return item;
	}

	public List<String> buildFoundConfirmLore(Guild guild) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.cost-bank", "cost", Formatter.formatMoney(Cache.mercenaryFormationCost));
		Double wealth = guild.getBank() == null ? null : guild.getBank().getWealth();
		if (wealth != null) {
			MenuText.add(lore, "menu.company.bank", "bank", Formatter.formatMoney(wealth));
		}
		MenuText.add(lore, "menu.company.charter-time", "time", TimeFormatter.formatTime(Cache.mercenaryFormationSeconds));
		MenuText.add(lore, "menu.company.slot-upkeep", "upkeep", Formatter.formatMoney(Cache.mercenarySlotUpkeep));
		lore.add(" ");
		MenuText.add(lore, "menu.company.found-confirm-lore");
		return lore;
	}

	public List<String> buildCompanyLore(Guild guild, MercenaryCompany company) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.leader", "leader", Texts.name(Members.display(company.getLeader())));
		MenuText.add(lore, "menu.company.home", "place", Texts.name(HomeSettlementNames.of(guild)));
		MenuText.add(lore, "menu.company.slots", "used", company.getFilledSlots(), "max", company.getSlots());
		MenuText.add(lore, "menu.company.reputation", "reputation", MenuText.coloured(company.getReputationString()));
		lore.add(" ");
		MenuText.add(lore, "menu.company.burn", "amount", Formatter.formatMoney(company.getDailyBurn()));
		MenuText.add(lore, "menu.company.burn-slots", "amount", Formatter.formatMoney(company.getSlotUpkeep()));
		MenuText.add(lore, "menu.company.burn-upgrades", "amount", Formatter.formatMoney(company.getUpgradeUpkeep()));
		MenuText.add(lore, "menu.company.burn-wages", "amount", Formatter.formatMoney(company.getWageUpkeep()));
		lore.add(" ");
		MenuText.add(lore, "menu.company.contract-income", "amount", Formatter.formatMoney(company.getContractIncome()));
		double net = company.getNetPosition();
		MenuText.add(lore, net < 0 ? "menu.company.net-loss" : "menu.company.net-gain", "amount", Formatter.formatMoney(net));
		if (burnExceedsIncome(guild, company)) {
			lore.add(" ");
			MenuText.add(lore, "menu.company.burn-warning");
		}
		Reply blocked = company.getExpansionBlockedReason();
		if (blocked != null) {
			lore.add(" ");
			MenuText.add(lore, "menu.company.cannot-expand", "reason", blocked.plain());
		}
		return lore;
	}

	/**
	 * Everything the guild earns before it pays for its company. The burn is already
	 * a cost inside {@code getNetIncome}, so comparing burn against net income
	 * directly would be comparing a figure against itself.
	 */
	public static double incomeBeforeBurn(Guild guild, MercenaryCompany company) {
		if (guild == null || guild.getLedger() == null) return 0;
		return guild.getLedger().getNetIncome() + company.getDailyBurn();
	}

	/** A bankrupt host voids every contract it holds, so this warning has to be loud. */
	public static boolean burnExceedsIncome(Guild guild, MercenaryCompany company) {
		if (guild == null || guild.getLedger() == null) return false;
		return company.getDailyBurn() > incomeBeforeBurn(guild, company);
	}

	/**
	 * Header of the company screen. A company flies its guild's cloth, so the
	 * guild banner item is the standard rather than a second pattern build.
	 */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createStandardItem(Guild guild, MercenaryCompany company) {
		ItemStack banner = guild.getBanner();
		ItemStack item = banner == null ? new ItemStack(Material.WHITE_BANNER, 1) : banner.clone();
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(name(company));
		meta.setLore(company.isForming()
				? buildFormingLore(company) : buildCompanyLore(guild, company));
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSlotsButton(Guild guild) {
		MercenaryCompany company = guild.getCompany();
		ItemStack item = new ItemStack(Material.IRON_HELMET, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.slots-name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.filled", "used", company.getFilledSlots(), "max", company.getSlots());
		MenuText.add(lore, "menu.company.upkeep", "amount", Formatter.formatMoney(company.getSlotUpkeep()));
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRosterButton(Guild guild) {
		MercenaryCompany company = guild.getCompany();
		ItemStack item = new ItemStack(Material.PAPER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.roster-name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.enlisted", "members", company.getEnlisted().size());
		MenuText.add(lore, "menu.company.roster-lore");
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradesButton(Guild guild) {
		MercenaryCompany company = guild.getCompany();
		ItemStack item = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.upgrades-name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.upkeep", "amount", Formatter.formatMoney(company.getUpgradeUpkeep()));
		MenuText.add(lore, "menu.company.hired-only");
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSlotItem(MercenaryCompany company, int index) {
		String occupant = index < company.getEnlisted().size()
				? company.getEnlisted().get(index) : null;
		ItemStack item = new ItemStack(
				occupant != null ? Material.IRON_CHESTPLATE : Material.LEATHER_CHESTPLATE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.slot-name", "slot", index + 1));
		meta.setLore(buildSlotLore(occupant));
		item.setItemMeta(meta);
		return item;
	}

	public List<String> buildSlotLore(String occupant) {
		List<String> lore = new ArrayList<>();
		if (occupant == null) {
			MenuText.add(lore, "menu.company.slot-empty");
			MenuText.click(lore, "menu.click.remove-slot");
		} else {
			MenuText.add(lore, "menu.company.slot-mercenary", "member", Texts.name(Members.display(occupant)));
			MenuText.add(lore, "menu.company.slot-lore");
		}
		MenuText.add(lore, "menu.company.upkeep", "amount", Formatter.formatMoney(Cache.mercenarySlotUpkeep));
		return lore;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSlotQueueItem(MilitaryExpansion expansion, int index, Guild guild) {
		ItemStack item = new ItemStack(Material.IRON_HELMET, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.expanding"));
		List<String> lore = new ArrayList<>();
		if (index == 0) {
			MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(expansion.getTimeLeft()));
			String frozen = PreparationFreeze.frozenLore(
					PreparationFreeze.freeze(guild.getCompany(), net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
			if (frozen != null) lore.add(frozen);
		} else {
			MenuText.add(lore, "menu.upgrade.queued");
		}
		MenuText.click(lore, "menu.click.cancel");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(
				Keys.QUEUE_CANCEL,
				PersistentDataType.STRING,
				QueueCancelPayload.companySlot(guild.getId(), index));
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createExpandButton(MercenaryCompany company) {
		Reply blocked = company.getExpansionBlockedReason();
		ItemStack item = new ItemStack(
				blocked == null ? Material.LIME_DYE : Material.GRAY_DYE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name(blocked == null ? "menu.company.add-slot" : "menu.company.add-slot-blocked"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.upgrade.time", "time", TimeFormatter.formatTime(
				company.getRegiment() == null ? 0 : company.getRegiment().getExpansionTime()));
		MenuText.add(lore, "menu.company.upkeep-per-slot", "amount", Formatter.formatMoney(Cache.mercenarySlotUpkeep));
		if (blocked != null) {
			lore.add(" ");
			MenuText.add(lore, blocked);
		}
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRosterItem(MercenaryCompany company, String member, boolean leader) {
		ItemStack item = new ItemStack(Material.PLAYER_HEAD, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.member", "member", Texts.name(Members.display(member))));
		MemberHeads.apply(meta, member);
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.company.of", "company", Texts.name(company.getName()));
		if (leader) {
			lore.add(" ");
			MenuText.click(lore, "menu.click.dismiss");
		}
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, member);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeItem(Upgrade upgrade) {
		ItemStack item = upgrade.getIconItem();
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(upgrade.getName());
		meta.setLore(buildUpgradeLore(upgrade));
		meta.getPersistentDataContainer()
				.set(Keys.STRING_KEY, PersistentDataType.STRING, upgrade.getId());
		item.setItemMeta(meta);
		return item;
	}

	public List<String> buildUpgradeLore(Upgrade upgrade) {
		List<String> lore = new ArrayList<>();
		if (upgrade.hasMaxLevel()) MenuText.add(lore, "menu.company.level-of", "level", upgrade.getLevel(), "max", upgrade.getMaxLevel());
		else MenuText.add(lore, "menu.company.level", "level", upgrade.getLevel());
		for (GuildModifier modifier : upgrade.getModifierKeys()) {
			MenuText.add(lore, "menu.company.upgrade-effect", "effect", MenuText.coloured(modifier.getName()),
					"amount", Formatter.formatMoney(upgrade.getModifier(modifier).getPerLevel()));
		}
		MenuText.add(lore, "menu.company.upkeep-per-level", "amount", Formatter.formatMoney(upgrade.getUpkeep()));
		for (String s : upgrade.getDescription()) {
			lore.add(s);
		}
		lore.add(" ");
		MenuText.add(lore, "menu.company.hired-only");
		if (upgrade.isMaxed()) {
			MenuText.add(lore, "menu.company.max-level");
		}
		return lore;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeQueueItem(UpgradeExpansion expansion, int index, Guild guild) {
		ItemStack item = expansion.getUpgrade().getIconItem();
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.training", "upgrade", MenuText.coloured(expansion.getUpgrade().getName())));
		List<String> lore = new ArrayList<>();
		if (index == 0) {
			MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(expansion.getTimeLeft()));
			String frozen = PreparationFreeze.frozenLore(
					PreparationFreeze.freeze(guild.getCompany(), net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
			if (frozen != null) lore.add(frozen);
		} else {
			MenuText.add(lore, "menu.upgrade.queued");
		}
		MenuText.click(lore, "menu.click.cancel");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(
				Keys.QUEUE_CANCEL,
				PersistentDataType.STRING,
				QueueCancelPayload.companyUpgrade(guild.getId(), index));
		item.setItemMeta(meta);
		return item;
	}
}
