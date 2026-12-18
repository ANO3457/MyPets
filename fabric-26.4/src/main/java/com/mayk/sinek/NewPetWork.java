package com.mayk.sinek;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** Server-only work loops for the three new professions. */
public final class NewPetWork {
    private static final WeakHashMap<PetEntity, CareTask> CARE_TASKS = new WeakHashMap<>();
    private static final List<String> CARE_SPECIES = List.of("cow", "sheep", "pig", "chicken");
    private static final WeakHashMap<PetEntity, Integer> CARE_SLAUGHTER_LEFT = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Long> NEXT_SLAUGHTER = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, BlockPos> COURIER_SOURCE = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, BlockPos> FOOD_DELIVERY = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Long> FOOD_CHECK_AT = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Integer> CHEST_DELAY = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, BlockPos> OPENED_CHESTS = new WeakHashMap<>();

    private static final class CareTask {
        final List<UUID> animals;
        final String species;
        final int foodSlot;
        int pair;
        boolean fed, firstFed;
        CareTask(List<Animal> animals, String species, int foodSlot) {
            this.animals = animals.stream().map(Animal::getUUID).toList();
            this.species = species; this.foodSlot = foodSlot;
        }
        UUID first() { return animals.get(pair*2); }
        UUID second() { return animals.get(pair*2+1); }
        String species() { return species; }
        int foodSlot() { return foodSlot; }
        int foodNeeded() { return animals.size()-pair*2; }
        boolean advance() { firstFed=false;return ++pair*2>=animals.size(); }
    }
    private NewPetWork() { }

    static List<BlockPos> chunkTargets(PetEntity pet) {
        var targets = new java.util.ArrayList<BlockPos>();
        if (COURIER_SOURCE.get(pet) != null) targets.add(COURIER_SOURCE.get(pet));
        if (FOOD_DELIVERY.get(pet) != null) targets.add(FOOD_DELIVERY.get(pet));
        return targets;
    }

    public static void tick(PetEntity pet, ServerLevel level) {
        if (pet.kind().requiresWorkArea() && pet.areaVolume() == 0) {
            pet.status("Alan seçilmedi");
            return;
        }
        if (pet.chestPos() == null) {
            pet.status(pet.kind() == PetKind.COURIER ? "Ana depo seçilmedi" : "Sandık seçilmedi");
            return;
        }
        Container output = pet.chest();
        if (output == null) { pet.status("Sandık yüklü değil"); return; }
        switch (pet.kind()) {
            case CARETAKER -> caretaker(pet, level, output);
            case ALCHEMIST -> alchemist(pet, level, output);
            case COURIER -> courier(pet, level, output);
            default -> { }
        }
    }

    public static void cancel(PetEntity pet) {
        PetFlightPath.clear(pet);
        CARE_TASKS.remove(pet);
        CaretakerEggs.clear(pet);
        CARE_SLAUGHTER_LEFT.remove(pet);
        NEXT_SLAUGHTER.remove(pet);
        COURIER_SOURCE.remove(pet);
        FOOD_DELIVERY.remove(pet);
        FOOD_CHECK_AT.remove(pet);
        CHEST_DELAY.remove(pet);
        BlockPos opened = OPENED_CHESTS.remove(pet);
        if (opened != null && pet.level() instanceof ServerLevel level && level.hasChunkAt(opened))
            close(level, opened);
    }

