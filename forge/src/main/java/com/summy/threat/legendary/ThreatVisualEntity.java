package com.summy.threat.legendary;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 仅同步表现。技能实例持有命中坐标、计时和伤害。 */
public final class ThreatVisualEntity extends Entity {
	public static final byte LEGENDARY = 0, LEADER = 1, EXIMUS = 2, BOSS = 3, TL = 4;
	public static final byte PRIMARY = 0, BEAM = 1, MARKER = 2, AURA = 3, GROUND_RING = 4;
	public static final byte WARNING = 0, ACTIVE = 1, IMPACT = 2, FADING = 3;
	public static final int LOCKED = 1;
	public static final String DRAGON_SCALES = "ancient_dragon_scales";
	public static final String BASE_RESISTANCE = "legendary_resistance";
	static final float JADE_BEAM_HEIGHT = 12.0F;
	private static final int FADE_IN_TICKS = 6;
	private static final int FADE_OUT_TICKS = 10;

	private static final EntityDataAccessor<Byte> CATEGORY = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<String> VISUAL_ID = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Byte> ROLE = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Float> PROGRESS = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ANGLE = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> INTENSITY = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> FLAGS = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3f> OFFSET = SynchedEntityData.defineId(ThreatVisualEntity.class, EntityDataSerializers.VECTOR3);

	// 多目标提示共用主代理。仅同步渲染所需的目标 ID 和冻结落点。
	private static final EntityDataAccessor<CompoundTag> DETAILS = SynchedEntityData.defineId(
			ThreatVisualEntity.class, EntityDataSerializers.COMPOUND_TAG);
	// 贴体层与末影龙护壳按宿主 ID 取状态和插值位置。
	private static final EntityDataAccessor<Integer> SURFACE_OWNER = SynchedEntityData.defineId(
			ThreatVisualEntity.class, EntityDataSerializers.INT);
	@javax.annotation.Nullable
	private LivingEntity auraOwner;
	@javax.annotation.Nullable
	private LivingEntity skillOwner;
	private long expiresAt;
	private int clientFadeStart;
	private int clientPhaseStart;
	private byte clientLastPhase = WARNING;
	private Vector3f previousOffset = new Vector3f();

