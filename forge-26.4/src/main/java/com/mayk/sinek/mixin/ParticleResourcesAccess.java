package com.mayk.sinek.mixin;

import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's own sprite-provider registration, so the sprite set is filled on every resource reload. */
@Mixin(ParticleResources.class)
public interface ParticleResourcesAccess {
    @Invoker("register")
    static <T extends ParticleOptions> void mypets$registerSprite(WritableRegistry<ParticleProvider<?>> registry, ParticleType<T> type,
        ParticleResources.SpriteParticleRegistration<T> provider) {
        throw new AssertionError();
    }
}
