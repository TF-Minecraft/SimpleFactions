package net.tfminecraft.simplefactions.government.movement;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.Said;

class MovementJoinCopyTest {

	@Test
	void notVassalSupporter_playerUsesYour() {
		Faction joining = mock(Faction.class);
		Faction host = mock(Faction.class);
		when(joining.getId()).thenReturn("Invaders");
		when(host.getId()).thenReturn("Lantan");

		Said.refusal("Your faction must be a vassal of the movement's faction to support it.",
				MovementJoinCopy.notVassalSupporter(false, joining, host));
	}

	@Test
	void notVassalSupporter_staffNamesIds() {
		Faction joining = mock(Faction.class);
		Faction host = mock(Faction.class);
		when(joining.getId()).thenReturn("Invaders");
		when(host.getId()).thenReturn("Lantan");

		Said.refusal("Invaders is not a vassal of Lantan.", MovementJoinCopy.notVassalSupporter(true, joining, host));
	}

	@Test
	void backerSameRealm_staffNamesIds() {
		Faction joining = mock(Faction.class);
		Faction host = mock(Faction.class);
		when(joining.getId()).thenReturn("Invaders");
		when(host.getId()).thenReturn("Lantan");

		Said.refusal("Invaders is in the same realm as Lantan and cannot be a foreign backer.",
				MovementJoinCopy.backerSameRealm(true, joining, host));
	}
}
