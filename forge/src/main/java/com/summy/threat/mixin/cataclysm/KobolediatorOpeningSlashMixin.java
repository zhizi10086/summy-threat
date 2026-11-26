package com.summy.threat.mixin.cataclysm;

import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.Kobolediator_Entity", remap = false)
public abstract class KobolediatorOpeningSlashMixin {
	// 两版连斩都在第 18 刻调用首刀判定，第 36 刻开始第二刀。
	@ModifyArg(method = "m_8107_()V",
			slice = @Slice(from = @At(value = "CONSTANT", args = "intValue=18"),
					to = @At(value = "CONSTANT", args = "intValue=36")),
			at = @At(value = "INVOKE", target = "Lcom/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Kobolediator_Entity;AreaAttack(FFFFI)V"),
			index = 0, allow = 1)
	private float summyThreat$openingSlashRange(float range) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (MonsterScaler.kindOf(self) == MonsterScaler.Kind.LEADER && MonsterScaler.cataclysmAttackProgress(self) > 0) {
			// 近战角色有时间退离首刀，后两段继续使用灾变原有范围。
			return Math.min(range, 6.0F);
		}
		return range;
	}
}
