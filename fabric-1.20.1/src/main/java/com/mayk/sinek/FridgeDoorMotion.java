package com.mayk.sinek;

/** A 25-tick opening/closing with smooth endpoints and continuous mid-flight reversals. */
final class FridgeDoorMotion {
    static float next(float current,boolean open) {return Math.max(0,Math.min(1,current+(open?1F:-1F)/25F));}
    static float angle(float previous,float current,float partialTick) {
        float t=previous+(current-previous)*Math.max(0,Math.min(1,partialTick));
        return 90*t*t*(3-2*t);
    }
}
