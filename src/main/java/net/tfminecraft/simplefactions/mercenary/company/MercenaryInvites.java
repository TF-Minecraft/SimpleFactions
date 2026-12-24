package net.tfminecraft.simplefactions.mercenary.company;

import net.tfminecraft.simplefactions.identity.Members;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.RequestManager;
import net.tfminecraft.simplefactions.objects.request.MercenaryInviteRequest;
import net.tfminecraft.simplefactions.objects.request.Request;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.messages.Texts;

/** Chat side of enlistment: invites, acceptance, and refusal. */
public final class MercenaryInvites {
    private MercenaryInvites() {
    }

    public static void invite(Player leader, String targetName) {
        Guild guild = net.tfminecraft.simplefactions.managers.FactionManager
                .getGuildByLeader(Members.key(leader));
        // Tells the leader when nobody online matches the name.
        Player target = Members.resolveOnline(leader, targetName);
        if (target == null) {
            return;
        }
        String targetKey = Members.key(target);
        MercenaryResult check = MercenaryCompanyService
                .canInvite(guild, Members.key(leader), targetKey);
        if (!check.ok()) {
            check.message().send(leader);
            return;
        }
        if (targetKey == null) {
            Texts.send(leader, "company.enlist.no-character", "player", target.getName());
            return;
        }
        MercenaryCompany company = guild.getCompany();
        MercenaryInviteRequest invitation = new MercenaryInviteRequest(company);
        RequestManager.addRequest(leader, target, invitation);
        if (RequestManager.getRequest(target) != invitation) {
            return;
        }
        Texts.send(leader, "company.enlist.invited", "player", Members.name(target), "company", Texts.name(company.getName()));
        Texts.send(target, "company.enlist.you-are-invited",
                "leader", Members.name(leader), "company", Texts.name(company.getName()));
        Texts.send(target, "company.enlist.how-to-answer");
    }

    public static void accept(Player player) {
        MercenaryInviteRequest request = pending(player);
        if (request == null) {
            Texts.send(player, "company.enlist.none-to-accept");
            return;
        }
        MercenaryCompany company = request.getCompany();
        if (company.getGuild().getCompany() != company) {
            RequestManager.remove(player);
            Texts.send(player, "company.enlist.expired");
            return;
        }
        MercenaryResult result = MercenaryCompanyService.join(company, Members.key(player));
        result.message().send(player);
        RequestManager.remove(player);
        if (!result.ok()) {
            return;
        }
        Members.online(request.getCompany().getLeader()).ifPresent(leaderPlayer ->
                Texts.send(leaderPlayer, "company.member-joined", "player", Members.name(player)));
    }

    public static void decline(Player player) {
        MercenaryInviteRequest request = pending(player);
        if (request == null) {
            Texts.send(player, "company.enlist.none-to-decline");
            return;
        }
        RequestManager.remove(player);
        Texts.send(player, "company.enlist.declined-yours", "company", Texts.name(request.getCompany().getName()));
        Members.online(request.getCompany().getLeader()).ifPresent(leaderPlayer ->
                Texts.send(leaderPlayer, "company.enlist.declined", "player", Members.name(player)));
    }

    private static MercenaryInviteRequest pending(Player player) {
        Request request = RequestManager.getRequest(player);
        return request instanceof MercenaryInviteRequest invite ? invite : null;
    }
}
