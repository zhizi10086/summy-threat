package com.summy.threat.legendary;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.summy.threat.SummyThreat;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraftforge.registries.ForgeRegistries;

/** 远古龙鳞复用宿主已经计算好的模型姿势，只叠加蒙版覆盖的鳞片。 */
public final class DragonScaleSurface {
	private static final String ICE_AND_FIRE_RENDERER =
			"com.github.alexthe666.iceandfire.client.render.entity.RenderDragonBase";
	private static final RenderType ENDER = SurfaceRenderType.create("ender_dragon");
	private static final RenderType ICE_AND_FIRE = SurfaceRenderType.create("ice_and_fire");

	private DragonScaleSurface() {
	}

	public static void renderEnderDragon(EnderDragon dragon, EntityModel<EnderDragon> model, PoseStack pose,
			MultiBufferSource buffers, float partialTick) {
		render(dragon, model, pose, buffers, partialTick, ENDER);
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
		Entity owner = visual.level().getEntity(visual.surfaceOwnerId());
		if (!(owner instanceof LivingEntity living)) {
			return false;
		}
		EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(living);
		return (owner instanceof EnderDragon && renderer instanceof EnderDragonRenderer)
				|| (DragonBossPolicy.isKnownIceFireDragon(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(owner.getType())))
						&& isIceAndFireRenderer(renderer));
	}

	private static <T extends LivingEntity> void render(T owner, EntityModel<T> model, PoseStack pose,
			MultiBufferSource buffers, float partialTick, RenderType renderType) {
		if (!owner.isAlive() || owner.isInvisible()) {
			return;
		}
		float alpha = 0;
		int color = 0;
		// 空间范围只用来缩小查询；必须匹配当前宿主的网络 ID。
		for (ThreatVisualEntity visual : owner.level().getEntitiesOfClass(ThreatVisualEntity.class,
				owner.getBoundingBox().inflate(8), proxy -> proxy.surfaceOwnerId() == owner.getId())) {
			float layerAlpha = (visual.drawnPhase() == ThreatVisualEntity.IMPACT ? 0.42F : 0.16F)
					* visual.opacity(partialTick);
			if (layerAlpha > alpha) {
				alpha = layerAlpha;
				color = visual.color();
			}
		}
		if (alpha > 0) {
			// 末影龙模型写死了白色；在顶点输出时染色，两类模型共用同一规则。
			VertexConsumer tinted = new SurfaceTint(buffers.getBuffer(renderType), color);
			model.renderToBuffer(pose, tinted, LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, 1, 1, 1, alpha);
		}
	}

	static <T extends LivingEntity, M extends EntityModel<T>> void addIceAndFireLayer(
			LivingEntityRenderer<T, M> renderer) {
		renderer.addLayer(new IceAndFireLayer<>(renderer));
	}

	private static final class IceAndFireLayer<T extends LivingEntity, M extends EntityModel<T>>
			extends RenderLayer<T, M> {
		private IceAndFireLayer(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack pose, MultiBufferSource buffers, int light, T owner,
				float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
			DragonScaleSurface.render(owner, getParentModel(), pose, buffers, partialTick, ICE_AND_FIRE);
		}
	}

	private static final class SurfaceTint extends VertexConsumerWrapper {
		private final int red;
		private final int green;
		private final int blue;

		private SurfaceTint(VertexConsumer delegate, int rgb) {
			super(delegate);
			red = (rgb >> 16) & 255;
			green = (rgb >> 8) & 255;
			blue = rgb & 255;
		}

		@Override
		public VertexConsumer color(int r, int g, int b, int a) {
			super.color(r * red / 255, g * green / 255, b * blue / 255, a);
			return this;
		}
	}

	private abstract static class SurfaceRenderType extends RenderType {
		private SurfaceRenderType() {
			super("summy_threat_dragon_surface", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
					256, false, false, () -> {}, () -> {});
		}

		private static RenderType create(String atlas) {
			ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID,
					"textures/entity/ancient_dragon_scales/" + atlas + ".png");
			// 只给共面的鳞片一个深度偏置，保持宿主轮廓，不向深度缓冲写入。
			return create("summy_threat_dragon_surface_" + atlas, DefaultVertexFormat.NEW_ENTITY,
					VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
							.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
							.setTextureState(new TextureStateShard(texture, false, false))
							.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
							.setDepthTestState(LEQUAL_DEPTH_TEST)
							.setLayeringState(POLYGON_OFFSET_LAYERING)
							.setCullState(NO_CULL)
							.setOverlayState(OVERLAY)
							.setWriteMaskState(COLOR_WRITE)
							.createCompositeState(false));
		}
	}
}
