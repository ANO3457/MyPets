package com.mayk.sinek;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Small amber lightning strokes, animated on the normal translucent particle atlas. */
final class WarmElectricParticle extends SingleQuadParticle {
    private final SpriteSet frames;
    private final float size;
    private WarmElectricParticle(ClientLevel level,double x,double y,double z,double vx,double vy,double vz,SpriteSet frames) {
        super(level,x,y,z,frames.first());this.frames=frames;xd=vx;yd=vy;zd=vz;gravity=0;friction=.9F;hasPhysics=false;
        lifetime=8+random.nextInt(5);size=.07F+random.nextFloat()*.025F;quadSize=size;
        rCol=1;gCol=.94F;bCol=.82F;alpha=.85F;roll=oRoll=random.nextFloat()*(float)(Math.PI*2);
        setSize(.04F,.04F);setSpriteFromAge(frames);
    }
    @Override public void tick() {super.tick();setSpriteFromAge(frames);alpha=.85F*(1-age/(float)lifetime);}
    @Override public float getQuadSize(float partialTick) {return size*(1-.25F*(age+partialTick)/lifetime);}
    @Override public int getLightCoords(float partialTick) {return 0xF000F0;}
    // Old PARTICLE_SHEET_TRANSLUCENT.
    @Override protected SingleQuadParticle.Layer getLayer() {return SingleQuadParticle.Layer.TRANSLUCENT;}
    static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet frames;
        Provider(SpriteSet frames) {this.frames=frames;}
        @Override public Particle createParticle(SimpleParticleType type,ClientLevel level,double x,double y,double z,double vx,double vy,double vz,RandomSource random) {return new WarmElectricParticle(level,x,y,z,vx,vy,vz,frames);}
    }
}
