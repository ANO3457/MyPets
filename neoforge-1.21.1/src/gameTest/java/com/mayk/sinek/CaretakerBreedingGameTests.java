package com.mayk.sinek;

import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Caretaker breeding: one chest visit takes food for four adult sheep, which form two pairs and two babies. */
@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class CaretakerBreedingGameTests {
    @GameTest(template="empty", timeoutTicks=100) public void fourFedSheepBreedTwoBabiesFromOneChestVisit(GameTestHelper h) {
        var level=h.getLevel();var home=h.absolutePos(new BlockPos(1,2,1));var pen=home.offset(5,0,3);
        PetEntity[] live={null};List<Animal> sheep=new ArrayList<>();
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home)) return;
                for(var p:BlockPos.betweenClosed(home.offset(-1,-1,-1),home.offset(6,-1,5))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(home.offset(-1,0,-1),home.offset(6,4,5))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var owner=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"caretaker-test"));
                level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.CARETAKER);
                var pet=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level);pet.tame(owner);
                pet.setNoAi(true);pet.setWorkEnabled(false);pet.setFollowing(false);pet.setChest(home);
                pet.setArea(home.offset(-1,0,-1),home.offset(6,4,5));move(pet,home);
                var saved=new CompoundTag();pet.addAdditionalSaveData(saved);saved.getCompound("Experience").putInt("WorkExperience",600);pet.readAdditionalSaveData(saved);
                level.addFreshEntity(pet);pet.animalLimit("sheep",6);
                for(int i=0;i<4;i++) {
                    var animal=net.minecraft.world.entity.EntityType.SHEEP.create(level);animal.setNoAi(true);animal.setPersistenceRequired();animal.setAge(0);
                    animal.setPos(pen.getX()+.5+(i%2)*.1,pen.getY(),pen.getZ()+.5+(i/2)*.05);level.addFreshEntity(animal);sheep.add(animal);
                }
                pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));live[0]=pet;return;
            }
            var pet=live[0];
            if(level.getEntitiesOfClass(Animal.class,box(pet),a->a.isAlive() && !(a instanceof PetEntity)).size()<4) return; // wait for the entity sections
            NewPetWork.tick(pet,level);NewPetWork.tick(pet,level);move(pet,pen);NewPetWork.tick(pet,level);NewPetWork.tick(pet,level);
            var group=level.getEntitiesOfClass(Animal.class,box(pet),a->a.isAlive() && !(a instanceof PetEntity));
            h.assertTrue(group.size()==6 && group.stream().filter(Animal::isBaby).count()==2,"four fed sheep form two pairs and two babies: animals="+group.size()+" babies="+group.stream().filter(Animal::isBaby).count()+" status="+pet.status());
            h.assertTrue(pet.inventory().isEmpty() && pet.chest().countItem(Items.WHEAT)==60,"exactly four wheat used from one chest visit: chest="+pet.chest().countItem(Items.WHEAT)+" carried="+pet.inventory().countItem(Items.WHEAT));
            NewPetWork.cancel(pet);pet.discard();group.forEach(Animal::discard);h.succeed();
        });
    }
    private static net.minecraft.world.phys.AABB box(PetEntity pet) {return net.minecraft.world.phys.AABB.encapsulatingFullBlocks(pet.cornerOne(),pet.cornerTwo()).inflate(1);}
    private static void move(PetEntity pet,BlockPos pos) {pet.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);}
}