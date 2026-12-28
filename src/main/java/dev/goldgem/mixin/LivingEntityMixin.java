package dev.goldgem.mixin;

import dev.goldgem.Passives;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float goldgem$certainState(float amount, ServerLevel level, DamageSource source) {
        return Passives.certainState((LivingEntity) (Object) this, source, amount);
    }
}
