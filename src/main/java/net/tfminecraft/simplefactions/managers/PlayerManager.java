package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.guild.loans.LoanBook;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.contract.ContractBook;
import net.tfminecraft.simplefactions.mercenary.contract.ContractTerms;
import net.tfminecraft.simplefactions.mercenary.contract.ContractValidator;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryContract;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.denareconomy.DenarEconomy;
import net.tfminecraft.denareconomy.item.Coin;
import net.tfminecraft.denareconomy.event.PlayerBankPulseEvent;
import net.tfminecraft.denareconomy.event.PlayerDepositMaterialsEvent;

public class PlayerManager implements Listener{
    @EventHandler
    public void joinEvent(PlayerJoinEvent e) {
        net.tfminecraft.simplefactions.inactivity.InactivityService.onLogin(e.getPlayer());
    }

    /** A character is active once it is played, which is usually after the join. */
    @EventHandler
    public void characterStart(net.tfminecraft.tlibs.character.CharacterSessionStartEvent e) {
        FactionManager.clearOverProvinceCapWarning(e.getPlayer().getUniqueId());
        net.tfminecraft.simplefactions.inactivity.InactivityService.onLogin(e.getPlayer());
        net.tfminecraft.simplefactions.war.notice.WarNotices.deliver(e.getPlayer());
        net.tfminecraft.simplefactions.war.campaign.vote.BattleVoteReminders.onCharacterStart(
                e.getPlayer(), net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now());
        net.tfminecraft.simplefactions.war.campaign.vote.InstallationPickReminders.onCharacterStart(
                e.getPlayer(), net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now());
    }

