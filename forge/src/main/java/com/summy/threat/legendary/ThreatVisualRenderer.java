package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** 客户端按视觉 ID 和角色绘制图元。 */
public final class ThreatVisualRenderer extends EntityRenderer<ThreatVisualEntity> {
	private static final ResourceLocation BEAM = texture("beam");
	private static final ResourceLocation JADE_BEAM = texture("jade_beam");
	private static final ResourceLocation JADE_ORB = texture("jade_orb");
	private static final ResourceLocation DRAGON_WAVE = texture("dragon_lair_wave");
	private static final ResourceLocation DECAY_WAVE = texture("decay_tide_wave");
	private static final ResourceLocation SHARD = texture("shard");
	private static final ResourceLocation COLUMN = texture("column");
	private static final ResourceLocation CLOUD = texture("cloud");
	private static final ResourceLocation POISON_CLOUD = texture("poison_cloud_v3");
	private static final ResourceLocation VAMPIRE_CLOUD = texture("vampire_cloud_v2");
	private static final ResourceLocation MAGNET_CLOUD = texture("magnet_cloud_v2");
	private static final ResourceLocation DIRECTION = texture("direction_strip");
	private static final ResourceLocation CRACK = texture("crack");
	private static final ResourceLocation COLLAPSE_MARK_CRACK = texture("ground_crack_a");
	private static final ResourceLocation TECTONIC_RUPTURE_CRACK = texture("ground_crack_b_v2");
	private static final ResourceLocation BRANCHED_GROUND_CRACK = texture("ground_crack_c");
	private static final ResourceLocation ARMOR_BREAKER_CHIP = texture("armor_breaker_chip");
	private static final ResourceLocation SECTOR = texture("sector");
	private static final ResourceLocation WING_GALE_STREAK = texture("wing_gale_streak");
	private static final ResourceLocation WARD_PLATE = texture("ward_plate");
	private static final ResourceLocation FROST_PLATE = texture("frost_shield");
	private static final ResourceLocation RUNE = texture("rune");
	private static final ResourceLocation RING = texture("ring");
	private static final ResourceLocation SHELL = texture("shell");
	private static final float RING_OUTER_DIAMETER_UV = 0.942F;
	private static final float SECTOR_OUTER_DIAMETER_UV = 0.930F;
	// 原贴图的最后一行可见像素位于第 123 行，反转后宽端贴住天幕。
	private static final float COLUMN_ROOT_V = 123.5F / 128.0F;
	private static final int WHITE = 0xFFFFFF;
	private static final int RESISTANCE_CHARGE_SHIFT = 2;
	private static final int RESISTANCE_CHARGE_MASK = 0xF;
	private static final int THRESHOLD_CONSUMED = 1 << 6;
	private static final float[][] SHELL_VERTICES = sphereVertices(8, 16);
	private static final float[][] FLAME_SHELL_VERTICES = sphereVertices(12, 24);
	private static final float[] ORBIT_TILT = {18, -38, 36, 58, -46, 24, -27};
	private static final float[] ORBIT_HEADING = {24, 48, 95, 4, 136, 124, 172};

	public ThreatVisualRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	private static ResourceLocation texture(String id) {
		return new ResourceLocation(SummyThreat.MOD_ID, "textures/effect/threat_" + id + ".png");
	}

