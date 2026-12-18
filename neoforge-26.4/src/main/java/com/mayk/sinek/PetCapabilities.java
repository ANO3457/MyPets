package com.mayk.sinek;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

final class PetCapabilities {
    private PetCapabilities() {
    }

    static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Energy.BLOCK, EnergySystem.STATION_ENTITY,
            EnergyStationBlockEntity::energyStorage);
        event.registerBlockEntity(Capabilities.Energy.BLOCK, EnergySystem.CABLE_ENTITY,
            EnergyCableBlockEntity::energyStorage);
        event.registerBlockEntity(Capabilities.Item.BLOCK, EnergySystem.STATION_ENTITY,
            EnergyStationBlockEntity::itemStorage);
        event.registerBlockEntity(Capabilities.Item.BLOCK, Sinek.WORK_CHEST_ENTITY,
            WorkChestBlockEntity::itemStorage);
        event.registerBlockEntity(Capabilities.Item.BLOCK, Sinek.FRIDGE_ENTITY,
            FridgeBlockEntity::itemStorage);
    }
}