    @EventHandler
    public void characterEnd(net.tfminecraft.tlibs.character.CharacterSessionEndEvent e) {
        FactionManager.clearOverProvinceCapWarning(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void quitEvent(org.bukkit.event.player.PlayerQuitEvent e) {
        FactionManager.clearOverProvinceCapWarning(e.getPlayer().getUniqueId());
    }

    //Loans and stuff
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void signBook(PlayerEditBookEvent e) {
        if(!e.isSigning()) return;
        BookMeta meta = e.getPreviousBookMeta();
        BookMeta newMeta = e.getNewBookMeta();
        Player p = e.getPlayer();
        String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
        if(id == null) return;
        Guild issuer = FactionManager.getGuildByString(id);
        if(issuer == null) return;
        Consumer<ItemStack> replacement = bookReplacement(e);
        Integer contractStage = ContractBook.stage(meta);
        if(contractStage != null) {
            signContractBook(e, p, issuer, contractStage, newMeta, replacement);
            return;
        }
        Integer stage = meta.getPersistentDataContainer().get(Keys.INT, PersistentDataType.INTEGER);
        if(stage == null) return;
        if((stage == 1 || stage == 2) && !issuer.isLeader(p)) {
            // Drafting and reviewing commit the lending guild's bank, so only its leader may sign.
            e.setCancelled(true);
            Texts.send(p, "loan.draft-not-leader", "guild", Texts.name(issuer.getName()));
            return;
        }
        if(stage == 1) {
            e.setCancelled(true);
            new BukkitRunnable() {
                @Override
                public void run() {
                    Long time = newMeta.getPersistentDataContainer().get(Keys.LONG, PersistentDataType.LONG);
                    if(time != null && time < System.currentTimeMillis()) {
                        Texts.send(p, "loan.expired");
                        replacement.accept(new ItemStack(Material.WRITABLE_BOOK));
                        return;
                    }
                    Loan draft = LoanBook.createLoanFromBook(newMeta, null);
                    if(draft == null) {
                        LoanBook.INVALID_TERMS.send(p);
                        return;
                    }
                    replacement.accept(LoanBook.getEstimatedBook(draft));
                }
            }.runTaskLater(SimpleFactions.plugin, 1L);
        }
        else if(stage == 2) {
            e.setCancelled(true);
            new BukkitRunnable() {
                @Override
                public void run() {
                    Long time = newMeta.getPersistentDataContainer().get(Keys.LONG, PersistentDataType.LONG);
                    if(time != null && time < System.currentTimeMillis()) {
                        Texts.send(p, "loan.expired");
                        replacement.accept(new ItemStack(Material.WRITABLE_BOOK));
                        return;
                    }
                    Loan draft = LoanBook.createLoanFromBook(newMeta, null);
                    if(draft == null) {
                        LoanBook.INVALID_TERMS.send(p);
                        return;
                    }
                    replacement.accept(LoanBook.getLoanBook(draft));
                }
            }.runTaskLater(SimpleFactions.plugin, 1L);
        } else if(stage == 3) {
            e.setCancelled(true);
            if (!LoanBook.currentIssuer(newMeta, issuer)) {
                Texts.send(p, "loan.outdated");
                return;
            }
            Guild borrowerGuild = FactionManager.getGuildByLeader(Members.key(p));
            String offerId = LoanBook.offerId(newMeta);
            Loan loan = offerId == null ? null : LoanBook.createLoanFromBook(newMeta, borrowerGuild, offerId);
            String validate = newMeta.getPersistentDataContainer().get(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING);
            Long time = newMeta.getPersistentDataContainer().get(Keys.LONG, PersistentDataType.LONG);
            if(time != null && time < System.currentTimeMillis()) {
                Texts.send(p, "loan.expired");
                replacement.accept(new ItemStack(Material.WRITABLE_BOOK));
                return;
            }
            if(offerId == null) {
                Texts.send(p, "loan.outdated");
                return;
            }
            if(validate == null) {
                Texts.send(p, "loan.tampered");
                new BukkitRunnable() {
                @Override
                    public void run() {
                        replacement.accept(new ItemStack(Material.WRITABLE_BOOK));
                    }
                }.runTaskLater(SimpleFactions.plugin, 1L);
                return;
            }
            Loan validation = LoanBook.createLoanFromString(validate, issuer, borrowerGuild);
            if(loan == null || validation == null || !loan.validate(validation)) {
                Texts.send(p, "loan.tampered");
                new BukkitRunnable() {
                @Override
                    public void run() {
                        replacement.accept(new ItemStack(Material.WRITABLE_BOOK));
                    }
                }.runTaskLater(SimpleFactions.plugin, 1L);
                return;
            }
            if(borrowerGuild == null) {
                Texts.send(p, "loan.not-a-leader");
                return;
            }
            if(issuer.getBank() == null || borrowerGuild.getBank() == null) {
                Texts.send(p, "loan.no-bank");
                return;
            }
            if(issuer.getBank().getWealth() < loan.getAmount()) {
                Texts.send(p, "loan.issuer-too-poor");
                return;
            }
            // Each agreement pays out once. The book is only swapped a few ticks later, so a
            // second signature before then, or after a restart, must not take the loan again.
            long bookExpiresAt = time != null ? time : System.currentTimeMillis() + 86400000L;
            if (!net.tfminecraft.simplefactions.economy.TreasuryActions.acceptLoan(p, loan, offerId, bookExpiresAt)) {
                Texts.send(p, "loan.not-accepted");
                return;
            }
            p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            Texts.send(p, "loan.taken");
            Player lender = Members.player(issuer.getLeader());
            if(lender != null && lender.isOnline()) {
                Texts.send(lender, "loan.accepted", "guild", Texts.name(borrowerGuild.getName()));
                lender.playSound(lender, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            }
            new BukkitRunnable() {
                // Keep the existing legacy text representation, formatting, and exact-string comparisons.
                @SuppressWarnings("deprecation")
                @Override
                public void run() {
                    ItemStack i = new ItemStack(Material.WRITTEN_BOOK);
                    BookMeta m = (BookMeta) i.getItemMeta();
                    ItemStack complete = LoanBook.getLoanBook(loan);
                    BookMeta completeMeta = (BookMeta) complete.getItemMeta();
                    m.setPages(completeMeta.getPages());
                    m.setDisplayName("§6Loan Agreement §7"+Cache.getFantasyDate(System.currentTimeMillis()));
                    m.setTitle("§6Loan Agreement §7"+Cache.getFantasyDate(System.currentTimeMillis()));
                    m.setAuthor(Members.display(issuer.getLeader())+" and "+Members.name(p));
                    i.setItemMeta(m);
                    replacement.accept(i);
                }
            }.runTaskLater(SimpleFactions.plugin, 5L);
        }
    }

    /**
     * The mercenary contract negotiation, same three stages as a loan: the company
     * leader edits and signs a draft, reviews and signs again to publish an offer,
     * and a government member of the hiring faction signs the agreement to accept.
     */
    private void signContractBook(
            PlayerEditBookEvent e, Player p, Guild host, int stage, BookMeta newMeta, Consumer<ItemStack> replacement) {
        e.setCancelled(true);
        MercenaryCompany company = host.getCompany();
        if(company == null || !company.isFormed()) {
            Texts.send(p, "company.contract.not-for-hire");
            return;
        }
        Long expiry = ContractBook.expiry(newMeta);
        if(expiry != null && expiry < System.currentTimeMillis()) {
            Texts.send(p, "company.contract.expired");
            replaceHeldBook(replacement, new ItemStack(Material.WRITABLE_BOOK));
            return;
        }
        ContractTerms terms = ContractBook.parseTerms(newMeta);
        if(terms == null) {
            Texts.send(p, "company.contract.unreadable");
            return;
        }
        if(stage == ContractBook.STAGE_DRAFT) {
            if(!company.isLeader(Members.key(p))) {
                Texts.send(p, "company.contract.draft-not-leader");
                return;
            }
            MercenaryResult valid = ContractValidator.validate(
                    terms, company, System.currentTimeMillis());
            if(!valid.ok()) {
                valid.message().send(p);
                return;
            }
            replaceHeldBook(replacement, ContractBook.reviewBook(company, terms));
            return;
        }
        if(stage == ContractBook.STAGE_REVIEW) {
            if(!company.isLeader(Members.key(p))) {
                Texts.send(p, "company.contract.publish-not-leader");
                return;
            }
            if(!ContractBook.matchesSnapshot(newMeta)) {
                Texts.send(p, "company.contract.tampered");
                replaceHeldBook(replacement, new ItemStack(Material.WRITABLE_BOOK));
                return;
            }
            Texts.send(p, "company.contract.choose-hirer");
            replaceHeldBook(replacement, ContractBook.reviewBook(company, terms));
            return;
        }
        if(stage == ContractBook.STAGE_AGREEMENT) {
            String contractId = ContractBook.contractId(newMeta);
            MercenaryContract contract = company.getContractHandler().getById(contractId);
            if(contract == null) {
                Texts.send(p, "company.contract.offer-gone");
                return;
            }
            if(!ContractBook.matchesSnapshot(newMeta)) {
                Texts.send(p, "company.contract.tampered");
                replaceHeldBook(replacement, new ItemStack(Material.WRITABLE_BOOK));
                return;
            }
            MercenaryResult result = company.getContractHandler()
                    .acceptAtHall(contractId, contract.getHirer(), p);
            result.message().send(p);
            if(!result.ok()) return;
            p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            Player leader = Members.player(company.getLeader());
            if(leader != null && leader.isOnline()) {
                result.message().send(leader);
                leader.playSound(leader, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            }
            replaceHeldBook(replacement, signedAgreement(company, contract, Members.name(p)));
        }
    }

    /** Keep delayed updates bound to the original inventory slot and its unchanged book. */
    private Consumer<ItemStack> bookReplacement(PlayerEditBookEvent event) {
        Player player = event.getPlayer();
        int slot = event.getSlot() == -1 ? 40 : event.getSlot();
        ItemStack original = player.getInventory().getItem(slot);
        ItemStack expected = original == null ? null : original.clone();
        return replacement -> {
            if (!player.isOnline() || expected == null || expected.getType() != Material.WRITABLE_BOOK) return;
            ItemStack current = player.getInventory().getItem(slot);
            if (current != null && current.getAmount() == expected.getAmount() && current.isSimilar(expected)) {
                player.getInventory().setItem(slot, replacement);
            }
        };
    }

    /** A signed book cannot be replaced in the same tick, so this waits one. */
    private void replaceHeldBook(Consumer<ItemStack> replacement, ItemStack book) {
        new BukkitRunnable() {
            @Override
            public void run() {
                replacement.accept(book);
            }
        }.runTaskLater(SimpleFactions.plugin, 1L);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private ItemStack signedAgreement(
            MercenaryCompany company, MercenaryContract contract, String signer) {
        ItemStack i = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta m = (BookMeta) i.getItemMeta();
        ItemStack agreement = ContractBook.agreementBook(contract);
        m.setPages(((BookMeta) agreement.getItemMeta()).getPages());
        String title = "§6Mercenary Contract §7"+Cache.getFantasyDate(System.currentTimeMillis());
        m.setDisplayName(title);
        m.setTitle(title);
        m.setAuthor(Members.display(company.getLeader())+" and "+signer);
        i.setItemMeta(m);
        return i;
    }

    @EventHandler
    public void depositMaterials(PlayerDepositMaterialsEvent e) {
        ItemStack i = e.getItem();
        Player p = e.getPlayer();
        Coin c = DenarEconomy.getMoneyManager().getCoin(i);
		if(c == null) return;
		if(c.canWithdraw()) return;
		if(!inFactionOrGuildBankChunk(p)) return;
        if (e.isCancelled()) return;
        Guild guild = FactionManager.getGuildByMember(Members.key(p));
        if (guild == null) return;
        if (net.tfminecraft.simplefactions.economy.TreasuryPhysical.material(p, e.getCharacter(), i, c.getValue()*i.getAmount(), guild))
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
    }

    @EventHandler
    public void bankPulse(PlayerBankPulseEvent e) {
        if(!isInBankChunk(e.getPlayer())) {
            e.setCancelled(true);
        }
    } 

    private boolean isInBankChunk(Player p) {
        Faction f = FactionManager.getByMember(Members.key(p));
        Guild g = FactionManager.getGuildByMember(Members.key(p));

        if (f == null && g == null) {
            Texts.send(p, "treasury.bank-no-guild");
            return false;
        }

        if (!inFactionOrGuildBankChunk(p)) {
            Texts.send(p, "treasury.bank-too-far");
            return false;
        }

        return true;
    }

    private boolean inFactionOrGuildBankChunk(Player p) {
        Faction f = FactionManager.getByMember(Members.key(p));
        Guild g = FactionManager.getGuildByMember(Members.key(p));
        Chunk playerChunk = p.getLocation().getChunk();

        if (f != null && f.getBank() != null && f.getBank().getChunk() != null
                && f.getBank().getChunk().equals(playerChunk)) {
            return true;
        }
        if (g != null && g.getBank() != null && g.getBank().getChunk() != null
                && g.getBank().getChunk().equals(playerChunk)) {
            return true;
        }
        return false;
    }
}
