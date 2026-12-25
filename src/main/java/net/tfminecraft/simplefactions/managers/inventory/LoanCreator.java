package net.tfminecraft.simplefactions.managers.inventory;

import net.kyori.adventure.text.Component;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.loans.CreditCalculator;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.guild.loans.LoanStatus;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.TLibs;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class LoanCreator {

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createLoansGivenButton(Guild guild) {
        ItemStack i = IconGetter.getIconOrDefault("loans_given", Material.BLACK_DYE);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.loan.given-name"));
        
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.loan.given-lore");
        lore.add("");
        MenuText.add(lore, "menu.loan.total-lent", "amount", String.format("%.2f", guild.getLoanHandler().getTotalLent()));
        lore.add("");
        MenuText.click(lore, "menu.click.view");
        
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createLoansTakenButton(Guild guild) {
        ItemStack i = IconGetter.getIconOrDefault("loans_taken", Material.BLACK_DYE);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.loan.taken-name"));
        
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.loan.taken-lore");
        lore.add("");
        MenuText.add(lore, "menu.loan.total-owed", "amount", Formatter.formatDouble(guild.getLoanHandler().getTotalOwed()));
        MenuText.add(lore, "menu.loan.daily-interest", "amount", Formatter.formatDouble(guild.getLoanHandler().getDailyInterestChange()));
        lore.add("");
        MenuText.click(lore, "menu.click.view");
        
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createIssueNewLoanButton() {
        ItemStack i = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.loan.issue-name"));
        
        List<String> lore = new ArrayList<>(MenuText.lines("menu.loan.issue-lore"));
        
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createLoanItem(Loan loan, boolean asIssuerView) {

        ItemStack item = new ItemStack(Material.WRITTEN_BOOK);
        ItemMeta meta = item.getItemMeta();

        // Determine perspective
        Object otherParty = Texts.name(asIssuerView ? loan.getBorrower().getName() : loan.getIssuer().getName());

        meta.setDisplayName(MenuText.name(asIssuerView ? "menu.loan.name-given" : "menu.loan.name-taken", "guild", otherParty));

        List<String> lore = new ArrayList<>();

        MenuText.add(lore, asIssuerView ? "menu.loan.borrower" : "menu.loan.issuer", "guild", otherParty);

        // Status
        if (loan.hasDefaulted()) {
            MenuText.add(lore, "menu.loan.in-default");
        } else if (loan.isPaidOff()) {
            MenuText.add(lore, "menu.loan.paid-off");
        } else if (loan.isOverdue()) {
            MenuText.add(lore, "menu.loan.overdue");
        }

        lore.add("");

        // Financials
        MenuText.add(lore, "menu.loan.amount", "amount", Formatter.formatDouble(loan.getAmount()));
        MenuText.add(lore, "menu.loan.paid", "amount", Formatter.formatDouble(loan.getPaid()));
        MenuText.add(lore, "menu.loan.owed", "amount", Formatter.formatDouble(loan.getTotalOwed()));

        if (loan.getUnpaidInterest() > 0) {
            MenuText.add(lore, "menu.loan.unpaid-interest", "amount", Formatter.formatDouble(loan.getUnpaidInterest()));
        }

        // Daily penalty (calculate once!)
        int dailyPenalty = CreditCalculator.calculateDailyOverduePenalty(loan);
        if (dailyPenalty < 0) {
            MenuText.add(lore, "menu.loan.daily-penalty", "points", dailyPenalty);
            MenuText.add(lore, "menu.loan.score-now", "score", score(loan));
        }

        lore.add("");

        // Interest
        MenuText.add(lore, "menu.loan.weekly-rate", "percent", Formatter.formatDouble(loan.getInterestRate()));
        MenuText.add(lore, "menu.loan.daily-interest", "amount", Formatter.formatDouble(loan.getDailyInterestChange()));
        MenuText.add(lore, "menu.loan.automatic", "answer", MenuText.coloured(MenuText.text(loan.isAutoPay() ? "menu.tick" : "menu.cross")));

        lore.add("");

        // Dates
        MenuText.add(lore, "menu.loan.issue-date", "date", formatDate(loan.getIssueDate()));
        MenuText.add(lore, "menu.loan.due-date", "date", formatDate(loan.getDueDate()));

        // Persistent data
        meta.getPersistentDataContainer().set(
                Keys.STRING_KEY,
                PersistentDataType.STRING,
                loan.getId()
        );

        if (!asIssuerView) {
            meta.getPersistentDataContainer().set(
                    Keys.SECONDARY_STRING_KEY,
                    PersistentDataType.STRING,
                    loan.getIssuer().getId()
            );
        }

        meta.setLore(lore);
        item.setItemMeta(meta);

        return item;
    }

    /** The borrower's credit score in its own colour, from red to green. */
    private static Component score(Loan loan) {
        return MenuText.coloured(loan.getBorrower().getLoanHandler().getCreditScoreString());
    }

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM")
                    .withZone(ZoneId.systemDefault());

    private String formatDate(long timestamp) {
        return DATE_FORMAT.format(Instant.ofEpochMilli(timestamp))
                + "/" + Cache.getFantasyYear(timestamp);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createPayOffLoanButton(Loan loan) {
        ItemStack i = TLibs.getItemAPI().getCreator().getItemFromPath("m.currency.pouch_of_coins");
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.loan.pay-name"));
        
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.loan.pay-lore");
        MenuText.add(lore, "menu.loan.total-owed", "amount", Formatter.formatDouble(loan.getTotalOwed()));
        if(loan.getStatus() != LoanStatus.PAID_OFF) {
            lore.add("");
            int bonus = CreditCalculator.calculatePayoffBonus(loan);
            if(bonus > 0) {
                MenuText.add(lore, "menu.loan.payoff-bonus", "points", bonus);
                MenuText.add(lore, "menu.loan.score-now", "score", score(loan));
            } else {
                MenuText.add(lore, "menu.loan.payoff-no-effect");
            }
        }
        lore.add("");
        MenuText.click(lore, "menu.click.pay");
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, loan.getId());
        meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, loan.getIssuer().getId());
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createToggleAutoPayButton(Loan loan, boolean button) {
        ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem(loan.isAutoPay() ? "mcicons:icon_confirm" : "mcicons:icon_cancel");
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name(button ? "menu.loan.automatic-toggle-name" : "menu.loan.automatic-name"));
        
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, loan.isAutoPay() ? "menu.loan.automatic-on" : "menu.loan.automatic-off");
        if(button) {
            MenuText.add(lore, "menu.loan.automatic-lore");
            lore.add("");
            MenuText.click(lore, "menu.click.toggle");
        }
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, loan.getId());
        meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, loan.getIssuer().getId());
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDefaultItem(Loan loan) {
        ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("iasurvival:sword_skin_bloodnite");
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name(loan.hasDefaulted() ? "menu.loan.resume-name" : "menu.loan.default-name"));
        
        List<String> lore = new ArrayList<>();
        if(loan.hasDefaulted()) {
            MenuText.add(lore, "menu.loan.resume-lore");
            lore.add("");
            MenuText.add(lore, "menu.loan.score-current", "score", score(loan));
        } else {
            MenuText.add(lore, "menu.loan.default-lore");
            lore.add("");
            MenuText.add(lore, "menu.loan.default-consequences");
            lore.add("");
            MenuText.add(lore, "menu.loan.default-warning");
            if(loan.getStatus() != LoanStatus.DEFAULTED) {
                lore.add("");
                int penalty = CreditCalculator.calculateDefaultPenalty(loan);
                if(penalty < 0) {
                    MenuText.add(lore, "menu.loan.default-penalty", "points", -penalty);
                    MenuText.add(lore, "menu.loan.score-now", "score", score(loan));
                } else {
                    MenuText.add(lore, "menu.loan.default-no-effect");
                }
            } else if(loan.getStatus() == LoanStatus.DEFAULTED) {
                lore.add("");
                MenuText.add(lore, "menu.loan.defaulted-before");
                lore.add("");
                MenuText.add(lore, "menu.loan.score-current", "score", score(loan));
            }
            lore.add("");
        }
        MenuText.click(lore, loan.hasDefaulted() ? "menu.click.resume-payments" : "menu.click.default");
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, loan.getId());
        meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, loan.getIssuer().getId());
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createPauseInterestItem(Loan loan) {
        ItemStack i = TLibs.getItemAPI().getCreator().getItemFromPath("m.currency.handful_of_coins");
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name(loan.isInterestPaused() ? "menu.loan.interest-resume-name" : "menu.loan.interest-pause-name"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, loan.isInterestPaused() ? "menu.loan.interest-paused" : "menu.loan.interest-running");
        MenuText.add(lore, "menu.loan.interest-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.toggle");
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, loan.getId());
        meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, loan.getIssuer().getId());
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createForgiveLoanItem(Loan loan) {
        ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("iasurvival:sword_skin_vyderlight");
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(MenuText.name(loan.isPaidOff() ? "menu.loan.settle-name" : "menu.loan.forgive-name"));
        
        List<String> lore = new ArrayList<>();
        if(loan.isPaidOff()) {
            MenuText.add(lore, "menu.loan.settle-lore");
        } else {
            MenuText.add(lore, "menu.loan.forgive-lore");
        }
        lore.add("");
        MenuText.click(lore, loan.isPaidOff() ? "menu.click.settle" : "menu.click.forgive");
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, loan.getId());
        meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, loan.getIssuer().getId());
        meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }
} 
