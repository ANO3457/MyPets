package com.mayk.sinek;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Small amber lightning strokes, animated on the normal translucent particle atlas. */
final class WarmElectricParticle extends TextureSheetParticle {
    private final SpriteSet frames;
    private final float size;
    private WarmElectricParticle(ClientLevel level,double x,double y,double z,double vx,double vy,double vz,SpriteSet frames) {
        super(level,x,y,z);this.frames=frames;xd=vx;yd=vy;zd=vz;gravity=0;friction=.9F;hasPhysics=false;
        lifetime=8+random.nextInt(5);size=.07F+random.nextFloat()*.025F;quadSize=size;
        rCol=1;gCol=.94F;bCol=.82F;alpha=.85F;roll=oRoll=random.nextFloat()*(float)(Math.PI*2);
        setSize(.04F,.04F);setSpriteFromAge(frames);
    }
    @Override public void tick() {super.tick();setSpriteFromAge(frames);alpha=.85F*(1-age/(float)lifetime);}
    @Override public float getQuadSize(float partialTick) {return size*(1-.25F*(age+partialTick)/lifetime);}
    @Override public int getLightColor(float partialTick) {return 0xF000F0;}
    @Override public ParticleRenderType getRenderType() {return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;}
    static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet frames;
        Provider(SpriteSet frames) {this.frames=frames;}
        @Override public Particle createParticle(SimpleParticleType type,ClientLevel level,double x,double y,double z,double vx,double vy,double vz) {return new WarmElectricParticle(level,x,y,z,vx,vy,vz,frames);}
    }
}
