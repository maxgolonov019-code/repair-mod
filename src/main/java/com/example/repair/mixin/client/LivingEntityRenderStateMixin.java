package com.example.repair.mixin.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements FullInvisibilityState {
    @Unique
    private boolean repairMod$fullyInvisible;

    @Override
    public boolean repairMod$isFullyInvisible() {
        return repairMod$fullyInvisible;
    }

    @Override
    public void repairMod$setFullyInvisible(boolean fullyInvisible) {
        repairMod$fullyInvisible = fullyInvisible;
    }
}
