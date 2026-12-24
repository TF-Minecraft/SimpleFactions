package net.tfminecraft.simplefactions.vehicles;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard;
import net.tfminecraft.vehicleframework.vehicles.Vehicle;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import net.tfminecraft.vfbuilders.core.Blueprint;
import net.tfminecraft.vfbuilders.events.BeginVehicleConstructionEvent;

@ExtendWith(Said.class)
class VehicleConstructionFreezeTest {

	@Test
	void civilianBlueprintStillRequiresAnAvailableSlot() {
		Player builder = mock(Player.class);
		when(builder.getName()).thenReturn("Builder");
		Blueprint blueprint = mock(Blueprint.class);
		Vehicle cart = mock(Vehicle.class);
		when(blueprint.getVehicle()).thenReturn(cart);
		when(cart.getId()).thenReturn("cart");
		when(cart.isCivilian()).thenReturn(true);
		try (var freeze = mockStatic(PreparationFreeze.class, CALLS_REAL_METHODS);
				var slots = mockStatic(VehicleSlotGuard.class)) {
			freeze.when(() -> PreparationFreeze.freeze(org.mockito.Mockito.eq("Builder"),
					org.mockito.Mockito.any(java.time.Instant.class), org.mockito.Mockito.eq(false)))
					.thenReturn(new PreparationFreeze.Freeze(PreparationFreeze.Reason.BUILDUP, null));
			slots.when(() -> VehicleSlotGuard.checkCanBuild(builder, "cart"))
					.thenReturn(VehicleSlotGuard.CanBuildResult.OK, VehicleSlotGuard.CanBuildResult.TOTAL_LIMIT);
			var listener = new VehicleIntegrationListener();
			var allowed = new BeginVehicleConstructionEvent(builder, blueprint, null, null);
			listener.onBeginVehicleConstruction(allowed);
			org.junit.jupiter.api.Assertions.assertFalse(allowed.isCancelled());
			var full = new BeginVehicleConstructionEvent(builder, blueprint, null, null);
			listener.onBeginVehicleConstruction(full);
			assertTrue(full.isCancelled());
		}
	}

	@Test
	void aFrozenBuilderCannotStartAVehicle() {
		Player builder = mock(Player.class);
		when(builder.getName()).thenReturn("Builder");
		Blueprint blueprint = mock(Blueprint.class);
		when(blueprint.getId()).thenReturn("ship");
		BeginVehicleConstructionEvent event = new BeginVehicleConstructionEvent(builder, blueprint, null, null);
		try (MockedStatic<PreparationFreeze> freeze = mockStatic(PreparationFreeze.class, CALLS_REAL_METHODS)) {
			freeze.when(() -> PreparationFreeze.freeze(org.mockito.Mockito.eq("Builder"),
					org.mockito.Mockito.any(java.time.Instant.class), org.mockito.Mockito.eq(false)))
					.thenReturn(new PreparationFreeze.Freeze(PreparationFreeze.Reason.BUILDUP, null));

			new VehicleIntegrationListener().onBeginVehicleConstruction(event);
		}

		assertTrue(event.isCancelled());
		Said.refused(builder, "§cYour war is in its buildup. No new vehicles can be started until the first battle.");
	}
}