	public ThreatVisualEntity(EntityType<? extends ThreatVisualEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	/** 场地代理固定在地面投影，生成失败时技能照常结算。 */
	@javax.annotation.Nullable
	static ThreatVisualEntity spawnGround(ServerLevel level, LegendaryActionId id, Vec3 center,
			int lifetime, float radius, float angle, float intensity) {
		return spawnGround(level, id, center, lifetime, radius, angle, intensity, id.color());
	}

	@javax.annotation.Nullable
	static ThreatVisualEntity spawnGround(ServerLevel level, LegendaryActionId id, Vec3 center,
			int lifetime, float radius, float angle, float intensity, int color) {
		ThreatVisualEntity visual = ModLegendaryEntities.THREAT_VISUAL.get().create(level);
		if (visual == null) {
			return null;
		}
		visual.initialize(LEGENDARY, id.id(), PRIMARY, color, level.getGameTime() + lifetime);
		visual.setPos(center.x, center.y, center.z);
		visual.update(WARNING, 0.0F, radius, angle, intensity, 0, Vec3.ZERO);
		return level.addFreshEntity(visual) ? visual : null;
	}

	@javax.annotation.Nullable
	public static ThreatVisualEntity spawnLeaderAura(LivingEntity owner, String id, int color, float radius) {
		if (!(owner.level() instanceof ServerLevel level) || !owner.isAlive()) {
			return null;
		}
		ThreatVisualEntity visual = ModLegendaryEntities.THREAT_VISUAL.get().create(level);
		if (visual == null) {
			return null;
		}
		visual.auraOwner = owner;
		visual.initialize(LEADER, id, AURA, color, Long.MAX_VALUE);
		visual.setPos(owner.getX(), owner.getY(), owner.getZ());
		visual.update(ACTIVE, 0.0F, radius, 0.0F, owner.getBbHeight(), 0, Vec3.ZERO);
		return level.addFreshEntity(visual) ? visual : null;
	}

	/** 尸爆不跟随死亡实体；死亡动画结束或来源提前移除都不截断预警。 */
	@javax.annotation.Nullable
	public static ThreatVisualEntity spawnDeathBurst(ServerLevel level, Vec3 point, long start, int wind,
			int tail, float radius) {
		var v = ModLegendaryEntities.THREAT_VISUAL.get().create(level);
		if (v == null) return null;
		v.initialize(TL, "death_burst", PRIMARY, 0x44E4FF, start + wind + tail);
		v.setPos(point.x, point.y, point.z);
		v.update(WARNING, 0, radius, 0, 1, 0, Vec3.ZERO);
		SkillVisuals.groundClock(v, 0, point, start, wind, tail, 1, 0, 0);
		return level.addFreshEntity(v) ? v : null;
	}

	static ThreatVisualEntity createSkill(LivingEntity owner, ServerLevel level, byte category,
			String id, byte role, int color, Vec3 origin) {
		ThreatVisualEntity visual = ModLegendaryEntities.THREAT_VISUAL.get().create(level);
		if (visual != null) {
			visual.skillOwner = owner;
			visual.initialize(category, id, role, color, Long.MAX_VALUE);
			if (DragonSurfaceRules.layer(category, role, id) != null
					|| owner instanceof EnderDragon && category == BOSS && role == AURA) {
				visual.entityData.set(SURFACE_OWNER, owner.getId());
			}
			visual.setPos(origin.x, origin.y, origin.z);
		}
		return visual;
	}

	void refreshSkill(byte phase, Vec3 origin, float radius, float progress, float intensity,
			int flags, Vec3 offset, int lifetime) {
		expiresAt = level().getGameTime() + Math.max(1, lifetime) - 1;
		setPos(origin.x, origin.y, origin.z);
		update(phase, progress, radius, 0.0F, intensity, flags, offset);
	}

	/** 血战退出时沿用正常淡出。同一来源重新生效时复用现有代理。 */
	public void setLeaderAuraActive(boolean active) {
		if (isRemoved() || auraOwner == null) {
			return;
		}
		if (active && phase() == FADING) {
			entityData.set(PHASE, ACTIVE);
			expiresAt = Long.MAX_VALUE;
		} else if (!active && phase() != FADING) {
			finish(LegendaryActionInstance.StopReason.COMPLETED);
		}
	}

	void initialize(byte category, String id, byte role, int color, long expiresAt) {
		this.expiresAt = expiresAt;
		entityData.set(CATEGORY, category);
		entityData.set(VISUAL_ID, id);
		entityData.set(ROLE, role);
		entityData.set(COLOR, color);
	}

	void update(byte phase, float progress, float radius, float angle, float intensity, int flags, Vec3 offset) {
		entityData.set(PHASE, phase);
		entityData.set(PROGRESS, progress);
		entityData.set(RADIUS, radius);
		entityData.set(ANGLE, angle);
		entityData.set(INTENSITY, intensity);
		entityData.set(FLAGS, flags);
		entityData.set(OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
	}

	/** 正常收尾只延长渲染，技能实例已从服务器的运行列表移除。 */
	void finish(LegendaryActionInstance.StopReason reason) {
		if (isRemoved()) {
			return;
		}
		if (reason != LegendaryActionInstance.StopReason.COMPLETED) {
			discard();
			return;
		}
		entityData.set(PHASE, FADING);
		// 给相位同步留两刻余量，客户端能先降到零，再收到移除。
		expiresAt = level().getGameTime() + FADE_OUT_TICKS + 2;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (key == DETAILS && level().isClientSide()) {
			if (firstSnapshot == Long.MIN_VALUE) firstSnapshot = level().getGameTime();
			if (controlData().contains("wallX") && "phase_lunge".equals(visualId())) LungePose.receive(this);
		}
		if (key == PHASE && level().isClientSide()) {
			if (phase() == FADING) {
				clientFadeStart = tickCount;
			} else {
				clientLastPhase = phase();
				clientPhaseStart = tickCount;
			}
		} else if (level().isClientSide() && phase() == IMPACT
				&& (key == PROGRESS && "bladebreak_carapace".equals(visualId())
				|| key == FLAGS && "warding_charges".equals(visualId()))) {
			// 重复触发可复用同一个短闪代理；其相位不一定改变。
			clientPhaseStart = tickCount;
		}
	}

	byte drawnPhase() { return phase() == FADING ? clientLastPhase : phase(); }

	float phaseTime(float partialTick) {
		return Math.max(0.0F, moteTime(partialTick) - clientPhaseStart);
	}

	float opacity(float partialTick) {
		float age = tickCount + partialTick;
		float fadeIn = net.minecraft.util.Mth.clamp(age / FADE_IN_TICKS, 0.0F, 1.0F);
		if (phase() != FADING) {
			return fadeIn;
		}
		float fadeOut = net.minecraft.util.Mth.clamp(1.0F - (age - clientFadeStart) / FADE_OUT_TICKS, 0.0F, 1.0F);
		return Math.min(fadeIn, fadeOut);
	}

	float moteTime(float partialTick) {
		return phase() == FADING ? clientFadeStart : tickCount + partialTick;
	}

	float fadeElapsed(float partialTick) {
		return phase() == FADING ? Math.max(0.0F, tickCount + partialTick - clientFadeStart) : 0.0F;
	}

	public byte category() { return entityData.get(CATEGORY); }
	public String visualId() { return entityData.get(VISUAL_ID); }
	public byte role() { return entityData.get(ROLE); }
	public int color() { return entityData.get(COLOR); }
	public byte phase() { return entityData.get(PHASE); }
	public float progress() { return entityData.get(PROGRESS); }
	public float radius() { return entityData.get(RADIUS); }
	public float angle() { return entityData.get(ANGLE); }
	public float intensity() { return entityData.get(INTENSITY); }
	public int surfaceOwnerId() { return entityData.get(SURFACE_OWNER); }
	public int flags() { return entityData.get(FLAGS); }
	public Vector3f offset() { return entityData.get(OFFSET); }

	// 阶段时长和锁定对象仅在生成时写入。命中快照复用同一个同步字段。
	private JadeGroundTrail jadeGround;

	void setJadeVisualTiming(int warning, int active, int targetId) {
		CompoundTag data = new CompoundTag();
		data.putInt("jade_warning", warning);
		data.putInt("jade_active", active);
		data.putInt("jade_target", targetId);
		entityData.set(DETAILS, data);
	}

	void setJadeImpact(int activeTick, Vec3 at) {
		CompoundTag data = entityData.get(DETAILS).copy();
		data.putInt("jade_hit", activeTick);
		data.putDouble("hit_x", at.x);
		data.putDouble("hit_y", at.y);
		data.putDouble("hit_z", at.z);
		entityData.set(DETAILS, data);
	}

	int jadeTargetId() { return entityData.get(DETAILS).getInt("jade_target"); }

	float jadeContactAge(float age) {
		CompoundTag data = entityData.get(DETAILS);
		return phase() == IMPACT && data.contains("jade_hit") ? age - data.getInt("jade_hit") : 5F;
	}

	Vec3 jadeStrike() {
		CompoundTag data = entityData.get(DETAILS);
		return new Vec3(data.getDouble("hit_x"), data.getDouble("hit_y"), data.getDouble("hit_z"));
	}

	JadeGroundTrail jadeGround() {
		if (jadeGround == null) jadeGround = new JadeGroundTrail();
		return jadeGround;
	}

	int jadeWarningTicks() { return Math.max(1, entityData.get(DETAILS).getInt("jade_warning")); }
	int jadeActiveTicks() { return Math.max(1, entityData.get(DETAILS).getInt("jade_active")); }

	void updateDetails(int[] targets, ListTag echoes) {
		CompoundTag data = new CompoundTag();
		if (targets.length > 0) {
			data.putIntArray("targets", targets);
		}
		if (!echoes.isEmpty()) {
			data.put("echoes", echoes);
		}
		entityData.set(DETAILS, data);
	}

	public int[] targetIds() {
		return entityData.get(DETAILS).getIntArray("targets");
	}

	int skillTargetId() {
		int[] ids = targetIds();
		return ids.length == 0 ? -1 : ids[0];
	}

	void setSkillTarget(int id) {
		if (skillTargetId() != id) {
			updateDetails(id == -1 ? new int[0] : new int[]{id}, new ListTag());
		}
	}

	// 点名动作的冻结点、有效输入和短时弹迹与代理同寿命，旁观者中途加入也能取得当前快照。
	// 首次追踪的时间用于过滤晚到的历史闪光，不能用最近一次续租代替。
	long firstSnapshot = Long.MIN_VALUE;
	CompoundTag controlData() { return entityData.get(DETAILS); }
	// 只给毒雾代理留二十刻出生位置；瞬移清代，离开视野不积累粒子对象。
	private Vec3[] trail;
	long jump = Long.MIN_VALUE;
	Vec3 fieldPast(int ticks, Vec3 fallback) {
		if (trail == null) return fallback;
		Vec3 past = trail[Math.min(20, Math.max(0, ticks))];
		return past == null || past.distanceToSqr(fallback) > 9 ? fallback : past;
	}

	void controlData(CompoundTag snapshot) { entityData.set(DETAILS, snapshot); }
	void releaseControl() {
		entityData.set(PHASE, FADING);
		expiresAt = level().getGameTime() + 18;
	}

	private StormSprintTrail stormTrail;
	private FrostShieldVisualState frostShield;

	boolean isFrostShield() {
		return category() == EXIMUS && role() == AURA && "frost".equals(visualId());
	}

	FrostShieldVisualState frostShield() { return frostShield; }

	FrostShieldVisualState.Orbit frostShieldOrbit(float partialTick) {
		Entity target = level().getEntity(skillTargetId());
		if (target instanceof EnderDragon dragon) {
			DragonBodyShell body = DragonBodyShell.of(dragon, 0, partialTick);
			if (body != null) {
				return new FrostShieldVisualState.Orbit(body.center(), body.radius() + 0.18F,
						Mth.clamp(body.halfHeight() * 0.55F, 0.32F, 0.95F));
			}
		}
		Vec3 origin = target == null ? getPosition(partialTick) : target.getPosition(partialTick);
		float height = target == null ? interpolatedOffset(partialTick).y() : target.getBbHeight();
		float radius = target == null ? radius() : Math.max(0.45F, target.getBbWidth() * 0.7F);
		return new FrostShieldVisualState.Orbit(origin.add(0.0D, height * 0.58D, 0.0D), radius + 0.18F,
				Mth.clamp(height * 0.26F, 0.20F, 0.95F));
	}

	StormSprintTrail stormTrail() {
		return stormTrail;
	}

	ListTag echoes() {
		return entityData.get(DETAILS).getList("echoes", Tag.TAG_COMPOUND);
	}

	public Vector3f interpolatedOffset(float partialTick) {
		return new Vector3f(previousOffset).lerp(offset(), partialTick);
	}

	@Override
	protected void defineSynchedData() {
		entityData.define(CATEGORY, LEGENDARY);
		entityData.define(VISUAL_ID, "");
		entityData.define(COLOR, 0xFFFFFF);
		entityData.define(ROLE, PRIMARY);
		entityData.define(PHASE, WARNING);
		entityData.define(PROGRESS, 0.0F);
		entityData.define(RADIUS, 0.0F);
		entityData.define(ANGLE, 0.0F);
		entityData.define(INTENSITY, 0.0F);
		entityData.define(FLAGS, 0);
		entityData.define(OFFSET, new Vector3f());
		entityData.define(DETAILS, new CompoundTag());
		entityData.define(SURFACE_OWNER, -1);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			previousOffset = offset();
			if (role() == BEAM && LegendaryActionId.JADE_LIGHT.id().equals(visualId())
					&& (phase() == ACTIVE || phase() == IMPACT)) {
				Vec3 foot = position().add(previousOffset.x, previousOffset.y, previousOffset.z);
				jadeGround().sample(Math.round(progress() * jadeActiveTicks()), JadeGroundTrail.surface(level(), foot));
			}
			if (category() == EXIMUS && role() == PRIMARY && "storm".equals(visualId())) {
				tickStormTrail();
			} else if (category() == EXIMUS && role() == PRIMARY && "poison".equals(visualId()) && phase() != FADING) {
				Entity source = level().getEntity(controlData().getInt("owner"));
				Vec3 feet = source == null ? position() : source.position();
				if (trail == null) trail = new Vec3[21];
				if (trail[0] != null && feet.distanceToSqr(trail[0]) > 4) {
					java.util.Arrays.fill(trail, null);
					jump = level().getGameTime();
				}
				System.arraycopy(trail, 0, trail, 1, trail.length - 1);
				trail[0] = feet;
			} else if (isFrostShield() && phase() != FADING) {
				if (frostShield == null) {
					frostShield = new FrostShieldVisualState();
				}
				frostShield.sample(intensity(), frostShieldOrbit(1.0F), tickCount);
			}
		} else if (skillOwner != null && (!skillOwner.isAlive() || skillOwner.level() != level()
				|| !com.summy.threat.scaling.ScalingState.enabled())) {
			discard();
		} else if (level().getGameTime() > expiresAt) {
			if (skillOwner != null && phase() != FADING) {
				finish(LegendaryActionInstance.StopReason.COMPLETED);
			} else {
				discard();
			}
		} else if (skillOwner != null && DragonSurfaceRules.layer(category(), role(), visualId()) != null) {
			setPos(skillOwner.getX(), skillOwner.getY(), skillOwner.getZ());
		} else if (auraOwner != null) {
			if (!auraOwner.isAlive() || auraOwner.level() != level()) {
				discard();
			} else {
				setPos(auraOwner.getX(), auraOwner.getY(), auraOwner.getZ());
			}
		}
	}

	private void tickStormTrail() {
		if (stormTrail == null) {
			stormTrail = new StormSprintTrail();
		}
		Entity runner = level().getEntity(skillTargetId());
		boolean active = runner != null && runner.isAlive() && phase() == ACTIVE;
		if (active) {
			stormTrail.height = Math.min(4.0D, runner.getBbHeight());
			stormTrail.width = Math.min(2.4D, runner.getBbWidth());
			stormTrail.grounded = runner.onGround();
		}
		stormTrail.tick(tickCount, active ? runner.position() : null, active);
	}

	@Override
	public boolean isPickable() { return false; }

	@Override
	public boolean isPushable() { return false; }

	@Override
	public boolean canBeCollidedWith() { return false; }

	@Override
	public boolean isAttackable() { return false; }

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSquared) {
		// 裁剪距离随客户端视距缩放，避免远处持续渲染。
		double range = 64.0D * getViewScale();
		// 远端可落在镜头前；不能按起点距离把整段误裁掉。
		if (role() == BEAM || role() == PRIMARY && (visualId().equals("mirror_step") || visualId().equals("phase_lunge")
				|| visualId().equals("legendary_riposte") || visualId().equals("hunt_ray") || visualId().equals("verdict_ray") || visualId().equals("sculk_sonic"))) {
			range += offset().length() + 6;
		}
		if (role() == PRIMARY && (visualId().equals("dragonfall_edict") || visualId().equals("echo_sentence")
				|| visualId().equals("frightful_presence") || visualId().equals("wing_gale"))) {
			// 已跟踪的名单和爆点可远离原点，按实际包围盒保守扩距。
			if (distanceSquared >= range * range) {
				var box = getBoundingBoxForCulling();
				range += position().distanceTo(box.getCenter()) + box.getSize() * 1.5;
			}
		}
		return distanceSquared < range * range;
	}

