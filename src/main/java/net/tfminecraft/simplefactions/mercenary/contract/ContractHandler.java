package net.tfminecraft.simplefactions.mercenary.contract;

import net.tfminecraft.simplefactions.war.history.WarVoting;
import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * The contracts a company holds, in the shape of
 * {@link net.tfminecraft.simplefactions.guild.loans.LoanHandler}: the company owns
 * the map, and a hiring faction finds its contracts by scanning companies.
 */
public class ContractHandler {
    private final MercenaryCompany company;
    private final Map<String, MercenaryContract> contracts = new LinkedHashMap<>();

    public ContractHandler(MercenaryCompany company) {
        this.company = company;
    }

    public MercenaryCompany getCompany() {
        return company;
    }

    public void add(MercenaryContract contract) {
        if (contract == null) return;
        contracts.put(contract.getId(), contract);
    }

    public void remove(String id) {
        contracts.remove(id);
    }

    public MercenaryContract getById(String id) {
        if (id == null) return null;
        for (MercenaryContract c : contracts.values()) {
            if (c.getId().equalsIgnoreCase(id)) return c;
        }
        return null;
    }

    public List<MercenaryContract> getAll() {
        return new ArrayList<>(contracts.values());
    }

    public List<MercenaryContract> getActive() {
        List<MercenaryContract> list = new ArrayList<>();
        for (MercenaryContract c : contracts.values()) {
            if (c.isActive()) list.add(c);
        }
        return list;
    }

    public List<MercenaryContract> getOffered() {
        List<MercenaryContract> list = new ArrayList<>();
        for (MercenaryContract c : contracts.values()) {
            if (c.isOffered()) list.add(c);
        }
        return list;
    }

    /** Offered and active both hold slots, so both matter to the reservation calendar. */
    public List<MercenaryContract> getReserving() {
        List<MercenaryContract> list = new ArrayList<>();
        for (MercenaryContract c : contracts.values()) {
            if (c.reservesSlots()) list.add(c);
        }
        return list;
    }

    public List<MercenaryContract> getForFaction(Faction faction) {
        List<MercenaryContract> list = new ArrayList<>();
        for (MercenaryContract c : contracts.values()) {
            if (c.isHirer(faction)) list.add(c);
        }
        return list;
    }

    public boolean hasActiveFor(Faction faction) {
        for (MercenaryContract c : contracts.values()) {
            if (c.isActive() && c.isHirer(faction)) return true;
        }
        return false;
    }

    /* =====================================================
     * Transitions
     * ===================================================== */

    /** An offer and why it was or was not written. */
    public record Offer(MercenaryResult result, MercenaryContract contract) {
        public boolean ok() {
            return result.ok();
        }

        public Reply message() {
            return result.message();
        }
    }

    public Offer offer(Faction hirer, ContractTerms terms) {
        return offer(hirer, ContractKind.MERCENARY, terms, System.currentTimeMillis());
    }

    /**
     * Writes an offer, which immediately holds its slots. The terms are validated
     * and loyalty is checked here rather than at acceptance, so a company cannot
     * dangle an offer it was never allowed to make.
     */
    public Offer offer(Faction hirer, ContractKind kind, ContractTerms terms, long now) {
        if (hirer == null) {
            return new Offer(MercenaryResult.deny(Reply.of("company.contract.faction-gone")), null);
        }
        MercenaryResult valid = ContractValidator.validate(terms, company, now);
        if (!valid.ok()) return new Offer(valid, null);

        MercenaryResult loyal = MercenaryLoyalty.canServe(company, hirer);
        if (!loyal.ok()) return new Offer(loyal, null);
        MercenaryResult alongside = MercenaryLoyalty.canServeAlongside(company, hirer);
        if (!alongside.ok()) return new Offer(alongside, null);

        MercenaryContract contract = new MercenaryContract(company, hirer, kind, terms, now);
        add(contract);
        return new Offer(MercenaryResult.ok(Reply.of("company.contract.offer-sent", "faction", Texts.name(hirer.getName()))), contract);
    }

    /**
     * The hiring faction accepts. Capacity is not re-checked because the offer has
     * been holding those slots all along; loyalty is, because the world moves.
     */
    public MercenaryResult acceptAtHall(String contractId, Faction hirer, Player signer) {
        MercenaryResult permission = MercenaryMarket.canSign(company, signer);
        if (!permission.ok()) return permission;
        return accept(contractId, hirer, Members.key(signer));
    }

