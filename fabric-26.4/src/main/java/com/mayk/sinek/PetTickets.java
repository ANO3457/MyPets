package com.mayk.sinek;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.TicketType;

/**
 * Chunk ticket types. Minecraft 26.x registers ticket types and no longer keys tickets by an object,
 * so the old per-pet keys are reference-counted in {@link PetWorkChunks}. Timeouts match the old ones.
 */
final class PetTickets {
    private static final int LOAD_AND_TICK = TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION;
    static final TicketType WORK = register("sinek_work", 100L);
    static final TicketType WORK_SETTING = register("sinek_work_setting", 200L);
    /** Same 5 tick lifetime as the removed vanilla POST_TELEPORT ticket. */
    static final TicketType POST_TELEPORT = register("sinek_post_teleport", 5L);

    private PetTickets() {}

    private static TicketType register(String name, long timeout) {
        return Registry.register(BuiltInRegistries.TICKET_TYPE, net.minecraft.resources.Identifier.fromNamespaceAndPath("pet", name), new TicketType(timeout, LOAD_AND_TICK));
    }

    static void init() {}
}
