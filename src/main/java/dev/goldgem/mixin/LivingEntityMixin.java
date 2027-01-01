package dev.goldgem.mixin;

import dev.goldgem.Bug;
import dev.goldgem.Passives;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void goldgem$eaten(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer p && p.isUsingItem()) Bug.eaten(p, p.getUseItem().copy());
    }

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float goldgem$certainState(float amount, ServerLevel level, DamageSource source) {
        LivingEntity victim = (LivingEntity) (Object) this;
        return Passives.certainState(victim, source, Bug.scale(victim, source, amount));
    }
}