	@Override
	public void render(ThreatVisualEntity entity, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int packedLight) {
		float fade = entity.opacity(partialTick);
		if (fade <= 0.0F) {
			return;
		}
		int color = entity.color();
		if (entity.category() == ThreatVisualEntity.LEGENDARY && entity.role() == ThreatVisualEntity.PRIMARY) {
			if (LegendaryActionId.COLLAPSING_HORIZON.id().equals(entity.visualId())) {
				drawHorizon(entity, pose, buffers, color, fade);
				drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(entity.radius(),
						entity.angle()), 0, 24, partialTick, color, fade, 2.0F, false);
			} else if (LegendaryActionId.DOOM_CLOCK.id().equals(entity.visualId())) {
				drawClock(entity, pose, buffers, color, fade);
				if (entity.intensity() > 0.0F) {
					drawMotes(entity, pose, buffers, new ThreatFieldMotes.Band(0.0D, entity.radius(),
							entity.angle() - Math.PI / 4.0D, Math.PI / 2.0D), 0, 14,
							partialTick, color, fade * (0.65F + entity.intensity() * 0.35F), 2.0F, false);
				}
			} else if (LegendaryActionId.DRAGON_LAIR_PULSE.id().equals(entity.visualId())) {
				drawWaveField(entity, LegendaryWavePattern.DRAGON, DRAGON_WAVE, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.DECAY_TIDE.id().equals(entity.visualId())) {
				drawWaveField(entity, LegendaryWavePattern.DECAY, DECAY_WAVE, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.MIRROR_STEP.id().equals(entity.visualId())) {
				drawMirrorStep(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.LAIR_BREACH.id().equals(entity.visualId())) {
				drawLairBreach(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.REVERSE_GRAVITY.id().equals(entity.visualId())) {
				drawReverseGravity(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.LEGENDARY_RIPOSTE.id().equals(entity.visualId())) {
				drawLegendaryRiposte(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.FRIGHTFUL_PRESENCE.id().equals(entity.visualId())) {
				drawFrightfulPresence(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.DRAGONFALL_EDICT.id().equals(entity.visualId())) {
				drawDragonfall(entity, pose, buffers, partialTick, color, fade);
			} else if (LegendaryActionId.ECHO_SENTENCE.id().equals(entity.visualId())) {
				drawEchoSentence(entity, pose, buffers, partialTick, color, fade);
			}
			return;
		}
		if (entity.category() == ThreatVisualEntity.LEADER && entity.role() != ThreatVisualEntity.AURA) {
			drawLeaderSkill(entity, pose, buffers, partialTick, color, fade);
			return;
		}
		if (entity.category() == ThreatVisualEntity.EXIMUS) {
			drawEximusSkill(entity, pose, buffers, partialTick, color, fade);
			return;
		}
		if (entity.category() == ThreatVisualEntity.BOSS) {
			drawBossAbility(entity, pose, buffers, partialTick, color, fade);
			return;
		}
		if (entity.role() == ThreatVisualEntity.AURA) {
			if (entity.category() == ThreatVisualEntity.LEADER) {
				if (ThreatVisualEntity.BASE_RESISTANCE.equals(entity.visualId())) {
					if (!DragonScaleSurface.hasModelLayer(entity)) {
						drawBossShell(entity, pose, buffers, partialTick, color, fade * 0.55F);
					}
				} else {
					drawLeaderAura(entity, pose, buffers, partialTick, color, fade);
				}
			} else {
				drawAura(pose, buffers, entity.radius(), color, fade * 0.65F);
			}
			return;
		}
		if (entity.role() == ThreatVisualEntity.GROUND_RING) {
			drawRing(pose, buffers, entity.radius(), color, fade * 0.8F);
			return;
		}
		if (entity.role() == ThreatVisualEntity.MARKER) {
			drawGround(pose, buffers, RUNE, entity.radius(), 0.025F, color, fade * 0.9F);
			return;
		}
		if (entity.role() != ThreatVisualEntity.BEAM || entity.category() != ThreatVisualEntity.LEGENDARY
				|| !LegendaryActionId.JADE_LIGHT.id().equals(entity.visualId())) {
			return;
		}
		float impact = Mth.clamp(entity.intensity(), 0.0F, 1.0F);
		float time = entity.tickCount + partialTick;
		if ((entity.flags() & ThreatVisualEntity.LOCKED) != 0) {
			drawGround(pose, buffers, RUNE, 0.7F, 0.025F, color, fade * 0.9F);
		}
		var offset = entity.interpolatedOffset(partialTick);
		pose.pushPose();
		pose.translate(offset.x(), offset.y(), offset.z());
		// 落点环跟随光柱，锁定符文继续留在目标脚下。
		drawRing(pose, buffers, entity.radius() * 1.5F, color, fade * 0.52F);
		boolean warning = entity.phase() == ThreatVisualEntity.WARNING;
		float width = warning ? 0.115F + 0.115F * entity.progress() : 0.414F + 0.138F * impact;
		float scale = entity.radius() / (float) JadeLightAction.CONTACT_RADIUS;
		width *= scale;
		float alpha = (warning ? 0.26F + 0.32F * entity.progress() : 0.88F + 0.12F * impact) * fade;
		float scroll = (time * (warning ? 0.028F : 0.065F + 0.055F * impact)) % 1.0F;
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(entity.angle() - entityRenderDispatcher.camera.getYRot()));
		drawBeam(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(JADE_BEAM)),
				width, scroll, alpha);
		if (warning) {
			drawBeam(pose, buffers.getBuffer(CoreLayer.TYPE), width * 0.36F, scroll, alpha * 0.28F);
		}
		pose.popPose();
		float orbSize = warning ? 0.25F + 0.12F * entity.progress() : 0.67F + 0.12F * impact;
		drawJadeOrb(pose, buffers, orbSize * scale, alpha);
		pose.popPose();
	}

	private void drawBossAbility(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		boolean warning = entity.drawnPhase() == ThreatVisualEntity.WARNING;
		float time = entity.moteTime(partialTick);
		var offset = entity.interpolatedOffset(partialTick);
		switch (entity.visualId()) {
			case "verdict_ray" -> drawAimedRay(pose, buffers, offset, warning, 0.75F, color, fade, time);
			case "sundering_ring" -> {
				float radius = entity.radius();
				drawAuraRim(pose, buffers, radius, 0.045F, time, 0, color, fade * 0.90F);
				float wave = warning ? Mth.lerp(entity.progress(), 0.38F, 0.94F) : 0.98F;
				drawRing(pose, buffers, radius * wave, warning ? color : 0xFFF0C7, fade * 0.82F);
			}
			case "collapse_mark" -> {
				float radius = entity.radius();
				drawAuraRim(pose, buffers, radius, 0.035F, time, 0, color, fade * 0.90F);
				float markRadius = radius * (warning ? Mth.lerp(entity.progress(), 0.80F, 0.34F) : 0.68F);
				drawGround(pose, buffers, warning ? RUNE : COLLAPSE_MARK_CRACK, markRadius, 0.050F,
						warning ? color : 0xFFDBA2, fade * (warning ? 0.56F : 0.94F));
			}
			case "gravity_tether" -> {
				if (entity.role() == ThreatVisualEntity.BEAM) {
					drawLink(pose, buffers, offset, entity.radius(), color, fade * 0.95F, time);
				} else {
					float radius = entity.radius();
					drawAuraRim(pose, buffers, radius, 0.04F, time, 0, color, fade * 0.84F);
					drawRing(pose, buffers, radius * (warning ? Mth.lerp(entity.progress(), 0.90F, 0.45F) : 0.98F),
							warning ? color : 0xECD5FF, fade * 0.76F);
				}
			}
			case "chain_punishment" -> {
				if (entity.role() == ThreatVisualEntity.BEAM) {
					drawLink(pose, buffers, offset, entity.radius(), color, fade, time);
				} else {
					drawGround(pose, buffers, RUNE, entity.radius(), 0.035F,
							warning ? color : 0xFFF0AD, fade * (warning ? 0.65F : 0.9F));
				}
			}
			case "wing_gale" -> drawWingGale(pose, buffers, entity.radius(), offset, color, fade, warning,
					entity.progress(), entity.phaseTime(partialTick));
			case "skull_barrage" -> {
				float radius = entity.radius();
				drawAuraRim(pose, buffers, radius, 0.045F, time, 0, color, fade * 0.82F);
				float rune = warning ? Mth.lerp(entity.progress(), 0.78F, 0.46F) : 0.52F;
				drawGround(pose, buffers, RUNE, radius * rune, 0.058F, color, fade * (warning ? 0.72F : 0.38F));
				if (!warning) {
					drawGround(pose, buffers, RING, radius * 0.86F / RING_OUTER_DIAMETER_UV,
							0.073F, 0xD6FFC7, fade * 0.91F);
				}
			}
			case "sculk_sonic" -> {
				if (entity.role() == ThreatVisualEntity.GROUND_RING) {
					pose.pushPose();
					// 声波环垂直于射线，向射线来向抬高环面可避开击中的墙壁。
					if (offset.lengthSquared() > 1.0E-6F) {
						pose.mulPose(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F,
								-offset.x(), -offset.y(), -offset.z()));
					}
					drawBossPulse(entity, pose, buffers, time, color, fade);
					pose.popPose();
				} else {
					drawAimedRay(pose, buffers, offset, warning, 0.75F, color, fade, time, 0xD7FBFF);
				}
			}
			case "prismatic_scale", "withering_shroud", "sculk_carapace" ->
				drawBossNativeShell(entity, pose, buffers, partialTick, color, fade);
			case "dragonheart_ignition", "crown_of_decay", "deepdark_resonance", "ancient_dragon_scales",
					"adaptive_hide", "afterglow_renewal", "warding_charges", "renewal_charges",
					"phoenix_ember", "bladebreak_carapace" ->
				drawResistanceUpgrade(entity, pose, buffers, partialTick, color, fade);
			case "dominion_roar", "tempo_guard" -> {
				if (entity.role() == ThreatVisualEntity.AURA) {
					drawBossShell(entity, pose, buffers, partialTick, color, fade * entity.intensity());
				} else {
					float radius = entity.radius();
					float pulse = warning ? Mth.lerp(entity.progress(), 0.45F, 0.98F) : 1.0F;
					drawAuraRim(pose, buffers, radius, 0.04F, time, 0, color, fade * 0.76F);
					drawRing(pose, buffers, radius * pulse, warning ? color : 0xFFF3CC, fade * 0.94F);
				}
			}
			case "reactive_carapace" -> {
				float strength = entity.intensity();
				drawBossShell(entity, pose, buffers, partialTick, color,
						fade * (warning ? Mth.lerp(strength, 0.20F, 0.42F) : Mth.lerp(strength, 0.45F, 0.95F)));
				if (!warning) {
					drawBodyCrack(pose, buffers, entity.radius() * 1.36F, offset.y() * 0.46F,
							0xFFF0AD, fade * 0.65F);
				}
			}
			case "unyielding_pressure" -> {
				drawBossShell(entity, pose, buffers, partialTick, 0xCB92FF, fade * 0.74F);
				drawAuraRim(pose, buffers, entity.radius() * 1.4F, 0.04F, time, 0, color, fade * 0.86F);
			}
			case "spell_eater" -> drawBossShell(entity, pose, buffers, partialTick, color,
					fade * Math.max(0.42F, entity.intensity()));
			case "fracture_guard" -> drawBodyCrack(pose, buffers, entity.radius() * 1.75F, offset.y() * 0.45F,
					color, fade * 0.97F);
			case "distant_bastion" -> drawAuraRim(pose, buffers, entity.radius(), 0.045F, time,
					0, color, fade * entity.intensity());
			case "projectile_aegis" -> {
				float radius = entity.radius();
				if (entity.drawnPhase() == ThreatVisualEntity.IMPACT) {
					drawBossShell(entity, pose, buffers, partialTick, 0xA9D6FF, fade * 0.92F);
				} else {
					for (int i = 0; i < entity.flags(); i++) {
						drawBillboard(pose, buffers, SHARD, (i - 1) * radius * 0.69F, offset.y() + 0.22F,
								0, 0.19F, 0.26F, color, fade * 0.96F);
					}
				}
			}
			case ThreatVisualEntity.BASE_RESISTANCE -> {
				if (!DragonScaleSurface.hasModelLayer(entity)) {
					drawBossShell(entity, pose, buffers, partialTick, color, fade * 0.55F);
				}
			}
			default -> { }
		}
	}

	private static void drawWingGale(PoseStack pose, MultiBufferSource buffers, float radius,
			org.joml.Vector3f direction, int color, float fade, boolean warning, float progress, float age) {
		if (direction.x() == 0.0F && direction.z() == 0.0F) {
			return;
		}
		float heading = (float) Math.atan2(direction.z(), direction.x());
		float halfAngle = Mth.PI / 3.0F;
		var matrix = pose.last();
		int segments = 30;
		var outline = buffers.getBuffer(RenderType.debugQuads());
		float stroke = fade * (warning ? Mth.lerp(progress, 0.42F, 0.92F) : 0.90F - 0.32F * Math.min(age / 8.0F, 1.0F));
		int edgeColor = FastColor.ARGB32.lerp(warning ? 0.40F : 0.67F, color, WHITE);
		float flash = warning ? 0.0F : fade * 0.30F * Math.max(0.0F, 1.0F - age / 3.0F);
		// 同一刻闪完整扇区，向外扫的是余波。外弧和侧边固定不动。
		for (int index = 0; index < segments; index++) {
			float angle0 = heading + (2.0F * index / segments - 1.0F) * halfAngle;
			float angle1 = heading + (2.0F * (index + 1) / segments - 1.0F) * halfAngle;
			Vec3 outer0 = wingPoint(angle0, radius, 0.059D);
			Vec3 outer1 = wingPoint(angle1, radius, 0.059D);
			float inner = Math.max(0.0F, radius - 0.095F);
			solidFace(outline, matrix, wingPoint(angle0, inner, 0.059D),
					wingPoint(angle1, inner, 0.059D), outer1, outer0, edgeColor, stroke);
			if (flash > 0.0F) {
				Vec3 origin = new Vec3(0.0D, 0.044D, 0.0D);
				solidFace(outline, matrix, origin, wingPoint(angle1, radius, origin.y),
						wingPoint(angle0, radius, origin.y), origin, edgeColor, flash);
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			float angle = heading + side * halfAngle;
			Vec3 start = new Vec3(0.0D, 0.056D, 0.0D);
			drawSolidBeam(outline, matrix, start, wingPoint(angle, radius, start.y), 0.045D, edgeColor, stroke);
		}
		if (!warning) {
			var streak = buffers.getBuffer(RenderType.entityTranslucentEmissive(WING_GALE_STREAK));
			float sweep = Mth.clamp(age / 8.0F, 0.0F, 1.0F);
			for (int index = -2; index <= 2; index++) {
				float angle = heading + index * 0.41F;
				float stagger = Math.abs(index) * 0.075F + (index > 0 ? 0.04F : 0.0F);
				float start = radius * (0.10F + stagger + sweep * 0.48F);
				float end = radius * Math.min(0.985F, 0.48F + stagger + sweep * 0.62F);
				float width = Math.min(0.66F, start * 0.18F);
				Vec3 across = wingPoint(angle + Mth.HALF_PI, width, 0.0D);
				drawStrip(streak, matrix, wingPoint(angle, start, 0.075D), wingPoint(angle, end, 0.075D),
						across, 1.0F, 0.0F, edgeColor, fade * (0.91F - 0.42F * sweep));
			}
		}
	}

	private static Vec3 wingPoint(float angle, float distance, double height) {
		return new Vec3(Mth.cos(angle) * distance, height, Mth.sin(angle) * distance);
	}

	private void drawBossNativeShell(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		String id = entity.visualId();
		byte phase = entity.drawnPhase();
		boolean impact = phase == ThreatVisualEntity.IMPACT;
		float time = entity.moteTime(partialTick);
		if (entity.role() == ThreatVisualEntity.MARKER) {
			drawGround(pose, buffers, RUNE, entity.radius(), 0.038F, color, fade * 0.64F);
			drawBillboard(pose, buffers, CLOUD, 0.0F, 0.50F, 0.0F, entity.radius() * 0.55F, 0.0F, color, fade * 0.54F);
			return;
		}
		float strength = switch (phase) {
			case ThreatVisualEntity.WARNING -> Mth.lerp(entity.intensity(), 0.19F, 0.36F);
			case ThreatVisualEntity.IMPACT -> 0.96F;
			default -> 0.46F;
		};
		drawBossShell(entity, pose, buffers, partialTick, color, fade * strength);
		float height = entity.interpolatedOffset(partialTick).y();
		if (id.equals("prismatic_scale") && impact) {
			drawShellFlash(entity, pose, buffers, SHARD, partialTick, height, color, fade);
		} else if (id.equals("withering_shroud") && phase != ThreatVisualEntity.WARNING) {
			drawShellMist(pose, buffers, entity.radius(), height, 3, time, color, fade * 0.29F);
		}
	}

	private void drawResistanceUpgrade(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		String id = entity.visualId();
		float time = entity.moteTime(partialTick);
		boolean impact = entity.drawnPhase() == ThreatVisualEntity.IMPACT;
		if (ThreatVisualEntity.DRAGON_SCALES.equals(id)
				&& (!impact || DragonScaleSurface.hasModelLayer(entity))) {
			return;
		}
		float height = entity.interpolatedOffset(partialTick).y();
		if (entity.role() == ThreatVisualEntity.GROUND_RING) {
			if (id.equals("afterglow_renewal")) {
				// 恢复期的环纹从脚下向上浮动，收到淡出后停在当前一刻。
				float rise = (time % 48.0F) / 48.0F;
				float alpha = (0.24F + 0.42F * Mth.sin(rise * Mth.PI)) * fade;
				drawAuraRim(pose, buffers, entity.radius(), 0.045F + rise * entity.radius() * 0.59F,
						time, 0, color, alpha);
			} else {
				drawBossPulse(entity, pose, buffers, time, color, fade);
			}
			return;
		}
		if (entity.role() == ThreatVisualEntity.MARKER) {
			float radius = entity.radius();
			if (id.equals("bladebreak_carapace")) {
				drawBladeSlowMarker(pose, buffers, radius, fade);
			} else {
				drawGround(pose, buffers, RUNE, radius, 0.045F, color, fade * 0.85F);
			}
			return;
		}
		switch (id) {
			case "warding_charges", "renewal_charges" -> {
				drawDefenseStock(entity, pose, buffers, partialTick, fade, id.equals("warding_charges"), impact);
				return;
			}
			case "bladebreak_carapace" -> {
				if (impact) {
					drawBladeFragments(entity, pose, buffers, partialTick, height, fade);
				}
				return;
			}
			default -> { }
		}
		// 充能、适应和云纹都由服务端同步，客户端只把层数绘成几何或亮度。
		int charge = (entity.flags() >> RESISTANCE_CHARGE_SHIFT) & RESISTANCE_CHARGE_MASK;
		float intensity = Mth.clamp(entity.intensity(), 0.0F, 1.0F);
		float strength = impact ? 0.94F : 0.20F + 0.51F * intensity;
		switch (id) {
			case "crown_of_decay" -> {
				drawShellMist(pose, buffers, entity.radius(), height, Math.min(3, charge), time, color,
						fade * (0.20F + 0.13F * Math.min(3, charge)));
				strength = impact ? strength : 0.31F * intensity;
			}
			case "ancient_dragon_scales" -> {
				if (impact) {
					drawShellFlash(entity, pose, buffers, SHARD, partialTick, height, color, fade);
				}
			}
			case "phoenix_ember" -> {
				if (impact) {
					drawShellFlash(entity, pose, buffers, SHARD, partialTick, height, color, fade);
				} else if ((entity.flags() & THRESHOLD_CONSUMED) != 0) {
					strength = 0.13F;
				}
			}
			default -> { }
		}
		int sockets = switch (id) {
			case "adaptive_hide" -> 2;
			default -> 0;
		};
		drawBossShell(entity, pose, buffers, partialTick, color, fade * strength, charge, sockets);
	}

	private static void drawBossPulse(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float time, int color, float fade) {
		float radius = entity.radius();
		if (entity.drawnPhase() == ThreatVisualEntity.IMPACT) {
			float progress = Mth.clamp(time / 9.0F, 0.0F, 1.0F);
			float wave = radius * Mth.lerp(progress, 0.30F, 1.0F);
			drawAuraRim(pose, buffers, wave, 0.062F, time, 0, color, fade * 0.94F);
		} else {
			drawAuraRim(pose, buffers, radius, 0.056F, time, 0, color,
					fade * Mth.lerp(Mth.clamp(entity.intensity(), 0.0F, 1.0F), 0.30F, 0.72F));
		}
	}

	private void drawDefenseStock(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float fade, boolean ward, boolean impact) {
		int count = BossDefenseVisualState.charges(entity.flags());
		int limit = ward ? 3 : 2;
		int layer = entity.bossShellLayer();
		DragonBodyShell body = entity.dragonBodyShell(layer, partialTick);
		float height = entity.interpolatedOffset(partialTick).y();
		Vec3 center = body == null ? new Vec3(0, height * 0.5F, 0)
				: body.center().subtract(entity.getPosition(partialTick));
		float scale = body == null ? Mth.clamp(height * 0.115F, 0.21F, 0.42F)
				: Mth.clamp(body.radius() * 0.125F, 0.30F, 0.56F);
		float top = (float) center.y + (body == null ? height * 0.61F : body.halfHeight() + 0.35F);
		float age = entity.phaseTime(partialTick);
		if (!impact) {
			int tokens = BossDefenseVisualState.tokens(count, limit);
			if (tokens > 0) {
				pose.pushPose();
				pose.translate(center.x, top, center.z);
				pose.mulPose(entityRenderDispatcher.cameraOrientation());
				boolean numbered = BossDefenseVisualState.numbered(count, limit);
				var marks = buffers.getBuffer(RenderType.entityTranslucentEmissive(ward ? WARD_PLATE : SHARD));
				for (int index = 0; index < tokens; index++) {
					float x = numbered ? scale * 0.86F : stockTokenX(index, scale);
					drawLocalToken(marks, pose.last(), x, 0.0F, ward ? scale : scale * 0.57F,
							ward ? 0xFFE6A7 : 0xA2F5AD, fade * 0.96F);
				}
				if (numbered) {
					pose.translate(scale * 0.19F, scale * 0.32F, 0.0D);
					float fontScale = scale * 0.082F;
					// 与原版头顶名牌使用同一坐标方向，保留正常深度裁剪。
					pose.scale(-fontScale, -fontScale, fontScale);
					int tint = ward ? 0xFFE6A7 : 0xA2F5AD;
					int labelColor = (Math.max(4, Math.round(fade * 255.0F)) << 24) | tint;
					getFont().drawInBatch(Integer.toString(count), 0, 0, labelColor,
							true, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
				}
				pose.popPose();
			}
			if (!ward && BossDefenseVisualState.reducing(entity.flags())) {
				drawRenewalMotes(entity, pose, buffers, body, center, height, scale, 1.0F, fade * 0.63F);
			}
			return;
		}
		if (ward) {
			float travel = Mth.clamp(age / 8.0F, 0.0F, 1.0F);
			float alpha = Math.max(fade, 0.18F) * (1.0F - travel * 0.84F);
			if (entity.phase() == ThreatVisualEntity.FADING) {
				alpha *= fade;
			}
			float slot = count < limit ? stockTokenX(count, scale) : scale * 0.86F;
			pose.pushPose();
			pose.translate(center.x, top, center.z);
			pose.mulPose(entityRenderDispatcher.cameraOrientation());
			var shards = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHARD));
			for (int index = -1; index <= 1; index++) {
				drawLocalToken(shards, pose.last(), slot + index * scale * (0.29F + travel * 0.52F),
						scale * (0.10F + travel * (0.42F - 0.2F * Math.abs(index))),
						scale * (0.29F - travel * 0.08F), 0xFFF3D5, alpha);
			}
			pose.popPose();
		} else {
			float travel = Mth.clamp(age / 10.0F, 0.0F, 1.0F);
			drawRenewalMotes(entity, pose, buffers, body, center, height, scale, travel,
					fade * (0.96F - travel * 0.52F));
		}
	}

	private static float stockTokenX(int index, float scale) {
		return switch (index) {
			case 1 -> -1.72F * scale;
			case 2 -> 1.72F * scale;
			default -> 0.0F;
		};
	}

	private static void drawLocalToken(VertexConsumer buffer, PoseStack.Pose matrix, float x, float y,
			float size, int color, float alpha) {
		vertex(buffer, matrix, x - size, y - size, 0, 0, 1, color, alpha);
		vertex(buffer, matrix, x + size, y - size, 0, 1, 1, color, alpha);
		vertex(buffer, matrix, x + size, y + size, 0, 1, 0, color, alpha);
		vertex(buffer, matrix, x - size, y + size, 0, 0, 0, color, alpha);
	}

	private void drawRenewalMotes(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			DragonBodyShell body, Vec3 center, float height, float scale, float travel, float alpha) {
		float coreWidth = body == null ? entity.radius() * 0.69F : body.radius() * 0.89F;
		float halfHeight = body == null ? height * 0.5F : body.halfHeight();
		boolean pulse = entity.drawnPhase() == ThreatVisualEntity.IMPACT;
		float spread = coreWidth + (pulse ? (1.0F - travel) * Math.min(0.98F, coreWidth * 0.75F + 0.22F) : 0.06F);
		int count = pulse ? 9 : 5;
		for (int i = 0; i < count; i++) {
			float angle = i * 2.40F + (pulse ? travel * 0.42F : 0.75F);
			float band = -0.30F + (i % 3) * 0.38F;
			float y = (float) center.y + Mth.lerp(travel, band - 0.46F, band) * halfHeight;
			drawBillboard(pose, buffers, SHARD, (float) center.x + Mth.cos(angle) * spread, y,
					(float) center.z + Mth.sin(angle) * spread, scale * (pulse ? 0.64F : 0.35F),
					i * 49.0F, pulse ? 0xC5FFAE : 0x9DE6AE, alpha);
		}
	}

	private void drawBladeFragments(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float height, float fade) {
		DragonBodyShell body = entity.dragonBodyShell(entity.bossShellLayer(), partialTick);
		Vec3 center = body == null ? new Vec3(0, height * 0.52F, 0)
				: body.center().subtract(entity.getPosition(partialTick));
		Vec3 direction = new Vec3(entity.offset().x(), 0, entity.offset().z()).normalize();
		Vec3 tangent = direction.lengthSqr() > 0.0D ? new Vec3(-direction.z, 0, direction.x) : new Vec3(1, 0, 0);
		double skin = body == null ? entity.radius() * 0.58F : body.radius() * 0.88F;
		float travel = Mth.clamp(entity.phaseTime(partialTick) / 8.0F, 0.0F, 1.0F);
		Vec3 root = center.add(direction.scale(skin + 0.09D));
		for (int i = -2; i <= 2; i++) {
			Vec3 point = root.add(tangent.scale(i * (0.12D + travel * 0.20D)))
					.add(0, (1.0D - travel * travel) * (0.18D - 0.08D * Math.abs(i)), 0);
			drawBillboard(pose, buffers, SHARD, (float) point.x, (float) point.y, (float) point.z,
					0.25F - Math.abs(i) * 0.038F, i * 35.0F + travel * 29.0F,
					i == 0 ? 0xFFDC9F : 0xAAB8C8, fade * (0.96F - travel * 0.63F));
		}
	}

	private void drawBladeSlowMarker(PoseStack pose, MultiBufferSource buffers, float radius, float fade) {
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(-entityRenderDispatcher.camera.getYRot()));
		var marker = buffers.getBuffer(RenderType.debugQuads());
		for (int row = 0; row < 2; row++) {
			double z = -0.22D + row * 0.38D;
			Vec3 point = new Vec3(0, 0.057D, z + 0.19D);
			for (int side : new int[]{-1, 1}) {
				drawSolidBeam(marker, pose.last(), new Vec3(side * radius * 0.67D, point.y, z), point,
						0.037D, 0xDFC499, fade * 0.80F);
			}
		}
		pose.popPose();
	}

	private void drawShellFlash(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			ResourceLocation texture, float partialTick, float height, int color, float alpha) {
		int layer = entity.bossShellLayer();
		DragonBodyShell body = entity.dragonBodyShell(layer, partialTick);
		Vec3 origin = entity.getPosition(partialTick);
		Vec3 center = body == null ? origin.add(0.0D, height * 0.5F, 0.0D) : body.center();
		float shellRadius = body == null ? entity.bossShellRadius(layer) : body.radius();
		var offset = entity.offset();
		Vec3 direction = new Vec3(offset.x(), 0.0D, offset.z());
		// 断刃甲壳同步受击方向。只同步壳体高度时，碎片贴近镜头可见的一侧。
		if (direction.lengthSqr() < 1.0E-6D) {
			direction = entityRenderDispatcher.camera.getPosition().subtract(center);
		}
		Vec3 point = center.subtract(origin).add(direction.normalize().scale(shellRadius * 0.90F));
		drawBillboard(pose, buffers, texture, (float) point.x, (float) point.y, (float) point.z,
				Math.min(0.85F, shellRadius * 0.28F), 23.0F, color, alpha);
	}

	private void drawShellMist(PoseStack pose, MultiBufferSource buffers, float radius, float height,
			int count, float time, int color, float alpha) {
		for (int index = 0; index < count; index++) {
			float angle = index * (Mth.TWO_PI / 3.0F) + time * 0.036F;
			drawBillboard(pose, buffers, CLOUD, Mth.cos(angle) * radius * 0.51F, height * 0.29F,
					Mth.sin(angle) * radius * 0.51F, radius * 0.46F, angle * 12.0F, color, alpha);
		}
	}

	private void drawBossShell(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float alpha) {
		drawBossShell(entity, pose, buffers, partialTick, color, alpha, 0, 0);
	}

	private void drawBossShell(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float alpha, int charge, int sockets) {
		if (alpha <= 0.0F) {
			return;
		}
		int layer = entity.bossShellLayer();
		DragonBodyShell body = entity.dragonBodyShell(layer, partialTick);
		Vec3 renderOrigin = entity.getPosition(partialTick);
		float radius = body == null ? entity.bossShellRadius(layer) : body.radius();
		float halfHeight = body == null ? radius : body.halfHeight();
		Vec3 center = body == null ? renderOrigin.add(0, entity.interpolatedOffset(partialTick).y() * 0.5F, 0)
				: body.center();
		Vec3 translation = center.subtract(renderOrigin);
		Vec3 view = entityRenderDispatcher.camera.getPosition().subtract(center).normalize();
		float time = entity.moteTime(partialTick);
		pose.pushPose();
		pose.translate(translation.x, translation.y, translation.z);
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHELL));
		var matrix = pose.last();
		// 从壳贴图的一个不透明像素取色。正面保持通透，侧廓略亮。
		for (float[] point : SHELL_VERTICES) {
			float face = (float) Math.abs(point[0] * view.x + point[1] * view.y + point[2] * view.z);
			float rim = 1.0F - face;
			vertex(buffer, matrix, point[0] * radius, point[1] * halfHeight, point[2] * radius,
					115.5F / 128, 81.5F / 128, color, alpha * (0.010F + 0.052F * rim * rim));
		}
		pose.mulPose(Axis.YP.rotationDegrees(ORBIT_HEADING[layer]));
		pose.mulPose(Axis.ZP.rotationDegrees(ORBIT_TILT[layer]));
		// 先定环面倾角，再绕环面的局部法线转动。各层保留自己的半径、色相与环面。
		pose.mulPose(Axis.YP.rotationDegrees((time * (1.6F + layer * 0.23F) * (layer % 2 == 0 ? 1 : -1)) % 360));
		drawGround(pose, buffers, SHELL, radius * 1.07F, 0.0F, color, alpha * 0.78F);
		int shards = sockets > 0 ? sockets : 2;
		float angleStep = sockets > 0 ? Mth.TWO_PI / sockets : 2.4F;
		float shardSize = radius * (sockets > 0 ? Math.min(0.12F, 0.82F / sockets) : 0.087F);
		for (int index = 0; index < shards; index++) {
			float angle = layer + index * angleStep;
			float x = Mth.cos(angle) * radius;
			float z = Mth.sin(angle) * radius;
			float shardAlpha = alpha;
			if (sockets > 0) {
				shardAlpha = index < charge ? Math.min(1.0F, alpha * 2.1F) : alpha * 0.39F;
			}
			drawGroundShard(pose, buffers, x, z, shardSize, color, shardAlpha);
		}
		pose.popPose();
	}

