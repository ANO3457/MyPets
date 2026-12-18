package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public class PetRosterScreen extends Screen {
    private static final String[] TAB_KEYS = {"ui.pet.tab_woodcutter", "ui.pet.ciftci", "ui.pet.tab_miner", "ui.pet.bakici", "ui.pet.tab_courier", "ui.pet.simyaci", "ui.pet.bekci", "ui.pet.enerji", "ui.pet.i_nsaatci", "ui.pet.kopyaci"};
    private CompoundTag data;
    private int tab;
    private int page;
    private int sourcePage;
    private int refreshTicks;
    private int snapshotTicks;
    private UUID sourceCourier;
    private boolean basketSelection;
    private UUID materialMiner;
    private UUID woodPet;
    private UUID caretakerPet;
    private UUID farmerPet;
    private int farmerPage;
    private int woodPage;
    private boolean woodSaplings;
    private UUID durationMiner;
    private EditBox minutesInput;
    private String durationDraft = "2";
    private int materialPage;
    private boolean materialInventory;
    private UUID confirmKill;
    private UUID resetPet;

    public PetRosterScreen(CompoundTag data) {
        super(PetText.message("ui.pet.petlerim"));
        this.data = data;
    }

    public void update(CompoundTag fresh) {
        this.data = fresh;
        refreshTicks = 0;
        snapshotTicks = 0;
        if(resetPet!=null && (petRow(resetPet)==null || petRow(resetPet).getBoolean("Dead"))) resetPet=null;
        if(woodPet!=null && (petRow(woodPet)==null || petRow(woodPet).getBoolean("Dead"))) woodPet=null;
        if(caretakerPet!=null && (petRow(caretakerPet)==null || petRow(caretakerPet).getBoolean("Dead"))) caretakerPet=null;
        if(farmerPet!=null && (petRow(farmerPet)==null || petRow(farmerPet).getBoolean("Dead"))) farmerPet=null;
        if(farmerPet!=null) farmerPage=Math.min(farmerPage,Math.max(0,(petRow(farmerPet).getCompound("Farmer").getList("Found",10).size()-1)/4));
        if(woodPet!=null) woodPage=Math.min(woodPage,Math.max(0,(petRow(woodPet).getCompound("Wood").getList(woodSaplings?"Saplings":"Found",10).size()-1)/3));
        page = Math.min(page, Math.max(0, (filtered().size() - 1) / 2));
        if (durationMiner != null) {
            if (petRow(durationMiner) != null && !petRow(durationMiner).getBoolean("Dead")) {
                // Keep the typed value and keyboard focus through the five-second refresh.
                return;
            }
            durationMiner = null;
        }
        if (sourceCourier != null) {
            CompoundTag courier = sourceRow();
            if (courier == null || courier.getBoolean("Dead")) sourceCourier = null;
            else sourcePage = Math.min(sourcePage,
                Math.max(0, (sourceRows(courier).size() - 1) / 6));
        }
        if (materialMiner != null) {
            CompoundTag miner = petRow(materialMiner);
            if (miner == null || miner.getBoolean("Dead")) materialMiner = null;
            else materialPage = Math.min(materialPage, Math.max(0, (materialRows(miner).size() - 1) / 6));
        }
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(510, width - 20);
        int left = (width - panelWidth) / 2;
        int top = Math.max(0, (height - 260) / 2);
        if(resetPet!=null) {
            PetResetView.init(petRow(resetPet),left,top,panelWidth,this::addRenderableWidget,
                action->sendAction(resetPet,action),()->{resetPet=null;rebuildWidgets();});return;
        }
        if(farmerPet!=null) {
            FarmerSettingsView.init(petRow(farmerPet).getCompound("Farmer"),left,top,panelWidth,farmerPage,this::addRenderableWidget,
                key->sendAction(farmerPet,"farmer:"+key),()->{farmerPet=null;rebuildWidgets();},delta->{farmerPage+=delta;rebuildWidgets();});return;
        }
        if(caretakerPet!=null) {initCaretaker(left,top,panelWidth);return;}
        if(woodPet!=null) {
            WoodSettingsView.init(petRow(woodPet).getCompound("Wood"),left,top,panelWidth,woodPage,woodSaplings,this::addRenderableWidget,
                (action,key)->sendAction(woodPet,"wood:"+action+":"+key),()->{woodPet=null;rebuildWidgets();},delta->{woodPage+=delta;rebuildWidgets();},()->{woodSaplings=!woodSaplings;woodPage=0;rebuildWidgets();});return;
        }
        if (durationMiner != null) {
            initDuration(left, top, panelWidth);
            return;
        }
        if (materialMiner != null) {
            initMaterials(left, top, panelWidth);
            return;
        }
        if (sourceCourier != null) {
            initSources(left, top, panelWidth);
            return;
        }
        for (int i = 0; i < TAB_KEYS.length; i++) {
            final int selected = i;
            // Two rows of tabs: one row of ten cut every label short at the default GUI scale.
            int perRow = (TAB_KEYS.length + 1) / 2, column = i % perRow, tabRow = i / perRow;
            int buttonLeft = left + column * panelWidth / perRow;
            int buttonWidth = (column + 1) * panelWidth / perRow - column * panelWidth / perRow - 2;
            String label = i == tab ? "[" + PetText.ui(TAB_KEYS[i]) + "]" : PetText.ui(TAB_KEYS[i]);
            addRenderableWidget(Button.builder(Component.literal(label), button -> {
                tab = selected;
                page = 0;
                confirmKill = null;
                rebuildWidgets();
            }).bounds(buttonLeft, top + 18 + tabRow * 18, buttonWidth, 16).build());
        }
        List<CompoundTag> visible = filtered();
        int start = Math.min(page * 2, visible.size());
        int end = Math.min(start + 2, visible.size());
        for (int i = start; i < end; i++) {
            CompoundTag row = visible.get(i);
            UUID id = row.getUUID("Id");
            int rowY = top + 65 + (i - start) * 70;
            if(row.getBoolean("Dead")) {
                addRenderableWidget(Button.builder(PetText.message("ui.pet.kaydi_kaldir"),button->sendAction(id,"forget_dead"))
                    .bounds(left+panelWidth-114,rowY+3,112,20).build());
                continue;
            }
            addRenderableWidget(Button.builder((row.getBoolean("Highlighted") ? PetText.message("ui.pet.i_saret_acik") : PetText.message("ui.pet.i_saret")), button -> sendAction(id, "highlight"))
                .bounds(left + panelWidth - 206, rowY + 3, 68, 20).build());
            if(!row.getString("Kind").equals(PetKind.ALCHEMIST.id) && !row.getString("Kind").equals(PetKind.LOADER.id)) {
                var area=Button.builder(PetText.message("ui.pet.alan", ((KeeperBorders.enabled(id) ? PetText.message("ui.pet.acik") : PetText.message("ui.pet.kapali")))),button->{KeeperBorders.toggle(row);rebuildWidgets();})
                    .bounds(left+panelWidth-286,rowY+3,76,20).tooltip(net.minecraft.client.gui.components.Tooltip.create(PetText.message("ui.pet.calisma_alani_sinirlarini_goster_gizle"))).build();
                area.active=row.getCompound("WorkArea").contains("MinX") && !row.getBoolean("Stored");addRenderableWidget(area);
            }
            addRenderableWidget(Button.builder(PetText.message("ui.pet.cikar"), button -> sendAction(id, "release"))
                .bounds(left + panelWidth - 134, rowY + 3, 62, 20).build());
            addRenderableWidget(Button.builder((id.equals(confirmKill) ? PetText.message("ui.pet.onayla") : PetText.message("ui.pet.oldur")),
                button -> {
                    if (id.equals(confirmKill)) sendAction(id, "kill");
                    else {
                        confirmKill = id;
                        rebuildWidgets();
                    }
                }).bounds(left + panelWidth - 68, rowY + 3, 66, 20).build());
            if (row.getString("Kind").equals(PetKind.COURIER.id)) {
                addRenderableWidget(Button.builder(PetText.message("ui.pet.kaynak_sandiklar"), button -> {
                    sourceCourier = id;
                    basketSelection = false;
                    sourcePage = 0;
                    rebuildWidgets();
                }).bounds(left + panelWidth - 206, rowY + 25, 138, 20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.yemek"), button -> {
                    sourceCourier = id; basketSelection = true; sourcePage = 0; rebuildWidgets();
                }).bounds(left + panelWidth - 64, rowY + 25, 62, 20).build());
            }
            if (row.getString("Kind").equals(PetKind.MINER.id)) {
                addRenderableWidget(Button.builder(PetText.message("ui.pet.tas_modu"),button->sendAction(id,"stone:screen")).bounds(left+panelWidth-286,rowY+25,76,20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.sandiga"), button -> sendAction(id, "recall"))
                    .bounds(left + panelWidth - 206, rowY + 25, 76, 20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.malzeme"), button -> {
                    materialMiner = id;
                    materialPage = 0;
                    rebuildWidgets();
                }).bounds(left + panelWidth - 126, rowY + 25, 76, 20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.sure"), button -> {
                    durationMiner = id;
                    durationDraft = Integer.toString(row.getInt("TripMinutes"));
                    rebuildWidgets();
                }).bounds(left + panelWidth - 46, rowY + 25, 44, 20).build());
            }
            if(row.getString("Kind").equals(PetKind.WOODCUTTER.id)) addRenderableWidget(Button.builder(PetText.message("ui.pet.agac_fidan_ayarlari"),button->{woodPet=id;woodPage=0;woodSaplings=false;rebuildWidgets();}).bounds(left+panelWidth-206,rowY+25,204,20).build());
            if(row.getString("Kind").equals(PetKind.CARETAKER.id)) addRenderableWidget(Button.builder(PetText.message("ui.pet.bakici_ayarlari"),button->{caretakerPet=id;rebuildWidgets();}).bounds(left+panelWidth-206,rowY+25,204,20).build());
            if(row.getString("Kind").equals(PetKind.FARMER.id)) addRenderableWidget(Button.builder(PetText.message("ui.pet.bitki_oncelik_ayarlari"),button->{farmerPet=id;farmerPage=0;rebuildWidgets();}).bounds(left+panelWidth-206,rowY+25,204,20).build());
            if(row.getString("Kind").equals(PetKind.LOADER.id)) addRenderableWidget(Button.builder(PetText.message("ui.pet.chunk_sinirlari", ((KeeperBorders.enabled(id) ? PetText.message("ui.pet.acik") : PetText.message("ui.pet.kapali")))),button->{KeeperBorders.toggle(row);rebuildWidgets();}).bounds(left+panelWidth-206,rowY+25,204,20).build());
            if(row.getString("Kind").equals(PetKind.BUILDER.id)) {
                addRenderableWidget(Button.builder(PetText.message("ui.pet.i_nsaat_takip"),button->sendAction(id,"builder:screen")).bounds(left+panelWidth-206,rowY+25,100,20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.yanima_cagir"),button->sendAction(id,"builder:call")).bounds(left+panelWidth-102,rowY+25,100,20).build());
            }
            if(row.getString("Kind").equals(PetKind.COPIER.id)) {
                addRenderableWidget(Button.builder(PetText.message("ui.pet.sema_yerlesim"),button->sendAction(id,"copier:screen")).bounds(left+panelWidth-206,rowY+25,100,20).build());
                addRenderableWidget(Button.builder(PetText.message("ui.pet.yanima_cagir"),button->sendAction(id,"builder:call")).bounds(left+panelWidth-102,rowY+25,100,20).build());
            }
            if(row.getString("Kind").equals(PetKind.ENERGY.id)) addRenderableWidget(Button.builder(PetText.message("ui.pet.i_stasyon_enerji_gelistirmeler"),button->sendAction(id,"energy:screen")).bounds(left+panelWidth-206,rowY+25,204,20).build());
            var work=Button.builder((row.getBoolean("WorkEnabled") ? PetText.message("ui.pet.calismayi_durdur") : PetText.message("ui.pet.calismaya_devam_et")),
                button->sendAction(id,row.getBoolean("WorkEnabled")?"work_stop":"work_start"))
                .bounds(left+panelWidth-206,rowY+47,128,20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(PetText.message("ui.pet.sandik_ve_alan_atamalarini_koruyarak_gorevi_durdur"))).build();
            work.active=!row.getBoolean("Stored");addRenderableWidget(work);
            var reset=Button.builder(PetText.message("ui.pet.sifirla"),button->{resetPet=id;rebuildWidgets();})
                .bounds(left+panelWidth-74,rowY+47,72,20).build();
            reset.active=!row.getBoolean("Stored");addRenderableWidget(reset);
        }
        if (page > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
            .bounds(left, top + 227, 24, 20).build());
        if (end < visible.size()) addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
            .bounds(left + panelWidth - 24, top + 227, 24, 20).build());
    }

    private void initCaretaker(int left,int top,int panelWidth) {
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->{caretakerPet=null;rebuildWidgets();}).bounds(left,top+27,55,20).build());
        CompoundTag settings=petRow(caretakerPet).getCompound("Caretaker");int tier=settings.getInt("WorkLevel");
        int index=0;
        for(var option:CaretakerSettings.OPTIONS) {
            String label=PetText.label(option.label())+": "+((tier<option.tier() ? PetText.ui("ui.pet.ustalik_gerekli", option.tier()) : (settings.getBoolean(option.field()) ? PetText.ui("ui.pet.acik") : PetText.ui("ui.pet.kapali"))));
            int columnWidth=(panelWidth-8)/2;
            var button=Button.builder(Component.literal(label),b->sendAction(caretakerPet,"caretaker:"+option.action())).bounds(left+(index%2)*(columnWidth+8),top+65+(index/2)*32,columnWidth,24).build();index++;
            button.active=settings.contains("WorkLevel") && tier>=option.tier();addRenderableWidget(button);
        }
        for(int i=0;i<CaretakerSettings.SPECIES.size();i++) {
            String species=CaretakerSettings.SPECIES.get(i);int y=top+124+i*23;
            var cut=Button.builder((tier<1 ? PetText.message("ui.pet.kesim_u1") : (settings.getBoolean("Slaughter_"+species) ? PetText.message("ui.pet.kesim_acik") : PetText.message("ui.pet.kesim_kapali"))),b->sendAction(caretakerPet,"caretaker:species_slaughter:"+species)).bounds(left+panelWidth-200,y,120,20).build();cut.active=tier>=1;addRenderableWidget(cut);
            addRenderableWidget(Button.builder(Component.literal("-"),b->sendAction(caretakerPet,"caretaker:animal_limit:-"+species)).bounds(left+panelWidth-76,y,34,20).build());
            addRenderableWidget(Button.builder(Component.literal("+"),b->sendAction(caretakerPet,"caretaker:animal_limit:+"+species)).bounds(left+panelWidth-38,y,34,20).build());
        }
    }

    private void renderCaretaker(GuiGraphics graphics,int left,int top,int panelWidth) {
        var row=petRow(caretakerPet);var settings=row.getCompound("Caretaker");
        graphics.drawCenteredString(font,PetText.ui("ui.pet.bakici_ayarlari_14d482be", PetText.label(row.getString("Name"))),left+panelWidth/2,top+8,0xFFFFFF);
        graphics.drawString(font,PetText.ui("ui.pet.sag_tik_menusuyle_ayni_ayarlari_kullanir"),left,top+51,0xBBBBBB);
        for(int i=0;i<CaretakerSettings.SPECIES.size();i++) {String species=CaretakerSettings.SPECIES.get(i);graphics.drawString(font,PetText.ui("ui.pet.hayvan_mevcut_hedef", PetText.label(CaretakerSettings.speciesName(species)), settings.getInt("Count_"+species), settings.getInt("Limit_"+species)),left,top+130+i*23,0xE6E6E6);}
        int tier=settings.getInt("WorkLevel");
        graphics.drawString(font,(settings.contains("WorkLevel") ? PetText.ui("ui.pet.ustalik_ganimet", tier, ((tier>=3 ? "III" : (tier>=2 ? "I" : PetText.ui("ui.pet.henuz_acilmadi"))))) : PetText.ui("ui.pet.ayar_bilgisi_icin_petin_bulundugu_bolgeyi_yukle")),left,top+220,0x91DDE8);
        graphics.drawString(font,(!row.getBoolean("Loaded") ? PetText.ui("ui.pet.secimler_kaydedilir_pet_yuklenince_uygulanir") : PetText.ui("ui.pet.turun_kesimi_kapaliysa_cogalma_ust_sinirinda_durur")),left,top+243,0xE4B873);
    }

    private void initSources(int left, int top, int panelWidth) {
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"), button -> {
            sourceCourier = null;
            rebuildWidgets();
        }).bounds(left, top + 27, 55, 20).build());
        CompoundTag courier = sourceRow();
        if (courier == null) return;
        ListTag sources = sourceRows(courier);
        int start = Math.min(sourcePage * 6, sources.size());
        int end = Math.min(start + 6, sources.size());
        for (int i = start; i < end; i++) {
            CompoundTag row = sources.getCompound(i);
            long key = row.getLong("Key");
            int y = top + 70 + (i - start) * 25;
            addRenderableWidget(Button.builder((row.getBoolean("Selected") ? PetText.message("ui.pet.kaldir") : PetText.message("ui.pet.sec")),
                button -> sendAction(sourceCourier, (basketSelection ? "basket:" : "source:") + key))
                .bounds(left + panelWidth - 68, y, 66, 20).build());
        }
        if (sourcePage > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            sourcePage--;
            rebuildWidgets();
        }).bounds(left, top + 227, 24, 20).build());
        if (end < sources.size()) addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            sourcePage++;
            rebuildWidgets();
        }).bounds(left + panelWidth - 24, top + 227, 24, 20).build());
    }

    private void initDuration(int left, int top, int panelWidth) {
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"), button -> {
            durationMiner = null;
            minutesInput = null;
            rebuildWidgets();
        }).bounds(left, top + 27, 55, 20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.dakika_kisa", 2), button -> setDuration("2"))
            .bounds(left, top + 78, 58, 20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.dakika_kisa", 5), button -> setDuration("5"))
            .bounds(left + 62, top + 78, 58, 20).build());
        minutesInput = new EditBox(font, left + 136, top + 78, 65, 20, PetText.message("ui.pet.calisma_suresi_dakika"));
        minutesInput.setMaxLength(4);
        minutesInput.setFilter(value -> value.matches("[0-9]*"));
        minutesInput.setValue(durationDraft);
        minutesInput.setResponder(value -> durationDraft = value);
        addRenderableWidget(minutesInput);
        addRenderableWidget(Button.builder(PetText.message("ui.pet.ayarla"), button -> setDuration(minutesInput.getValue()))
            .bounds(left + 209, top + 78, 64, 20).build());
    }

    private void setDuration(String value) {
        if (minutesInput != null) minutesInput.setValue(value);
        sendAction(durationMiner, "minutes:" + value);
    }

    private void renderDuration(GuiGraphics graphics, int left, int top, int panelWidth, CompoundTag miner) {
        graphics.drawCenteredString(font, PetText.ui("ui.pet.calisma_suresi", PetText.label(miner.getString("Name"))), width / 2, top + 8, 0xFFFFFF);
        graphics.drawString(font, PetText.ui("ui.pet.ayarli_sure_dk", miner.getInt("TripMinutes")), left + 63, top + 33, 0xE6C86E);
        graphics.drawString(font, PetText.ui("ui.pet.hazir_sureler_ozel_dakika_1_1440"), left, top + 61, 0xCCCCCC);
        graphics.drawString(font, detail(miner), left, top + 116, 0xE6C86E);
        graphics.drawString(font, PetText.ui("ui.pet.calisirken_degistirirsen_sayac_bastan_baslar"), left, top + 143, 0xAAAAAA);
        graphics.drawString(font, PetText.ui("ui.pet.donuste_degistirirsen_sonraki_turda_uygulanir"), left, top + 157, 0xAAAAAA);
        graphics.drawString(font, PetText.ui("ui.pet.sandik_yolculugu_calisma_suresinden_sayilmaz"), left, top + 171, 0xAAAAAA);
        if (!miner.getBoolean("Loaded")) graphics.drawString(font,
            PetText.ui("ui.pet.pet_yuklu_degil_yeni_ayar_yuklenince_uygulanir"), left, top + 194, 0xE4B873);
        if (data.contains("Feedback")) graphics.drawString(font,
            font.plainSubstrByWidth(PetText.label(data.getString("Feedback")), panelWidth), left, top + 219,
            data.getBoolean("FeedbackPending") ? 0xE4B873 : data.getBoolean("FeedbackSuccess") ? 0x91EFA3 : 0xFF7777);
    }

    private CompoundTag sourceRow() {
        return petRow(sourceCourier);
    }
    private ListTag sourceRows(CompoundTag courier) { return courier.getList(basketSelection ? "Baskets" : "Sources", 10); }

    private CompoundTag petRow(UUID id) {
        if (id == null) return null;
        ListTag all = data.getList("Pets", 10);
        for (int i = 0; i < all.size(); i++) {
            CompoundTag row = all.getCompound(i);
            if (row.hasUUID("Id") && id.equals(row.getUUID("Id"))) return row;
        }
        return null;
    }

    private void initMaterials(int left, int top, int panelWidth) {
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"), button -> {
            materialMiner = null;
            rebuildWidgets();
        }).bounds(left, top + 27, 55, 20).build());
        CompoundTag miner = petRow(materialMiner);
        if (miner == null) return;
        addRenderableWidget(Button.builder(PetText.message("ui.pet.toplam_toplanan"), button -> {
            materialInventory = false; materialPage = 0; rebuildWidgets();
        }).bounds(left+63, top+27, 110, 20).build()).active = materialInventory;
        addRenderableWidget(Button.builder(PetText.message("ui.pet.su_an_envanterde"), button -> {
            materialInventory = true; materialPage = 0; rebuildWidgets();
        }).bounds(left+177, top+27, 116, 20).build()).active = !materialInventory;
        ListTag materials = materialRows(miner);
        int start = materialPage * 6;
        for (int i = start; i < Math.min(start + 6, materials.size()); i++) {
            CompoundTag row = materials.getCompound(i);
            String key = row.getString("Key");
            addRenderableWidget(Button.builder((row.getBoolean("Disabled") ? PetText.message("ui.pet.toplama_kapali") : PetText.message("ui.pet.toplama_acik")),
                button -> sendAction(materialMiner, "material:" + key))
                .bounds(left + panelWidth - 100, top + 67 + (i - start) * 25, 98, 20).build());
            addRenderableWidget(Button.builder((key.equals(miner.getString("Priority")) ? PetText.message("ui.pet.oncelikli") : PetText.message("ui.pet.oncelik_10cc4332")),
                button->sendAction(materialMiner,"priority:"+key))
                .bounds(left+panelWidth-178,top+67+(i-start)*25,74,20).build());
        }
        if (materialPage > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            materialPage--;
            rebuildWidgets();
        }).bounds(left, top + 227, 24, 20).build());
        if (start + 6 < materials.size()) addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            materialPage++;
            rebuildWidgets();
        }).bounds(left + panelWidth - 24, top + 227, 24, 20).build());
    }

    private ListTag materialRows(CompoundTag miner) {
        ListTag all = miner.getList("Materials",10);
        if (!materialInventory) return all;
        ListTag inventory = new ListTag();
        for (int i=0;i<all.size();i++) if (all.getCompound(i).getInt("Carried")>0) inventory.add(all.getCompound(i));
        return inventory;
    }
    private void renderMaterials(GuiGraphics graphics, int left, int top, int panelWidth, CompoundTag miner) {
        graphics.drawCenteredString(font, PetText.ui("ui.pet.pet_malzemeler_baslik", PetText.label(miner.getString("Name"))), width / 2, top + 8, 0xFFFFFF);
        String priority=PetText.ui("ui.pet.oncelik_9f91c84c", (miner.getString("Priority").isEmpty()?PetText.ui("ui.pet.none"):PetScreen.materialName(miner.getString("Priority"))), ((miner.getBoolean("Loaded") ? "" : PetText.ui("ui.pet.son_kayit_pet_yuklu_degil"))));
        graphics.drawString(font,font.plainSubstrByWidth(priority,panelWidth-8),left,top+53,0xE6C86E);
        ListTag materials = materialRows(miner);
        if (materials.isEmpty()) graphics.drawString(font, (materialInventory ? PetText.ui("ui.pet.su_an_cantasinda_malzeme_yok") : PetText.ui("ui.pet.henuz_malzeme_kesfetmedi")), left, top + 73, 0xAAAAAA);
        int start = materialPage * 6;
        for (int i = start; i < Math.min(start + 6, materials.size()); i++) {
            CompoundTag row = materials.getCompound(i);
            int y = top + 68 + (i - start) * 25;
            graphics.drawString(font, font.plainSubstrByWidth(PetScreen.materialName(row.getString("Key")), panelWidth - 186),
                left, y, row.getBoolean("Disabled") ? 0xD38D8D : 0x91EFA3);
            graphics.drawString(font, (materialInventory ? PetText.ui("ui.pet.tasidigi", row.getInt("Carried")) : PetText.ui("ui.pet.total", row.getInt("Count") < 0 ? "—" : row.getInt("Count"))), left, y + 10, 0xCCCCCC);
        }
        graphics.drawString(font, PetText.ui("ui.pet.tas_toprak_kapali_olsa_da_gecis_icin"), left, top + 213, 0xAAAAAA);
        if (materials.size() > 6) graphics.drawCenteredString(font,
            (materialPage + 1) + "/" + ((materials.size() + 5) / 6), width / 2, top + 232, 0xCCCCCC);
    }

    private void turnPage(int delta) {
        page += delta;
        confirmKill = null;
        rebuildWidgets();
    }

    private List<CompoundTag> filtered() {
        List<CompoundTag> rows = new ArrayList<>();
        ListTag all = data.getList("Pets", 10);
        for (int i = 0; i < all.size(); i++) {
            CompoundTag row = all.getCompound(i);
            String kind = row.getString("Kind");
            boolean match = switch (tab) {
                case 0 -> kind.equals(PetKind.WOODCUTTER.id);
                case 1 -> kind.equals(PetKind.FARMER.id);
                case 2 -> kind.equals(PetKind.MINER.id);
                case 3 -> kind.equals(PetKind.CARETAKER.id);
                case 4 -> kind.equals(PetKind.COURIER.id);
                case 5 -> kind.equals(PetKind.ALCHEMIST.id);
                case 6 -> kind.equals(PetKind.LOADER.id);
                case 7 -> kind.equals(PetKind.ENERGY.id);
                case 8 -> kind.equals(PetKind.BUILDER.id);
                default -> kind.equals(PetKind.COPIER.id);
            };
            if (match) rows.add(row);
        }
        return rows;
    }

    private void sendAction(UUID id, String action) {
        FriendlyByteBuf packet = PacketByteBufs.create();
        packet.writeUUID(id);
        packet.writeUtf(action);
        PetClientPayloads.send(PetRosterPackets.ACTION, packet);
        confirmKill = null;
    }

    public static void request() {
        PetClientPayloads.send(PetRosterPackets.REQUEST, PacketByteBufs.create());
    }

    @Override
    public void tick() {
        snapshotTicks++;
        if (++refreshTicks >= 100) {
            refreshTicks = 0;
            request();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(510, width - 20);
        int left = (width - panelWidth) / 2;
        int top = Math.max(0, (height - 260) / 2);
        String themeKind=new String[]{PetKind.WOODCUTTER.id,PetKind.FARMER.id,PetKind.MINER.id,PetKind.CARETAKER.id,PetKind.COURIER.id,PetKind.ALCHEMIST.id,PetKind.LOADER.id,PetKind.ENERGY.id,PetKind.BUILDER.id,PetKind.COPIER.id}[tab];
        PetUiTheme.panel(graphics,left-6,top-2,panelWidth+12,Math.min(height-top+2,268),themeKind);
        if(resetPet!=null && petRow(resetPet)!=null) {PetResetView.render(petRow(resetPet),graphics,font,left,top,panelWidth);super.render(graphics,mouseX,mouseY,delta);return;}
        if(caretakerPet!=null && petRow(caretakerPet)!=null) {renderCaretaker(graphics,left,top,panelWidth);super.render(graphics,mouseX,mouseY,delta);return;}
        if(farmerPet!=null && petRow(farmerPet)!=null) {FarmerSettingsView.render(petRow(farmerPet).getCompound("Farmer"),graphics,font,left,top,panelWidth,farmerPage);super.render(graphics,mouseX,mouseY,delta);return;}
        if(woodPet!=null && petRow(woodPet)!=null) {
            WoodSettingsView.render(petRow(woodPet).getCompound("Wood"),graphics,font,left,top,panelWidth,woodPage,woodSaplings);
            if(!petRow(woodPet).getBoolean("Loaded")) graphics.drawString(font,PetText.ui("ui.pet.yuklu_degil_ayarlar_yeniden_yuklenince_uygulanir"),left,top+256,0xE4B873);
            super.render(graphics,mouseX,mouseY,delta);return;
        }
        CompoundTag duration = petRow(durationMiner);
        if (durationMiner != null && duration != null) {
            renderDuration(graphics, left, top, panelWidth, duration);
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        CompoundTag miner = petRow(materialMiner);
        if (materialMiner != null && miner != null) {
            renderMaterials(graphics, left, top, panelWidth, miner);
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        CompoundTag courier = sourceRow();
        if (sourceCourier != null && courier != null) {
            renderSources(graphics, left, top, panelWidth, courier);
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        graphics.drawCenteredString(font, title, width / 2, top + 8, 0xFFFFFF);
        List<CompoundTag> visible = filtered();
        graphics.drawString(font, PetText.ui(TAB_KEYS[tab]) + " (" + visible.size() + ")", left, top + 55, 0xE8E8E8);
        if (visible.isEmpty()) {
            graphics.drawCenteredString(font, PetText.ui("ui.pet.bu_bolumde_pet_yok"), width / 2, top + 110, 0xAAAAAA);
        }
        int start = Math.min(page * 2, visible.size());
        int end = Math.min(start + 2, visible.size());
        for (int i = start; i < end; i++) {
            CompoundTag row = visible.get(i);
            int textWidth = panelWidth - (row.getBoolean("Dead")?120:!row.getString("Kind").equals(PetKind.ALCHEMIST.id) && !row.getString("Kind").equals(PetKind.LOADER.id)?290:215);
            int y = top + 65 + (i - start) * 70;
            graphics.drawString(font, font.plainSubstrByWidth(PetText.label(row.getString("Name")), textWidth),
                left, y, row.getBoolean("Dead")?0xEF9191:0xFFFFFF);
            String location = dimensionName(row.getString("Dimension")) + "  "
                + row.getInt("X") + ", " + row.getInt("Y") + ", " + row.getInt("Z");
            graphics.drawString(font, font.plainSubstrByWidth(((row.getBoolean("Dead") ? PetText.ui("ui.pet.olum") : ""))+location, textWidth), left, y + 11, row.getBoolean("Dead")?0xEF9191:0xB9DBED);
            graphics.drawString(font, font.plainSubstrByWidth(detail(row), textWidth),
                left, y + 23, row.getBoolean("Dead")?0xFF7777:0xE6C86E);
            if(row.getBoolean("Dead")) graphics.drawString(font,PetText.ui("ui.pet.kayit_sen_kaldirana_kadar_kalir"),left,y+34,0xAAAAAA);
            else if (!row.getBoolean("Loaded")) graphics.drawString(font,
                (row.getBoolean("Stored") ? PetText.ui("ui.pet.keseyi_acarak_cikarabilirsin") : PetText.ui("ui.pet.son_bilinen_konum")), left, y + 34, 0xE4B873);
            else graphics.drawString(font,PetText.ui("ui.pet.tokluk_100_ustalik", row.getInt("Satiety"), row.getInt("WorkLevel")),left,y+34,
                row.getInt("Satiety")<=20 ? 0xEF9191 : 0xB8DCA0);
        }
        if (visible.size() > 2) graphics.drawCenteredString(font,
            (page + 1) + "/" + ((visible.size() + 1) / 2), width / 2, top + 232, 0xCCCCCC);
        graphics.drawString(font, PetText.ui("ui.pet.i_saret_yalniz_yuklu_petlerde_gorunur"), left, top + 213, 0xAAAAAA);
        if (data.contains("Feedback")) graphics.drawString(font,
            font.plainSubstrByWidth(PetText.label(data.getString("Feedback")), panelWidth), left, top + 246,
            data.getBoolean("FeedbackPending") ? 0xE4B873 : data.getBoolean("FeedbackSuccess") ? 0x91EFA3 : 0xFF7777);
        super.render(graphics, mouseX, mouseY, delta);
    }

    private void renderSources(GuiGraphics graphics, int left, int top, int panelWidth, CompoundTag courier) {
        graphics.drawCenteredString(font, (basketSelection ? PetText.ui("ui.pet.pet_yemek_sepetleri_baslik", PetText.label(courier.getString("Name"))) : PetText.label(courier.getString("Name")) + PetText.ui("ui.pet.kaynak_sandiklari")),
            width / 2, top + 8, 0xFFFFFF);
        ListTag sources = sourceRows(courier);
        int selected = 0;
        for (int i = 0; i < sources.size(); i++) if (sources.getCompound(i).getBoolean("Selected")) selected++;
        graphics.drawString(font, PetText.ui("ui.pet.secili", selected, sources.size()), left + 63, top + 33, 0xE6C86E);
        if (!courier.getString("Dimension").equals(data.getString("PlayerDimension"))) {
            graphics.drawString(font, PetText.ui("ui.pet.kargocu_baska_boyutta_oraya_gidince_sandik_secebilirsin"),
                left, top + 56, 0xE4B873);
        } else if (sources.isEmpty()) {
            graphics.drawString(font, (basketSelection ? PetText.ui("ui.pet.yakinda_bir_yemek_sepeti_yerlestir") : PetText.ui("ui.pet.kargocu_asasiyla_kaynak_sandiklarini_sec")),
                left, top + 68, 0xAAAAAA);
        }
        int start = Math.min(sourcePage * 6, sources.size());
        int end = Math.min(start + 6, sources.size());
        for (int i = start; i < end; i++) {
            CompoundTag row = sources.getCompound(i);
            int y = top + 75 + (i - start) * 25;
            String name = PetText.label(row.getString("Role")) + "  " + row.getString("Pos");
            graphics.drawString(font, font.plainSubstrByWidth(name, panelWidth - 80),
                left, y, row.getBoolean("Selected") ? 0x91EFA3 : 0xCCCCCC);
        }
        if (sources.size() > 6) graphics.drawCenteredString(font,
            (sourcePage + 1) + "/" + ((sources.size() + 5) / 6), width / 2, top + 232, 0xCCCCCC);
        if (basketSelection) graphics.drawString(font, PetText.ui("ui.pet.depodan_tasir_ustalikla_sefer_yuku_1_3"), left, top + 213, 0xAAAAAA);
    }

    private String detail(CompoundTag row) {
        if(row.getBoolean("Dead")) return PetText.ui("ui.pet.petin_oldu");
        if(row.getBoolean("Stored")) return PetText.ui("ui.pet.kesede_tasiniyor");
        if (!row.getBoolean("Loaded")) return PetText.ui("ui.pet.pet_su_an_yuklu_degil");
        String kind = row.getString("Kind");
        if(kind.equals(PetKind.LOADER.id)) return PetText.ui("ui.pet.aktif_chunk_sayisi", row.getLongArray("KeeperChunks").length, row.getInt("KeeperCapacity"));
        if(kind.equals(PetKind.ENERGY.id)) return PetText.ui("ui.pet.uretim_fe_t_b6f5f22c", EnergyPetScreen.number(row.getInt("EnergyActualProduction")));
        if (kind.equals(PetKind.WOODCUTTER.id)) return PetText.ui("ui.pet.tasidigi_odun", row.getInt("CarriedLogs"));
        if (kind.equals(PetKind.MINER.id)) {
            int mode = row.getInt("MiningMode");
            if (mode == 1) return PetText.ui("ui.pet.sandiga_donuyor");
            if (mode == 2) return PetText.ui("ui.pet.kazi_noktasina_donuyor");
            int seconds = Math.max(0, row.getInt("ReturnSeconds")
                - (row.getBoolean("ActiveClock") ? snapshotTicks / 20 : 0));
            return PetText.ui("ui.pet.donuse", seconds / 60, String.format("%02d", seconds % 60), ((row.getBoolean("ActiveClock") ? "" : PetText.ui("ui.pet.durakladi"))));
        }
        if (kind.equals(PetKind.COURIER.id)) {
            ListTag sources = row.getList("Sources", 10);
            int selected = 0;
            for (int i = 0; i < sources.size(); i++) if (sources.getCompound(i).getBoolean("Selected")) selected++;
            return PetText.ui("ui.pet.kargocu_ozet", selected, PetMastery.courierCapacity(row.getInt("WorkLevel"))/64);
        }
        return PetText.ui("ui.pet.yuklu");
    }

    private static String kindName(String kind) {
        return switch (kind) {
            case "woodcutter" -> PetText.ui("ui.pet.tab_woodcutter");
            case "farmer" -> PetText.ui("ui.pet.ciftci");
            case "miner" -> PetText.ui("ui.pet.tab_miner");
            case "caretaker" -> PetText.ui("ui.pet.bakici");
            case "courier" -> PetText.ui("ui.pet.tab_courier");
            case "alchemist" -> PetText.ui("ui.pet.simyaci");
            case "chunk_keeper" -> PetText.ui("ui.pet.bolge_bekcisi");
            case "energy_pet" -> PetText.ui("ui.pet.enerji");
            case "builder" -> PetText.ui("ui.pet.i_nsaatci");
            case "copier" -> PetText.ui("ui.pet.kopyaci");
            default -> kind;
        };
    }

    private static String dimensionName(String dimension) {
        return switch (dimension) {
            case "minecraft:overworld" -> PetText.ui("ui.pet.ust_dunya");
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> dimension;
        };
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
