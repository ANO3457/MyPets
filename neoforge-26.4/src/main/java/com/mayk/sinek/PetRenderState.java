package com.mayk.sinek;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** 26.x renderers animate from a snapshot instead of the live entity. Fields mirror what PetModel read before. */
public class PetRenderState extends LivingEntityRenderState {
    public PetKind kind = PetKind.values()[0];
    public boolean stoneGenerator;
    public int energyUpgradeVisual;
    public int entityId;
    public float speed;
    public float attackAnim;
    public boolean celebrating;
    public boolean generatingEnergy;
    public boolean carryingCargo;
}
