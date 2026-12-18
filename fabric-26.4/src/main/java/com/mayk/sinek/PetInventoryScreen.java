package com.mayk.sinek;

import java.util.Arrays;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A live, read-only view: slot clicks never move items or modify the pet's cargo. */
public final class PetInventoryScreen extends CompatScreen {
    private final int entityId;
    private final int returnPage;
    private final ItemStack[] cargo = new ItemStack[18];
    private final ItemStack[] food = new ItemStack[3];
    private int refreshTicks;
    private int satiety;
    private String kind="";

    public PetInventoryScreen(CompoundTag data, int returnPage) {
        super(PetText.message("ui.pet.pet_envanter_baslik", PetText.label(data.getStringOr("Name", ""))));
        this.entityId = data.getIntOr("EntityId", 0);
        this.returnPage = returnPage;
        update(data);
    }

    public int entityId() { return entityId; }
    public int returnPage() { return returnPage; }

    public void update(CompoundTag data) {
        satiety=data.getIntOr("Satiety", 0);kind=data.getStringOr("Kind", "");
        readSlots(data.getListOrEmpty("Items"), cargo);
        readSlots(data.getListOrEmpty("FoodItems"), food);
        refreshTicks = 0;
    }

    private static void readSlots(ListTag rows, ItemStack[] slots) {
        Arrays.fill(slots, ItemStack.EMPTY);
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompoundOrEmpty(i);
            int slot = row.getIntOr("Slot", 0);
            if (slot >= 0 && slot < slots.length) slots[slot] = PetCompat.parseStack(net.minecraft.client.Minecraft.getInstance().level.registryAccess(), row);
        }
    }

    @Override protected void init() {
        int top = Math.max(0, (height - 200) / 2);
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"), button -> request("inspect"))
            .bounds(width / 2 - 50, top + 166, 100, 20).build());
    }

    private void request(String action) {
        FriendlyByteBuf packet = FriendlyByteBufs.create();
        packet.writeVarInt(entityId);
        packet.writeUtf(action);
        packet.writeUtf("");
        PetClientPayloads.send(PetPackets.ACTION, packet);
    }

    @Override public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null || minecraft.player == null
            || !(minecraft.level.getEntity(entityId) instanceof PetEntity pet) || !pet.isAlive()
            || minecraft.player.distanceToSqr(pet) > 64D * 64D) {
            onClose();
            return;
        }
        if (++refreshTicks >= 20) {
            refreshTicks = 0;
            request("inventory_refresh");
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 90;
        int top = Math.max(0, (height - 200) / 2);
        PetUiTheme.panel(graphics,left-12,top,204,198,kind);
        graphics.drawCenteredString(font, title, width / 2, top + 12, 0xFFFFFF);
        graphics.drawString(font, PetText.ui("ui.pet.tasidigi_esyalar"), left, top + 35, 0xE6C86E);
        ItemStack hovered = drawSlots(graphics, cargo, left, top + 49, 9, mouseX, mouseY);
        graphics.drawString(font, PetText.ui("ui.pet.yiyecek_haznesi_tokluk", satiety), left, top + 98, 0xB8DCA0);
        ItemStack hoveredFood = drawSlots(graphics, food, left, top + 112, 3, mouseX, mouseY);
        if (!hoveredFood.isEmpty()) hovered = hoveredFood;
        graphics.drawCenteredString(font, PetText.ui("ui.pet.esyalar_burada_yalniz_goruntulenir"), width / 2, top + 146, 0xAAAAAA);
        super.render(graphics, mouseX, mouseY, delta);
        if (!hovered.isEmpty()) graphics.renderTooltip(font, hovered, mouseX, mouseY);
    }

    private ItemStack drawSlots(GuiGraphics graphics, ItemStack[] slots, int left, int top, int columns,
                                int mouseX, int mouseY) {
        ItemStack hovered = ItemStack.EMPTY;
        for (int slot = 0; slot < slots.length; slot++) {
            int x = left + slot % columns * 20;
            int y = top + slot / columns * 20;
            graphics.fill(x, y, x + 18, y + 18, 0xFF91969C);
            graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF343A42);
            ItemStack stack = slots[slot];
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, x + 1, y + 1);
                graphics.renderItemDecorations(font, stack, x + 1, y + 1);
            }
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                graphics.fill(x, y, x + 18, y + 18, 0x40FFFFFF);
                hovered = stack;
            }
        }
        return hovered;
    }

    @Override public boolean isPauseScreen() { return false; }
}
