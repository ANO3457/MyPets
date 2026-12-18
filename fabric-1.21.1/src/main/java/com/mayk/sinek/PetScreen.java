package com.mayk.sinek;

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

public class PetScreen extends Screen {
    private final CompoundTag data;
    private int page;
    private int ticksOpen;
    private EditBox minutesInput;
    private boolean baskets;
    public boolean baskets() { return baskets; }
    public void baskets(boolean value) { baskets = value; }

    public PetScreen(CompoundTag data) {
        this(data, 0);
    }

    public PetScreen(CompoundTag data, int page) {
        super(Component.literal(PetText.label(data.getString("Name"))));
        this.data = data;
        this.page = page;
    }

    public int entityId() { return data.getInt("EntityId"); }
    public int page() { return page; }

    @Override
    public void tick() {
        super.tick();
        ticksOpen++;
    }

    @Override
    protected void init() {
        int left = width / 2 - 140;
        String kind = data.getString("Kind");
        int panelHeight = kind.equals(PetKind.CARETAKER.id)?300:kind.equals(PetKind.MINER.id)?278:254;
        int top = Math.max(0, (height - panelHeight) / 2);
        int contentTop = top + (kind.equals(PetKind.CARETAKER.id)?46:kind.equals(PetKind.MINER.id)?24:0);
        addRenderableWidget(Button.builder(PetText.message("ui.pet.sifirla"),button->minecraft.setScreen(new PetResetScreen(data))).bounds(left+220,top,60,18).build());
        addRenderableWidget(Button.builder((kind.equals(PetKind.ALCHEMIST.id) && data.getBoolean("FollowSuspended") ? PetText.message("ui.pet.takip_gorevde_durur") : (data.getBoolean("Follow") ? PetText.message("ui.pet.takip_acik") : PetText.message("ui.pet.takip_kapali"))),
            button -> send("follow", "")).bounds(left, top + 28, 132, 20).build());
        if (kind.equals(PetKind.FARMER.id)) {
            addRenderableWidget(Button.builder(PetText.message("ui.pet.bitki_oncelik_ayarlari"),
                button -> minecraft.setScreen(new FarmerSettingsScreen(data))).bounds(left + 148, top + 51, 132, 20).build());
        } else if (kind.equals(PetKind.WOODCUTTER.id)) {
            addRenderableWidget(Button.builder(PetText.message("ui.pet.agac_fidan_ayarlari"),button->minecraft.setScreen(new WoodSettingsScreen(data))).bounds(left+148,top+51,132,20).build());

        } else if (kind.equals(PetKind.ALCHEMIST.id)) {
            addRenderableWidget(Button.builder((data.getBoolean("IngredientSelection") ? PetText.message("ui.pet.malzeme_seciliyor") : PetText.message("ui.pet.malzeme_sandigi_sec")),
                button -> send("source_mode", "")).bounds(left + 148, top + 51, 132, 20).build());
        }
        addRenderableWidget(Button.builder((data.getBoolean("WorkEnabled") ? PetText.message("ui.pet.gorev_acik") : PetText.message("ui.pet.gorev_kapali")),
            button -> send("work", "")).bounds(left + 148, top + 28, 132, 20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),
            button -> send("inventory", "")).bounds(left, top + 51, 132, 20).build());
        if (kind.equals(PetKind.MINER.id)) {
            addRenderableWidget(Button.builder(PetText.message("ui.pet.tas_jeneratoru_5", data.getInt("GeneratorApples")),
                button -> minecraft.setScreen(new MinerGeneratorScreen(data))).bounds(left + 148, top + 51, 132, 20).build());
            addRenderableWidget(Button.builder(PetText.message("ui.pet.dakika_kisa", 2), button -> send("trip_minutes", "2"))
                .bounds(left, top + 74, 50, 20).build());
            addRenderableWidget(Button.builder(PetText.message("ui.pet.dakika_kisa", 5), button -> send("trip_minutes", "5"))
                .bounds(left + 54, top + 74, 50, 20).build());
            minutesInput = new EditBox(font, left + 112, top + 74, 80, 20, PetText.message("ui.pet.calisma_suresi_dakika"));
            minutesInput.setMaxLength(4);
            minutesInput.setFilter(value -> value.isEmpty() || value.matches("[0-9]{1,4}"));
            minutesInput.setHint(PetText.message("ui.pet.dakika"));
            minutesInput.setValue(Integer.toString(data.getInt("TripMinutes")));
            addRenderableWidget(minutesInput);
            addRenderableWidget(Button.builder(PetText.message("ui.pet.ayarla"),
                button -> send("trip_minutes", minutesInput.getValue()))
                .bounds(left + 200, top + 74, 80, 20).build());
        }
        if (kind.equals(PetKind.MINER.id) || kind.equals(PetKind.WOODCUTTER.id)) {
            ListTag found = data.getList("Found", 10);
            int from = page * 4;
            int to = Math.min(found.size(), from + 4);
            for (int i = from; i < to; i++) {
                CompoundTag row = found.getCompound(i);
                String key = row.getString("Key");
                int y = contentTop + 98 + (i - from) * 21;
                addRenderableWidget(Button.builder(row.getBoolean("Disabled") ? PetText.message("ui.pet.topla") : PetText.message("ui.pet.toplama"),
                    button -> send("toggle", key)).bounds(left + 142, y, 63, 20).build());
                String label = (kind.equals(PetKind.WOODCUTTER.id) ? PetText.ui("ui.pet.yalnizca") : PetText.ui("ui.pet.oncelik_10cc4332"));
                if (data.getString("Priority").equals(key)) label = PetText.ui("ui.pet.secili_cab5ee48");
                addRenderableWidget(Button.builder(Component.literal(label),
                    button -> send("priority", key)).bounds(left + 210, y, 70, 20).build());
            }
            if (page > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                .bounds(left, contentTop + 183, 22, 20).build());
            if (to < found.size()) addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                .bounds(left + 258, contentTop + 183, 22, 20).build());
        }
        if (kind.equals(PetKind.CARETAKER.id)) {
            int optionIndex=0;
            for(var setting:CaretakerSettings.OPTIONS) {
                Button option=Button.builder(Component.literal(PetText.label(setting.label())+": "+((data.getInt("WorkLevel")<setting.tier() ? PetText.ui("ui.pet.ustalik_kisa", setting.tier()) : (data.getBoolean(setting.field()) ? PetText.ui("ui.pet.acik") : PetText.ui("ui.pet.kapali"))))),
                    button->send(setting.action(),"")).bounds(left+(optionIndex%2)*148,top+74+(optionIndex/2)*22,132,20).build();
                option.active=data.getInt("WorkLevel")>=setting.tier();addRenderableWidget(option);optionIndex++;
            }
            String[] species = {"cow", "sheep", "pig", "chicken"};
            for (int i = 0; i < species.length; i++) {
                String type = species[i];
                int y = contentTop + 97 + i * 21;
                var cut=Button.builder((data.getInt("WorkLevel")<1 ? PetText.message("ui.pet.kesim_u1") : (data.getBoolean("Slaughter_"+type) ? PetText.message("ui.pet.kesim_acik") : PetText.message("ui.pet.kesim_kapali"))),button->send("species_slaughter",type)).bounds(left+85,y,119,20).build();
                cut.active=data.getInt("WorkLevel")>=1;addRenderableWidget(cut);
                addRenderableWidget(Button.builder(Component.literal("-"), button -> send("animal_limit", "-" + type))
                    .bounds(left + 210, y, 30, 20).build());
                addRenderableWidget(Button.builder(Component.literal("+"), button -> send("animal_limit", "+" + type))
                    .bounds(left + 246, y, 30, 20).build());
            }
        }
        if(kind.equals(PetKind.LOADER.id)) {
            addRenderableWidget(Button.builder(PetText.message("ui.pet.chunk_sinirlari", ((KeeperBorders.enabled(data.getUUID("Id")) ? PetText.message("ui.pet.acik") : PetText.message("ui.pet.kapali")))),button->{KeeperBorders.toggle(data);rebuildWidgets();})
                .bounds(left+148,top+51,132,20).build());
        }
        if (kind.equals(PetKind.COURIER.id)) {
            addRenderableWidget(Button.builder((baskets ? PetText.message("ui.pet.kaynak_sandiklari_4efa873f") : PetText.message("ui.pet.yemek_sepetleri")), button -> {
                baskets = !baskets; page = 0; rebuildWidgets();
            }).bounds(left + 148, top + 51, 132, 20).build());
            ListTag sources = data.getList(baskets ? "Baskets" : "Sources", 10);
            int from = page * 4;
            for (int i = from; i < Math.min(sources.size(), from + 4); i++) {
                CompoundTag row = sources.getCompound(i);
                addRenderableWidget(Button.builder((row.getBoolean("Selected") ? PetText.message("ui.pet.kaldir") : PetText.message("ui.pet.sec")),
                    button -> send(baskets ? "courier_basket" : "courier_toggle", Long.toString(row.getLong("Key"))))
                    .bounds(left + 198, contentTop + 98 + (i - from) * 21, 50, 20).build());
                if (!baskets) addRenderableWidget(Button.builder(PetText.message("ui.pet.rezerv_kisa", row.getInt("Reserve")),
                    button -> send("courier_reserve", Long.toString(row.getLong("Key"))))
                    .bounds(left + 250, contentTop + 98 + (i - from) * 21, 30, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(PetText.message("ui.pet.her_dolu_yuvada_esya_birakir_fazlasini_tasir", row.getInt("Reserve")))).build());
            }
            if (page > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                .bounds(left, contentTop + 183, 22, 20).build());
            if (from + 4 < sources.size()) addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                .bounds(left + 258, contentTop + 183, 22, 20).build());
        }
    }

    private void turnPage(int delta) {
        page += delta;
        rebuildWidgets();
    }

    private void send(String action, String key) {
        FriendlyByteBuf packet = PacketByteBufs.create();
        packet.writeVarInt(data.getInt("EntityId"));
        packet.writeUtf(action);
        packet.writeUtf(key);
        PetClientPayloads.send(PetPackets.ACTION, packet);
    }

    private static String cropName(String crop) {
        return switch (crop) {
            case "auto" -> PetText.ui("ui.pet.otomatik");
            case "carrots" -> PetText.ui("ui.pet.havuc");
            case "potatoes" -> PetText.ui("ui.pet.patates");
            case "beetroots" -> PetText.ui("ui.pet.pancar");
            default -> PetText.ui("ui.pet.bugday");
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 140;
        String kind = data.getString("Kind");
        int panelHeight = kind.equals(PetKind.CARETAKER.id)?300:kind.equals(PetKind.MINER.id)?278:254;
        int top = Math.max(0, (height - panelHeight) / 2);
        int contentTop = top + (kind.equals(PetKind.CARETAKER.id)?46:kind.equals(PetKind.MINER.id)?24:0);
        PetUiTheme.panel(graphics,left-9,top-3,298,Math.min(height-top+3,panelHeight+6),kind);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(title.getString(),210), left+105, top + 8, 0xFFFFFF);
        boolean feedback = !PetText.label(data.getString("Feedback")).isEmpty() && ticksOpen < 80;
        graphics.drawString(font, font.plainSubstrByWidth((feedback ? PetText.label(data.getString("Feedback")) : PetText.ui("ui.pet.durum", PetText.label(data.getString("Status")))), 280), left, contentTop + 73,
            feedback ? (data.getBoolean("FeedbackSuccess") ? 0x91EFA3 : 0xEF9191) : 0xDDDDDD);
        graphics.drawCenteredString(font, PetText.ui("ui.pet.tokluk_i_stek_tatmin_ustalik", data.getInt("Satiety"), data.getInt("Urge"), data.getInt("Dopamine"), data.getInt("WorkLevel"), data.getInt("WorkExperience")), width / 2, top + 18, 0xE6C86E);
        if (kind.equals(PetKind.FARMER.id)) {
            graphics.drawString(font, (data.getBoolean("BoneMealAvailable") ? PetText.ui("ui.pet.kemik_tozu_hazir") : PetText.ui("ui.pet.kemik_tozu_yok")), left, contentTop + 86, 0xB8DCA0);
            long growth = data.getLong("Growth");
            if (growth > 0) graphics.drawString(font, PetText.ui("ui.pet.ortalama_buyume_sn", growth / 20), left + 148, contentTop + 86, 0xB8DCA0);
        } else if (kind.equals(PetKind.MINER.id) || kind.equals(PetKind.WOODCUTTER.id)) {
            String heading = PetText.ui("ui.pet.kesfedilenler");
            graphics.drawString(font, heading, left, contentTop + 86, 0xFFFFFF);
            ListTag found = data.getList("Found", 10);
            for (int i = page * 4; i < Math.min(found.size(), (page + 1) * 4); i++) {
                CompoundTag row = found.getCompound(i);
                graphics.drawString(font, font.plainSubstrByWidth(materialName(row.getString("Key")), 136),
                    left, contentTop + 104 + (i - page * 4) * 21, 0xE6E6E6);
            }
        }
        if(kind.equals(PetKind.LOADER.id)) {
            long[] chunks=data.getLongArray("KeeperChunks");
            graphics.drawString(font,PetText.ui("ui.pet.secili_chunk_en_fazla_3_3", chunks.length, data.getInt("KeeperCapacity")),left,contentTop+86,0x91DDE8);
            for(int i=0;i<chunks.length;i++) {var c=new net.minecraft.world.level.ChunkPos(chunks[i]);
                graphics.drawString(font,"["+c.x+", "+c.z+"]",left+(i%3)*94,contentTop+107+(i/3)*19,0xE6E6E6);}
            graphics.fill(left,contentTop+158,left+280,contentTop+193,0xC022303D);
            int cost=data.getInt("KeeperNextCost");
            graphics.drawString(font,(cost>0 ? PetText.ui("ui.pet.sonraki_gelistirme_kademe", (data.getInt("KeeperTier")+1)) : PetText.ui("ui.pet.gelistirmeler_tamamlandi")),left+6,contentTop+161,0x91DDE8);
            if(cost>0) {
                var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(data.getString("KeeperNextItem")));
                graphics.renderItem(new net.minecraft.world.item.ItemStack(item),left+6,contentTop+174);
                String next=PetText.ui("ui.pet.chunk_gelistirme_satiri", cost, item.getDescription().getString(), data.getInt("KeeperNextCapacity"));
                graphics.drawString(font,font.plainSubstrByWidth(next,247),left+28,contentTop+178,0xE6C86E);
            } else graphics.drawString(font,PetText.ui("ui.pet.son_kademe_9_chunk"),left+6,contentTop+178,0xE6C86E);
        }
        if (kind.equals(PetKind.CARETAKER.id)) {
            graphics.drawString(font,PetText.ui("ui.pet.hayvanlar_mevcut_hedef"),left,contentTop+86,0xFFFFFF);
            String[] species = {"cow", "sheep", "pig", "chicken"};
            String[] names = {PetText.ui("ui.pet.i_nek"), PetText.ui("ui.pet.koyun"), PetText.ui("ui.pet.domuz"), PetText.ui("ui.pet.tavuk")};
            for (int i = 0; i < species.length; i++)
                graphics.drawString(font, names[i] + ": " + data.getInt("Count_"+species[i])+"/"+data.getInt("Limit_" + species[i]),
                    left, contentTop + 103 + i * 21, 0xE6E6E6);
        }
        if (kind.equals(PetKind.ALCHEMIST.id)) {
            graphics.drawString(font, PetText.ui("ui.pet.simya_puani", data.getInt("AlchemyPoints"), (data.getInt("AlchemyHalfRemainder")==1?",5":""), AlchemyBatch.BOTTLE_COST), left, contentTop + 86, 0xA5EF85);
            graphics.drawString(font, PetText.ui("ui.pet.malzeme_7d7c343d", PetText.label(data.getString("IngredientChest"))), left, contentTop + 108, 0xC3DEB5);
            graphics.drawString(font, PetText.ui("ui.pet.her_esya_donusturulur_sise_gerekmez"), left, contentTop + 130, 0xC3DEB5);
        }
        if (kind.equals(PetKind.COURIER.id)) {
            ListTag sources = data.getList(baskets ? "Baskets" : "Sources", 10);
            graphics.drawString(font, (baskets ? PetText.ui("ui.pet.yemek_sepetleri_sayisi", sources.size()) : PetText.ui("ui.pet.kaynak_sandiklari_fdbfe34e") + sources.size() + ")"), left, contentTop + 86, 0xFFFFFF);
            for (int i = page * 4; i < Math.min(sources.size(), (page + 1) * 4); i++) {
                CompoundTag row = sources.getCompound(i);
                graphics.drawString(font, font.plainSubstrByWidth(PetText.label(row.getString("Role")) + " " + row.getString("Pos"), 185),
                    left, contentTop + 104 + (i - page * 4) * 21, 0xE6E6E6);
            }
        }
        {
            int mastery=data.getInt("WorkLevel");
            String perk=(kind.equals(PetKind.LOADER.id) ? PetText.ui("ui.pet.malzemeyi_tutup_pete_sag_tikla") : (kind.equals(PetKind.MINER.id) ? PetText.ui("ui.pet.servet_deger", mastery) : (kind.equals(PetKind.FARMER.id) ? PetText.ui("ui.pet.yakindaki_is_sayisi", PetMastery.farmerActions(mastery)) : (kind.equals(PetKind.COURIER.id) ? PetText.ui("ui.pet.sefer_yuku_stack", PetMastery.courierCapacity(mastery)/64) : (kind.equals(PetKind.ALCHEMIST.id) ? PetText.ui("ui.pet.ucuz_malzeme_puani", (1+mastery)) : (kind.equals(PetKind.CARETAKER.id) ? PetText.ui("ui.pet.kesim_sinir_ustu_en_az_2_yetiskin") : (mastery<1 ? PetText.ui("ui.pet.fidan_dikme_ustalik_1_de_acilir") : PetText.ui("ui.pet.fidan_kendi_sandigi_en_az_5_blok"))))))));
            graphics.drawString(font,font.plainSubstrByWidth(perk,216),left+32,contentTop+195,0x91DDE8);
            if (kind.equals(PetKind.MINER.id)) {
                int mode = data.getInt("MiningMode");
                String trip = (mode == 1 ? PetText.ui("ui.pet.sandiga_donuyor") : (mode == 2 ? PetText.ui("ui.pet.son_kazi_yerine_donuyor") : null));
                int seconds = Math.max(0, data.getInt("ReturnSeconds")
                    - (data.getBoolean("ActiveClock") ? ticksOpen / 20 : 0));
                graphics.drawString(font, (trip == null ? PetText.ui("ui.pet.sonraki_donus", seconds / 60, String.format("%02d", seconds % 60)) : PetText.ui("ui.pet.donus_sayaci_durdu", trip)), left + 32, contentTop + 207, 0xE6C86E);
            }
            if (!kind.equals(PetKind.MINER.id)) graphics.drawString(font,
                PetText.ui("ui.pet.yemek_sepeti_hazne", PetText.label(data.getString("FoodBasket")), data.getInt("FoodSlots")),
                left, contentTop + 207, 0xD9C18D);
            graphics.drawString(font, (kind.equals(PetKind.ALCHEMIST.id) ? PetText.ui("ui.pet.alan_gerekmez_iki_sandikla_calisir") : (kind.equals(PetKind.COURIER.id) ? (baskets ? PetText.ui("ui.pet.secilen_sepetleri_depodaki_yemekle_doldurur") : PetText.ui("ui.pet.yalniz_secilen_kaynaklardan_tasir")) : (kind.equals(PetKind.LOADER.id) ? PetText.ui("ui.pet.aclikta_durur_besleyince_bolgeyi_yine_yukler") : PetText.ui("ui.pet.alan", PetText.label(data.getString("Area")))))), left, contentTop + 219, 0xB0B0B0);
            graphics.drawString(font, (kind.equals(PetKind.LOADER.id) ? PetText.ui("ui.pet.sandik_gerektirmez_oyuncu_uzaklassa_da_calisir") : (kind.equals(PetKind.ALCHEMIST.id) ? PetText.ui("ui.pet.xp_ciktisi_deger", PetText.label(data.getString("Chest"))) : PetText.ui("ui.pet.sandik", PetText.label(data.getString("Chest"))))), left, contentTop + 230, 0xB0B0B0);
            graphics.drawString(font, (kind.equals(PetKind.LOADER.id) ? PetText.ui("ui.pet.bekci_asasi_pet_chunk_tekrar_tik_kaldir") : (kind.equals(PetKind.COURIER.id) ? PetText.ui("ui.pet.kargocu_asasi_pet_kaynak_sandiklari") : (kind.equals(PetKind.BUILDER.id) ? PetText.ui("ui.pet.i_nsaatci_asasi_alan_alan_asasi_egil") : (kind.equals(PetKind.ALCHEMIST.id) ? PetText.ui("ui.pet.alan_asasi_egil_sandik_sec") : PetText.ui("ui.pet.alan_araci_pet_2_kose_egil_sandik"))))), left, contentTop + 241, 0xB0B0B0);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    static String materialName(String key) {
        if (key.contains(":")) {
            var id = net.minecraft.resources.ResourceLocation.tryParse(key);
            if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))
                return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id).getDescription().getString();
        }
        return switch (key) {
            case "coal" -> PetText.ui("ui.pet.komur");
            case "iron" -> PetText.ui("ui.pet.demir");
            case "copper" -> PetText.ui("ui.pet.bakir");
            case "gold" -> PetText.ui("ui.pet.altin");
            case "redstone" -> PetText.ui("ui.pet.kiziltas");
            case "lapis" -> "Lapis";
            case "diamond" -> PetText.ui("ui.pet.elmas");
            case "emerald" -> PetText.ui("ui.pet.zumrut");
            case "quartz" -> PetText.ui("ui.pet.kuvars");
            case "ancient_debris" -> PetText.ui("ui.pet.antik_kalinti");
            case "oak_log" -> PetText.ui("ui.pet.mese");
            case "spruce_log" -> PetText.ui("ui.pet.ladin");
            case "birch_log" -> PetText.ui("ui.pet.hus");
            case "jungle_log" -> PetText.ui("ui.pet.orman_agaci");
            case "acacia_log" -> PetText.ui("ui.pet.akasya");
            case "dark_oak_log" -> PetText.ui("ui.pet.koyu_mese");
            case "mangrove_log" -> PetText.ui("ui.pet.mangrov");
            case "cherry_log" -> PetText.ui("ui.pet.kiraz");
            default -> key.replace("_log", "").replace('_', ' ');
        };
    }
}
