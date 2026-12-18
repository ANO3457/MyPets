package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;

/** Opaque profession panels stay legible over bright crops and dark caves. */
final class PetUiTheme {
    static int accent(String kind) {
        if(kind.equals(PetKind.FARMER.id))return 0xFFA8CB71;
        if(kind.equals(PetKind.WOODCUTTER.id))return 0xFFD4A370;
        if(kind.equals(PetKind.MINER.id))return 0xFF7AC7DD;
        if(kind.equals(PetKind.CARETAKER.id))return 0xFFE1C795;
        if(kind.equals(PetKind.COURIER.id))return 0xFF97B7E2;
        if(kind.equals(PetKind.ALCHEMIST.id))return 0xFFC89FE8;
        if(kind.equals(PetKind.LOADER.id))return 0xFF83E4D6;
        if(kind.equals(PetKind.BUILDER.id))return 0xFFFFCC62;
        if(kind.equals(PetKind.COPIER.id))return 0xFF64DEDB;
        return 0xFFE7A365;
    }
    static int background(String kind) {
        if(kind.equals(PetKind.FARMER.id))return 0xFF354336;
        if(kind.equals(PetKind.WOODCUTTER.id))return 0xFF493D32;
        if(kind.equals(PetKind.MINER.id))return 0xFF34434F;
        if(kind.equals(PetKind.CARETAKER.id))return 0xFF4B4438;
        if(kind.equals(PetKind.COURIER.id))return 0xFF35445C;
        if(kind.equals(PetKind.ALCHEMIST.id))return 0xFF47374F;
        if(kind.equals(PetKind.LOADER.id))return 0xFF304B4D;
        if(kind.equals(PetKind.BUILDER.id))return 0xFF494535;
        if(kind.equals(PetKind.COPIER.id))return 0xFF293D51;
        return 0xFF41454D;
    }
    static void panel(GuiGraphics g,int x,int y,int width,int height,String kind) {
        g.fill(x,y,x+width,y+height,0xFF24272C);g.fill(x+2,y+2,x+width-2,y+height-2,background(kind));
        g.hLine(x+3,x+width-4,y+2,accent(kind));
    }
}