	private static void drawGroundShard(PoseStack pose, MultiBufferSource buffers, float x, float z,
			float size, int color, float alpha) {
		pose.pushPose();
		pose.translate(x, 0.014F, z);
		drawGround(pose, buffers, SHARD, size, 0, color, alpha);
		pose.popPose();
	}

	private static float[][] sphereVertices(int latitudes, int longitudes) {
		float[][] mesh = new float[latitudes * longitudes * 4][];
		float[][][] points = new float[latitudes + 1][longitudes][];
		for (int row = 0; row <= latitudes; row++) {
			float latitude = (float) (Math.PI * (row / (double) latitudes - 0.5));
			for (int col = 0; col < longitudes; col++) {
				float longitude = (float) (2 * Math.PI * col / longitudes);
				points[row][col] = new float[]{Mth.cos(latitude) * Mth.cos(longitude),
						Mth.sin(latitude), Mth.cos(latitude) * Mth.sin(longitude)};
			}
		}
		int vertex = 0;
		for (int row = 0; row < latitudes; row++) {
			for (int col = 0; col < longitudes; col++) {
				int next = (col + 1) % longitudes;
				mesh[vertex++] = points[row][col];
				mesh[vertex++] = points[row + 1][col];
				mesh[vertex++] = points[row + 1][next];
				mesh[vertex++] = points[row][next];
			}
		}
		return mesh;
	}

	private static void drawBeam(PoseStack pose, VertexConsumer buffer, float width, float scroll,
			float alpha) {
		pose.pushPose();
		float height = ThreatVisualEntity.JADE_BEAM_HEIGHT;
		float seam = height * (1.0F - scroll);
		// V 从柱顶到地面递增。拆分接缝后亮纹随时间向下，无需采样器环绕。
		for (int i = 0; i < 2; i++) {
			var matrix = pose.last();
			beamSegment(buffer, matrix, width, 0.0F, seam, 1.0F - scroll, 0.0F, alpha);
			if (scroll > 0.0F) {
				beamSegment(buffer, matrix, width, seam, height, 1.0F, 1.0F - scroll, alpha);
			}
			pose.mulPose(Axis.YP.rotationDegrees(90.0F));
		}
		pose.popPose();
	}

	private static void beamSegment(VertexConsumer buffer, PoseStack.Pose pose, float width,
			float bottom, float top, float bottomV, float topV, float alpha) {
		vertex(buffer, pose, -width, bottom, 0.0F, 0.0F, bottomV, WHITE, alpha);
		vertex(buffer, pose, width, bottom, 0.0F, 1.0F, bottomV, WHITE, alpha);
		vertex(buffer, pose, width, top, 0.0F, 1.0F, topV, WHITE, alpha);
		vertex(buffer, pose, -width, top, 0.0F, 0.0F, topV, WHITE, alpha);
	}

