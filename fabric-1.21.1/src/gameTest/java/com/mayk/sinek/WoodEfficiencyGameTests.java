package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

public class WoodEfficiencyGameTests implements FabricGameTest {
    private static PetEntity wood(GameTestHelper h,int tier) {
        var pet=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(h.getLevel());var tag=new CompoundTag();pet.addAdditionalSaveData(tag);
        tag.getCompound("Experience").putInt("WorkExperience",new int[]{0,80,250,600}[tier]);pet.readAdditionalSaveData(tag);return pet;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void vanillaAndBwgLogsMatchRealGroundedPlayerWithEfficiencyOneThreeFive(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,2,2));var player=h.makeMockServerPlayerInLevel();
        var blocks=new java.util.ArrayList<>(java.util.List.of(Blocks.OAK_LOG,Blocks.BIRCH_LOG,Blocks.CHERRY_LOG));
        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("biomeswevegone")) for(String id:new String[]{"aspen_log","cypress_log"}) {
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomeswevegone",id));h.assertTrue(block!=Blocks.AIR,"real BWG log registered");blocks.add(block);
        }
        for(var block:blocks) for(int tier=0;tier<4;tier++) {
            var axe=new ItemStack(Items.IRON_AXE);int efficiency=new int[]{0,1,3,5}[tier];if(efficiency>0)axe.enchant(GT.enchantment(level,Enchantments.EFFICIENCY),efficiency);
            player.getMainHandItem().forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND,(attribute,modifier)->{var instance=player.getAttribute(attribute);if(instance!=null)instance.removeModifier(modifier.id());});player.setItemInHand(InteractionHand.MAIN_HAND,axe);/* equipment attributes (Efficiency is an attribute since 1.21) are normally applied on the next entity tick */axe.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND,(attribute,modifier)->{var instance=player.getAttribute(attribute);if(instance!=null){instance.removeModifier(modifier.id());instance.addTransientModifier(modifier);}});player.setOnGround(true);var state=block.defaultBlockState();level.setBlock(pos,state,2);
            int nativeTicks=(int)Math.ceil(1D/state.getDestroyProgress(player,level,pos));
            h.assertTrue(PetMastery.woodCutTicks(tier,state,level,pos)==nativeTicks,"actual player equivalence: "+block+" tier="+tier+" native="+nativeTicks+" pet="+PetMastery.woodCutTicks(tier,state,level,pos)+" miningEfficiency="+player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MINING_EFFICIENCY)+" mode="+player.gameMode.getGameModeForPlayer()+" ground="+player.onGround());
            h.assertTrue(GT.enchantmentLevel(level,Enchantments.EFFICIENCY,PetMastery.woodTool(tier,level))==efficiency,"loot tool uses same Efficiency level");
        }
        h.assertTrue(PetMastery.woodCutTicks(0,Blocks.OAK_LOG.defaultBlockState(),level,pos)==10 && PetMastery.woodCutTicks(3,Blocks.OAK_LOG.defaultBlockState(),level,pos)==2,"normal/maximum oak cutting is 10/2 ticks");
        h.assertTrue(PetMastery.woodCutTicks(3,Blocks.BEDROCK.defaultBlockState(),level,pos)==Integer.MAX_VALUE,"unbreakable hardness cannot be bypassed");
        h.assertTrue(PetMastery.woodCutTicks(0,Blocks.TNT.defaultBlockState(),level,pos)==1,"zero hardness needs only one tick");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=30)
    public void realBreakTimersFinishAtVanillaDurationsWithoutDuplicateProgressCalls(GameTestHelper h) {
        var pets=new java.util.ArrayList<PetEntity>();var targets=new java.util.ArrayList<BlockPos>();boolean[] done=new boolean[4];
        for(int tier=0;tier<4;tier++) {
            var pos=h.absolutePos(new BlockPos(2,2,2)).east(16000+tier*4);h.getLevel().getChunk(pos);h.getLevel().setBlock(pos,Blocks.OAK_LOG.defaultBlockState(),2);
            var pet=wood(h,tier);pets.add(pet);targets.add(pos);h.assertTrue(!PetWork.woodCutProgress(pet,h.getLevel(),pos),"timer begins at zero elapsed ticks");
            h.assertTrue(!PetWork.woodCutProgress(pet,h.getLevel(),pos),"duplicate same-tick call cannot speed cutting up");
        }
        long start=h.getLevel().getGameTime();
        h.onEachTick(()-> {
            long elapsed=h.getLevel().getGameTime()-start;
            for(int tier=0;tier<4;tier++)if(!done[tier]) {
                boolean finished=PetWork.woodCutProgress(pets.get(tier),h.getLevel(),targets.get(tier));
                h.assertTrue(finished==(elapsed>=new int[]{10,8,4,2}[tier]),"native elapsed cutting tier="+tier+" ticks="+elapsed);done[tier]=finished;
            }
            if(elapsed>=10)h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=30)
    public void changingTreeTargetStartsItsOwnTimer(GameTestHelper h) {
        var first=h.absolutePos(new BlockPos(2,2,2));var second=first.east();var level=h.getLevel();
        level.setBlock(first,Blocks.OAK_LOG.defaultBlockState(),2);level.setBlock(second,Blocks.CHERRY_LOG.defaultBlockState(),2);var pet=wood(h,3);
        h.assertTrue(!PetWork.woodCutProgress(pet,level,first),"first log begins");
        h.runAfterDelay(2,()-> {
            h.assertTrue(!PetWork.woodCutProgress(pet,level,second),"new log cannot reuse previous log elapsed time");
            h.runAfterDelay(1,()->h.assertTrue(!PetWork.woodCutProgress(pet,level,second),"new log is unfinished after one tick"));
            h.runAfterDelay(2,()->{h.assertTrue(PetWork.woodCutProgress(pet,level,second),"new log finishes after its own two ticks");h.succeed();});
        });
    }
}