	int bossShellLayer() {
		if (role() != AURA) {
			return -1;
		}
		if (BASE_RESISTANCE.equals(visualId())) {
			return 0;
		}
		if (category() != BOSS) {
			return -1;
		}
		return switch (visualId()) {
			case "unyielding_pressure" -> 1;
			case "reactive_carapace" -> 2;
			case "spell_eater" -> 3;
			case "dominion_roar" -> 4;
			case "projectile_aegis", "tempo_guard", "dragonheart_ignition", "crown_of_decay",
					"deepdark_resonance", "ancient_dragon_scales", "adaptive_hide", "afterglow_renewal",
					"warding_charges", "renewal_charges", "phoenix_ember", "bladebreak_carapace" -> 5;
			case "prismatic_scale", "withering_shroud", "sculk_carapace" -> 6;
			default -> -1;
		};
	}

	float bossShellRadius(int layer) {
		// 对角线保留模型四角，额外留出首领头部、肢体和环带的空间。
		return (float) Math.hypot(radius() * 0.85F, offset().y() * 0.5F) + 0.30F + 0.22F * layer;
	}

	DragonBodyShell dragonBodyShell(int layer, float partialTick) {
		return surfaceOwnerId() >= 0 && level().getEntity(surfaceOwnerId()) instanceof EnderDragon dragon
				? DragonBodyShell.of(dragon, layer, partialTick) : null;
	}