    public MercenaryResult accept(String contractId, Faction hirer, String signer) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!contract.isOffered()) {
            return MercenaryResult.deny(Reply.of("company.contract.offer-closed"));
        }
        if (!contract.isHirer(hirer)) {
            return MercenaryResult.deny(Reply.of("company.contract.offer-not-yours"));
        }
        if (contract.isOfferExpired()) {
            expire(contract);
            return MercenaryResult.deny(Reply.of("company.contract.offer-lapsed"));
        }
        if (hirer.getGovernment() == null || !hirer.getGovernment().isCouncilMember(signer)) {
            return MercenaryResult.deny(Reply.of("company.contract.sign-not-in-government"));
        }
        MercenaryResult loyal = MercenaryLoyalty.canServe(company, hirer);
        if (!loyal.ok()) {
            expire(contract);
            return loyal;
        }
        MercenaryResult alongside = MercenaryLoyalty.canServeAlongside(company, hirer);
        if (!alongside.ok()) {
            expire(contract);
            return alongside;
        }
        contract.activate();
        // The company now votes on the hirer's battles.
        WarVoting.mercenaryVotersChanged(hirer);
        return MercenaryResult.ok(Reply.of("company.contract.signed", "company", Texts.name(company.getName())));
    }

    /** The hirer refuses, or the company withdraws. Either way the hold is released. */
    public MercenaryResult decline(String contractId) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!contract.isOffered()) {
            return MercenaryResult.deny(Reply.of("company.contract.offer-closed"));
        }
        expire(contract);
        return MercenaryResult.ok(Reply.of("company.contract.offer-declined"));
    }

    private void expire(MercenaryContract contract) {
        contract.finish(ContractStatus.TERMINATED);
    }

    /**
     * The company leader offers a new slot count on an active contract. Nothing
     * about the signed terms changes until the hiring government accepts. An
     * increase holds the extra slots immediately; a decrease holds nothing.
     */
    public MercenaryResult proposeSlots(String contractId, String actor, int slots, long now) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.not-leader"));
        }
        if (!contract.isActive()) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.not-active"));
        }
        contract.takeExpiredSlotChange(now);
        if (contract.hasPendingSlots(now)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.already-waiting"));
        }
        if (now >= contract.getDueDate()) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.contract-over"));
        }
        if (slots < 1) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.too-few"));
        }
        if (slots == contract.getSlots()) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.same"));
        }
        int room = SlotReservations.maxForAmendment(company, contract, now);
        if (slots > room) {
            int more = Math.max(0, room - contract.getSlots());
            if (more == 0) {
                return MercenaryResult.deny(Reply.of("company.contract.slots.none-free"));
            }
            return MercenaryResult.deny(more == 1 ? Reply.of("company.contract.slots.one-free")
                    : Reply.of("company.contract.slots.some-free", "count", more));
        }
        int from = contract.getSlots();
        contract.offerSlotChange(slots, now + MercenaryContract.OFFER_WINDOW_MS);
        Faction hirer = contract.getHirer();
        tellGovernment(hirer, Reply.of("company.contract.slots.offered", "company", Texts.name(company.getName()),
                "from", from, "slots", slots,
                "day", Formatter.formatMoney(contract.getPricePerSlotPerDay() * slots),
                "battle", Formatter.formatMoney(contract.getPricePerSlotPerBattle() * slots)));
        return MercenaryResult.ok(Reply.of("company.contract.slots.offer-sent", "faction", hirerName(hirer)));
    }

    /** The company leader takes the offer back. The signed slot count stays. */
    public MercenaryResult withdrawSlots(String contractId, String actor, long now) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.withdraw-not-leader"));
        }
        if (!contract.hasPendingSlots(now)) {
            contract.takeExpiredSlotChange(now);
            return MercenaryResult.deny(Reply.of("company.contract.slots.none-waiting"));
        }
        int slots = contract.getPendingSlots(now);
        contract.clearPendingSlots();
        tellGovernment(contract.getHirer(), Reply.of("company.contract.slots.offer-withdrawn", "company", Texts.name(company.getName()),
                "slots", slots));
        return MercenaryResult.ok(Reply.of("company.contract.slots.withdrawn"));
    }

    /**
     * The hiring government accepts. Refused while one of their battles has
     * started, because that battle is already using the old slot count.
     */
    public MercenaryResult acceptSlots(String contractId, Faction hirer, String signer, long now) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!contract.isActive()) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.not-running"));
        }
        if (!contract.isHirer(hirer)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.not-yours"));
        }
        if (!contract.hasPendingSlots(now)) {
            contract.takeExpiredSlotChange(now);
            return MercenaryResult.deny(Reply.of("company.contract.slots.lapsed"));
        }
        if (hirer.getGovernment() == null || !hirer.getGovernment().isCouncilMember(signer)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.accept-not-in-government"));
        }
        if (ContractBattleGate.hirerIsFighting(hirer)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.in-battle"));
        }
        int slots = contract.getPendingSlots(now);
        if (slots > SlotReservations.maxForAmendment(company, contract, now)) {
            contract.clearPendingSlots();
            tell(company.getLeader(), Reply.of("company.contract.slots.dropped", "faction", hirerName(hirer)));
            return MercenaryResult.deny(Reply.of("company.contract.slots.no-room"));
        }
        contract.applyPendingSlots(now);
        tell(company.getLeader(), Reply.of("company.contract.slots.accepted", "faction", Texts.name(hirer.getName()), "slots", slots));
        return MercenaryResult.ok(Reply.of("company.contract.slots.accepted-yours", "slots", slots));
    }

    /** The hiring government refuses. The signed slot count stays. */
    public MercenaryResult declineSlots(String contractId, Faction hirer, String signer, long now) {
        MercenaryContract contract = getById(contractId);
        if (contract == null) {
            return MercenaryResult.deny(Reply.of("company.contract.gone"));
        }
        if (!contract.isHirer(hirer)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.not-yours"));
        }
        if (!contract.hasPendingSlots(now)) {
            contract.takeExpiredSlotChange(now);
            return MercenaryResult.deny(Reply.of("company.contract.slots.none-waiting"));
        }
        if (hirer.getGovernment() == null || !hirer.getGovernment().isCouncilMember(signer)) {
            return MercenaryResult.deny(Reply.of("company.contract.slots.decline-not-in-government"));
        }
        int slots = contract.getPendingSlots(now);
        contract.clearPendingSlots();
        tell(company.getLeader(), Reply.of("company.contract.slots.refused", "faction", Texts.name(hirer.getName()), "slots", slots));
        return MercenaryResult.ok(Reply.of("company.contract.slots.declined"));
    }

    /**
     * A company that shrank can no longer cover a pending increase. The signed
     * contract stays; only the unaccepted extra is released.
     */
    public List<MercenaryContract> lapseAmendmentsThatNoLongerFit(long now) {
        List<MercenaryContract> lapsed = new ArrayList<>();
        for (MercenaryContract c : getActive()) {
            Integer pending = c.getPendingSlots(now);
            if (pending == null || pending <= c.getSlots()) continue;
            if (pending <= SlotReservations.maxForAmendment(company, c, now)) continue;
            c.clearPendingSlots();
            lapsed.add(c);
            Faction hirer = c.getHirer();
            tell(company.getLeader(), Reply.of("company.contract.slots.dropped", "faction", hirerName(hirer)));
            tellGovernment(hirer, Reply.of("company.contract.slots.dropped-yours", "company", Texts.name(company.getName())));
        }
        return lapsed;
    }

    /** Driven from {@code MercenaryCompany.tick()}; a lapsed offer frees its slots. */
    public List<MercenaryContract> tickExpiry() {
        List<MercenaryContract> lapsed = new ArrayList<>();
        for (MercenaryContract c : new ArrayList<>(contracts.values())) {
            if (!c.isOfferExpired()) continue;
            expire(c);
            lapsed.add(c);
        }
        return lapsed;
    }

    /** A slot change that was not accepted within a day releases its hold. */
    public List<MercenaryContract> tickAmendments(long now) {
        List<MercenaryContract> lapsed = new ArrayList<>();
        for (MercenaryContract c : new ArrayList<>(contracts.values())) {
            if (!c.takeExpiredSlotChange(now)) continue;
            lapsed.add(c);
            Faction hirer = c.getHirer();
            tell(company.getLeader(), Reply.of("company.contract.slots.offer-lapsed", "faction", hirerName(hirer)));
            tellGovernment(hirer, Reply.of("company.contract.slots.offer-lapsed-yours", "company", Texts.name(company.getName())));
        }
        return lapsed;
    }

    private static Object hirerName(Faction hirer) {
        return hirer == null ? Reply.of("company.contract.nameless-hirer") : Texts.name(hirer.getName());
    }

    private static void tell(String player, Reply message) {
        if (player == null || message == null || SimpleFactions.plugin == null) return;
        Members.online(player).ifPresent(online -> message.send(online));
    }

    private static void tellGovernment(Faction hirer, Reply message) {
        if (hirer == null || hirer.getGovernment() == null || SimpleFactions.plugin == null) return;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online != null && hirer.getGovernment().isCouncilMember(Members.key(online))) {
                message.send(online);
            }
        }
    }
}
