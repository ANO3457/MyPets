package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.ChestType;

/** A normal single chest beside a job chest inherits its temporary role, owner and tier. */
final class ChestExpansion {
    private static boolean joining;
    private ChestExpansion() { }
    static void tick(ServerLevel level,BlockPos pos) {
        if(joining || ChestLifecycle.converting())return;
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof WorkChestBlock block) || block.role()==ChestRole.FOOD
            || state.getValue(WorkChestBlock.TYPE)!=ChestType.SINGLE) return;
        var registry=ChestRegistry.get(level.getServer());var owner=registry.at(level,pos);
        if(owner==null || !(level.getBlockEntity(pos) instanceof WorkChestBlockEntity original))return;
        var facing=state.getValue(WorkChestBlock.FACING);BlockPos normal=null;Direction side=null;
        for(var direction:new Direction[]{facing.getClockWise(),facing.getCounterClockWise()}) {
            var candidate=pos.relative(direction);
            if(!level.hasChunkAt(candidate))return;
            var adjacent=level.getBlockState(candidate);
            if(!adjacent.is(Blocks.CHEST) || adjacent.getValue(WorkChestBlock.TYPE)!=ChestType.SINGLE
                || adjacent.getValue(WorkChestBlock.FACING)!=facing || registry.at(level,candidate)!=null)continue;
            if(normal!=null)return; // Ambiguous row of three stays separate.
            normal=candidate;side=direction;
        }
        if(normal==null)return;
        joining=true;
        try {
            var normalInventory=(net.minecraft.world.Container)level.getBlockEntity(normal);
            for(var player:level.players()) if(player.containerMenu.slots.stream().anyMatch(slot->
                slot.container==original || slot.container==normalInventory
                || slot.container instanceof net.minecraft.world.CompoundContainer pair && (pair.contains(original) || pair.contains(normalInventory))
                || slot.container instanceof DepotPageContainer page && (page.uses(original) || page.uses(normalInventory))))player.closeContainer();
            if(!WorkChestAccess.mark(level,normal,owner.owner(),owner.role()))return;
            if(level.getBlockEntity(normal) instanceof WorkChestBlockEntity second) {second.upgradeTier(original.tier());second.stoneGenerator(original.stoneGenerator());}
            var type=side==facing.getClockWise()?ChestType.LEFT:ChestType.RIGHT;
            level.setBlock(pos,state.setValue(WorkChestBlock.TYPE,type),2);
            level.setBlock(normal,level.getBlockState(normal).setValue(WorkChestBlock.TYPE,type.getOpposite()),2);
            registry.link(level,pos,normal);
            level.updateNeighborsAt(pos,block);level.updateNeighborsAt(normal,block);
        } finally {joining=false;}
    }
}
