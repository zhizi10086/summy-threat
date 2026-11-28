package com.summy.threat.scaling;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static com.summy.threat.scaling.MobParticipation.ADVANCED;
import static com.summy.threat.scaling.MobParticipation.NATIVE;
import static com.summy.threat.scaling.MobParticipation.ORDINARY;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MobParticipationTest {
	@Test
	void aetherRoomBossesStayNativeWithoutAffectingTheQueen() {
		assertEquals(NATIVE, forId("aether:slider", false));
		assertEquals(NATIVE, forId("aether:sun_spirit", false));
		assertEquals(ADVANCED, forId("aether:valkyrie_queen", false));
	}

	@Test
	void ferrousWroughtnautNeedsTheVerifiedPatch() {
		assertEquals(NATIVE, forId("mowziesmobs:ferrous_wroughtnaut", false));
		assertEquals(ADVANCED, forId("mowziesmobs:ferrous_wroughtnaut", true));
	}

	@Test
	void immortalStaysNativeWithoutRestrictingTheRestOfEeeab() {
		assertEquals(NATIVE, forId("eeeabsmobs:immortal", false));
		assertEquals(ADVANCED, forId("eeeabsmobs:immortal_executioner", false));
	}

	@Test
	void mowzieNagaIsOrdinaryWithoutRestrictingOtherBosses() {
		assertEquals(ORDINARY, forId("mowziesmobs:naga", false));
		assertEquals(ADVANCED, forId("mowziesmobs:frostmaw", false));
		assertEquals(ADVANCED, forId("mowziesmobs:umvuthi", false));
		assertEquals(ADVANCED, forId("twilightforest:naga", false));
		assertEquals(ADVANCED, forId("twilightforest:lich", false));
	}

	@Test
	void youkaiHomecomingKeepsNativeCombatForTheWholeNamespace() {
		assertEquals(NATIVE, forId("youkaishomecoming:rumia", false));
		assertEquals(NATIVE, forId("youkaishomecoming:remilia_scarlet", false));
		assertEquals(ADVANCED, forId("other_mod:rumia", false));
	}

	@Test
	void sheltererAndItsDetachedFormKeepNativeCombat() {
		assertEquals(NATIVE, forId("stalwart_dungeons:shelterer", false));
		assertEquals(NATIVE, forId("stalwart_dungeons:shelterer_without_armor", false));
		assertEquals(ADVANCED, forId("stalwart_dungeons:awful_ghast", false));
		assertEquals(ADVANCED, forId("other_mod:shelterer", false));
	}

	private static MobParticipation forId(String id, boolean verifiedFkPatch) {
		return MobParticipation.forId(new ResourceLocation(id), verifiedFkPatch);
	}
}
