package com.example.repair;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

public final class InvisibilityPotions implements ModInitializer {
    public static final Holder<MobEffect> FULL_INVISIBILITY_EFFECT =
            Registry.registerForHolder(
                    BuiltInRegistries.MOB_EFFECT,
                    Identifier.fromNamespaceAndPath(RepairMod.MOD_ID, "full_invisibility"),
                    new FullInvisibilityEffect());

    public static final Holder<Potion> FULL_INVISIBILITY =
            registerPotion("full_invisibility", 3600);
    public static final Holder<Potion> LONG_FULL_INVISIBILITY =
            registerPotion("long_full_invisibility", 9600);

    @Override
    public void onInitialize() {
        FabricBrewingRecipeRegistryBuilder.BUILD.register(builder -> {
            builder.addMix(Potions.INVISIBILITY, Items.GOLD_NUGGET, FULL_INVISIBILITY);
            builder.addMix(Potions.LONG_INVISIBILITY, Items.GOLD_NUGGET, LONG_FULL_INVISIBILITY);
        });

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
            entries.accept(PotionContents.createItemStack(Items.POTION, FULL_INVISIBILITY));
            entries.accept(PotionContents.createItemStack(Items.POTION, LONG_FULL_INVISIBILITY));
        });
    }

    private static Holder<Potion> registerPotion(String name, int duration) {
        return Registry.registerForHolder(
                BuiltInRegistries.POTION,
                Identifier.fromNamespaceAndPath(RepairMod.MOD_ID, name),
                new Potion(name,
                        new MobEffectInstance(MobEffects.INVISIBILITY, duration),
                        new MobEffectInstance(FULL_INVISIBILITY_EFFECT, duration, 0, true, false, false)));
    }
}
