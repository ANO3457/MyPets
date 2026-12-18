package com.mayk.sinek;

import net.minecraft.server.level.TicketType;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Chunk ticket types. Minecraft 26.x registers ticket types and no longer keys tickets by an object,
 * so the old per-pet keys are reference-counted in {@link PetWorkChunks}. Timeouts match the old ones.
 * NeoForge registries are frozen at class load, so the instances are created here and registered in RegisterEvent.
 */
final class PetTickets {
    private static final int LOAD_AND_TICK = TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION;
    static final TicketType WORK = new TicketType(100L, LOAD_AND_TICK);
    static final TicketType WORK_SETTING = new TicketType(200L, LOAD_AND_TICK);
    /** Same 5 tick lifetime as the removed vanilla POST_TELEPORT ticket. */
    static final TicketType POST_TELEPORT = new TicketType(5L, LOAD_AND_TICK);

    private PetTickets() {}

    static void register(RegisterEvent.RegisterHelper<TicketType> helper) {
        helper.register(Sinek.id("sinek_work"), WORK);
        helper.register(Sinek.id("sinek_work_setting"), WORK_SETTING);
        helper.register(Sinek.id("sinek_post_teleport"), POST_TELEPORT);
    }

    static void init() {}
}
