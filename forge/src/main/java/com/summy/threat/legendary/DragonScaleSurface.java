package com.summy.threat.legendary;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.SlimeRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class DragonScaleSurface {
	private static final ResourceLocation ENDER_SKIN =
			ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/enderdragon/dragon.png");
	private static final Set<EntityRenderer<?>> LAYER_RENDERERS = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final Map<Integer, List<ThreatVisualEntity>> PROXIES = new HashMap<>();
	private static final Map<ResourceLocation, RenderType> MASK_TYPES = new HashMap<>();
	private static final Map<RenderType, BufferBuilder> MASK_BUFFERS = new IdentityHashMap<>();
	private static final List<BufferBuilder> MASK_BUFFER_POOL = new ArrayList<>();
	private static ShaderInstance maskShader;
	private static ShaderInstance outlineShader;
	private static TextureTarget maskTarget;
	private static boolean deferForVanillaGlow;

	private DragonScaleSurface() {
	}

	static void registerShaders(RegisterShadersEvent event) throws IOException {
		event.registerShader(new ShaderInstance(event.getResourceProvider(), shaderId("defense_mask"),
				DefaultVertexFormat.NEW_ENTITY), shader -> maskShader = shader);
		event.registerShader(new ShaderInstance(event.getResourceProvider(), shaderId("defense_outline"),
				DefaultVertexFormat.POSITION), shader -> outlineShader = shader);
	}

	private static ResourceLocation shaderId(String name) {
		return ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID, name);
	}

	/** 每帧索引一次已同步的代理，普通生物渲染时只需按 ID 查表。 */
	public static void beginFrame() {
		PROXIES.clear();
		deferForVanillaGlow = false;
		var level = Minecraft.getInstance().level;
		if (level == null || maskShader == null || outlineShader == null) {
			return;
		}
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof ThreatVisualEntity visual && visual.surfaceOwnerId() >= 0
					&& DragonSurfaceRules.layer(visual.category(), visual.role(), visual.visualId()) != null) {
				PROXIES.computeIfAbsent(visual.surfaceOwnerId(), ignored -> new ArrayList<>(3)).add(visual);
			}
		}
	}

	public static void renderEnderDragon(EnderDragon dragon, EntityModel<EnderDragon> model, PoseStack pose,
			float partialTick) {
		render(dragon, model, ENDER_SKIN, pose, partialTick);
	}

	static void addLivingLayers(EntityRenderersEvent.AddLayers event) {
		LAYER_RENDERERS.clear();
		for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
			EntityRenderer<?> renderer = event.getEntityRenderer(type);
			if (renderer instanceof LivingEntityRenderer<?, ?> living && LAYER_RENDERERS.add(renderer)) {
				if (renderer instanceof SlimeRenderer slime) {
					// 半透明外壳写入深度，取内核轮廓会被外壳遮住。
					addLivingLayer(slime, new SlimeModel<>(event.getEntityModels().bakeLayer(ModelLayers.SLIME_OUTER)));
				} else {
					addLivingLayer(living, null);
				}
			}
		}
	}

	static boolean hasModelLayer(ThreatVisualEntity visual) {
		if (maskShader == null || outlineShader == null) {
			return false;
		}
		Entity owner = visual.level().getEntity(visual.surfaceOwnerId());
		if (!(owner instanceof LivingEntity living)) {
			return false;
		}
		if (owner.isInvisible()) {
			return true;
		}
		EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(living);
		return LAYER_RENDERERS.contains(renderer) || renderer instanceof EnderDragonRenderer;
	}

	private static <T extends LivingEntity> void render(T owner, EntityModel<T> model, ResourceLocation texture,
			PoseStack pose, float partialTick) {
		var proxies = PROXIES.get(owner.getId());
		if (proxies == null || !owner.isAlive() || owner.isInvisible()) {
			return;
		}
		var layers = new DragonSurfaceRules.Layers();
		for (ThreatVisualEntity visual : proxies) {
			var layer = DragonSurfaceRules.layer(visual.category(), visual.role(), visual.visualId());
			layers.add(layer, visual.drawnPhase(), visual.opacity(partialTick));
		}
		if (layers.gold() == 0.0F && layers.rose() == 0.0F && layers.cyan() == 0.0F) {
			return;
		}
		RenderType type = MASK_TYPES.computeIfAbsent(texture, MaskType::create);
		BufferBuilder buffer = MASK_BUFFERS.computeIfAbsent(type, ignored -> {
			// BufferBuilder ?????????????????????????
			int index = MASK_BUFFERS.size();
			if (index == MASK_BUFFER_POOL.size()) {
				MASK_BUFFER_POOL.add(new BufferBuilder(256));
			}
			BufferBuilder builder = MASK_BUFFER_POOL.get(index);
			builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
			return builder;
		});
		// 冰火与原版龙模型可能自行提供顶点颜色，遮罩始终使用独立的三通道状态。
		VertexConsumer mask = new VertexConsumerWrapper(buffer) {
			@Override
			public VertexConsumer color(int red, int green, int blue, int alpha) {
				parent.color(Math.round(layers.gold() * 255.0F), Math.round(layers.rose() * 255.0F),
						Math.round(layers.cyan() * 255.0F), 255);
				return this;
			}
		};
		model.renderToBuffer(pose, mask, 0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
		deferForVanillaGlow |= Minecraft.getInstance().shouldEntityAppearGlowing(owner);
	}

	@SubscribeEvent
	public static void renderOutline(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || MASK_BUFFERS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget scene = minecraft.getMainRenderTarget();
		try {
			prepareMask(scene);
			for (var entry : MASK_BUFFERS.entrySet()) {
				entry.getKey().end(entry.getValue(), RenderSystem.getVertexSorting());
			}
			scene.bindWrite(true);
			if (!deferForVanillaGlow) {
				composite(false);
			}
		} finally {
			MASK_BUFFERS.clear();
			scene.bindWrite(true);
		}
	}

	public static void compositeAfterVanillaGlow(boolean handDepthReady) {
		if (!deferForVanillaGlow) {
			return;
		}
		deferForVanillaGlow = false;
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
		composite(handDepthReady);
	}

	private static void prepareMask(RenderTarget scene) {
		if (maskTarget == null) {
			maskTarget = new TextureTarget(scene.width, scene.height, true, Minecraft.ON_OSX);
			maskTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
		}
		if (maskTarget.width != scene.width || maskTarget.height != scene.height) {
			maskTarget.resize(scene.width, scene.height, Minecraft.ON_OSX);
		}
		if (scene.isStencilEnabled() && !maskTarget.isStencilEnabled()) {
			maskTarget.enableStencil();
		}
		maskTarget.clear(Minecraft.ON_OSX);
		// 模型遮罩先和世界深度比较。合成时再检查边缘扩张像素处的深度。
		maskTarget.copyDepthFrom(scene);
		maskTarget.bindWrite(true);
	}

	private static void composite(boolean handDepthReady) {
		// 手部绘制前会清空主深度。延后合成时只通过仍处于最远深度的像素。
		if (handDepthReady) {
			RenderSystem.enableDepthTest();
		} else {
			RenderSystem.disableDepthTest();
		}
		RenderSystem.depthMask(false);
		ShaderInstance previousShader = RenderSystem.getShader();
		try {
			RenderSystem.setShader(() -> outlineShader);
			outlineShader.setSampler("MaskSampler", maskTarget.getColorTextureId());
			outlineShader.setSampler("DepthSampler", maskTarget.getDepthTextureId());
			BufferBuilder quad = Tesselator.getInstance().getBuilder();
			quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
			quad.vertex(-1.0D, -1.0D, 1.0D).endVertex();
			quad.vertex(1.0D, -1.0D, 1.0D).endVertex();
			quad.vertex(1.0D, 1.0D, 1.0D).endVertex();
			quad.vertex(-1.0D, 1.0D, 1.0D).endVertex();
			BufferUploader.drawWithShader(quad.end());
		} finally {
			RenderSystem.setShader(() -> previousShader);
			RenderSystem.disableBlend();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}

	private static <T extends LivingEntity, M extends EntityModel<T>> void addLivingLayer(
			LivingEntityRenderer<T, M> renderer, EntityModel<T> outerModel) {
		renderer.addLayer(new BodyRimLayer<>(renderer, outerModel));
	}

	private static final class BodyRimLayer<T extends LivingEntity, M extends EntityModel<T>>
			extends RenderLayer<T, M> {
		private final EntityModel<T> outerModel;

		private BodyRimLayer(RenderLayerParent<T, M> parent, EntityModel<T> outerModel) {
			super(parent);
			this.outerModel = outerModel;
		}

		@Override
		public void render(PoseStack pose, MultiBufferSource buffers, int light, T owner,
				float limbSwing, float limbAmount, float partialTick, float age, float yaw, float pitch) {
			if (!PROXIES.containsKey(owner.getId())) {
				return;
			}
			EntityModel<T> model = getParentModel();
			if (outerModel != null) {
				model.copyPropertiesTo(outerModel);
				outerModel.prepareMobModel(owner, limbSwing, limbAmount, partialTick);
				outerModel.setupAnim(owner, limbSwing, limbAmount, age, yaw, pitch);
				model = outerModel;
			}
			DragonScaleSurface.render(owner, model, getTextureLocation(owner), pose, partialTick);
		}
	}

	private abstract static class MaskType extends RenderType {
		private MaskType() {
			super("summy_threat_defense_mask", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
					256, false, false, () -> {}, () -> {});
		}

		private static RenderType create(ResourceLocation texture) {
			return RenderType.create("summy_threat_defense_mask", DefaultVertexFormat.NEW_ENTITY,
					VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
							.setShaderState(new ShaderStateShard(() -> maskShader))
							.setTextureState(new TextureStateShard(texture, false, false))
							.setDepthTestState(LEQUAL_DEPTH_TEST)
							.setCullState(NO_CULL)
							.createCompositeState(false));
		}
	}
}
