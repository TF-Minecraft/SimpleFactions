package net.tfminecraft.simplefactions.mercenary.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;

class MercenaryCompanyFormationTest {
    private double oldCost;
    private int oldSeconds;

    @BeforeEach
    void setUp() {
        oldCost = Cache.mercenaryFormationCost;
        oldSeconds = Cache.mercenaryFormationSeconds;
        Cache.mercenaryFormationCost = 100.0;
        Cache.mercenaryFormationSeconds = 2;
        CompanyFixture.installMercenaryPrototype();
    }

    @AfterEach
    void tearDown() {
        Cache.mercenaryFormationCost = oldCost;
        Cache.mercenaryFormationSeconds = oldSeconds;
        CompanyFixture.clearRegiments();
    }

    @Test
    void formationDebitsOnceAndOpensWithOneSlot() {
        CompanyFixture fixture = new CompanyFixture(500.0);

        MercenaryResult result = fixture.requestFormation("Ivar", "Hired Blades");

        assertTrue(result.ok());
        assertTrue(Said.text(result.message()).startsWith("Founding "), Said.text(result.message()));
        assertTrue(Said.text(result.message()).contains("Hired Blades"), Said.text(result.message()));
        assertTrue(Said.text(result.message()).contains("100.00d"), Said.text(result.message()));
        assertEquals(400.0, fixture.balance());
        MercenaryCompany company = fixture.company();
        assertNotNull(company);
        assertTrue(company.isForming());
        assertEquals(0, company.getSlots());

        company.tick();
        company.tick();

        assertTrue(company.isFormed());
        assertEquals(1, company.getSlots());
        assertEquals(400.0, fixture.balance());
        assertEquals(java.util.List.of("Ivar"), company.getEnlisted());
        assertEquals(1, company.getFilledSlots());
        assertFalse(company.hasFreeSlot());
    }

