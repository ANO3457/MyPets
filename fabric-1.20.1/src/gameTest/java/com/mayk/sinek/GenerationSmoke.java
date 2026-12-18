package com.mayk.sinek;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Opt-in normal terrain generation test; never included in the released mod. */
public final class GenerationSmoke implements ModInitializer {
    @Override public void onInitialize() {
        if(!Boolean.getBoolean("sinek.generation-smoke")) return;
        long started=System.nanoTime();
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            if(!(server.overworld().getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator))
                throw new AssertionError("Smoke test must generate normal terrain, not a flat game-test world");
            Sinek.LOGGER.info("GENERATION_SMOKE_READY: normal world and spawn region generated in {} ms",(System.nanoTime()-started)/1000000);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()==100) {
                Sinek.LOGGER.info("GENERATION_SMOKE_PASS: 100 normal server ticks completed");
                server.halt(false);
            }
        });
    }
}
