package com.example.repair;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

final class FullInvisibilityEffect extends MobEffect {
    FullInvisibilityEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x8060A8);
    }
}
