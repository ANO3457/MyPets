package com.mayk.sinek;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers.AddSpawnsBiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

record EnergyPetBiomeModifier(AddSpawnsBiomeModifier spawns) implements BiomeModifier {
    static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
        DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Sinek.MOD_ID);

    private static final java.util.function.Supplier<MapCodec<EnergyPetBiomeModifier>> CODEC =
        SERIALIZERS.register("energy_pet_spawns", () -> NeoForgeMod.ADD_SPAWNS_BIOME_MODIFIER_TYPE.get()
            .xmap(EnergyPetBiomeModifier::new, EnergyPetBiomeModifier::spawns));

    @Override
    public void modify(net.minecraft.core.RegistryAccess registries, Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (EnergySystem.isAe2Loaded()) spawns.modify(registries, biome, phase, builder);
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC.get();
    }
}
