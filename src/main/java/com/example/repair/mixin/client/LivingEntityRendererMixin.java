package com.example.repair.mixin.client;

import com.example.repair.InvisibilityPotions;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void repairMod$markFullInvisibility(
            LivingEntity entity,
            LivingEntityRenderState state,
            float partialTick,
            CallbackInfo callbackInfo) {
        ((FullInvisibilityState) state).repairMod$setFullyInvisible(entity.hasEffect(InvisibilityPotions.FULL_INVISIBILITY_EFFECT));
    }

    @Inject(method = "shouldRenderLayers", at = @At("HEAD"), cancellable = true)
    private void repairMod$hideEquipmentLayers(
            LivingEntityRenderState state,
            CallbackInfoReturnable<Boolean> callbackInfo) {
        if (((FullInvisibilityState) state).repairMod$isFullyInvisible()) {
            callbackInfo.setReturnValue(false);
        }
    }
}
