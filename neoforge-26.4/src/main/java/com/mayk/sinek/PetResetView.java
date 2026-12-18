package com.mayk.sinek;

import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Both menus expose the same assignment reset actions and preservation rules. */
final class PetResetView {
    static void init(CompoundTag data,int left,int top,int width,Consumer<Button> add,Consumer<String> send,Runnable back) {
        add.accept(Button.builder(PetText.message("ui.pet.geri"),b->back.run()).bounds(left,top+27,55,20).build());
        String kind=data.getStringOr("Kind", "");
        var area=Button.builder((kind.equals(PetKind.LOADER.id) ? PetText.message("ui.pet.chunk_secimini_sifirla") : PetText.message("ui.pet.calisma_alanini_sifirla")),b->send.accept("reset_area"))
            .bounds(left,top+62,width,24).build();
        area.active=!kind.equals(PetKind.ENERGY.id) && !kind.equals(PetKind.ALCHEMIST.id) && !kind.equals(PetKind.COURIER.id) && !data.getBooleanOr("Stored", false);add.accept(area);
        var job=Button.builder(PetText.message("ui.pet.gorevi_sifirla"),b->send.accept("reset_job")).bounds(left,top+119,width,24).build();
        job.active=!data.getBooleanOr("Stored", false);add.accept(job);
    }
    static void render(CompoundTag data,GuiGraphics graphics,Font font,int left,int top,int width) {
        graphics.drawCenteredString(font,PetText.message("ui.pet.sifirlama", PetText.label(data.getStringOr("Name", ""))),left+width/2,top+8,0xFFFFFF);
        graphics.drawWordWrap(font,PetText.message("ui.pet.alani_kaldirir_gorev_sandigi_korunur"),left,top+91,width,0xBBBBBB);
        graphics.drawWordWrap(font,PetText.message("ui.pet.calismayi_durdurur_alan_chunk_secimi_ve_gorev"),left,top+148,width,0xE4B873);
        graphics.drawWordWrap(font,PetText.message("ui.pet.esyalar_ustalik_davranis_ayarlari_ve_yemek_sepeti"),left,top+191,width,0x91EFA3);
        if(!data.getBooleanOr("Loaded", false) && data.contains("Loaded")) graphics.drawWordWrap(font,PetText.message("ui.pet.pet_yuklu_degilse_islem_yuklenince_uygulanir"),left,top+224,width,0xBBBBBB);
    }
}
