package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DataSlot;

/** Native chest transfers and synchronization, with server-controlled storage pages. */
public final class DepotMenu extends ChestMenu {
    private final DepotPageContainer view;
    private final DataSlot currentPage = DataSlot.standalone();
    private final DataSlot pageCount = DataSlot.standalone();

    public DepotMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(DepotPageContainer.PAGE_SIZE));
    }

    public DepotMenu(int id, Inventory inventory, Container storage) {
        this(id, inventory, new DepotPageContainer(storage));
    }

    private DepotMenu(int id, Inventory inventory, DepotPageContainer view) {
        super(Sinek.DEPOT_MENU, id, inventory, view, 6);
        this.view = view;
        currentPage.set(0);
        pageCount.set(view.pages());
        addDataSlot(currentPage);
        addDataSlot(pageCount);
    }

    public int page() { return currentPage.get(); }
    public int pages() { return pageCount.get(); }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player) || (button != 0 && button != 1)) return false;
        int next = view.page() + (button == 0 ? -1 : 1);
        if (next < 0 || next >= view.pages()) return false;
        resetQuickCraft();
        view.page(next);
        currentPage.set(next);
        broadcastFullState();
        return true;
    }
}
