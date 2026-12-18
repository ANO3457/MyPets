package com.mayk.sinek;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ForgeBiomeModifiers.AddSpawnsBiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

record EnergyPetBiomeModifier(AddSpawnsBiomeModifier spawns) implements BiomeModifier {
    static final DeferredRegister<Codec<? extends BiomeModifier>> SERIALIZERS =
        DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Sinek.MOD_ID);

    // Keep Forge's spawn JSON shape without resolving another mod's registry entry during registration.
    private static final Codec<AddSpawnsBiomeModifier> SPAWN_CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Biome.LIST_CODEC.fieldOf("biomes").forGetter(AddSpawnsBiomeModifier::biomes),
        new ExtraCodecs.EitherCodec<>(SpawnerData.CODEC.listOf(), SpawnerData.CODEC)
            .xmap(value -> value.map(list -> list, List::of),
                list -> list.size() == 1 ? Either.right(list.get(0)) : Either.left(list))
            .fieldOf("spawners").forGetter(AddSpawnsBiomeModifier::spawners)
    ).apply(instance, AddSpawnsBiomeModifier::new));

    private static final java.util.function.Supplier<Codec<EnergyPetBiomeModifier>> CODEC =
        SERIALIZERS.register("energy_pet_spawns", () -> SPAWN_CODEC
            .fieldOf("spawn").xmap(EnergyPetBiomeModifier::new, EnergyPetBiomeModifier::spawns).codec());

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (EnergySystem.isAe2Loaded()) spawns.modify(biome, phase, builder);
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return CODEC.get();
    }
}
