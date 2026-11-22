package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 将同步防护代理绘制为有深度遮挡的模型轮廓光。 */
public final class DragonScaleSurface {
	private static final String ICE_AND_FIRE_RENDERER =
			"com.github.alexthe666.iceandfire.client.render.entity.RenderDragonBase";
	private static final float MODEL_EXPANSION = 1.035F;
	private static final ResourceLocation WHITE =
			ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");
	private static final RenderType BODY_RIM = BodyRimType.create();

	private DragonScaleSurface() {
	}

	public static void renderEnderDragon(EnderDragon dragon, EntityModel<EnderDragon> model, PoseStack pose,
			MultiBufferSource buffers, float partialTick) {
		render(dragon, model, pose, buffers, partialTick);
	}

	static void addLivingLayers(EntityRenderersEvent.AddLayers event) {
		Set<EntityRenderer<?>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
			String id = String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(type));
			if (type.getCategory() != MobCategory.MONSTER && !DragonBossPolicy.hasScaleAtlas(id)) {
				continue;
			}
			EntityRenderer<?> renderer = event.getEntityRenderer(type);
			if (renderer instanceof LivingEntityRenderer<?, ?> living && seen.add(renderer)
					&& (!DragonBossPolicy.isKnownIceFireDragon(id) || isIceAndFireRenderer(renderer))) {
				addLivingLayer(living);
			}
		}
	}

	static boolean isIceAndFireRenderer(Object renderer) {
		for (Class<?> type = renderer == null ? null : renderer.getClass(); type != null; type = type.getSuperclass()) {
			if (ICE_AND_FIRE_RENDERER.equals(type.getName())) {
				return true;
			}
		}
		return false;
	}

	static boolean hasModelLayer(ThreatVisualEntity visual) {
		if (!DragonSurfaceRules.tracksSurfaceOwner(visual.category(), visual.role(), visual.visualId())) {
			return false;
		}
		Entity owner = visual.level().getEntity(visual.surfaceOwnerId());
		if (!(owner instanceof LivingEntity living)) {
			return false;
		}
		EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(living);
		if (visual.category() == ThreatVisualEntity.EXIMUS) {
			return renderer instanceof LivingEntityRenderer<?, ?>;
		}
		String id = String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(owner.getType()));
		return owner instanceof EnderDragon && renderer instanceof EnderDragonRenderer
				|| DragonBossPolicy.isKnownIceFireDragon(id) && isIceAndFireRenderer(renderer);
	}

	private static <T extends LivingEntity> void render(T owner, EntityModel<T> model, PoseStack pose,
			MultiBufferSource buffers, float partialTick) {
		if (!owner.isAlive() || owner.isInvisible()) {
			return;
		}
		String ownerTypeId = String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(owner.getType()));
		boolean supportedDragon = owner instanceof EnderDragon || DragonBossPolicy.isKnownIceFireDragon(ownerTypeId);
		if (!DragonSurfaceRules.needsOwnerVisualLookup(supportedDragon,
				owner.getPersistentData().getBoolean("summy_threat:eximus"))) {
			return;
		}
		float alpha = 0.0F;
		int color = 0;
		for (ThreatVisualEntity visual : owner.level().getEntitiesOfClass(ThreatVisualEntity.class,
				owner.getBoundingBox().inflate(1.25D), proxy -> proxy.surfaceOwnerId() == owner.getId())) {
			if (!DragonSurfaceRules.tracksSurfaceOwner(visual.category(), visual.role(), visual.visualId())) {
				continue;
			}
			float baseAlpha = visual.drawnPhase() == ThreatVisualEntity.IMPACT ? 0.98F : 0.64F;
			float layerAlpha = baseAlpha * visual.opacity(partialTick);
			if (layerAlpha > alpha) {
				alpha = layerAlpha;
				color = DragonSurfaceRules.color(visual.category(), visual.visualId(), visual.color());
			}
		}
		if (alpha <= 0.0F) {
			return;
		}
		VertexConsumer rim = new RimQuadConsumer(buffers.getBuffer(BODY_RIM), color, alpha);
		pose.pushPose();
		pose.scale(MODEL_EXPANSION, MODEL_EXPANSION, MODEL_EXPANSION);
		model.renderToBuffer(pose, rim, LightTexture.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
		pose.popPose();
	}

	private static <T extends LivingEntity, M extends EntityModel<T>> void addLivingLayer(
			LivingEntityRenderer<T, M> renderer) {
		renderer.addLayer(new BodyRimLayer<>(renderer));
	}

	private static final class BodyRimLayer<T extends LivingEntity, M extends EntityModel<T>>
			extends RenderLayer<T, M> {
		private BodyRimLayer(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack pose, MultiBufferSource buffers, int light, T owner,
				float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
			DragonScaleSurface.render(owner, getParentModel(), pose, buffers, partialTick);
		}
	}

	private static final class RimQuadConsumer extends VertexConsumerWrapper {
		private final float[][] quad = new float[4][3];
		private final float[][] normals = new float[4][3];
		private final int red;
		private final int green;
		private final int blue;
		private final int alpha;
		private int quadSize;
		private float x;
		private float y;
		private float z;
		private float normalX;
		private float normalY;
		private float normalZ;

		private RimQuadConsumer(VertexConsumer parent, int color, float alpha) {
			super(parent);
			red = (color >> 16) & 255;
			green = (color >> 8) & 255;
			blue = color & 255;
			this.alpha = Math.round(alpha * 255.0F);
		}

		@Override
		public VertexConsumer vertex(double x, double y, double z) {
			this.x = (float) x;
			this.y = (float) y;
			this.z = (float) z;
			return this;
		}

		@Override
		public VertexConsumer color(int r, int g, int b, int a) {
			return this;
		}

		@Override
		public VertexConsumer uv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer overlayCoords(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer uv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer normal(float x, float y, float z) {
			normalX = x;
			normalY = y;
			normalZ = z;
			return this;
		}

		@Override
		public VertexConsumer misc(VertexFormatElement element, int... values) {
			return this;
		}

		@Override
		public void defaultColor(int r, int g, int b, int a) {
		}

		@Override
		public void unsetDefaultColor() {
		}

		@Override
		public void endVertex() {
			float[] vertex = quad[quadSize];
			vertex[0] = x;
			vertex[1] = y;
			vertex[2] = z;
			float[] normal = normals[quadSize++];
			normal[0] = normalX;
			normal[1] = normalY;
			normal[2] = normalZ;
			if (quadSize != 4) {
				return;
			}
			for (int index = 0; index < 4; index++) {
				float[] point = quad[index];
				float[] faceNormal = normals[index];
				int vertexAlpha = Math.round(alpha * DragonSurfaceRules.rimStrength(faceNormal[2]) * 255.0F);
				parent.vertex(point[0], point[1], point[2]).color(red, green, blue, vertexAlpha)
						.uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY)
						.uv2(LightTexture.FULL_BRIGHT)
						.normal(faceNormal[0], faceNormal[1], faceNormal[2]).endVertex();
			}
			quadSize = 0;
		}
	}

	private abstract static class BodyRimType extends RenderType {
		private BodyRimType() {
			super("summy_threat_body_rim", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
					256, false, true, () -> {}, () -> {});
		}

		private static RenderType create() {
			return RenderType.create("summy_threat_body_rim", DefaultVertexFormat.NEW_ENTITY,
					VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
							.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
							.setTextureState(new TextureStateShard(WHITE, false, false))
							.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
							.setDepthTestState(LEQUAL_DEPTH_TEST)
							.setLayeringState(NO_LAYERING)
							.setCullState(NO_CULL)
							.setOverlayState(OVERLAY)
							.setWriteMaskState(COLOR_WRITE)
							.createCompositeState(false));
		}
	}
}