    @Test
    void formationIsDeniedWhileTheTreasuryCannotFundIt() {
        CompanyFixture fixture = new CompanyFixture(500.0);
        try (var treasury = org.mockito.Mockito.mockStatic(
                net.tfminecraft.simplefactions.economy.TreasuryActions.class)) {
            treasury.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.formation(
                    org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                    org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyDouble()))
                    .thenReturn(false);
            MercenaryResult result = MercenaryCompanyService.requestFormation(fixture.guild, "Ivar", "Hired Blades");
            assertFalse(result.ok());
            Said.refusal("Company formation is awaiting treasury recovery or could not be funded.", result.message());
        }
        assertNull(fixture.company(), "a denied formation must not attach a company");
        assertEquals(500.0, fixture.balance());
    }

    @Test
    void instantFormationEnlistsTheLeader() {
        Cache.mercenaryFormationSeconds = 0;
        CompanyFixture fixture = new CompanyFixture(500.0);

        fixture.requestFormation("Ivar", "Hired Blades");

        MercenaryCompany company = fixture.company();
        assertTrue(company.isFormed());
        assertTrue(company.isEnlisted("Ivar"));
        assertEquals(1, company.getFilledSlots());
    }

    @Test
    void leaderServingElsewhereLeavesTheFoundingSlotOpen() {
        CompanyFixture other = new CompanyFixture(500.0);
        other.requestFormation("Ivar", "Other Blades");
        other.company().tick();
        other.company().tick();
        CompanyFixture fixture = new CompanyFixture(500.0);
        CompanyFixture.registerGlobally(other.guild, fixture.guild);
        try {
            fixture.requestFormation("Ivar", "Hired Blades");
            fixture.company().tick();
            fixture.company().tick();

            assertTrue(fixture.company().isFormed());
            assertTrue(fixture.company().getEnlisted().isEmpty());
            assertTrue(fixture.company().hasFreeSlot());
        } finally {
            CompanyFixture.clearGlobalGuilds();
        }
    }

    @Test
    void canFoundChecksWithoutCharging() {
        CompanyFixture fixture = new CompanyFixture(500.0);

        MercenaryResult check = MercenaryCompanyService.canFound(fixture.guild, "Ivar", "Hired Blades");

        assertTrue(check.ok());
        assertEquals(500.0, fixture.balance());
        assertNull(fixture.company());
    }

    @Test
    void canFoundRefusesAFrozenFaction() {
        CompanyFixture fixture = new CompanyFixture(500.0);
        try (org.mockito.MockedStatic<net.tfminecraft.simplefactions.war.freeze.PreparationFreeze> freeze =
                org.mockito.Mockito.mockStatic(net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.class,
                        org.mockito.Mockito.CALLS_REAL_METHODS)) {
            freeze.when(() -> net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.block(
                    (net.tfminecraft.simplefactions.objects.Faction) org.mockito.ArgumentMatchers.any(),
                    org.mockito.ArgumentMatchers.eq(Reply.of("war.freeze.companies"))))
                    .thenReturn(Reply.of("war.freeze.buildup", "what", Reply.of("war.freeze.companies")));

            MercenaryResult check = MercenaryCompanyService.canFound(fixture.guild, "Ivar", "Hired Blades");

            assertFalse(check.ok());
            Said.refusal("Your war is in its buildup. No new mercenary companies can be started until the first battle.", check.message());
            assertEquals(500.0, fixture.balance());
            assertNull(fixture.company());
        }
    }

    @Test
    void canFoundRefusesAPoorGuild() {
        CompanyFixture fixture = new CompanyFixture(99.0);

        MercenaryResult check = MercenaryCompanyService.canFound(fixture.guild, "Ivar", "Hired Blades");

        assertFalse(check.ok());
        Said.refusal("Your guild bank needs 100.00d to found a company.", check.message());
    }

    @Test
    void secondRequestWhileFoundingIsRefusedWithoutCharging() {
        CompanyFixture fixture = new CompanyFixture(500.0);
        fixture.requestFormation("Ivar", "Hired Blades");

        MercenaryResult second = fixture.requestFormation("Ivar", "Second Blades");

        assertFalse(second.ok());
        Said.refusal("Your guild is already founding a mercenary company.", second.message());
        assertEquals(400.0, fixture.balance());
    }

    @Test
    void secondCompanyRefusedOnceTheFirstExists() {
        CompanyFixture fixture = new CompanyFixture(500.0);
        fixture.requestFormation("Ivar", "Hired Blades");
        fixture.company().tick();
        fixture.company().tick();

        MercenaryResult second = fixture.requestFormation("Ivar", "Second Blades");

        assertFalse(second.ok());
        Said.refusal("Your guild already has a mercenary company.", second.message());
        assertEquals(400.0, fixture.balance());
    }

    @Test
    void onlyTheGuildLeaderMayFound() {
        CompanyFixture fixture = new CompanyFixture(500.0);

        MercenaryResult result = fixture.requestFormation("Sigrun", "Hired Blades");

        assertFalse(result.ok());
        Said.refusal("Only the guild leader can found a mercenary company.", result.message());
        assertEquals(500.0, fixture.balance());
        assertNull(fixture.company());
    }

    @Test
    void tooPoorToFoundIsRefusedWithoutCharging() {
        CompanyFixture fixture = new CompanyFixture(99.0);

        MercenaryResult result = fixture.requestFormation("Ivar", "Hired Blades");

        assertFalse(result.ok());
        Said.refusal("Your guild bank needs 100.00d to found a company.", result.message());
        assertEquals(99.0, fixture.balance());
        assertNull(fixture.company());
    }

    @Test
    void unnamedCompanyIsRefused() {
        CompanyFixture fixture = new CompanyFixture(500.0);

        MercenaryResult result = fixture.requestFormation("Ivar", "   ");

        assertFalse(result.ok());
        Said.refusal("Give the company a name.", result.message());
        assertEquals(500.0, fixture.balance());
    }

    @Test
    void missingRegimentConfigRefusesFormation() {
        CompanyFixture.clearRegiments();
        CompanyFixture fixture = new CompanyFixture(500.0);

        MercenaryResult result = fixture.requestFormation("Ivar", "Hired Blades");

        assertFalse(result.ok());
        Said.refusal("Mercenary companies are not configured on this server.", result.message());
        assertEquals(500.0, fixture.balance());
    }

    @Test
    void leadershipFollowsTheGuildLeader() {
        CompanyFixture fixture = new CompanyFixture(500.0);
        fixture.requestFormation("Ivar", "Hired Blades");
        MercenaryCompany company = fixture.company();

        assertEquals("Ivar", company.getLeader());
        assertTrue(company.isLeader("Ivar"));
        assertFalse(company.isLeader("ivar"), "Member keys match exactly");

        fixture.setLeader("Sigrun");

        assertEquals("Sigrun", company.getLeader());
        assertFalse(company.isLeader("Ivar"));
        assertTrue(company.isLeader("Sigrun"));
    }
}