	@Override
	public AABB getBoundingBoxForCulling() {
		Vector3f offset = offset();
		Vec3 beam = position().add(offset.x(), offset.y(), offset.z());
		float horizontal = Math.max(1.0F, radius());
		if (role() == BEAM && LegendaryActionId.JADE_LIGHT.id().equals(visualId())) {
			horizontal = Math.max(horizontal, 2.0F * radius());
		}
		if (role() == PRIMARY && ("mirror_step".equals(visualId()) || "phase_lunge".equals(visualId())
				|| "legendary_riposte".equals(visualId()) || "iron_guard".equals(visualId()))) {
			var data = controlData();
			Vec3 start = data.contains("x") ? new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z")) : position();
			Vec3 end = data.contains("dx") ? new Vec3(data.getDouble("dx"), data.getDouble("dy"), data.getDouble("dz")) : beam;
			double pad = Math.max(4, Math.max(horizontal, data.getFloat("outer")) + 1);
			return new AABB(start, end).inflate(pad, 1, pad).expandTowards(0, 6, 0);
		}
		int shellLayer = bossShellLayer();
		if (shellLayer >= 0) {
			DragonBodyShell body = dragonBodyShell(shellLayer, 1.0F);
			double extent = body == null ? bossShellRadius(shellLayer) + 0.25D : body.radius() * 1.07D + 0.9D;
			Vec3 center = body == null ? position().add(0.0D, offset.y() * 0.5D, 0.0D) : body.center();
			return new AABB(center, center).inflate(extent);
		}
		if (category() == EXIMUS && role() == PRIMARY && "flame".equals(visualId())) {
			// 球壳与地圈同心，上下半球都必须参与裁剪。
			return new AABB(position(), position()).inflate(radius() + 0.25D);
		}
		if (isFrostShield()) {
			AABB bounds = frostShieldOrbit(1.0F).bounds();
			return frostShield == null ? bounds : frostShield.includeShards(bounds);
		}
		if (role() == PRIMARY && LegendaryActionId.COLLAPSING_HORIZON.id().equals(visualId())) {
			// 同步半径是安全圈，同步角度通道同时携带真实外圈半径。
			horizontal = Math.max(horizontal, angle());
		} else if (role() == PRIMARY && LegendaryActionId.LAIR_BREACH.id().equals(visualId())) {
			horizontal += (float) LairBreachAction.VENT_OFFSET + 1.8F;
		} else if (category() == TL && "death_burst".equals(visualId())) {
			return new AABB(position(), position()).inflate(Math.max(5.1F, horizontal + 1.3F));
		} else if (role() == PRIMARY && LegendaryActionId.ECHO_SENTENCE.id().equals(visualId())) {
			horizontal = Math.max(horizontal, 8.0F);
		}
		if (role() == PRIMARY && ("dragon_lair_pulse".equals(visualId()) || "decay_tide".equals(visualId())))
			horizontal = Math.max(horizontal, 8);
		double height = JADE_BEAM_HEIGHT;
		if (category() == LEADER && role() == AURA) {
			height = Math.max(1.0D, intensity());
		} else if (category() != LEGENDARY) {
			height = role() == MARKER ? 12.0D : Math.max(3.0D, intensity());
		} else if (role() == PRIMARY) {
			// 地面贴花之外仍有烟雾、悬浮光点和身体裂纹。
			height = switch (visualId()) {
				case "lair_breach" -> 2.0D;
				case "legendary_riposte" -> 2.55D;
				case "reverse_gravity" -> ReverseGravityAction.MOTE_HEIGHT;
				case "collapsing_horizon", "doom_clock" -> 3.0D;
				case "dragon_lair_pulse", "decay_tide" -> 2.0D;
				default -> 0.8D;
			};
		}
		AABB bounds = new AABB(position(), beam).inflate(horizontal, 1.0D, horizontal)
				.expandTowards(0.0D, height, 0.0D);
		// 多层预警可能只露出球顶或下沿，震荡的末柱与起点同样需要留足高度。
		if (role() == PRIMARY && switch (visualId()) {
			case "shock", "tectonic_rupture", "collapse_field", "collapse_mark" -> true;
			default -> false;
		}) {
			var data = controlData();
			Vec3 start = data.contains("x") ? new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z")) : position();
			bounds = bounds.minmax(new AABB(start, start.add(offset.x(), offset.y(), offset.z())).inflate(radius() + 0.08D));
		}
		if (stormTrail != null) {
			double lift = stormTrail.height;
			for (StormSprintTrail.Fragment fragment : stormTrail.fragments()) {
				bounds = bounds.minmax(new AABB(fragment.start(), fragment.end()).inflate(1.0D + stormTrail.width * 0.5D)
						.expandTowards(0.0D, lift, 0.0D));
			}
		}
		if (LegendaryActionId.DRAGONFALL_EDICT.id().equals(visualId())
				|| LegendaryActionId.ECHO_SENTENCE.id().equals(visualId())
				|| LegendaryActionId.FRIGHTFUL_PRESENCE.id().equals(visualId())) {
			// 头顶天幕与被标记单位可能远离代理本身。
			bounds = bounds.expandTowards(0.0D, intensity(), 0.0D);
			for (int id : targetIds()) {
				Entity target = level().getEntity(id);
				if (target != null) {
					bounds = bounds.minmax(target.getBoundingBox().inflate(4.0D).expandTowards(0, 5, 0));
				}
			}
			for (Tag tag : controlData().getList("crowns", Tag.TAG_COMPOUND)) {
				var crown = (CompoundTag) tag;
				Vec3 top = EchoSentenceAction.echoPosition(crown).add(0, Math.max(4.4, crown.getFloat("height") + 1), 0);
				bounds = bounds.minmax(new AABB(top, top).inflate(3));
			}
			for (Tag tag : echoes()) {
				Vec3 point = EchoSentenceAction.echoPosition((CompoundTag) tag);
				bounds = bounds.minmax(new AABB(point, point).inflate(radius(), 2.0D, radius()));
			}
		}
		return bounds;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		// 恢复世界时不存在对应技能实例。
		discard();
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	public Packet<ClientGamePacketListener> getAddEntityPacket() {
		return new ClientboundAddEntityPacket(this);
	}
}
