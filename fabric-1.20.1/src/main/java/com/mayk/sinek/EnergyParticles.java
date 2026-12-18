package com.mayk.sinek;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

final class EnergyParticles {
    static final SimpleParticleType ARC=Registry.register(BuiltInRegistries.PARTICLE_TYPE,Sinek.id("sicak_elektrik"),FabricParticleTypes.simple());
    static void register() { }
    private EnergyParticles() { }
}