    private static boolean approach(PetEntity pet, BlockPos pos, String status) {
        if (pet.level() instanceof ServerLevel level && PetFlightPath.chestReachableAt(pet,level,pet.position(),pos,9)) {PetFlightPath.clear(pet);return true;}
        pet.status(status);
        if(pet.level() instanceof ServerLevel level) PetFlightPath.approach(pet,level,pos);
        else pet.getNavigation().moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, pet.flightSpeed());
        return false;
    }

    private static void open(ServerLevel level, BlockPos pos) {
        WorkChestBlock.setPetOpen(level, pos, true);
        boolean basket = level.getBlockState(pos).getBlock() instanceof WorkChestBlock block && block.role() == ChestRole.FOOD;
        level.playSound(null, pos, basket ? SoundEvents.WOOL.hitSound().orElseThrow().value() : SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, basket ? 0.25F : 0.5F, 1F);
    }
    private static void close(ServerLevel level, BlockPos pos) {
        WorkChestBlock.setPetOpen(level, pos, false);
        if (!(level.getBlockState(pos).getBlock() instanceof WorkChestBlock block) || block.role() != ChestRole.FOOD)
            level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1F);
    }
    static void closeTransferChest(PetEntity pet, ServerLevel level) {
        BlockPos opened=OPENED_CHESTS.remove(pet);
        CHEST_DELAY.remove(pet);
        if(opened!=null && level.hasChunkAt(opened)) close(level,opened);
    }

    private static boolean canDepositCargo(PetEntity pet, Container target, boolean animalProducts) {
        for(int i=0;i<pet.inventory().getContainerSize();i++) {
            var stack=pet.inventory().getItem(i);
            if(!stack.isEmpty() && (!animalProducts || !PetMastery.breedingSupply(stack)) && canInsert(target,stack)) return true;
        }
        return false;
    }
    private static boolean approachDeposit(PetEntity pet,ServerLevel level,BlockPos pos,String status) {
        if(PetFlightPath.readyToDeposit(pet,level,pos))return true;
        pet.status(status);PetFlightPath.approachDeposit(pet,level,pos);return false;
    }

    private static boolean chestPause(PetEntity pet, ServerLevel level, BlockPos pos) {
        BlockPos previous = OPENED_CHESTS.get(pet);
        if (previous != null && !previous.equals(pos)) {
            close(level, previous);
            OPENED_CHESTS.remove(pet);
            CHEST_DELAY.remove(pet);
        }
        int delay = CHEST_DELAY.getOrDefault(pet, 0);
        if (delay == 0) {
            open(level, pos);
            CHEST_DELAY.put(pet, 2);
            OPENED_CHESTS.put(pet, pos.immutable());
            return true;
        }
        CHEST_DELAY.remove(pet);
        OPENED_CHESTS.remove(pet);
        close(level, pos);
        return false;
    }

    private static void caretaker(PetEntity pet, ServerLevel level, Container chest) {
        CaretakerEggs.nearby(pet,level);
        if(!pet.slaughter() || pet.workLevel()<1) CARE_SLAUGHTER_LEFT.remove(pet);
        boolean products=false,otherProducts=false;
        for(int i=0;i<pet.inventory().getContainerSize();i++)
            if(!pet.inventory().getItem(i).isEmpty() && !PetMastery.breedingSupply(pet.inventory().getItem(i))) {
                products=true;if(!pet.inventory().getItem(i).is(Items.EGG)) otherProducts=true;
            }
        AABB area = pet.workAreaBox();
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, area, animal ->
            animal.isAlive() && (animal instanceof Cow || animal instanceof Sheep || animal instanceof Pig || animal instanceof Chicken)
            && pet.inArea(animal.blockPosition()));
        // Continue the same trip before returning with its accumulated products.
        if(CARE_SLAUGHTER_LEFT.containsKey(pet) && caretakerSlaughter(pet,level,animals)) return;
        if(products && !otherProducts && !CARE_TASKS.containsKey(pet) && caretakerSlaughter(pet,level,animals)) return;
        if(CaretakerEggs.active(pet) && CaretakerEggs.tour(pet,level)) return;
        if(products && !CARE_TASKS.containsKey(pet)) {
            if(!canDepositCargo(pet,chest,true)) {
                PetWork.waitForStorage(pet,level,"Ürün sandığı dolu; yer açılmasını bekliyor");return;
            }
            if(!approachDeposit(pet,level,pet.chestPos(),"Hayvan ürünlerini sandığına götürüyor")) return;
            if(chestPause(pet,level,pet.chestPos())) {pet.status("Ürün sandığını açıyor");return;}
            for(int i=0;i<pet.inventory().getContainerSize();i++) {
                var stack=pet.inventory().getItem(i);
                if(!stack.isEmpty() && !PetMastery.breedingSupply(stack)) pet.inventory().setItem(i,insert(chest,stack));
            }
            pet.status("Hayvan ürünlerini sandığına bıraktı");return;
        }
        CareTask task = CARE_TASKS.get(pet);
        if(task==null && CaretakerEggs.tour(pet,level)) return;
        if (task == null) {
            int bestCount = Integer.MAX_VALUE, bestLimit = 1;
            for (int offset=0;offset<CARE_SPECIES.size();offset++) {
                String species=CARE_SPECIES.get(Math.floorMod(pet.workCursor()+offset,CARE_SPECIES.size()));
                List<Animal> group = animals.stream().filter(a -> species(a).equals(species)).toList();
                int limit=caretakerBreedingLimit(pet,species);
                if (group.size() >= limit) continue;
                // Compare population/target exactly. Distance chooses adults within
                // one species, never which species receives the shared food stock.
                if(task!=null && group.size()*bestLimit>=bestCount*limit) continue;
                List<Animal> ready = group.stream().filter(a -> a.getAge() == 0 && a.canFallInLove()).toList();
                if (ready.size() < 2) continue;
                int foodSlot = -2;
                for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
                    ItemStack stack = pet.inventory().getItem(i);
                    if (stack.getCount() >= 2 && ready.get(0).isFood(stack)
                        && ready.get(1).isFood(stack)) { foodSlot = -1; break; }
                }
                if (foodSlot == -2) for (int i = 0; i < chest.getContainerSize(); i++) {
                    ItemStack stack = chest.getItem(i);
                    if (stack.getCount() >= 2 && ready.get(0).isFood(stack)
                        && ready.get(1).isFood(stack)) { foodSlot = i; break; }
                }
                if (foodSlot >= -1) {
                    ItemStack available=foodSlot>=0?chest.getItem(foodSlot):ItemStack.EMPTY;
                    if(foodSlot==-1) for(int i=0;i<pet.inventory().getContainerSize();i++) {
                        var stack=pet.inventory().getItem(i);
                        if(stack.getCount()>=2 && ready.get(0).isFood(stack) && ready.get(1).isFood(stack)) {available=stack;break;}
                    }
                    final ItemStack chosenFood=available;
                    var compatible=ready.stream().filter(a->a.isFood(chosenFood))
                        .sorted(Comparator.comparingDouble(pet::distanceToSqr)).toList();
                    int pairs=Math.min(2,Math.min(compatible.size()/2,Math.min(available.getCount()/2,
                        caretakerBreedingLimit(pet,species)-group.size())));
                    if(pairs<=0) continue;
                    task = new CareTask(compatible.subList(0,pairs*2), species, foodSlot);
                    task.fed = foodSlot == -1;
                    bestCount=group.size();bestLimit=limit;
                }
            }
            if(task!=null) CARE_TASKS.put(pet,task);
        }
        if (task == null) {
            if(caretakerSlaughter(pet,level,animals)) return;
            pet.status("Uygun hayvan çifti veya yiyecek bekliyor"); return;
        }
        CareTask selected = task;
        Animal first = animals.stream().filter(a -> a.getUUID().equals(selected.first())).findFirst().orElse(null);
        Animal second = animals.stream().filter(a -> a.getUUID().equals(selected.second())).findFirst().orElse(null);
        if (first == null || second == null || first.getAge()!=0 || second.getAge()!=0
            || (task.firstFed?!first.isInLove():!first.canFallInLove()) || !second.canFallInLove()
            || animals.stream().filter(a -> species(a).equals(selected.species())).count() >= caretakerBreedingLimit(pet,selected.species())) {
            if(task.advance()) CARE_TASKS.remove(pet);
            return;
        }
        if (!task.fed) {
            if (!approach(pet, pet.chestPos(), "Hayvan yemini almaya gidiyor")) return;
            ItemStack food = chest.getItem(task.foodSlot());
            int needed=task.foodNeeded();
            if (food.getCount() < needed || !first.isFood(food)) { CARE_TASKS.remove(pet); return; }
            if (chestPause(pet, level, pet.chestPos())) { pet.status("Yem sandığını açıyor"); return; }
            ItemStack carrying = food.copy();
            carrying.setCount(needed);
            if(!pet.inventory().canAddItem(carrying)) {pet.status("Yem taşımak için yer yok");CARE_TASKS.remove(pet);return;}
            int taken = needed - pet.inventory().addItem(carrying).getCount();
            if (taken > 0) food.shrink(taken);
            chest.setChanged();
            if (taken < needed) {
                pet.status("Yem taşımak için yer yok"); CARE_TASKS.remove(pet); return;
            }
            task.fed = true;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(pet.getOwnerUUID());
        if(!task.firstFed) {
            if(!approach(pet,first.blockPosition(),"Toplu çiftleştirme: ilk hayvana yem götürüyor")) return;
            if(!feedAnimal(pet,first,owner)) {CARE_TASKS.remove(pet);return;}
            task.firstFed=true;
        }
        if(!approach(pet,second.blockPosition(),"Toplu çiftleştirme: diğer hayvana yem götürüyor")) return;
        if(!feedAnimal(pet,second,owner)) {CARE_TASKS.remove(pet);return;}
        pet.swing(InteractionHand.MAIN_HAND);
        first.spawnChildFromBreeding(level, second);
        pet.rewardWork("breeding_" + task.species(), 12);
        pet.status("Toplu çiftleştirme: yeni yavru doğdu");
        if(task.advance()) {
            CARE_TASKS.remove(pet);
            // Rotate equal-priority species after a finished batch. A shared
            // wheat slot must not repeatedly favor the first species in the list.
            pet.workCursor((CARE_SPECIES.indexOf(task.species())+1)%CARE_SPECIES.size());
        }
    }

    private static boolean feedAnimal(PetEntity pet,Animal animal,ServerPlayer owner) {
        for(int i=0;i<pet.inventory().getContainerSize();i++) {
            var food=pet.inventory().getItem(i);
            if(!food.isEmpty() && animal.isFood(food)) {
                food.shrink(1);pet.inventory().setChanged();animal.setInLove(owner);return true;
            }
        }
        return false;
    }

    private static String species(Animal animal) {
        if (animal instanceof Cow) return "cow";
        if (animal instanceof Sheep) return "sheep";
        if (animal instanceof Pig) return "pig";
        return "chicken";
    }

    private static int caretakerBreedingLimit(PetEntity pet,String species) {
        int limit=pet.animalLimit(species);
        return limit<=0 ? 0 : pet.slaughter() && pet.speciesSlaughter(species) && pet.workLevel()>=1 ? Math.max(2,limit)+2 : limit;
    }

    private static boolean caretakerSlaughter(PetEntity pet,ServerLevel level,List<Animal> animals) {
        if(!pet.slaughter() || pet.workLevel()<1) {CARE_SLAUGHTER_LEFT.remove(pet);return false;}
        for(String species:List.of("cow","sheep","pig","chicken")) {
            if(pet.animalLimit(species)<=0 || !pet.speciesSlaughter(species)) continue;
            var group=animals.stream().filter(a->a.isAlive() && species(a).equals(species)).toList();
            if(group.size()<=Math.max(2,pet.animalLimit(species))) continue;
            long adults=group.stream().filter(a->!a.isBaby()).count();
            if(adults<=2) continue;
            var victim=group.stream().filter(a->!a.isBaby() && !a.hasCustomName() && !a.isLeashed() && !a.isInLove()
                && !(a instanceof net.minecraft.world.entity.TamableAnimal tame && tame.isTame()))
                .min(Comparator.comparingDouble(pet::distanceToSqr)).orElse(null);
            if(victim==null) continue;
            if(level.getGameTime()<NEXT_SLAUGHTER.getOrDefault(pet,0L)) return CARE_SLAUGHTER_LEFT.containsKey(pet);
            CARE_SLAUGHTER_LEFT.putIfAbsent(pet,4);
            if(!approach(pet,victim.blockPosition(),"Ustalık: sınırı aşan hayvana yaklaşıyor")) return true;
            AABB drops=victim.getBoundingBox().inflate(2);
            var old=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,drops).stream()
                .map(net.minecraft.world.entity.Entity::getUUID).collect(java.util.stream.Collectors.toSet());
            ItemStack held=pet.getMainHandItem();
            int fire=victim.getRemainingFireTicks();
            pet.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,PetMastery.caretakerTool(pet.workLevel(),pet.cookMeat(),pet.useLooting(),level));
            boolean cooked=pet.cookMeat() && pet.workLevel()>=3;
            boolean killed;
            try {
                if(cooked) victim.igniteForSeconds(2);
                killed=victim.hurtServer((net.minecraft.server.level.ServerLevel)victim.level(),pet.damageSources().mobAttack(pet),1000) && !victim.isAlive();
            } finally {
                pet.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,held);
                if(victim.isAlive()) victim.setRemainingFireTicks(fire);
            }
            NEXT_SLAUGHTER.put(pet,level.getGameTime()+40);
            if(!killed) {CARE_SLAUGHTER_LEFT.remove(pet);pet.status("Hayvana zarar verilemedi; diğer işleri sürdürüyor");return true;}
            for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,drops,e->!old.contains(e.getUUID()))) {
                ItemStack left=pet.inventory().addItem(item.getItem().copy());
                if(left.isEmpty()) item.discard();else item.setItem(left);
            }
            pet.swing(InteractionHand.MAIN_HAND);
            int left=CARE_SLAUGHTER_LEFT.get(pet)-1;
            if(left<=0) CARE_SLAUGHTER_LEFT.remove(pet);else CARE_SLAUGHTER_LEFT.put(pet,left);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,victim.getX(),victim.getY()+.5,victim.getZ(),1,0,0,0,0);
            pet.rewardWork("animal_products",4);pet.status(cooked?"Ustalık: pişmiş eti ve ürünleri topladı":"Ustalık: hayvan ürünlerini topladı");return true;
        }
        CARE_SLAUGHTER_LEFT.remove(pet);return false;
    }

    private static void alchemist(PetEntity pet, ServerLevel level, Container output) {
        if (level.getGameTime() < pet.alchemyNextTick()) return;
        Container cargo = pet.inventory();
        int ingredient = AlchemyBatch.ingredientSlot(cargo);
        boolean finished = ingredient < 0 && pet.alchemyPoints() < AlchemyBatch.BOTTLE_COST;
        if (AlchemyBatch.hasOutput(cargo) && (finished || AlchemyBatch.outputFull(cargo))) {
            if (!canInsert(output, new ItemStack(Items.EXPERIENCE_BOTTLE))) { PetWork.waitForStorage(pet,level,"XP çıktı sandığı dolu; yer açılmasını bekliyor"); return; }
            if (!approachDeposit(pet,level,pet.chestPos(),"XP şişelerini topluca taşıyor")) return;
            if (chestPause(pet, level, pet.chestPos())) { pet.status("Çıktı sandığını açıyor"); return; }
            for (int i = 9; i < 18; i++) if (!cargo.getItem(i).isEmpty())
                cargo.setItem(i, insert(output, cargo.getItem(i)));
            pet.status(AlchemyBatch.hasOutput(cargo) ? "XP çıktı sandığı dolu" : "XP şişelerini topluca bıraktı");
            return;
        }
        if (!canInsert(output, new ItemStack(Items.EXPERIENCE_BOTTLE))) { PetWork.waitForStorage(pet,level,"XP çıktı sandığı dolu; yer açılmasını bekliyor"); return; }
        if (pet.alchemyPoints() >= AlchemyBatch.BOTTLE_COST || ingredient >= 0) {
            long now = level.getGameTime();
            long next = Math.max(now - pet.workInterval(), Math.min(now,pet.alchemyNextTick()));
            for (int step=0; step<8 && next<=now; step++) {
                if (pet.alchemyPoints()>=AlchemyBatch.BOTTLE_COST) {
                    if (!AlchemyBatch.storeBottle(cargo)) { pet.status("Üretilen şişeler için yer bekliyor"); return; }
                    pet.alchemyPoints(pet.alchemyPoints()-AlchemyBatch.BOTTLE_COST); pet.rewardWork("xp_bottle",12);
                    next += WorkMotivation.bottleTicks(pet.workLevel());
                    pet.status("XP şişesini çantasında üretti");
                } else {
                    int slot=AlchemyBatch.ingredientSlot(cargo);
                    if (slot<0) break;
                    ItemStack stack=cargo.getItem(slot); int earned=ingredientHalfUnits(stack,pet.workLevel());
                    stack.shrink(1); cargo.setChanged(); pet.addAlchemyHalfUnits(earned);
                    next += WorkMotivation.ingredientTicks(pet.workLevel());
                    pet.status("Çantasındaki malzemeleri hızlı işliyor: "+pet.alchemyPoints()+(pet.alchemyHalfRemainder()==1?",5":"")+"/"+AlchemyBatch.BOTTLE_COST);
                }
            }
            pet.alchemyNextTick(next);
            return;
        }
        if (pet.ingredientPos() == null) { pet.status("Simya malzeme sandığı seçilmedi"); return; }
        Container input = pet.ingredientChest();
        if (input == null) { pet.status("Malzeme sandığı yüklü değil"); return; }
        if (input.isEmpty()) { pet.status("Malzeme bekliyor"); return; }
        if (!approach(pet, pet.ingredientPos(), "Simya malzemesine gidiyor")) return;
        if (chestPause(pet, level, pet.ingredientPos())) { pet.status("Malzeme sandığını açıyor"); return; }
        int taken = AlchemyBatch.takeRow(input, cargo);
        pet.alchemyNextTick(level.getGameTime());
        pet.status("Bir satır malzeme aldı: " + taken + " eşya");
    }

    static int ingredientHalfUnits(ItemStack stack,int level) {
        // Crafted netherite receives its own value; scraps retain the ingredient value.
        if(stack.is(Items.NETHERITE_INGOT)) return 640; // 320 points: two bottles.
        if(stack.is(Items.NETHERITE_SCRAP)) return 60; // 30 points: four scraps contribute 120.
        return PetMastery.alchemyHalfUnits(points(stack),level);
    }

    private static int points(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (id.contains("diamond") || id.contains("netherite")) return 64;
        if (id.contains("gold")) return 24;
        if (id.contains("iron") || id.contains("emerald")) return 16;
        if (id.contains("log") || id.contains("wood")) return 4;
        int plant=AlchemyPlants.basePoints(stack);
        if(plant>0) return plant;
        return 1;
    }

    private static void courier(PetEntity pet, ServerLevel level, Container depot) {
        PetRosterData roster = PetRosterData.get(level.getServer());
        if (courierFood(pet, level, depot, roster)) return;
        if (hasCargo(pet)) {
            if(!canDepositCargo(pet,depot,false)) {
                PetWork.waitForStorage(pet,level,"Ana depo dolu; yer açılmasını bekliyor");return;
            }
            if (!approachDeposit(pet,level,pet.chestPos(),"Ana depoya taşıyor")) return;
            if (chestPause(pet, level, pet.chestPos())) { pet.status("Ana depoyu açıyor"); return; }
            for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
                ItemStack cargo = pet.inventory().getItem(i);
                if (!cargo.isEmpty()) pet.inventory().setItem(i, insert(depot, cargo));
            }
            if (hasCargo(pet)) pet.status("Ana depo dolu");
            else { pet.rewardWork("delivery", 10); pet.status("Teslimat tamamlandı"); }
            return;
        }
        BlockPos target = COURIER_SOURCE.get(pet);
        CourierSourceAccess source = target == null || !CourierRange.contains(pet,target) ? null : CourierSourceAccess.at(level, target);
        BlockPos remembered = target;
        CourierSource selected = roster.inventorySources(pet.getUUID(), level).stream().filter(entry -> entry.contains(remembered == null ? Long.MIN_VALUE : remembered.asLong())).findFirst().orElse(null);
        if (source == null || !roster.selectedSource(pet.getUUID(), selected) || !shouldCollect(source, target, pet)) {
            target = null;
            for (CourierSource entry : roster.inventorySources(pet.getUUID(), level)) {
                if (ChestLifecycle.sameChest(level, entry.pos(), pet.chestPos())
                    || !CourierRange.contains(pet,entry.pos()) || entry.partner()!=null && !CourierRange.contains(pet,entry.partner())
                    || !roster.selectedSource(pet.getUUID(), entry)
                    || !level.hasChunkAt(entry.pos())) continue;
                CourierSourceAccess candidate = CourierSourceAccess.at(level, entry.pos());
                if (candidate != null && shouldCollect(candidate, entry.pos(), pet)) {
                    target = entry.pos();
                    source = candidate;
                    break;
                }
            }
            if (target == null) {
                pet.status("Seçili sandıklarda taşınacak eşya bekliyor");
                COURIER_SOURCE.remove(pet);
                return;
            }
            COURIER_SOURCE.put(pet, target);
        }
        if (!approach(pet, target, "Seçilen kaynak sandığına gidiyor")) return;
        if (chestPause(pet, level, target)) { pet.status("Kaynak sandığından eşya alıyor"); return; }
        ChestRegistry.Entry entry = ChestRegistry.get(level.getServer()).at(level, target);
        int remaining = PetMastery.courierCapacity(pet.workLevel());
        var shipment=new net.minecraft.world.SimpleContainer(remaining/64);
        for (int i = 0; i < source.size() && remaining > 0; i++) {
            ItemStack stack = source.item(i);
            if (stack.isEmpty() || entry != null && reserved(entry.role(), stack)) continue;
            int take = Math.max(0,stack.getCount()-pet.courierReserve(target.asLong()));
            if (take <= 0) continue;
            remaining -= source.move(i, shipment, Math.min(take, remaining));
        }
        for(int i=0;i<shipment.getContainerSize();i++) pet.inventory().setItem(i,shipment.getItem(i));
        pet.status(hasCargo(pet) ? "Eşyaları ana depoya götürüyor" : "Taşınacak eşya yok");
    }

    private static boolean courierFood(PetEntity pet, ServerLevel level, Container depot, PetRosterData roster) {
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        BlockPos destination = FOOD_DELIVERY.get(pet);
        if (destination != null) {
            ChestRegistry.Entry basketRole = registry.at(level, destination);
            Container basket = level.hasChunkAt(destination) ? WorkChestAccess.at(level, destination) : null;
            if (basketRole == null || basketRole.role() != ChestRole.FOOD
                || !CourierRange.contains(pet,destination)
                || !roster.courierBasketSelected(pet.getUUID(), destination.asLong()) || basket == null
                || !CourierFood.acceptsFood(basket, pet.inventory())) {
                FOOD_DELIVERY.remove(pet); // Return any remaining food to the real depot instead of losing it.
                return false;
            }
            if (!approachDeposit(pet,level,destination,"Yemek sepetine yiyecek taşıyor")) return true;
            if (chestPause(pet, level, destination)) { pet.status("Yemeği sepete bırakıyor"); return true; }
            int moved = CourierFood.move(pet.inventory(), basket, PetMastery.courierCapacity(pet.workLevel()));
            FOOD_DELIVERY.remove(pet);
            FOOD_CHECK_AT.remove(pet); // Keep stocking selected baskets while food and actual space remain.
            if (moved > 0) { pet.rewardWork("food_delivery", 10); pet.status("Yemek sepetine " + moved + " yiyecek bıraktı"); }
            return true;
        }
        if (hasCargo(pet) || level.getGameTime() < FOOD_CHECK_AT.getOrDefault(pet, 0L)) return false;
        ChestRegistry.Entry chosen = registry.foodBaskets(level.dimension().identifier().toString()).stream()
            .filter(entry -> roster.courierBasketSelected(pet.getUUID(), entry.pos().asLong()) && level.hasChunkAt(entry.pos()))
            .filter(entry -> CourierRange.contains(pet,entry.pos()))
            .filter(entry -> { Container basket = WorkChestAccess.at(level, entry.pos()); return basket != null && CourierFood.acceptsFood(basket, depot); })
            .min(Comparator.comparingInt(entry -> CourierFood.count(WorkChestAccess.at(level, entry.pos())))).orElse(null);
        if (chosen == null) { FOOD_CHECK_AT.put(pet, level.getGameTime() + 100L); return false; }
        if (!approach(pet, pet.chestPos(), "Yemek almak için ana depoya gidiyor")) return true;
        if (chestPause(pet, level, pet.chestPos())) { pet.status("Depodan yiyecek alıyor"); return true; }
        Container basket = WorkChestAccess.at(level, chosen.pos());
        int moved = CourierFood.takeShipment(depot, pet.inventory(), basket, PetMastery.courierCapacity(pet.workLevel()));
        if (moved > 0) FOOD_DELIVERY.put(pet, chosen.pos());
        else FOOD_CHECK_AT.put(pet, level.getGameTime() + 100L);
        return moved > 0;
    }

    private static boolean reserved(ChestRole role, ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return role == ChestRole.FARMER && (stack.is(Items.BONE_MEAL) || id.contains("seeds"))
            || role == ChestRole.WOODCUTTER && WoodReplanting.plant(stack)!=null
            || role == ChestRole.CARETAKER && PetMastery.breedingSupply(stack);
    }
    private static boolean shouldCollect(CourierSourceAccess source, BlockPos pos, PetEntity pet) {
        if (pos == null) return false;
        ChestRegistry.Entry entry = ChestRegistry.get(((ServerLevel) pet.level()).getServer())
            .at((ServerLevel) pet.level(), pos);
        for (int i = 0; i < source.size(); i++) {
            ItemStack stack = source.item(i);
            if (stack.isEmpty() || entry != null && reserved(entry.role(), stack)
                || PetJobRules.courierTransferCount(stack.getCount(), pet.courierReserve(pos.asLong())) == 0) continue;
            return true;
        }
        return false;
    }
    private static boolean hasCargo(PetEntity pet) {
        return !pet.inventory().isEmpty();
    }
    private static boolean canInsert(Container target, ItemStack item) {
        for (int i = 0; i < target.getContainerSize(); i++) {
            ItemStack current = target.getItem(i);
            if (current.isEmpty() || (ItemStack.isSameItemSameComponents(current, item)
                && current.getCount() < current.getMaxStackSize())) return true;
        }
        return false;
    }
    private static ItemStack insert(Container target, ItemStack input) {
        ItemStack left = input.copy();
        for (int i = 0; i < target.getContainerSize() && !left.isEmpty(); i++) {
            ItemStack current = target.getItem(i);
            if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, left)) {
                int n = Math.min(left.getCount(), current.getMaxStackSize() - current.getCount());
                if (n > 0) { current.grow(n); left.shrink(n); target.setChanged(); }
            }
        }
        for (int i = 0; i < target.getContainerSize() && !left.isEmpty(); i++) {
            if (target.getItem(i).isEmpty()) {
                int n = Math.min(left.getCount(), left.getMaxStackSize());
                ItemStack placed = left.copy(); placed.setCount(n);
                target.setItem(i, placed);
                left.shrink(n);
            }
        }
        return left;
    }
}
