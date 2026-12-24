package net.tfminecraft.simplefactions.mercenary.contract;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.messages.Reply;

/**
 * Every rule a contract must pass before it is written, each with its own
 * refusal so a company knows which figure to change.
 */
public final class ContractValidator {
    private ContractValidator() {
    }

    /**
     * @param from when the window opens, used for the overlapping-window capacity check
     */
    public static MercenaryResult validate(
            ContractTerms terms, MercenaryCompany company, long from) {
        if (terms == null) {
            return MercenaryResult.deny(Reply.of("company.contract.terms-unreadable"));
        }
        if (company == null || !company.isFormed()) {
            return MercenaryResult.deny(Reply.of("company.contract.not-for-hire-yet"));
        }
        MercenaryResult prices = validatePrices(terms);
        if (!prices.ok()) return prices;

        MercenaryResult duration = validateDuration(terms);
        if (!duration.ok()) return duration;

        MercenaryResult refunds = validateRefunds(terms);
        if (!refunds.ok()) return refunds;

        return validateSlots(terms, company, from);
    }

    static MercenaryResult validatePrices(ContractTerms terms) {
        if (terms.pricePerSlotPerBattle() < Cache.mercenaryMinPricePerBattle) {
            return MercenaryResult.deny(Reply.of("company.contract.battle-price-too-low",
                    "price", Formatter.formatMoney(Cache.mercenaryMinPricePerBattle)));
        }
        if (terms.pricePerSlotPerDay() < Cache.mercenaryMinPricePerDay) {
            return MercenaryResult.deny(Reply.of("company.contract.day-price-too-low",
                    "price", Formatter.formatMoney(Cache.mercenaryMinPricePerDay)));
        }
        return MercenaryResult.allowed();
    }

    static MercenaryResult validateDuration(ContractTerms terms) {
        if (terms.durationDays() < 1) {
            return MercenaryResult.deny(Reply.of("company.contract.too-short"));
        }
        if (terms.durationDays() > Cache.mercenaryMaxContractDays) {
            return MercenaryResult.deny(Reply.of("company.contract.too-long",
                    "days", Cache.mercenaryMaxContractDays));
        }
        return MercenaryResult.allowed();
    }

    /**
     * The absence refund floor is the rule that keeps the incentive the right way
     * round. Refund a company less than it was paid for a battle and it earns more
     * per head by staying home than by fighting.
     */
    static MercenaryResult validateRefunds(ContractTerms terms) {
        if (terms.absenceRefundPerSlotPerBattle() < terms.pricePerSlotPerBattle()) {
            return MercenaryResult.deny(Reply.of("company.contract.absence-refund-too-low",
                    "price", Formatter.formatMoney(terms.pricePerSlotPerBattle())));
        }
        if (terms.breachRefund() < 0) {
            return MercenaryResult.deny(Reply.of("company.contract.breach-refund-negative"));
        }
        return MercenaryResult.allowed();
    }

    static MercenaryResult validateSlots(
            ContractTerms terms, MercenaryCompany company, long from) {
        if (terms.slots() < 1) {
            return MercenaryResult.deny(Reply.of("company.contract.no-slots"));
        }
        if (terms.slots() > company.getSlots()) {
            return MercenaryResult.deny(Reply.of("company.contract.too-many-slots",
                    "slots", MercenaryCompany.slots(company.getSlots())));
        }
        return SlotReservations.canPromise(
                company, terms.slots(), from, from + terms.durationMillis());
    }
}
