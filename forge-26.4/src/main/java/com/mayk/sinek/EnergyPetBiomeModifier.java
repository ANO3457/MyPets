package com.mayk.sinek;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ForgeBiomeModifiers.AddSpawnsBiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Same JSON shape as forge:add_spawns, but only active when AE2 (the energy pet's partner mod) is loaded. */
record EnergyPetBiomeModifier(AddSpawnsBiomeModifier spawns) implements BiomeModifier {
    static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
        DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Sinek.MOD_ID);

    private static final java.util.function.Supplier<MapCodec<EnergyPetBiomeModifier>> CODEC =
        SERIALIZERS.register("energy_pet_spawns", () -> AddSpawnsBiomeModifier.CODEC
            .xmap(EnergyPetBiomeModifier::new, EnergyPetBiomeModifier::spawns));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (EnergySystem.isAe2Loaded()) spawns.modify(biome, phase, builder);
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC.get();
    }
}