	private void drawJadeOrb(PoseStack pose, MultiBufferSource buffers, float size, float alpha) {
		pose.pushPose();
		pose.translate(0.0D, ThreatVisualEntity.JADE_BEAM_HEIGHT, 0.0D);
		pose.mulPose(entityRenderDispatcher.cameraOrientation());
		var matrix = pose.last();
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(JADE_ORB));
		vertex(buffer, matrix, -size, -size, 0.0F, 0.0F, 1.0F, WHITE, alpha);
		vertex(buffer, matrix, size, -size, 0.0F, 1.0F, 1.0F, WHITE, alpha);
		vertex(buffer, matrix, size, size, 0.0F, 1.0F, 0.0F, WHITE, alpha);
		vertex(buffer, matrix, -size, size, 0.0F, 0.0F, 0.0F, WHITE, alpha);
		pose.popPose();
	}

	private static void drawHorizon(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, int color, float fade) {
		float flash = entity.intensity();
		drawGround(pose, buffers, RING, entity.angle() / RING_OUTER_DIAMETER_UV,
				0.025F, color, fade * (0.70F + flash * 0.25F));
		drawGround(pose, buffers, RING, entity.radius() / RING_OUTER_DIAMETER_UV,
				0.035F, 0xFFE099, fade * (0.78F + flash * 0.22F));
	}

	private static void drawClock(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, int color, float fade) {
		float radius = entity.radius();
		float tile = radius / SECTOR_OUTER_DIAMETER_UV;
		boolean impact = entity.phase() == ThreatVisualEntity.IMPACT;
		drawGround(pose, buffers, RING, radius / RING_OUTER_DIAMETER_UV, 0.021F, color, 0.55F * fade);
		for (int sector = 0; sector < 4; sector++) {
			pose.pushPose();
			// 正角度朝 +Z，对齐服务端 atan2(dz, dx)。
			pose.mulPose(Axis.YP.rotation(-entity.angle()
					- (float) LegendaryActionMath.clockwiseSectorOffset(sector)));
			float glow = sector == 0 ? entity.intensity() : 0.0F;
			int tint = glow > 0.0F ? (impact ? 0xFFF2AF : 0xFFD579) : color;
			drawGround(pose, buffers, SECTOR, tile, 0.028F, tint, fade * (0.36F + 0.64F * glow));
			pose.popPose();
		}
	}

	private void drawWaveField(ThreatVisualEntity entity, LegendaryWavePattern pattern, ResourceLocation texture,
			PoseStack pose, MultiBufferSource buffers, float partialTick, int color, float fade) {
		if (entity.phase() == ThreatVisualEntity.WARNING) {
			drawGround(pose, buffers, RING, (float) pattern.warningRadius / RING_OUTER_DIAMETER_UV,
					0.035F, color, fade * (0.42F + 0.40F * entity.progress() * pattern.endAge(entity.radius()) / pattern.warningTicks));
			return;
		}
		int age = Math.round(entity.progress() * pattern.endAge(entity.radius()));
		boolean fading = entity.phase() == ThreatVisualEntity.FADING;
		float interpolation = fading ? 0.0F : partialTick;
		int newest = Math.min(LegendaryWavePattern.COUNT - 1, (age - pattern.warningTicks) / LegendaryWavePattern.INTERVAL);
		float blend = Math.min(1.0F, (pattern.waveAge(age, newest) + interpolation) / 4.0F);
		boolean dragon = pattern == LegendaryWavePattern.DRAGON;
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(texture));
		var matrix = pose.last();
		for (int index = 0; index <= newest; index++) {
			int waveAge = pattern.waveAge(age, index);
			if (!pattern.isPresent(waveAge, entity.radius())) {
				continue;
			}
			float radius = (float) pattern.radiusAt(waveAge + interpolation, entity.radius());
			if (radius < 0.01F) {
				continue;
			}
			float alpha = index == newest ? 0.90F * blend : 0.28F;
			if (index == newest - 1) {
				alpha = Mth.lerp(blend, 0.90F, alpha);
			}
			if (index < LegendaryWavePattern.COUNT - 1) {
				alpha *= Mth.clamp(((float) (entity.radius() / LegendaryWavePattern.SPEED + 3.0D) - waveAge - interpolation) / 3.0F, 0.0F, 1.0F);
			}
			float inner = Math.max(0.0F, radius - (float) pattern.width);
			double start = pattern.gapCenter(entity.angle(), index) + pattern.gapHalfWidth;
			double span = 2.0D * Math.PI - 2.0D * pattern.gapHalfWidth;
			// 凋亡潮汐保留暗色波身，仅让当前波前在暗地面上显形。
			int edgeColor = dragon || index != newest ? color
					: FastColor.ARGB32.lerp(0.56F * blend, color, 0xC8ED94);
			drawWaveBand(buffer, matrix, start, span, inner, radius, dragon, color, edgeColor, alpha * fade);
			if (!dragon) {
				float front = index == newest ? 0.56F + 0.34F * blend : Math.max(0.40F, 0.8F * alpha);
				int tint = FastColor.ARGB32.lerp(index == newest ? 0.68F : 0.43F, color, 0xC8ED94);
				drawDecayFront(buffer, matrix, start, span, radius, tint, front * fade);
			}
		}
		// 先提交所有波带顶点，再切换贴图绘制光点。
		for (int index = 0; index <= newest; index++) {
			int waveAge = pattern.waveAge(age, index);
			if (!pattern.isPresent(waveAge, entity.radius())) {
				continue;
			}
			double outer = pattern.radiusAt(waveAge + interpolation, entity.radius());
			if (outer < 0.8D) {
				continue;
			}
			double start = pattern.gapCenter(entity.angle(), index) + pattern.gapHalfWidth;
			var band = new ThreatFieldMotes.Band(Math.max(0.0D, outer - pattern.width),
					outer, start, ThreatFieldMotes.FULL_CIRCLE - 2 * pattern.gapHalfWidth);
			float alpha = index == newest ? 0.90F * blend : 0.48F;
			if (index < LegendaryWavePattern.COUNT - 1) {
				alpha *= Mth.clamp(((float) (entity.radius() / LegendaryWavePattern.SPEED + 3.0D) - waveAge - interpolation) / 3.0F, 0.0F, 1.0F);
			}
			drawMotes(entity, pose, buffers, band, index * 6, 6, partialTick, color,
					alpha * fade, dragon ? 1.35F : 1.05F, false);
		}
	}

	private static void drawWaveBand(VertexConsumer buffer, PoseStack.Pose pose,
			double start, double span, float inner, float outer, boolean dragon, int color, int edgeColor, float alpha) {
		// 在真实伤害弧上分段铺纹理，缺口两侧在几何上截断。
		int tiles = Math.max(1, (int) Math.ceil(span * outer / 9.0D));
		int segments = tiles * 8;
		float insideV = dragon ? 0.55F : 0.60F;
		float frontHeight = dragon ? 0.18F : 0.08F;
		for (int segment = 0; segment < segments; segment++) {
			double a = start + span * segment / segments;
			double b = start + span * (segment + 1) / segments;
			float ax = (float) Math.cos(a), az = (float) Math.sin(a);
			float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
			float u0 = (segment % 8) / 8.0F;
			float u1 = u0 + 0.125F;
			vertex(buffer, pose, ax * inner, 0.04F, az * inner, u0, insideV, color, alpha);
			vertex(buffer, pose, bx * inner, 0.04F, bz * inner, u1, insideV, color, alpha);
			vertex(buffer, pose, bx * outer, frontHeight, bz * outer, u1, 0.95F, edgeColor, alpha);
			vertex(buffer, pose, ax * outer, frontHeight, az * outer, u0, 0.95F, edgeColor, alpha);
		}
	}

	private static void drawDecayFront(VertexConsumer buffer, PoseStack.Pose pose,
			double start, double span, float radius, int color, float alpha) {
		// 从地面波带的外缘起弧；半径越大，保留的纬度越低。
		float root = 0.08F;
		double limit = Math.asin(Math.min(Math.sin(Math.toRadians(30.0D)), (DecayTideAction.ABOVE - root) / radius));
		int segments = Math.max(1, (int) Math.ceil(span * radius / 9.0D)) * 8;
		int bands = 3;
		for (int row = 0; row < bands; row++) {
			float t0 = row / (float) bands, t1 = (row + 1) / (float) bands;
			float r0 = (float) Math.cos(t0 * limit) * radius, r1 = (float) Math.cos(t1 * limit) * radius;
			float y0 = root + (float) Math.sin(t0 * limit) * radius;
			float y1 = root + (float) Math.sin(t1 * limit) * radius;
			float v0 = Mth.lerp(t0, 0.95F, 0.40F), v1 = Mth.lerp(t1, 0.95F, 0.40F);
			float a0 = alpha * flameLatitudeFade(t0), a1 = alpha * flameLatitudeFade(t1);
			for (int segment = 0; segment < segments; segment++) {
				double a = start + span * segment / segments, b = start + span * (segment + 1) / segments;
				float ax = (float) Math.cos(a), az = (float) Math.sin(a);
				float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
				float u0 = (segment % 8) / 8.0F, u1 = u0 + 0.125F;
				vertex(buffer, pose, ax * r0, y0, az * r0, u0, v0, color, a0);
				vertex(buffer, pose, bx * r0, y0, bz * r0, u1, v0, color, a0);
				vertex(buffer, pose, bx * r1, y1, bz * r1, u1, v1, color, a1);
				vertex(buffer, pose, ax * r1, y1, az * r1, u0, v1, color, a1);
			}
		}
	}

	private void drawMirrorStep(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, float partialTick, int color, float fade) {
		float baseAngle = entity.angle();
		if (entity.phase() == ThreatVisualEntity.WARNING) {
			drawGround(pose, buffers, RUNE, 1.0F, 0.032F, color, fade * 0.84F);
			drawRing(pose, buffers, 1.2F, color, fade * 0.58F);
			drawShardRing(pose, buffers, 0.82F, 1.08F, 0.52F,
					baseAngle, color, fade * (0.62F + entity.progress() * 0.28F));
			drawShardDecals(pose, buffers, 0.76F, 0.42F, baseAngle, color, fade * 0.78F);
			return;
		}
		var offset = entity.interpolatedOffset(partialTick);
		pose.pushPose();
		pose.translate(offset.x(), offset.y(), offset.z());
		float radius = entity.radius();
		boolean impact = entity.phase() == ThreatVisualEntity.IMPACT;
		drawGround(pose, buffers, RING, radius / RING_OUTER_DIAMETER_UV,
				0.035F, color, fade * (impact ? 0.94F : 0.74F));
		drawGround(pose, buffers, CRACK, Math.max(0.75F, radius * 0.42F),
				0.045F, color, fade * (impact ? 0.72F : 0.30F));
		drawShardRing(pose, buffers, radius * 0.68F, 1.12F, 0.54F,
				baseAngle + entity.progress() * 180.0F, color, fade * (impact ? 0.96F : 0.7F));
		drawShardDecals(pose, buffers, Math.max(0.5F, radius * 0.68F), 0.46F,
				baseAngle + entity.progress() * 180.0F, color, fade * (impact ? 0.86F : 0.66F));
		drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.0D, radius),
				0, 8, partialTick, color, fade * 0.85F, 0.5F, false);
		pose.popPose();

		if (offset.lengthSquared() > 0.01F) {
			drawGround(pose, buffers, RUNE, 0.82F, 0.03F, color, fade * 0.4F);
			drawShardRing(pose, buffers, 0.68F, 0.96F, 0.4F,
					baseAngle + 45.0F, color, fade * 0.52F);
			drawShardDecals(pose, buffers, 0.58F, 0.34F,
					baseAngle + 45.0F, color, fade * 0.48F);
		}
	}

	private void drawLairBreach(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, float partialTick, int color, float fade) {
		boolean warning = entity.phase() == ThreatVisualEntity.WARNING;
		boolean fading = entity.phase() == ThreatVisualEntity.FADING;
		float age = Math.round(entity.progress() * LairBreachAction.DURATION_TICKS);
		float burstAge = age + (fading ? entity.fadeElapsed(partialTick) : partialTick);
		int highlighted = Math.round(entity.angle());
		int erupted = entity.flags();
		for (int vent = 0; vent < 4; vent++) {
			Vec3 offset = LairBreachAction.ventCenter(Vec3.ZERO, vent);
			boolean isCurrent = vent == highlighted;
			boolean hasErupted = (erupted & (1 << vent)) != 0;
			float alpha = hasErupted ? 0.10F : isCurrent ? 0.34F + entity.intensity() * 0.22F : 0.26F;
			float elapsed = burstAge - LairBreachAction.burstTick(vent);
			pose.pushPose();
			pose.translate(offset.x, 0.0D, offset.z);
			drawGround(pose, buffers, RUNE, 1.55F, 0.032F, color, fade * alpha);
			drawAuraRim(pose, buffers, entity.radius(), 0.04F, 0.0F, 0, color,
					fade * (hasErupted ? 0.22F : isCurrent ? 0.64F : 0.36F));
			if (hasErupted && elapsed < 8.0F) {
				drawLairBurst(pose, buffers, Math.max(0.0F, elapsed), entity.radius(), fade);
			}
			float moteElapsed = age - LairBreachAction.burstTick(vent);
			if (!fading && (warning || !hasErupted || moteElapsed < 3.0F)) {
				drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.0D, entity.radius()),
						vent * 4, 4, partialTick, color, fade * 0.61F, 1.30F, false);
			}
			pose.popPose();
		}
	}

	private void drawLairBurst(PoseStack pose, MultiBufferSource buffers, float elapsed, float radius, float fade) {
		float travel = Mth.clamp(elapsed / 5.0F, 0.0F, 1.0F);
		float ringRadius = Mth.lerp(1.0F - (1.0F - travel) * (1.0F - travel),
				Math.min(0.55F, radius), radius);
		float flash = Math.max(0.0F, 1.0F - elapsed / 3.5F);
		drawGround(pose, buffers, CRACK, 1.75F + travel * 0.65F, 0.055F,
				0xFFF3D4, fade * flash);
		drawAuraRim(pose, buffers, ringRadius, 0.065F, 0.0F, 0, 0xFFDCAC,
				fade * (1.0F - elapsed / 8.0F));
		float smoke = (1.0F - elapsed / 8.0F) * Math.min(1.0F, (elapsed + 0.45F) / 2.0F);
		for (int puff = 0; puff < 3; puff++) {
			double angle = puff * ThreatFieldMotes.FULL_CIRCLE / 3.0D + 0.35D;
			float spread = 0.24F + 1.22F * travel;
			drawBillboard(pose, buffers, CLOUD, (float) Math.cos(angle) * spread,
					0.48F + 0.45F * travel, (float) Math.sin(angle) * spread,
					0.68F + travel * 0.52F, (puff - 1) * 19.0F, 0xB69779, fade * smoke * 0.86F);
		}
	}

	private void drawReverseGravity(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, float partialTick, int color, float fade) {
		float radius = entity.radius();
		float phaseAlpha = entity.phase() == ThreatVisualEntity.WARNING ? 0.56F
				: entity.intensity() > 0.0F ? 0.96F : 0.76F;
		drawGround(pose, buffers, RING, radius / RING_OUTER_DIAMETER_UV,
				0.03F, color, fade * phaseAlpha);
		if (entity.phase() != ThreatVisualEntity.WARNING) {
			float time = entity.moteTime(partialTick);
			float pulse = entity.intensity() > 0.0F ? 0.55F + 0.45F * Mth.cos(time * 1.55F) : 0.0F;
			drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.0D, radius), 0, 24,
					partialTick, pulse > 0.4F ? 0xF0E8FF : 0xC9A8FF,
					fade * (0.87F + 0.13F * pulse), ReverseGravityAction.MOTE_HEIGHT, true);
		}
		if ((entity.flags() & ThreatVisualEntity.LOCKED) != 0) {
			var offset = entity.interpolatedOffset(partialTick);
			pose.pushPose();
			pose.translate(offset.x(), offset.y(), offset.z());
			drawGround(pose, buffers, RUNE, 0.88F, 0.035F, color, fade * 0.88F);
			pose.popPose();
		}
	}

	private void drawLegendaryRiposte(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, float partialTick, int color, float fade) {
		float charge = Mth.clamp(entity.intensity(), 0.0F, 1.0F);
		boolean impact = charge >= 1.0F;
		float alpha = fade * (impact ? 1.0F : 0.34F + charge * 0.54F);
		drawGround(pose, buffers, RING, entity.radius() / RING_OUTER_DIAMETER_UV,
				0.035F, color, alpha);
		drawGround(pose, buffers, RUNE, 1.1F, 0.04F, color, alpha * 0.8F);
		drawGround(pose, buffers, CRACK, impact ? 2.2F : 0.85F,
				0.05F, color, alpha * (impact ? 0.95F : 0.28F + charge * 0.35F));
		if (charge >= 0.5F) {
			drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.0D, entity.radius()),
					0, 8, partialTick, color, alpha, 0.5F, false);
		}
		var bodyOffset = entity.interpolatedOffset(partialTick);
		pose.pushPose();
		pose.translate(bodyOffset.x(), bodyOffset.y(), bodyOffset.z());
		drawBodyCrack(pose, buffers, 2.55F, 0.92F, color,
				alpha * (impact ? 1.0F : 0.22F + charge * 0.64F));
		var viewOffset = entityRenderDispatcher.camera.getPosition()
				.subtract(entity.position().add(bodyOffset.x(), bodyOffset.y(), bodyOffset.z()))
				.normalize().scale(0.22D);
		drawBillboard(pose, buffers, CRACK, (float) viewOffset.x, 1.25F + (float) viewOffset.y,
				(float) viewOffset.z, 0.78F, entity.tickCount * 1.5F,
				color, alpha * (impact ? 0.95F : 0.48F + charge * 0.35F));
		if (impact) {
			drawShardRing(pose, buffers, 0.78F, 1.15F, 0.34F,
					entity.tickCount + partialTick, color, fade * 0.88F);
		}
		pose.popPose();
	}

	private static void drawFrightfulPresence(ThreatVisualEntity entity, PoseStack pose,
			MultiBufferSource buffers, float partialTick, int color, float fade) {
		float pressure = entity.progress();
		float edge = entity.radius() / RING_OUTER_DIAMETER_UV;
		drawRing(pose, buffers, edge, color, fade * (0.45F + pressure * 0.45F));
		drawGround(pose, buffers, RING, edge * 0.82F, 0.042F, color, fade * pressure * 0.33F);
		// 高处的两层环向内收拢，落地边界保持 24 格。
		float sky = entity.intensity();
		drawGround(pose, buffers, RING, edge * (0.94F - pressure * 0.24F),
				sky, color, fade * 0.49F);
		drawGround(pose, buffers, RING, edge * (0.80F - pressure * 0.24F),
				sky + 1.1F, color, fade * 0.24F);
		drawTargetRunes(entity, pose, buffers, partialTick, 0.84F, color, fade * 0.72F);
	}

	private void drawDragonfall(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		boolean warning = entity.phase() == ThreatVisualEntity.WARNING;
		float flash = entity.phase() == ThreatVisualEntity.FADING ? 0.0F : entity.intensity();
		Vec3 origin = entity.getPosition(partialTick);
		float flow = (entity.moteTime(partialTick) * 0.10F) % 1.0F;
		for (int id : entity.targetIds()) {
			Entity target = entity.level().getEntity(id);
			if (target == null || !target.isAlive()) {
				continue;
			}
			Vec3 feet = target.getPosition(partialTick).subtract(origin);
			float top = target.getBbHeight() + 2.4F;
			float radius = warning ? 2.55F - 0.52F * entity.progress() : 2.02F - 0.32F * flash;
			pose.pushPose();
			pose.translate(feet.x, feet.y, feet.z);
			drawGround(pose, buffers, RING, radius, top, color, fade * (0.74F + flash * 0.23F));
			drawGround(pose, buffers, RING, radius * 0.67F, top - 0.48F,
					0xBCA0FF, fade * (0.4F + flash * 0.35F));
			if (!warning) {
				pose.mulPose(Axis.YP.rotationDegrees(-entityRenderDispatcher.camera.getYRot()));
				var layer = buffers.getBuffer(RenderType.entityTranslucentEmissive(COLUMN));
				float source = top - 0.48F;
				float side = radius * 0.54F;
				float strength = fade * (0.64F + 0.28F * flash);
				drawDownwardJet(layer, pose.last(), -side, source, flow, strength);
				drawDownwardJet(layer, pose.last(), side, source, (flow + 0.5F) % 1.0F, strength);
			}
			pose.popPose();
		}
	}

	private static void drawDownwardJet(VertexConsumer buffer, PoseStack.Pose matrix, float center,
			float source, float flow, float alpha) {
		float end = 0.25F;
		drawInvertedColumn(buffer, matrix, center, 0.47F, source, end,
				0xBCA0FF, alpha, alpha * 0.30F);

		// 亮纹从环下向尖端落下，淡过两端后再开始下一轮。
		float length = source - end;
		float streakTop = source - flow * length * 0.70F;
		float streakBottom = streakTop - length * 0.30F;
		float streakWidth = Mth.lerp(flow, 0.30F, 0.08F);
		float streakAlpha = alpha * 0.85F * Math.min(1.0F, Math.min(flow, 1.0F - flow) * 6.0F);
		drawInvertedColumn(buffer, matrix, center, streakWidth, streakTop, streakBottom,
				0xF4E8FF, streakAlpha, streakAlpha * 0.40F);
	}

	private static void drawInvertedColumn(VertexConsumer buffer, PoseStack.Pose matrix, float center,
			float halfWidth, float top, float bottom, int color, float topAlpha, float bottomAlpha) {
		vertex(buffer, matrix, center - halfWidth, bottom, 0.0F, 0.0F, 0.0F, color, bottomAlpha);
		vertex(buffer, matrix, center + halfWidth, bottom, 0.0F, 1.0F, 0.0F, color, bottomAlpha);
		vertex(buffer, matrix, center + halfWidth, top, 0.0F, 1.0F, COLUMN_ROOT_V, color, topAlpha);
		vertex(buffer, matrix, center - halfWidth, top, 0.0F, 0.0F, COLUMN_ROOT_V, color, topAlpha);
	}

	private static void drawTargetRunes(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float radius, int color, float alpha) {
		Vec3 origin = entity.getPosition(partialTick);
		for (int id : entity.targetIds()) {
			Entity target = entity.level().getEntity(id);
			if (target != null && target.isAlive()) {
				Vec3 feet = target.getPosition(partialTick).subtract(origin);
				pose.pushPose();
				pose.translate(feet.x, feet.y, feet.z);
				drawGround(pose, buffers, RUNE, radius, 0.045F, color, alpha);
				pose.popPose();
			}
		}
	}

	private static void drawEchoSentence(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		float wave = (entity.moteTime(partialTick) % 22.0F) / 22.0F;
		drawGround(pose, buffers, RUNE, 2.6F, 0.036F, color, fade * 0.56F);
		drawRing(pose, buffers, 2.7F + 4.3F * wave, color, fade * (0.65F - 0.48F * wave));
		drawTargetRunes(entity, pose, buffers, partialTick, 0.7F, color, fade * 0.58F);

		Vec3 origin = entity.getPosition(partialTick);
		for (Tag tag : entity.echoes()) {
			CompoundTag echo = (CompoundTag) tag;
			Vec3 point = EchoSentenceAction.echoPosition(echo).subtract(origin);
			float elapsed = entity.level().getGameTime() - echo.getLong("tick") + partialTick;
			float radius = entity.radius() / RING_OUTER_DIAMETER_UV;
			pose.pushPose();
			pose.translate(point.x, point.y, point.z);
			if (echo.getBoolean("impact")) {
				float expansion = Mth.clamp(elapsed / EchoSentenceAction.ECHO_FLASH, 0.0F, 1.0F);
				float flash = fade * (1.0F - expansion);
				drawRing(pose, buffers, radius * (0.58F + 0.42F * expansion), 0xB4FFFF, flash);
				drawGround(pose, buffers, RUNE, radius * 0.78F, 0.065F, color, flash * 0.68F);
			} else {
				float charge = Mth.clamp(1.0F + elapsed / Math.max(1.0F, entity.angle()), 0.0F, 1.0F);
				drawRing(pose, buffers, radius, color, fade * (0.65F + 0.35F * charge));
				drawGround(pose, buffers, RUNE, radius * 0.78F, 0.052F, color, fade * 0.72F);
				// 十颗音点随倒计时逐个亮起，完整外环始终标出原地爆发半径。
				int lit = Mth.clamp(Mth.ceil(charge * EchoSentenceAction.ECHO_DELAY), 0, EchoSentenceAction.ECHO_DELAY);
				for (int i = 0; i < EchoSentenceAction.ECHO_DELAY; i++) {
					double angle = Math.PI * 2.0D * i / EchoSentenceAction.ECHO_DELAY;
					pose.pushPose();
					pose.translate(0.8D * entity.radius() * Math.cos(angle), 0.12D, 0.8D * entity.radius() * Math.sin(angle));
					drawGround(pose, buffers, SHARD, 0.23F, 0.0F,
							i < lit ? 0xB4FFFF : color, fade * (i < lit ? 1.0F : 0.28F));
					pose.popPose();
				}
			}
			pose.popPose();
		}
	}

	private void drawShardRing(PoseStack pose, MultiBufferSource buffers, float radius,
			float height, float size, float rotationDegrees, int color, float alpha) {
		for (int shard = 0; shard < 4; shard++) {
			double angle = Math.toRadians(rotationDegrees + shard * 90.0D);
			drawBillboard(pose, buffers, SHARD, (float) Math.cos(angle) * radius,
					height + (shard % 2) * 0.22F, (float) Math.sin(angle) * radius,
					size, rotationDegrees + shard * 41.0F, color, alpha);
		}
	}

	private static void drawShardDecals(PoseStack pose, MultiBufferSource buffers, float radius,
			float halfSize, float rotationDegrees, int color, float alpha) {
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHARD));
		for (int shard = 0; shard < 4; shard++) {
			double angle = Math.toRadians(rotationDegrees + shard * 90.0D);
			pose.pushPose();
			pose.translate(Math.cos(angle) * radius, 0.055D, Math.sin(angle) * radius);
			pose.mulPose(Axis.YP.rotationDegrees(-rotationDegrees - shard * 41.0F));
			var matrix = pose.last();
			vertex(buffer, matrix, -halfSize, 0.0F, -halfSize, 0.0F, 1.0F, color, alpha);
			vertex(buffer, matrix, -halfSize, 0.0F, halfSize, 0.0F, 0.0F, color, alpha);
			vertex(buffer, matrix, halfSize, 0.0F, halfSize, 1.0F, 0.0F, color, alpha);
			vertex(buffer, matrix, halfSize, 0.0F, -halfSize, 1.0F, 1.0F, color, alpha);
			pose.popPose();
		}
	}

	private void drawBillboard(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture,
			float x, float y, float z, float size, float rotation, int color, float alpha) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.mulPose(entityRenderDispatcher.cameraOrientation());
		pose.mulPose(Axis.ZP.rotationDegrees(rotation));
		var matrix = pose.last();
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(texture));
		vertex(buffer, matrix, -size, -size, 0.0F, 0.0F, 1.0F, color, alpha);
		vertex(buffer, matrix, size, -size, 0.0F, 1.0F, 1.0F, color, alpha);
		vertex(buffer, matrix, size, size, 0.0F, 1.0F, 0.0F, color, alpha);
		vertex(buffer, matrix, -size, size, 0.0F, 0.0F, 0.0F, color, alpha);
		pose.popPose();
	}

	private void drawMotes(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			ThreatFieldMotes.Band band, int first, int count, float partialTick, int color,
			float alpha, float maxY, boolean rising) {
		if (alpha <= 0.02F) {
			return;
		}
		float time = entity.moteTime(partialTick);
		long seed = entity.getUUID().getLeastSignificantBits();
		for (int slot = first; slot < Math.min(ThreatFieldMotes.BUDGET, first + count); slot++) {
			Vec3 point = band.sample(seed, slot, time);
			double phase = ThreatFieldMotes.unit(seed, slot * 4 + 2);
			double height = rising ? phase + 0.017D * time : phase + 0.12D * Math.sin(time * 0.08D + phase * 8.0D);
			float level = rising ? (float) (height - Math.floor(height)) : Mth.clamp((float) height, 0.0F, 1.0F);
			float brightness = rising ? Math.min(1.0F, Math.min(level, 1.0F - level) * 9.0F) : 1.0F;
			float size = (float) (0.075D + 0.075D * ThreatFieldMotes.unit(seed, slot * 4 + 3));
			drawBillboard(pose, buffers, SHARD, (float) point.x, Mth.lerp(level, 0.3F, maxY),
					(float) point.z, size, slot * 47.0F + time * 0.68F, color, alpha * brightness * 0.8F);
		}
	}

	private void drawLeaderSkill(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		byte phase = entity.drawnPhase();
		boolean warning = phase == ThreatVisualEntity.WARNING;
		float radius = entity.radius();
		float progress = Mth.clamp(entity.progress(), 0.0F, 1.0F);
		var offset = entity.interpolatedOffset(partialTick);
		float time = entity.moteTime(partialTick);
		switch (entity.visualId()) {
			case "tectonic_rupture" -> {
				drawGround(pose, buffers, RUNE, radius * 0.53F, 0.026F, color, fade * 0.70F);
				drawAuraRim(pose, buffers, radius, 0.036F, time, 0, color, fade * 0.84F);
				if (warning) {
					drawRing(pose, buffers, radius * Mth.lerp(progress, 0.93F, 0.60F), color, fade * 0.56F);
				} else {
					drawGround(pose, buffers, TECTONIC_RUPTURE_CRACK, radius, 0.051F, color, fade);
					drawColumn(pose, buffers, 1.20F, 4.3F, color, fade * 0.89F);
				}
			}
			case "armor_breaker" -> drawArmorBreaker(entity, pose, buffers, partialTick, progress, fade, warning);
			case "hunt_ray", "prowler_laser_lock" -> drawAimedRay(pose, buffers, offset, warning, radius, color, fade, time);
			case "gravity_pulse" -> {
				if (entity.role() == ThreatVisualEntity.BEAM) {
					drawLink(pose, buffers, offset, radius, color, fade * 0.80F, time);
				} else {
					drawAuraRim(pose, buffers, radius, 0.038F, time, 8, color, fade * 0.90F);
					drawRing(pose, buffers, radius * (warning ? Mth.lerp(progress, 0.92F, 0.20F) : 0.84F),
							color, fade * 0.62F);
					drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.35D, radius), 0, 14,
							partialTick, color, fade * 0.72F, 2.0F, false);
				}
			}
			case "phase_lunge" -> {
				drawDirection(pose, buffers, offset, radius, color, fade * (warning ? 0.75F : 0.95F));
				drawEndpointRing(pose, buffers, offset, 1.5F, color, fade * 0.91F);
				if (!warning) {
					drawLink(pose, buffers, offset, 0.23F, 0xFFF1A6, fade * 0.76F, time);
				}
			}
			case "iron_guard" -> {
				if (entity.flags() >= 3) {
					drawAuraRim(pose, buffers, radius, 0.053F, time, 0, 0xFFF1B7, fade);
					drawGround(pose, buffers, CRACK, radius * 0.80F, 0.043F, color, fade);
				} else {
					drawAura(pose, buffers, radius, color, fade * 0.76F);
					for (int i = 0; i < 3; i++) {
						drawBillboard(pose, buffers, SHARD, (i - 1) * radius * 0.70F,
								entity.intensity() + 0.30F, 0.0F, 0.21F, 0.0F,
								i < entity.flags() ? 0x8B6431 : 0xFFF0AE, fade);
					}
				}
			}
			case "collapse_field" -> {
				float flash = warning ? progress * 0.25F : Mth.clamp(entity.intensity(), 0.0F, 1.0F);
				drawAuraRim(pose, buffers, radius, 0.042F, time, 8, color, fade * (0.66F + flash * 0.30F));
				drawGround(pose, buffers, BRANCHED_GROUND_CRACK, radius * 0.85F, 0.033F, color,
						fade * (0.23F + flash * 0.49F));
				if (!warning) {
					for (int i = 0; i < 4; i++) {
						float angle = Mth.TWO_PI * i / 4.0F;
						pose.pushPose();
						pose.translate(Mth.cos(angle) * radius * 0.94F, 0.03D, Mth.sin(angle) * radius * 0.94F);
						drawColumn(pose, buffers, 0.29F, 1.35F + flash * 0.35F, color, fade * 0.43F);
						pose.popPose();
					}
					drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.30D, radius), 0, 14,
							partialTick, color, fade * 0.78F, 2.0F, false);
				}
			}
			default -> { }
		}
	}

	private void drawArmorBreaker(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float progress, float fade, boolean warning) {
		if (warning) {
			Entity target = entity.level().getEntity(entity.skillTargetId());
			var client = Minecraft.getInstance();
			if (target == null || !target.isAlive()
					|| target == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) {
				return;
			}
			// 使用目标的客户端插值位置，避免代理位置更新比生物模型慢一拍。
			Vec3 shift = target.getPosition(partialTick).subtract(entity.getPosition(partialTick));
			drawBillboard(pose, buffers, ArmorBreakerOverlay.LOCK,
					(float) shift.x, (float) shift.y + target.getBbHeight() + 0.38F, (float) shift.z,
					Mth.lerp(progress, 0.58F, 0.43F), 0.0F, ArmorBreakerOverlay.COPPER, fade);
			return;
		}
		float age = entity.phaseTime(partialTick) + entity.fadeElapsed(partialTick);
		float travel = Mth.clamp(age / 12.0F, 0.0F, 1.0F);
		float spread = Mth.lerp(travel * (2.0F - travel), 0.29F, 1.28F) * entity.radius();
		for (int index = 0; index < 5; index++) {
			float angle = index * 2.39996F + entity.getId() * 0.19F;
			float y = (index - 2) * 0.12F + 1.45F * travel * (1.0F - travel) - 0.39F * travel * travel;
			drawBillboard(pose, buffers, ARMOR_BREAKER_CHIP, Mth.cos(angle) * spread, y,
					Mth.sin(angle) * spread, 0.25F + 0.032F * (index % 3),
					index * 73.0F + age * (index % 2 == 0 ? 7.0F : -7.0F),
					index % 2 == 0 ? 0xD6E4F1 : 0xA7B8CF, fade * (1.0F - travel * travel));
		}
	}

	private static void drawFrostShield(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float fade) {
		FrostShieldVisualState state = entity.frostShield();
		if (state == null) {
			return;
		}
		Vec3 origin = entity.getPosition(partialTick);
		float time = entity.moteTime(partialTick);
		if (state.count() > 0) {
			var orbit = entity.frostShieldOrbit(partialTick);
			var plates = buffers.getBuffer(RenderType.entityTranslucentEmissive(FROST_PLATE));
			float alpha = fade * (0.88F + 0.12F * state.flash(time));
			for (int slot = 0; slot < state.count(); slot++) {
				pose.pushPose();
				frostShieldPlane(pose, origin, orbit, slot, time, 0.0F);
				drawLocalToken(plates, pose.last(), 0.0F, 0.0F, orbit.halfPlate(), WHITE, alpha);
				pose.popPose();
			}
		}
		for (int slot = 0; slot < 3; slot++) {
			var shard = state.shatter(slot);
			if (shard == null) {
				continue;
			}
			float travel = (entity.tickCount + partialTick - shard.tick()) / FrostShieldVisualState.SHATTER_TICKS;
			if (travel >= 1.0F) {
				continue;
			}
			var orbit = shard.orbit();
			float size = orbit.halfPlate();
			var shards = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHARD));
			pose.pushPose();
			frostShieldPlane(pose, origin, orbit, slot, shard.tick(), travel * (0.16F + size * 0.37F));
			for (int bit = 0; bit < 4; bit++) {
				int side = bit % 2 == 0 ? -1 : 1;
				int lift = bit < 2 ? 1 : -1;
				pose.pushPose();
				pose.translate(side * size * (0.27F + travel * 0.43F),
						lift * size * (0.28F + travel * 0.28F) - travel * travel * 0.13F, 0.0F);
				pose.mulPose(Axis.ZP.rotationDegrees(side * (15.0F + bit * 18.0F + travel * 55.0F)));
				drawLocalToken(shards, pose.last(), 0.0F, 0.0F, size * (0.32F - travel * 0.09F),
						bit == 0 ? 0xF2FBFF : 0xB8E0FF, fade * (1.0F - travel) * 0.95F);
				pose.popPose();
			}
			pose.popPose();
		}
	}

	private static void frostShieldPlane(PoseStack pose, Vec3 origin, FrostShieldVisualState.Orbit orbit,
			int slot, float time, float outward) {
		Vec3 local = orbit.center().subtract(origin);
		pose.translate(local.x, local.y, local.z);
		// 沿用防护环的绕轴再外移绘法，只绕竖轴，盾面始终竖直向外。
		pose.mulPose(Axis.YP.rotationDegrees(FrostShieldVisualState.angle(slot, time)));
		pose.translate(0.0F, 0.0F, orbit.radius() + outward);
	}

	private void drawEximusSkill(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		if (entity.isFrostShield()) {
			drawFrostShield(entity, pose, buffers, partialTick, fade);
			return;
		}
		if (DragonSurfaceRules.layer(entity.category(), entity.role(), entity.visualId()) != null
				&& DragonScaleSurface.hasModelLayer(entity)) {
			return;
		}
		byte phase = entity.drawnPhase();
		boolean warning = phase == ThreatVisualEntity.WARNING;
		boolean impact = phase == ThreatVisualEntity.IMPACT;
		float radius = entity.radius();
		float time = entity.moteTime(partialTick);
		float progress = Mth.clamp(entity.progress(), 0.0F, 1.0F);
		var offset = entity.interpolatedOffset(partialTick);
		if (entity.role() == ThreatVisualEntity.AURA) {
			float strength = impact ? 1.0F : 0.30F + 0.55F * Mth.clamp(entity.intensity(), 0.0F, 1.0F);
			pose.pushPose();
			float height = offset.y() > 0.0F ? offset.y() * 1.12F : 2.0F * radius;
			pose.scale(1.0F, height / Math.max(0.01F, 2.0F * radius), 1.0F);
			drawAura(pose, buffers, radius, color, fade * strength);
			pose.popPose();
			if (impact) {
				drawAuraRim(pose, buffers, radius * 2.0F, 0.065F, time, 0, color, fade);
			}
			return;
		}
		if (entity.role() == ThreatVisualEntity.BEAM) {
			drawLink(pose, buffers, offset, Math.max(0.09F, radius), color, fade * 0.84F, time);
			return;
		}
		switch (entity.visualId()) {
			case "flame" -> {
				if (warning) {
					drawGround(pose, buffers, RUNE, radius * 1.40F, 0.045F, color, fade * (0.45F + progress * 0.50F));
				} else if (radius > 0.05F) {
					drawFlameShell(entity, pose, buffers, partialTick, radius, time, color, fade);
					drawAuraRim(pose, buffers, radius, 0.06F, time, 6, color, fade);
					drawAuraRim(pose, buffers, Math.max(0.06F, radius - 0.38F), 0.04F, time, 0,
							0xFFA747, fade * 0.50F);
				}
			}
			case "frost" -> {
				drawAuraRim(pose, buffers, radius, 0.043F, time, 8, color,
						fade * (0.70F + 0.23F * entity.intensity()));
				if (warning) {
					drawGround(pose, buffers, RUNE, radius * 0.65F, 0.03F, 0xC4F5FF, fade * 0.78F);
				}
			}
			case "poison", "vampire", "magnet" -> {
				if (entity.role() == ThreatVisualEntity.MARKER) {
					drawAuraRim(pose, buffers, radius, 0.045F, time, 0, color, fade);
					return;
				}
				boolean vampire = "vampire".equals(entity.visualId());
				// 边界位置不随雾体缩放；只在出伤时短暂提亮。
				float vampireFlash = impact ? 1.0F - Mth.clamp(entity.phaseTime(partialTick) / 4.0F, 0.0F, 1.0F) : 0.0F;
				drawAuraRim(pose, buffers, radius, 0.037F, time, vampire ? 0 : 6,
						vampire ? FastColor.ARGB32.lerp(vampireFlash * 0.38F, color, 0xFF889B) : color,
						fade * (vampire ? 0.81F + vampireFlash * 0.17F : impact ? 1.0F : 0.74F));
				if (warning) {
					drawGround(pose, buffers, RUNE, radius * 0.50F, 0.026F, color, fade * 0.62F);
				} else if ("poison".equals(entity.visualId())) {
					drawPoisonPlume(entity, pose, buffers, partialTick, radius, offset.y(), time, color, fade);
				} else {
					drawEximusCloud(entity.visualId(), pose, buffers, radius, time, color, fade, impact);
					if ("magnet".equals(entity.visualId())) {
						drawMagnetMotes(entity, pose, buffers, partialTick, radius, time, color, fade);
					}
				}
			}
			case "storm" -> {
				if (entity.role() == ThreatVisualEntity.PRIMARY) {
					drawStormSprint(entity, pose, buffers, partialTick, color, fade);
				} else if (warning) {
					drawStormTracking(entity, pose, buffers, partialTick, time, progress, color, fade);
				} else {
					drawAuraRim(pose, buffers, radius, 0.047F, time, 0, impact ? 0xFFF4BD : color,
							fade * (impact ? 0.97F : 0.78F + progress * 0.20F));
					if (impact) {
						drawGround(pose, buffers, BRANCHED_GROUND_CRACK, radius * 0.79F, 0.071F, 0xFFF4BD, fade);
					} else if (phase == ThreatVisualEntity.ACTIVE) {
						// 外圈标示危险范围，浅金内圈每波重新收缩，标示下次落雷。
						drawAuraRim(pose, buffers, radius * Mth.lerp(progress, 0.88F, 0.16F),
								0.065F, time, 0, 0xFFF2AC, fade * 0.90F);
					}
				}
			}
			case "shock" -> {
				if (entity.role() == ThreatVisualEntity.PRIMARY) {
					int count = entity.flags();
					for (int index = 1; index <= count; index++) {
						float distance = index / (float) count;
						float signal = Mth.clamp((progress - distance * 0.69F) * 3.3F, 0.0F, 1.0F);
						pose.pushPose();
						pose.translate(offset.x() * distance, offset.y() * distance, offset.z() * distance);
						drawShockWarning(pose, buffers, radius, signal * 0.60F, time, color, fade, 0.023F);
						pose.popPose();
					}
				} else if (warning) {
					drawShockWarning(pose, buffers, radius, progress, time, color, fade, 0.033F);
				} else {
					// 柱体伤害窗口可调，首次爆闪仍按实际经过的刻数衰减。
					float age = progress * entity.flags() + (entity.phase() == ThreatVisualEntity.FADING
							? entity.fadeElapsed(partialTick) : partialTick);
					drawShockBurst(pose, buffers, radius, offset.y(), age, time, color, fade);
				}
			}
			case "guardian" -> drawAuraRim(pose, buffers, radius, 0.036F, time, 8, color, fade * 0.67F);
			default -> { }
		}
	}

	private void drawFlameShell(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float radius, float time, int color, float fade) {
		Vec3 view = entityRenderDispatcher.camera.getPosition().subtract(entity.getPosition(partialTick)).normalize();
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHELL));
		var matrix = pose.last();
		for (float[] point : FLAME_SHELL_VERTICES) {
			float rim = 1.0F - (float) Math.abs(point[0] * view.x + point[1] * view.y + point[2] * view.z);
			// 让火舌之间也有连续的火墙。增亮只覆盖赤道附近，两极沿用原来的渐隐。
			float height = point[1];
			float wall = flameLatitudeFade(Math.min(Math.abs(height) / 0.58F, 1.0F));
			float alpha = 0.62F * wall + flameLatitudeFade(height) * (0.035F + 0.17F * rim * rim);
			vertex(buffer, matrix, point[0] * radius, point[1] * radius, point[2] * radius,
					115.5F / 128, 81.5F / 128, color, fade * alpha);
		}
		// 每簇沿赤道错相生灭：主火舌上卷，背面的暗流只覆盖较低的纬度。
		for (int group = 0; group < 8; group++) {
			float seed = group * 2.39996F;
			float angle = Mth.TWO_PI * group / 8.0F + 0.17F * Mth.sin(seed);
			float size = 0.87F + 0.19F * Mth.cos(seed * 2.1F);
			float cycle = time * (0.071F + 0.010F * Mth.sin(seed)) + group * 0.379F;
			drawFlameTongue(buffer, matrix, radius + 0.035F, angle, -0.018F, 0.56F * size, 0.093F * size,
					seed, cycle, fade, true);
			drawFlameTongue(buffer, matrix, radius + 0.035F, angle + 0.095F, 0.022F, 0.37F / size, 0.056F,
					seed + 1.8F, cycle + 0.21F, fade * 0.78F, true);
			drawFlameTongue(buffer, matrix, radius + 0.035F, angle - 0.11F, 0.014F, -0.34F * size, 0.075F,
					seed + 3.4F, cycle + 0.43F, fade * 0.48F, false);
		}
	}

	private static float flameLatitudeFade(float height) {
		float distance = Math.abs(height);
		return 1.0F - distance * distance * (3.0F - 2.0F * distance);
	}

	private static void drawFlameTongue(VertexConsumer buffer, PoseStack.Pose matrix, float radius, float azimuth,
			float root, float height, float width, float seed, float cycle, float fade, boolean rising) {
		float life = cycle - Mth.floor(cycle);
		float strength = fade * Math.min(1.0F, Math.min(life * 5.5F, (1.0F - life) * 3.2F));
		float reach = height * Mth.lerp(life, 0.45F, 1.18F);
		float lean = 0.19F * Mth.sin(seed + life * 2.0F);
		int edge = rising ? 0xFF5727 : 0xC43F15;
		int core = rising ? 0xFFCA65 : 0xEF761C;
		for (int section = 0; section < 5; section++) {
			float a = section / 5.0F;
			float b = (section + 1) / 5.0F;
			float y0 = root + reach * a;
			float y1 = root + reach * b;
			float angle0 = flameCurl(azimuth, seed, lean, life, a);
			float angle1 = flameCurl(azimuth, seed, lean, life, b);
			float w0 = flameWidth(width, seed, a);
			float w1 = flameWidth(width, seed, b);
			float alpha0 = strength * (1.0F - a) * flameLatitudeFade(Mth.sin(y0));
			float alpha1 = strength * (1.0F - b) * flameLatitudeFade(Mth.sin(y1));
			// 亮芯靠内，外缘淡开；收窄和翻卷共同形成火舌，而不是一片同色的亮条。
			for (int side = -1; side <= 1; side += 2) {
				flameVertex(buffer, matrix, radius, y0, angle0 + side * w0, edge, alpha0 * 0.30F);
				flameVertex(buffer, matrix, radius, y1, angle1 + side * w1, edge, alpha1 * 0.30F);
				flameVertex(buffer, matrix, radius, y1, angle1, core, alpha1 * 0.83F);
				flameVertex(buffer, matrix, radius, y0, angle0, core, alpha0 * 0.83F);
			}
		}
		if (rising && life > 0.56F) {
			float age = (life - 0.56F) / 0.44F;
			float angle = flameCurl(azimuth, seed, lean, life, 0.85F) + lean * (0.32F + age * 0.36F);
			float y = root + reach * 0.88F + 0.11F * age;
			float alpha = fade * Mth.sin(age * Mth.PI) * flameLatitudeFade(Mth.sin(y)) * 0.72F;
			float spark = width * (0.13F + 0.08F * age);
			flameVertex(buffer, matrix, radius, y - spark * 1.8F, angle, edge, alpha * 0.42F);
			flameVertex(buffer, matrix, radius, y, angle - spark, core, alpha);
			flameVertex(buffer, matrix, radius, y + spark * 1.8F, angle + lean * 0.10F, core, alpha * 0.35F);
			flameVertex(buffer, matrix, radius, y, angle + spark, edge, alpha * 0.70F);
		}
	}

	private static float flameCurl(float azimuth, float seed, float lean, float life, float part) {
		return azimuth + part * (lean * part + 0.10F * Mth.sin(seed + life * 3.0F + 4.8F * part));
	}

	private static float flameWidth(float width, float seed, float part) {
		return width * (1.0F - part) * (0.82F + 0.18F * Mth.cos(seed + 8.0F * part));
	}

	private static void flameVertex(VertexConsumer buffer, PoseStack.Pose matrix, float radius, float latitude,
			float azimuth, int color, float alpha) {
		float width = radius * Mth.cos(latitude);
		vertex(buffer, matrix, width * Mth.cos(azimuth), radius * Mth.sin(latitude), width * Mth.sin(azimuth),
				115.5F / 128, 81.5F / 128, color, alpha);
	}

	private static void drawShockWarning(PoseStack pose, MultiBufferSource buffers, float radius, float progress,
			float time, int color, float fade, float y) {
		// 路径中的裂纹保持分段，当前即将爆发的落点才出现亮边和浅色裂芯。
		int bright = progress > 0.58F ? 0xFFE5AA : color;
		drawGround(pose, buffers, CRACK, radius * 0.95F, y, bright, fade * (0.37F + 0.58F * progress));
		if (progress > 0.45F) {
			drawAuraRim(pose, buffers, radius, y + 0.013F, time, 0, bright, fade * (progress - 0.45F) * 1.65F);
		}
	}

	private static void drawShockBurst(PoseStack pose, MultiBufferSource buffers, float radius, float height,
			float age, float time, int color, float fade) {
		float flash = Mth.clamp(1.0F - age / 6.0F, 0.0F, 1.0F);
		drawAuraRim(pose, buffers, radius, 0.055F, time, 0, color, fade * (0.66F + flash * 0.29F));
		drawGround(pose, buffers, CRACK, radius * 0.97F, 0.043F, flash > 0.20F ? 0xFFF1C5 : color,
				fade * (0.32F + flash * 0.66F));
		if (flash <= 0.0F) {
			return;
		}
		float expansion = 1.0F - flash;
		drawAuraRim(pose, buffers, radius * Mth.lerp(expansion, 0.42F, 1.0F), 0.095F,
				time, 0, 0xFFF3CB, fade * flash);
		// 不同高度的扇面从裂口向外掀起；尖端透明，地面爆闪为主。
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHELL));
		var matrix = pose.last();
		for (int ray = 0; ray < 9; ray++) {
			float angle = ray * Mth.TWO_PI / 9.0F + 0.15F * (ray % 3);
			float x = Mth.cos(angle);
			float z = Mth.sin(angle);
			float base = radius * (0.20F + 0.18F * expansion);
			float edge = radius * (0.40F + 0.51F * expansion);
			float top = height * (0.42F + 0.25F * (ray % 4) / 3.0F + 0.25F * expansion);
			float width = radius * (0.16F + 0.045F * (ray % 3));
			float alpha = fade * flash;
			shockVertex(buffer, matrix, x * base + z * width, 0.07F, z * base - x * width, 0xFFE3AB, 0.80F * alpha);
			shockVertex(buffer, matrix, x * base - z * width, 0.07F, z * base + x * width, color, 0.66F * alpha);
			shockVertex(buffer, matrix, x * edge - z * width * 0.24F, top * 0.54F,
					z * edge + x * width * 0.24F, 0xFFC27C, 0.50F * alpha);
			shockVertex(buffer, matrix, x * edge + z * width * 0.10F, top,
					z * edge - x * width * 0.10F, 0xFFE0B2, 0.008F * alpha);
		}
	}

	private static void shockVertex(VertexConsumer buffer, PoseStack.Pose matrix, float x, float y, float z,
			int color, float alpha) {
		vertex(buffer, matrix, x, y, z, 115.5F / 128, 81.5F / 128, color, alpha);
	}

	private void drawPoisonPlume(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float radius, float sourceY, float time, int color, float fade) {
		// 三小团毒雾错开出生，从躯干散向低处，末端先变淡再消失。
		float source = Mth.clamp(sourceY, 0.22F, 1.70F);
		drawBillboard(pose, buffers, POISON_CLOUD, 0.0F, source, 0.0F, radius * 0.20F,
				12.0F * Mth.sin(time * 0.09F), color, fade * 0.31F);
		for (int slot = 0; slot < 3; slot++) {
			float cycle = (time + slot * 8.0F) / 24.0F;
			float age = cycle - Mth.floor(cycle);
			float travel = age * (2.0F - age);
			float distance = radius * Mth.lerp(travel, 0.08F, 0.76F);
			float angle = slot * Mth.TWO_PI / 3.0F + Mth.floor(cycle) * 1.71F;
			float height = Mth.lerp(age, source, 0.30F);
			float alpha = fade * Math.min(age * 7.0F, 1.0F - age) * 0.85F;
			drawBillboard(pose, buffers, POISON_CLOUD, Mth.cos(angle) * distance, height,
					Mth.sin(angle) * distance, radius * Mth.lerp(age, 0.16F, 0.31F),
					slot * 67.0F, color, alpha);
		}
		drawMotes(entity, pose, buffers, ThreatFieldMotes.Band.ring(0.25D, radius), 0, 7,
				partialTick, color, fade * 0.57F, 1.45F, false);
	}

	private static void drawEximusCloud(String id, PoseStack pose, MultiBufferSource buffers,
			float radius, float time, int color, float fade, boolean impact) {
		// 保留透明间隙，单层云纹不会把重叠区域堆成一整块剪影。
		switch (id) {
			case "vampire" -> drawVampireMist(pose, buffers, radius, time, color, fade, impact);
			case "magnet" -> {
				pose.pushPose();
				// 贴图的旋臂从外向内顺时针弯曲。俯视时负 Y 转角才是顺时针。
				pose.mulPose(Axis.YP.rotationDegrees(-time * 1.5F));
				drawGround(pose, buffers, MAGNET_CLOUD, radius * 0.93F, 0.16F, color,
						fade * (impact ? 0.72F : 0.54F));
				pose.popPose();
			}
			default -> { }
		}
	}

	private void drawMagnetMotes(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float radius, float time, int color, float fade) {
		// 三团平分现有光点预算。淡出时只让已经出现的碎屑跑完轨迹。
		int count = ThreatFieldMotes.BUDGET / 3;
		float fadeElapsed = entity.fadeElapsed(partialTick);
		long seed = entity.getId();
		int tint = FastColor.ARGB32.lerp(0.58F, color, 0xF1DEFF);
		for (int index = 0; index < count; index++) {
			float cycle = (time + (float) ThreatFieldMotes.unit(seed, index) * 20.0F) / 20.0F;
			int turn = Mth.floor(cycle);
			float life = cycle - turn + fadeElapsed / 20.0F;
			if (life >= 1.0F) {
				continue;
			}
			int slot = index + turn * count;
			float angle = (float) ThreatFieldMotes.unit(seed, slot) * Mth.TWO_PI - life * 0.62F;
			float distance = radius * Mth.lerp(life, 0.88F, 0.14F);
			float height = 0.13F + 0.28F * Mth.sin(Mth.PI * life);
			float alpha = fade * 0.83F * Math.min(1.0F, Math.min(life * 7.0F, (1.0F - life) * 4.0F));
			drawBillboard(pose, buffers, SHARD, Mth.cos(angle) * distance, height, Mth.sin(angle) * distance,
					0.105F + 0.035F * (index % 3), 45.0F + index * 53.0F, tint, alpha);
		}
	}

	private static void drawVampireMist(PoseStack pose, MultiBufferSource buffers,
			float fieldRadius, float time, int color, float fade, boolean impact) {
		float pulse = 0.5F + 0.5F * Mth.sin(time * 0.24F);
		float radius = fieldRadius * (0.80F + pulse * 0.09F);
		float height = fieldRadius * (0.21F + pulse * 0.035F);
		float centerY = height + 0.08F;
		// 稳定底雾之上叠两道错相向心雾纹，起止都透明，循环时不会跳帧。
		drawGround(pose, buffers, VAMPIRE_CLOUD, fieldRadius * 0.91F, 0.080F, color,
				fade * (impact ? 0.34F : 0.27F));
		for (int layer = 0; layer < 2; layer++) {
			float loop = time / 47.0F + layer * 0.5F;
			float life = loop - Mth.floor(loop);
			float alpha = Mth.sin(Mth.PI * life);
			pose.pushPose();
			pose.mulPose(Axis.YP.rotationDegrees(layer * 47.0F + (layer == 0 ? 1.0F : -1.0F) * (5.0F + life * 12.0F)));
			drawGround(pose, buffers, VAMPIRE_CLOUD, fieldRadius * Mth.lerp(life, 0.96F, 0.40F),
					0.105F + layer * 0.024F, layer == 0 ? color : 0xEF6579,
					fade * alpha * (impact ? 0.56F : 0.43F));
			pose.popPose();
		}
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(VAMPIRE_CLOUD));
		var matrix = pose.last();
		int bands = 8;
		int sides = 24;
		float drift = -(time * 0.003F) % 1.0F;
		float strength = fade * (0.32F + pulse * 0.10F + (impact ? 0.10F : 0.0F));
		for (int row = 0; row < bands; row++) {
			float v0 = row / (float) bands;
			float v1 = (row + 1) / (float) bands;
			float latitude0 = Mth.PI * (0.5F - v0);
			float latitude1 = Mth.PI * (0.5F - v1);
			float h0 = Mth.sin(latitude0), h1 = Mth.sin(latitude1);
			float y0 = centerY + height * h0;
			float y1 = centerY + height * h1;
			float width0 = radius * Mth.cos(latitude0);
			float width1 = radius * Mth.cos(latitude1);
			float alpha0 = strength * vampireMistLatitude(h0);
			float alpha1 = strength * vampireMistLatitude(h1);
			for (int col = 0; col < sides; col++) {
				float a = col / (float) sides;
				float b = (col + 1) / (float) sides;
				float ax = Mth.cos(Mth.TWO_PI * a), az = Mth.sin(Mth.TWO_PI * a);
				float bx = Mth.cos(Mth.TWO_PI * b), bz = Mth.sin(Mth.TWO_PI * b);
				float u0 = 2.0F * a + drift;
				float u1 = 2.0F * b + drift;
				vertex(buffer, matrix, ax * width0, y0, az * width0, u0, v0, color, alpha0);
				vertex(buffer, matrix, ax * width1, y1, az * width1, u0, v1, color, alpha1);
				vertex(buffer, matrix, bx * width1, y1, bz * width1, u1, v1, color, alpha1);
				vertex(buffer, matrix, bx * width0, y0, bz * width0, u1, v0, color, alpha0);
			}
		}
	}

	private static float vampireMistLatitude(float height) {
		// 沿用烈焰的渐隐曲线，将清晰区压到赤道偏下，顶部只剩很淡的体积。
		float rise = Mth.clamp((height + 0.40F) / 1.35F, 0.0F, 1.0F);
		float groundFade = Mth.clamp((height + 1.0F) / 0.22F, 0.0F, 1.0F);
		return groundFade * (0.034F + 0.66F * flameLatitudeFade(rise));
	}

	private static void drawStormTracking(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, float time, float progress, int color, float fade) {
		Entity target = entity.level().getEntity(entity.skillTargetId());
		Minecraft client = Minecraft.getInstance();
		if (target != null && target == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) {
			// 第一人称由视野两侧的原版电火花提示。
			return;
		}
		boolean attached = target != null && target.isAlive();
		pose.pushPose();
		if (attached) {
			Vec3 shift = target.getPosition(partialTick).subtract(entity.getPosition(partialTick));
			pose.translate(shift.x, shift.y, shift.z);
			pose.mulPose(Axis.YP.rotationDegrees(-target.getViewYRot(partialTick)));
		}
		var buffer = buffers.getBuffer(RenderType.debugQuads());
		int count = !attached ? 1 : progress >= 0.70F ? 4 : progress >= 0.35F ? 3 : 2;
		for (int side = 0; side < count; side++) {
			float clock = time + 2.5F * (side % 2) + 1.25F * (side / 2);
			int pulse = Mth.floor(clock / 5.0F);
			float age = clock - pulse * 5.0F;
			if (age >= 2.5F) {
				continue;
			}
			// 每次熄灭后再换形状与起点，避免折线在目标身上持续滑动。
			long seed = entity.getId() * 151L + pulse * 523L + side * 239L;
			double sign = side % 2 == 0 ? -1.0D : 1.0D;
			double edge = attached ? target.getBbWidth() * 0.52D : 0.21D;
			// 后段新增的电弧从腰腿起闪，给肩胸的电弧留出空间。
			double height = attached ? target.getBbHeight() * ((side < 2 ? 0.44D : 0.15D)
					+ 0.31D * ThreatFieldMotes.unit(seed, 1))
					: 0.13D;
			Vec3 root = new Vec3(sign * edge, height, (ThreatFieldMotes.unit(seed, 2) - 0.5D) * 0.43D);
			double rise = (ThreatFieldMotes.unit(seed, 3) - 0.38D) * 0.95D;
			Vec3 bend = root.add(sign * 0.28D, rise * 0.28D + 0.11D, 0.15D);
			Vec3 elbow = root.add(sign * 0.43D, rise * 0.66D - 0.07D, -0.12D);
			Vec3 end = root.add(sign * (0.53D + 0.19D * ThreatFieldMotes.unit(seed, 4)), rise, 0.09D);
			float alpha = fade * Mth.clamp(age * 3.0F, 0.0F, 1.0F) * (1.0F - age * 0.34F);
			drawSolidBeam(buffer, pose.last(), root, bend, 0.025D, color, alpha);
			drawSolidBeam(buffer, pose.last(), bend, elbow, 0.020D, 0xECFAFF, alpha);
			drawSolidBeam(buffer, pose.last(), elbow, end, 0.014D, 0xECFAFF, alpha);
			if (ThreatFieldMotes.unit(seed, 5) > 0.36D) {
				Vec3 branch = bend.add(sign * 0.31D, 0.18D - rise, 0.15D);
				drawSolidBeam(buffer, pose.last(), bend, branch, 0.012D, color, alpha * 0.68F);
			}
		}
		pose.popPose();
	}

	private static void drawStormSprint(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		StormSprintTrail trail = entity.stormTrail();
		if (trail == null || trail.fragments().isEmpty()) {
			return;
		}
		Vec3 origin = entity.getPosition(partialTick);
		Entity runner = entity.level().getEntity(entity.skillTargetId());
		Vec3 head = runner == null ? null
				: runner.getPosition(partialTick).add(0.0D, runner.getBbHeight() * StormSprintTrail.BODY_HEIGHT, 0.0D);
		double upperLift = entity.stormTrailUpperLift();
		var buffer = buffers.getBuffer(RenderType.debugQuads());
		for (StormSprintTrail.Fragment fragment : trail.fragments()) {
			float remaining = (fragment.expires() - entity.tickCount - partialTick) / StormSprintTrail.LIFETIME;
			float alpha = fade * Mth.clamp(remaining, 0.0F, 1.0F);
			Vec3 start = fragment.start();
			Vec3 end = fragment.end();
			if (head != null && fragment.born() == entity.tickCount) {
				// 刚生成的一截只显露到这一帧模型所在的位置。
				Vec3 step = end.subtract(start);
				double visible = Mth.clamp(head.subtract(start).dot(step) / step.lengthSqr(), 0.0D, 1.0D);
				if (visible <= 0.0D) {
					continue;
				}
				end = start.lerp(end, visible);
			}
			Vec3 localStart = start.subtract(origin);
			Vec3 localEnd = end.subtract(origin);
			boolean recent = fragment.born() >= entity.tickCount - 2;
			// 急转缩短寿命的旧段不再提亮，让当前冲刺方向更容易辨认。
			boolean vivid = recent && fragment.expires() - fragment.born() == StormSprintTrail.LIFETIME;
			float trailAlpha = vivid ? Math.min(fade, alpha * 1.28F) : alpha;
			double width = 1.4D * (0.013D + 0.024D * alpha);
			Vec3 bend = localStart.lerp(localEnd, 0.45D).add(0.0D, width * 2.6D, 0.0D);
			drawSolidBeam(buffer, pose.last(), localStart, bend, width, vivid ? 0x268FFF : color, trailAlpha);
			drawSolidBeam(buffer, pose.last(), bend, localEnd, width * 0.7D, vivid ? 0x86DFFF : 0xBFEFFF, trailAlpha);
			if (recent) {
				// 上层碎电取自同一段真实轨迹，随急转和停步一同淡出。
				Vec3 direction = localEnd.subtract(localStart);
				Vec3 shift = new Vec3(-direction.z, 0.0D, direction.x).normalize().scale(0.11D)
						.add(0.0D, upperLift, 0.0D);
				Vec3 sparkStart = localStart.lerp(localEnd, 0.12D).add(shift);
				Vec3 sparkBend = localStart.lerp(localEnd, 0.47D).add(shift).add(0.0D, 0.08D, 0.0D);
				Vec3 sparkEnd = localStart.lerp(localEnd, 0.88D).add(shift);
				drawSolidBeam(buffer, pose.last(), sparkStart, sparkBend, width * 0.76D, 0xBFEFFF, trailAlpha * 0.89F);
				drawSolidBeam(buffer, pose.last(), sparkBend, sparkEnd, width * 0.63D, 0xECFAFF, trailAlpha * 0.78F);
			}
		}
	}

	private static void drawSolidBeam(VertexConsumer buffer, PoseStack.Pose matrix, Vec3 start, Vec3 end,
			double halfWidth, int color, float alpha) {
		Vec3 direction = end.subtract(start);
		if (direction.lengthSqr() < 1.0E-6D) {
			return;
		}
		Vec3 normal = direction.normalize();
		Vec3 axis = Math.abs(normal.y) < 0.99D ? new Vec3(0.0D, 1.0D, 0.0D) : new Vec3(1.0D, 0.0D, 0.0D);
		Vec3 u = normal.cross(axis).normalize().scale(halfWidth);
		Vec3 v = normal.cross(u);
		Vec3 a = u.add(v);
		Vec3 b = u.subtract(v);
		solidFace(buffer, matrix, start.add(a), start.add(b), end.add(b), end.add(a), color, alpha);
		solidFace(buffer, matrix, start.add(b), start.subtract(a), end.subtract(a), end.add(b), color, alpha);
		solidFace(buffer, matrix, start.subtract(a), start.subtract(b), end.subtract(b), end.subtract(a), color, alpha);
		solidFace(buffer, matrix, start.subtract(b), start.add(a), end.add(a), end.subtract(b), color, alpha);
	}

	private static void solidFace(VertexConsumer buffer, PoseStack.Pose matrix,
			Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
		solidVertex(buffer, matrix, a, color, alpha);
		solidVertex(buffer, matrix, b, color, alpha);
		solidVertex(buffer, matrix, c, color, alpha);
		solidVertex(buffer, matrix, d, color, alpha);
	}

	private static void solidVertex(VertexConsumer buffer, PoseStack.Pose matrix, Vec3 point, int color, float alpha) {
		buffer.vertex(matrix.pose(), (float) point.x, (float) point.y, (float) point.z)
				.color((color >> 16) & 255, (color >> 8) & 255, color & 255, Math.round(alpha * 255.0F))
				.endVertex();
	}

	private static void drawEndpointRing(PoseStack pose, MultiBufferSource buffers, org.joml.Vector3f offset,
			float radius, int color, float alpha) {
		pose.pushPose();
		pose.translate(offset.x(), offset.y(), offset.z());
		drawGround(pose, buffers, RUNE, radius, 0.055F, color, alpha);
		pose.popPose();
	}

	private static void drawColumn(PoseStack pose, MultiBufferSource buffers, float halfWidth,
			float height, int color, float alpha) {
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(COLUMN));
		pose.pushPose();
		for (int i = 0; i < 2; i++) {
			var matrix = pose.last();
			vertex(buffer, matrix, -halfWidth, 0.01F, 0.0F, 0.0F, COLUMN_ROOT_V, color, alpha);
			vertex(buffer, matrix, halfWidth, 0.01F, 0.0F, 1.0F, COLUMN_ROOT_V, color, alpha);
			vertex(buffer, matrix, halfWidth, height, 0.0F, 1.0F, 0.0F, color, alpha * 0.65F);
			vertex(buffer, matrix, -halfWidth, height, 0.0F, 0.0F, 0.0F, color, alpha * 0.65F);
			pose.mulPose(Axis.YP.rotationDegrees(90.0F));
		}
		pose.popPose();
	}

	private static void drawDirection(PoseStack pose, MultiBufferSource buffers, org.joml.Vector3f offset,
			float halfWidth, int color, float alpha) {
		Vec3 end = new Vec3(offset.x(), offset.y(), offset.z());
		Vec3 across = new Vec3(-end.z, 0.0D, end.x).normalize().scale(halfWidth);
		if (across.lengthSqr() < 1.0E-6D) {
			return;
		}
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(DIRECTION));
		Vec3 lift = new Vec3(0.0D, 0.065D, 0.0D);
		drawStrip(buffer, pose.last(), lift, end.add(lift), across, 0.0F,
				Math.max(1.0F, (float) end.horizontalDistance() / 5.0F), color, alpha);
	}

	private static void drawAimedRay(PoseStack pose, MultiBufferSource buffers, org.joml.Vector3f offset,
			boolean warning, float radius, int color, float fade, float time) {
		drawAimedRay(pose, buffers, offset, warning, radius, color, fade, time, 0xFFF6CD);
	}

	private static void drawAimedRay(PoseStack pose, MultiBufferSource buffers, org.joml.Vector3f offset,
			boolean warning, float radius, int color, float fade, float time, int coreColor) {
		if (warning) {
			drawSolidBeam(buffers.getBuffer(RenderType.debugQuads()), pose.last(), Vec3.ZERO,
					new Vec3(offset.x(), offset.y(), offset.z()), 0.025D, color, fade * 0.74F);
		} else {
			drawLink(pose, buffers, offset, 0.25F, coreColor, fade * 0.98F, time);
			drawLink(pose, buffers, offset, radius, color, fade * 0.61F, time);
		}
	}

	private static void drawLink(PoseStack pose, MultiBufferSource buffers, org.joml.Vector3f offset,
			float halfWidth, int color, float alpha, float time) {
		Vec3 end = new Vec3(offset.x(), offset.y(), offset.z());
		if (end.lengthSqr() < 1.0E-6D) {
			return;
		}
		Vec3 normal = end.normalize();
		Vec3 cross = end.cross(new Vec3(0.0D, 1.0D, 0.0D));
		Vec3 width = cross.lengthSqr() < 1.0E-6D ? new Vec3(halfWidth, 0.0D, 0.0D)
				: cross.normalize().scale(halfWidth);
		float start = -(time * 0.037F) % 1.0F;
		float tail = start + Math.max(1.0F, (float) end.length() / 5.0F);
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(BEAM));
		drawStrip(buffer, pose.last(), Vec3.ZERO, end, width, start, tail, color, alpha);
		drawStrip(buffer, pose.last(), Vec3.ZERO, end, normal.cross(width), start, tail, color, alpha);
	}

	private static void drawStrip(VertexConsumer buffer, PoseStack.Pose matrix, Vec3 start, Vec3 end,
			Vec3 across, float startV, float endV, int color, float alpha) {
		var a = start.subtract(across);
		var b = start.add(across);
		var c = end.add(across);
		var d = end.subtract(across);
		vertex(buffer, matrix, (float) a.x, (float) a.y, (float) a.z, 0.0F, startV, color, alpha);
		vertex(buffer, matrix, (float) b.x, (float) b.y, (float) b.z, 1.0F, startV, color, alpha);
		vertex(buffer, matrix, (float) c.x, (float) c.y, (float) c.z, 1.0F, endV, color, alpha);
		vertex(buffer, matrix, (float) d.x, (float) d.y, (float) d.z, 0.0F, endV, color, alpha);
	}

	private static void drawLeaderAura(ThreatVisualEntity entity, PoseStack pose, MultiBufferSource buffers,
			float partialTick, int color, float fade) {
		float time = entity.moteTime(partialTick);
		float alpha;
		float y;
		int divisions;
		switch (entity.visualId()) {
			case "command_aura" -> {
				alpha = 0.80F;
				y = 0.025F;
				divisions = 4;
			}
			case "intimidation_aura" -> {
				alpha = 0.68F + 0.15F * Mth.sin(time * 0.19F);
				y = 0.045F;
				divisions = 0;
			}
			case "bastion_aura" -> {
				alpha = 0.77F;
				y = 0.063F;
				divisions = 8;
				drawAura(pose, buffers, Math.max(0.45F, entity.intensity() * 0.56F), color, fade * 0.42F);
			}
			case "suppression_aura" -> {
				alpha = 0.61F;
				y = 0.082F;
				divisions = 12;
			}
			case "bloodlust_aura" -> {
				alpha = 0.73F + 0.16F * Mth.sin(time * 0.31F);
				y = 0.10F;
				divisions = 0;
			}
			default -> {
				return;
			}
		}
		drawAuraRim(pose, buffers, entity.radius(), y, time, divisions, color, fade * alpha);
	}

	private static void drawAuraRim(PoseStack pose, MultiBufferSource buffers, float radius,
			float y, float time, int divisions, int color, float alpha) {
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(RING));
		var matrix = pose.last();
		int segments = 64;
		float uvOuter = RING_OUTER_DIAMETER_UV * 0.5F;
		// 只取原圆环最外侧的像素，露出内环区域的地面。
		float uvInner = 56.0F / 128.0F;
		float inner = radius * uvInner / uvOuter;
		for (int i = 0; i < segments; i++) {
			float a = Mth.TWO_PI * i / segments;
			float b = Mth.TWO_PI * (i + 1) / segments;
			float ax = Mth.cos(a), az = Mth.sin(a), bx = Mth.cos(b), bz = Mth.sin(b);
			float light = divisions == 0 ? 1.0F
					: 0.72F + 0.28F * Math.max(0.0F, Mth.cos(a * divisions - time * 0.045F));
			float opacity = alpha * light;
			rimVertex(buffer, matrix, ax, az, inner, uvInner, y, color, opacity * 0.62F);
			rimVertex(buffer, matrix, bx, bz, inner, uvInner, y, color, opacity * 0.62F);
			rimVertex(buffer, matrix, bx, bz, radius, uvOuter, y, color, opacity);
			rimVertex(buffer, matrix, ax, az, radius, uvOuter, y, color, opacity);
		}
	}

	private static void rimVertex(VertexConsumer buffer, PoseStack.Pose matrix,
			float x, float z, float radius, float uvRadius, float y, int color, float alpha) {
		vertex(buffer, matrix, x * radius, y, z * radius,
				0.5F + x * uvRadius, 0.5F + z * uvRadius, color, alpha);
	}

	private static void drawBodyCrack(PoseStack pose, MultiBufferSource buffers,
			float height, float halfWidth, int color, float alpha) {
		var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(CRACK));
		pose.pushPose();
		pose.translate(0.0D, 0.05D, 0.0D);
		for (int plane = 0; plane < 2; plane++) {
			var matrix = pose.last();
			vertex(buffer, matrix, -halfWidth, 0.0F, 0.0F, 0.0F, 1.0F, color, alpha);
			vertex(buffer, matrix, halfWidth, 0.0F, 0.0F, 1.0F, 1.0F, color, alpha);
			vertex(buffer, matrix, halfWidth, height, 0.0F, 1.0F, 0.0F, color, alpha);
			vertex(buffer, matrix, -halfWidth, height, 0.0F, 0.0F, 0.0F, color, alpha);
			pose.mulPose(Axis.YP.rotationDegrees(90.0F));
		}
		pose.popPose();
	}

	private static void drawRing(PoseStack pose, MultiBufferSource buffers, float radius, int color, float alpha) {
		drawGround(pose, buffers, RING, radius, 0.018F, color, alpha);
	}

	private static void drawGround(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture,
			float radius, float y, int color, float alpha) {
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(texture));
		var matrix = pose.last();
		vertex(buffer, matrix, -radius, y, -radius, 0.0F, 0.0F, color, alpha);
		vertex(buffer, matrix, -radius, y, radius, 0.0F, 1.0F, color, alpha);
		vertex(buffer, matrix, radius, y, radius, 1.0F, 1.0F, color, alpha);
		vertex(buffer, matrix, radius, y, -radius, 1.0F, 0.0F, color, alpha);
	}

	private static void drawAura(PoseStack pose, MultiBufferSource buffers, float radius, int color, float alpha) {
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHELL));
		pose.pushPose();
		for (int i = 0; i < 2; i++) {
			var matrix = pose.last();
			vertex(buffer, matrix, -radius, 0.0F, 0.0F, 0.0F, 1.0F, color, alpha);
			vertex(buffer, matrix, radius, 0.0F, 0.0F, 1.0F, 1.0F, color, alpha);
			vertex(buffer, matrix, radius, 2.0F * radius, 0.0F, 1.0F, 0.0F, color, alpha);
			vertex(buffer, matrix, -radius, 2.0F * radius, 0.0F, 0.0F, 0.0F, color, alpha);
			pose.mulPose(Axis.YP.rotationDegrees(90.0F));
		}
		pose.popPose();
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
			float u, float v, int color, float alpha) {
		buffer.vertex(pose.pose(), x, y, z)
				.color((color >> 16) & 255, (color >> 8) & 255, color & 255, Math.round(255.0F * alpha))
				.uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
				.normal(pose.normal(), 0.0F, 1.0F, 0.0F).endVertex();
	}

	@Override
	public ResourceLocation getTextureLocation(ThreatVisualEntity entity) {
		return BEAM;
	}

	/** 隔墙只保留低透明的预警细芯。 */
	private abstract static class CoreLayer extends RenderType {
		private static final RenderType TYPE = create("summy_threat_warning_core", DefaultVertexFormat.NEW_ENTITY,
				VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
						.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
						.setTextureState(new TextureStateShard(JADE_BEAM, false, false))
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setDepthTestState(NO_DEPTH_TEST)
						.setCullState(NO_CULL)
						.setOverlayState(OVERLAY)
						.setWriteMaskState(COLOR_WRITE)
						.createCompositeState(false));

		private CoreLayer() {
			super("summy_threat_warning_core", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
					256, false, true, () -> {}, () -> {});
		}
	}
}
