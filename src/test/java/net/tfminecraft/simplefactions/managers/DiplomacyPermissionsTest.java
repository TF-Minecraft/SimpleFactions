package net.tfminecraft.simplefactions.managers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import net.tfminecraft.simplefactions.diplomacy.Attitude;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyAccess;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.request.RelationRequest;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.utils.Permissions;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DiplomacyPermissionsTest {
  private FactionDomainFixture fixture;
  private Field requestsField;
  private Object originalRequests;

  @BeforeEach
  void setup() throws Exception {
    fixture = new FactionDomainFixture();
    requestsField = RequestManager.class.getDeclaredField("requests");
    requestsField.setAccessible(true);
    originalRequests = requestsField.get(null);
    requestsField.set(null, new HashMap<>());
  }

  @AfterEach
  void close() throws Exception {
    try {
      if (requestsField != null) requestsField.set(null, originalRequests);
    } finally {
      if (fixture != null) fixture.close();
    }
  }

  private Attitude attitude(String id, int target, double cost) {
    YamlConfiguration yaml = new YamlConfiguration();
    yaml.set(id + ".name", id);
    yaml.set(id + ".target", target);
    yaml.set(id + ".cost", cost);
    Attitude attitude = new Attitude(id, yaml.getConfigurationSection(id));
    RelationLoader.attitudes.add(attitude);
    return attitude;
  }

  @Test
  void ordinaryMemberCannotChangeAttitudeRelationTradeOrTreatyOrSendRequests() {
    Faction origin = fixture.saved("origin", "Alice");
    origin.addMember("Member");
    Faction target = fixture.saved("target", "Bob");
    Player member = fixture.player("Member");
    Player bob = fixture.player("Bob");

    Attitude hostile = attitude("hostile", -50, 0);
    RelationType rival = fixture.relationType("rival", Map.of("name", "Rival"));
    RelationType ally = fixture.relationType("ally", Map.of("name", "Ally", "mutual", true));
    RelationType embargo =
        fixture.relationType(
            "embargo", Map.of("name", "Embargo", "trade-agreement", true, "blocks-shops", true));
    RelationType tradeDeal =
        fixture.relationType(
            "trade_deal", Map.of("name", "Trade Deal", "trade-agreement", true, "mutual", true));
    RelationType pact =
        fixture.relationType(
            "nap",
            Map.of(
                "name",
                "Non-Aggression Pact",
                "treaty",
                true,
                "mutual",
                true,
                "blocks-war",
                true,
                "cancel-notice-days",
                14));
    RelationType clearTreaty =
        fixture.relationType("clear_treaty", Map.of("name", "No Treaty", "treaty", true, "clear", true));

    assertFalse(DiplomacyAccess.canManage(member, origin));
    assertFalse(RelationManager.setAttitude(member, hostile, target, origin));
    assertSame(RelationLoader.getDefaultAttitude(), origin.getRelation(target.getId()).getAttitude());

    assertFalse(RelationManager.setRelation(member, rival, target, origin, true, false));
    assertSame(RelationLoader.getDefaultType(), origin.getRelation(target.getId()).getType());

    assertDoesNotThrow(() -> RelationManager.setRelation(member, ally, target, origin, true));
    assertFalse(RequestManager.hasRequest(bob));
    assertSame(RelationLoader.getDefaultType(), origin.getRelation(target.getId()).getType());

    assertDoesNotThrow(() -> RelationManager.setTradeRelation(member, embargo, target, origin, true));
    assertNull(origin.getDiplomacyHandler().getTradeRelation(target.getId()));

    assertDoesNotThrow(() -> RelationManager.setTradeRelation(member, tradeDeal, target, origin, true));
    assertFalse(RequestManager.hasRequest(bob));
    assertNull(origin.getDiplomacyHandler().getTradeRelation(target.getId()));

    assertDoesNotThrow(() -> RelationManager.setTreatyRelation(member, pact, target, origin, true));
    assertFalse(RequestManager.hasRequest(bob));
    assertNull(origin.getDiplomacyHandler().getTreatyRelation(target.getId()));

    // Member also cannot end leader's embargo or give notice / clear / withdraw a leader's treaty.
    RelationManager.setTradeRelationForced(embargo, target, origin);
    assertFalse(RelationManager.endTradeRelation(member, target, origin));
    assertSame(embargo, origin.getDiplomacyHandler().getTradeRelation(target.getId()));

    RelationManager.setTreatyRelationForced(pact, target, origin);
    RelationManager.setTreatyRelation(member, clearTreaty, target, origin, true);
    assertSame(pact, origin.getDiplomacyHandler().getTreatyRelation(target.getId()));
    assertNull(RelationManager.treatyNoticeEnd(origin, target));

    // Recipient never received any request or false notification.
    Said.parts(0, bob, "requesting");
    Said.parts(0, member, "Sent a request");
    Said.parts(8, member, "Only the faction leader can manage diplomacy");
  }

  @Test
  void wrongFactionLeaderAndRevokedLeaderCannotMutateOriginDiplomacy() {
    Faction origin = fixture.saved("origin", "Alice");
    Faction target = fixture.saved("target", "Bob");
    Faction outsider = fixture.saved("outsider", "Cara");
    Player alice = fixture.player("Alice");
    Player cara = fixture.player("Cara");

    RelationType embargo =
        fixture.relationType("embargo", Map.of("name", "Embargo", "trade-agreement", true));
    Attitude friendly = attitude("friendly", 20, 0);

    // Leader of another faction cannot act on origin's behalf.
    assertFalse(DiplomacyAccess.canManage(cara, origin));
    assertFalse(RelationManager.setAttitude(cara, friendly, target, origin));
    RelationManager.setTradeRelation(cara, embargo, target, origin, true);
    assertNull(origin.getDiplomacyHandler().getTradeRelation(target.getId()));
    assertNull(outsider.getDiplomacyHandler().getTradeRelation(target.getId()));

    // Revoked leader loses write authority immediately.
    origin.addMember("NewLeader");
    origin.setLeader("NewLeader");
    assertFalse(DiplomacyAccess.canManage(alice, origin));
    assertFalse(RelationManager.setAttitude(alice, friendly, target, origin));
    RelationManager.setTradeRelation(alice, embargo, target, origin, true);
    assertNull(origin.getDiplomacyHandler().getTradeRelation(target.getId()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"relation", "trade", "treaty"})
  void duplicateRequestWhileRecipientBusyDoesNotSendFalseSuccessOrSpamRecipient(String kind) {
    Faction origin = fixture.saved("origin", "Alice");
    Faction target = fixture.saved("target", "Bob");
    Faction third = fixture.saved("third", "Cara");
    Player alice = fixture.player("Alice");
    Player bob = fixture.player("Bob");
    Player cara = fixture.player("Cara");

    RelationType firstType =
        fixture.relationType(
            kind + "_first",
            Map.of(
                "name",
                "First",
                "mutual",
                true,
                "trade-agreement",
                kind.equals("trade"),
                "treaty",
                kind.equals("treaty")));
    RelationType secondType =
        fixture.relationType(
            kind + "_second",
            Map.of(
                "name",
                "Second",
                "mutual",
                true,
                "trade-agreement",
                kind.equals("trade"),
                "treaty",
                kind.equals("treaty")));

    // First request queues normally.
    send(kind, alice, firstType, target, origin);
    RelationRequest queued =
        assertInstanceOf(RelationRequest.class, RequestManager.getRequest(bob));
    assertSame(firstType, queued.getType());
    assertEquals(target.getId(), queued.getTargetFactionId());
    Said.part(alice, "Sent a request");
    Said.part(bob, "is requesting");

    // Second concurrent request to the same recipient must fail cleanly with request.busy.
    Said.clear();
    send(kind, cara, secondType, target, third);
    assertSame(queued, RequestManager.getRequest(bob));
    Said.parts(0, cara, "Sent a request");
    Said.part(cara, "already considering another request");
    Said.parts(0, bob, "is requesting");
  }

  @ParameterizedTest
  @ValueSource(strings = {"relation", "trade", "treaty"})
  void leaderWhoSwitchedFactionsCannotAcceptRequestIntendedForFormerFaction(String kind) {
    Faction origin = fixture.saved("origin", "Alice");
    Faction formerTarget = fixture.saved("former", "Bob");
    Faction otherFaction = fixture.saved("other", "Cara");
    Player alice = fixture.player("Alice");
    Player bob = fixture.player("Bob");

    RelationType pact =
        fixture.relationType(
            kind + "_pact",
            Map.of(
                "name",
                "Pact",
                "mutual",
                true,
                "trade-agreement",
                kind.equals("trade"),
                "treaty",
                kind.equals("treaty")));

    send(kind, alice, pact, formerTarget, origin);
    assertTrue(RequestManager.hasRequest(bob));

    // Bob leaves formerTarget and becomes leader of otherFaction before accepting.
    formerTarget.addMember("Replacement");
    formerTarget.setLeader("Replacement");
    otherFaction.addMember("Bob");
    otherFaction.setLeader("Bob");

    Said.clear();
    RequestManager.accept(bob);
    assertFalse(RequestManager.hasRequest(bob));
    Said.part(bob, "no longer valid");
    assertNotSame(pact, selected(kind, origin, otherFaction));
    assertNotSame(pact, selected(kind, otherFaction, origin));
    assertNotSame(pact, selected(kind, origin, formerTarget));
  }

  @Test
  void missingActorAndAdminCommandAreHandledSafely() {
    Faction origin = fixture.saved("origin", "Alice");
    Faction target = fixture.saved("target", "Bob");
    Player staff = fixture.player("Staff");
    Player nonStaff = fixture.player("NonStaff");
    when(staff.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
    when(nonStaff.hasPermission(Permissions.Permission_Admin)).thenReturn(false);

    RelationType ally = fixture.relationType("ally", Map.of("name", "Ally", "mutual", true));
    RelationType tradeDeal =
        fixture.relationType(
            "trade_deal", Map.of("name", "Trade Deal", "trade-agreement", true, "mutual", true));
    RelationType pact =
        fixture.relationType("pact", Map.of("name", "Pact", "treaty", true, "mutual", true));

    // Null sender with check=true does not NPE.
    assertDoesNotThrow(() -> RelationManager.setRelation(null, ally, target, origin, true));
    assertDoesNotThrow(() -> RelationManager.setTradeRelation(null, tradeDeal, target, origin, true));
    assertDoesNotThrow(() -> RelationManager.setTreatyRelation(null, pact, target, origin, true));

    // Staff admin command succeeds; non-admin is rejected.
    assertFalse(RelationManager.setRelationByAdmin(nonStaff, ally, target, origin));
    assertNotSame(ally, origin.getRelation(target.getId()).getType());

    assertTrue(RelationManager.setRelationByAdmin(staff, ally, target, origin));
    assertSame(ally, origin.getRelation(target.getId()).getType());
  }

  @ParameterizedTest
  @ValueSource(strings = {"relation", "trade", "treaty"})
  void originLeadershipTransferInvalidatesPendingDiplomacyRequest(String kind) {
    Faction origin = fixture.saved("origin", "Alice");
    Faction target = fixture.saved("target", "Bob");
    Player alice = fixture.player("Alice");
    Player bob = fixture.player("Bob");

    RelationType pact =
        fixture.relationType(
            kind + "_transfer",
            Map.of(
                "name",
                "Pact",
                "mutual",
                true,
                "trade-agreement",
                kind.equals("trade"),
                "treaty",
                kind.equals("treaty")));

    send(kind, alice, pact, target, origin);
    assertTrue(RequestManager.hasRequest(bob));

    // Origin transfers leadership before target accepts.
    origin.addMember("Successor");
    origin.setLeader("Successor");

    Said.clear();
    RequestManager.accept(bob);
    assertFalse(RequestManager.hasRequest(bob));
    Said.part(bob, "no longer valid");
    assertNotSame(pact, selected(kind, origin, target));
    assertNotSame(pact, selected(kind, target, origin));
  }

  @ParameterizedTest
  @ValueSource(strings = {"relation", "trade", "treaty"})
  void dissolvedVassalGuildTransferCannotBindOverlordOnAcceptance(String kind) {
    Faction overlord = fixture.saved("overlord", "OverlordLeader");
    Faction vassal = fixture.saved("vassal", "Alice");
    Faction target = fixture.saved("target", "Bob");
    Player alice = fixture.player("Alice");
    Player bob = fixture.player("Bob");

    RelationType pact =
        fixture.relationType(
            kind + "_vassal",
            Map.of(
                "name",
                "Pact",
                "mutual",
                true,
                "trade-agreement",
                kind.equals("trade"),
                "treaty",
                kind.equals("treaty")));

    send(kind, alice, pact, target, vassal);
    RelationRequest queued =
        assertInstanceOf(RelationRequest.class, RequestManager.getRequest(bob));
    assertEquals(vassal.getId(), queued.getOriginFactionId());

    // Simulate vassal dissolving and its main guild transferring to the overlord.
    queued.getSender().setHost(overlord);
    overlord.getGuildHandler().addGuild(queued.getSender());
    FactionManager.factions.remove(vassal);
    assertSame(overlord, queued.getFaction());

    Said.clear();
    RequestManager.accept(bob);
    assertFalse(RequestManager.hasRequest(bob));
    Said.part(bob, "no longer valid");
    assertNotSame(pact, selected(kind, overlord, target));
    assertNotSame(pact, selected(kind, target, overlord));
  }

  @Test
  void nullSelfAndMissingRequestBoundariesAreHandledCleanly() {
    Faction origin = fixture.saved("origin", "Alice");
    Player alice = fixture.player("Alice");
    Attitude hostile = attitude("hostile", -50, 0);
    RelationType embargo =
        fixture.relationType("embargo", Map.of("name", "Embargo", "trade-agreement", true));
    RelationType pact = fixture.relationType("pact", Map.of("name", "Pact", "treaty", true));

    assertFalse(DiplomacyAccess.canManage((Player) null, origin));
    assertFalse(DiplomacyAccess.canManage(alice, null));
    assertFalse(DiplomacyAccess.canManage((String) null, origin));

    assertFalse(RelationManager.setAttitude(alice, hostile, origin, origin));
    RelationManager.setTradeRelation(alice, null, origin, origin, true);
    RelationManager.setTradeRelation(alice, embargo, origin, origin, true);
    RelationManager.setTreatyRelation(alice, null, origin, origin, true);
    RelationManager.setTreatyRelation(alice, pact, origin, origin, true);
    assertNull(origin.getDiplomacyHandler().getTradeRelation(origin.getId()));
    assertNull(origin.getDiplomacyHandler().getTreatyRelation(origin.getId()));

    // Calling accept helpers when no RelationRequest is queued is a safe no-op.
    assertDoesNotThrow(() -> RelationManager.acceptRequest(alice));
    assertDoesNotThrow(() -> RelationManager.acceptTradeRequest(alice));
    assertDoesNotThrow(() -> RelationManager.acceptTreatyRequest(alice));
  }

  private void send(String kind, Player player, RelationType type, Faction target, Faction origin) {
    switch (kind) {
      case "trade" -> RelationManager.setTradeRelation(player, type, target, origin, true);
      case "treaty" -> RelationManager.setTreatyRelation(player, type, target, origin, true);
      default -> RelationManager.setRelation(player, type, target, origin, true);
    }
  }

  private RelationType selected(String kind, Faction from, Faction to) {
    return switch (kind) {
      case "trade" -> from.getDiplomacyHandler().getTradeRelation(to.getId());
      case "treaty" -> from.getDiplomacyHandler().getTreatyRelation(to.getId());
      default -> from.getRelation(to.getId()).getType();
    };
  }
}
