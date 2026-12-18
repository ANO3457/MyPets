package com.mayk.sinek;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.renderer.blockentity.ChestRenderer;

/** Runs without an open game, against the mapped Minecraft classes used by this build. */
public final class PetJobRegression {
    private static int checks;

    /** Under NeoForge's JUnit launch vanilla assets live in the game layer, not the test class loader. */
    private static java.io.InputStream vanillaResource(String resource) {
        for (ClassLoader loader : new ClassLoader[] {PetJobRegression.class.getClassLoader(), net.minecraft.server.Bootstrap.class.getClassLoader(),
            Thread.currentThread().getContextClassLoader()}) {
            var input = loader == null ? null : loader.getResourceAsStream(resource);
            if (input != null) return input;
        }
        return null;
    }

    /** Project-relative path; the loader's JUnit launch runs in its own working directory. */
    private static java.nio.file.Path project(String path) {
        String root = System.getProperty("mypets.projectDir");
        return root == null ? java.nio.file.Path.of(path) : java.nio.file.Path.of(root, path);
    }

    public static void main(String[] args) throws Exception {
        check(java.util.Arrays.equals(EnergyPetState.PRODUCTION, new int[] {40, 80, 160, 300, 600, 1000, 1300}),
            "energy production matches the seven release tiers");
        for (String species : new String[] {"cow", "pig", "sheep", "chicken"}) {
            check(PetJobRules.animalLimitCommand("+" + species), "increase " + species);
            check(PetJobRules.animalLimitCommand("-" + species), "decrease " + species);
        }
        for (String bad : new String[] {"", "+", "cow", "*pig", "+creeper"})
            check(!PetJobRules.animalLimitCommand(bad), "reject malformed caretaker command");
        check(PetJobRules.courierTransferCount(1, 0) == 1, "one item starts a courier trip");
        check(PetJobRules.courierTransferCount(42, 0) == 42, "partial log stack starts a trip");
        check(PetJobRules.courierTransferCount(16, 16) == 0, "reserve is retained");
        check(PetJobRules.courierTransferCount(17, 16) == 1, "only surplus is transferred");
        check(PetJobRules.courierTransferCount(0, 0) == 0, "empty chest stays idle");
        check(PetJobRules.minerAreaFits(512, 512), "512 by 512 surface selection is accepted");
        check(!PetJobRules.minerAreaFits(513, 1) && !PetJobRules.minerAreaFits(1, 513), "oversized selection rejected");
        for (int minutes : new int[] {2, 5, 10, 1440})
            check(PetJobRules.parseMiningMinutes(Integer.toString(minutes)) == minutes, "accept mining trip minutes " + minutes);
        for (String invalid : new String[] {"", "0", "-1", "1441", "1.5", "abc", "999999999999"})
            check(PetJobRules.parseMiningMinutes(invalid) == -1, "reject invalid duration " + invalid);
        check(PetJobRules.remainingMiningSeconds(2, 2400) == 0, "two-minute trip expires at its deadline");
        check(PetJobRules.remainingMiningSeconds(5, 2400) == 180, "five-minute trip continues after two minutes");
        check(PetJobRules.remainingMiningSeconds(10, 2400) == 480, "ten-minute trip uses custom duration");
        check(PetJobRules.remainingMiningSeconds(10, 12001) == 0, "overdue trip never reports negative time");

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // 26.x binds item default components on datapack load; do the same for this test JVM. NeoForge's dev-only
        // component check rejects the placeholder tag sets of this throwaway lookup, so it is paused for this call.
        boolean devChecks = net.minecraft.util.DevUtil.IS_RUNNING_IN_IDE;
        net.minecraft.util.DevUtil.IS_RUNNING_IN_IDE = false;
        try {
            net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(net.minecraft.data.registries.VanillaRegistries.createWorldLookup())
                .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        } finally {
            net.minecraft.util.DevUtil.IS_RUNNING_IN_IDE = devChecks;
        }
        // Standalone bootstrap freezes registries; NeoForge normally registers mod blocks before that.
        // Reopen only this isolated test JVM's block registry, register the test block, and freeze it again.
        var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        frozen.set(registry, false);
        var holders = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        holders.setAccessible(true);
        holders.set(registry, new java.util.IdentityHashMap<>());
        WorkChestBlock block = new WorkChestBlock(ChestRole.MINER, BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST).setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "miner_chest"))));
        net.minecraft.core.Registry.register(registry,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "miner_chest"), block);
        WorkChestBlock depot = new WorkChestBlock(ChestRole.COURIER, BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST).setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "depot"))));
        net.minecraft.core.Registry.register(registry,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "depot"), depot);
        WorkChestBlock basket = new WorkChestBlock(ChestRole.FOOD, BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST).setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "basket"))));
        net.minecraft.core.Registry.register(registry,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test", "basket"), basket);
        // 26.x freeze() refuses to run twice once tags are bound, so restore the frozen flags directly.
        holders.set(registry, null);
        frozen.set(registry, true);
        doubleChestStates(block);
        doubleChestRecords();
        depotStorage(block, depot);
        savedRouteDetours();
        alchemyBatches();
        concentratedExperienceRolls();
        miningSurvey();
        basketAndStaffModels(basket);
        petChestModels();
        rosterDurationPersistence();
        chestAssignmentPersistence();
        courierFoodTransfers();
        survivalChestLoot();
        motivationAndShortcuts();
        transportAndHungerRules();
        for (var layer : java.util.List.of(net.minecraft.client.model.object.chest.ChestModel.createSingleBodyLayer(),
                net.minecraft.client.model.object.chest.ChestModel.createDoubleBodyLeftLayer(), net.minecraft.client.model.object.chest.ChestModel.createDoubleBodyRightLayer())) {
            var model = layer.bakeRoot();
            check(model.hasChild("lid") && model.hasChild("lock") && model.hasChild("bottom"), "native animated chest parts exist");
        }
        check(MinerWork.materialKey(new ItemStack(Items.RAW_IRON)).equals("iron"), "ore preference maps to raw iron cargo");
        check(MinerWork.materialKey(new ItemStack(Items.COBBLESTONE)).equals("minecraft:cobblestone"), "tunnel filler has its own preference");
        playerTextIsTranslatable();
        System.out.println("Pet job regression checks passed: " + checks);
    }

    private static void transportAndHungerRules() {
        BlockPos chest=new BlockPos(0,60,0);
        check(CourierRange.contains(chest,new BlockPos(256,-60,256)),"courier square includes corner and ignores elevation");
        check(!CourierRange.contains(chest,new BlockPos(257,60,0)),"courier rejects x beyond depot boundary");
        check(!CourierRange.contains(chest,new BlockPos(0,60,-257)),"courier rejects negative z beyond depot boundary");
        check(!CourierRange.contains((BlockPos)null,chest),"courier requires assigned center");
        CompoundTag saved=new CompoundTag();saved.put("Chest",PetPositions.write(chest));
        check(!PetTransportRules.distant(saved,"a","a",chest.east(128)),"near pouch boundary preserves links");
        check(PetTransportRules.distant(saved,"a","a",chest.east(129)),"distant pouch resets links");
        check(PetTransportRules.distant(saved,"a","b",chest),"different dimension resets even matching coordinates");
        saved.put("CornerOne",PetPositions.write(chest));
        saved.put("CornerTwo",PetPositions.write(chest.east(500)));
        check(!PetTransportRules.distant(saved,"a","a",chest.east(500).above(200)),"large old area uses nearest boundary instead of chest distance");
        check(PetTransportRules.CAPACITY==4,"pouch capacity fixed to four");
        check(PetHunger.drainInterval(true,false)==240,"working hunger twelve seconds");
        check(PetHunger.drainInterval(true,true)==400,"travel hunger twenty seconds");
        check(PetHunger.drainInterval(false,false)==1200,"idle hunger sixty seconds");
        check(PetHunger.nutrition(new ItemStack(Items.CARROT))==12,"carrot nutrition");
        check(PetHunger.nutrition(new ItemStack(Items.APPLE))==16,"apple nutrition");
        check(PetHunger.nutrition(new ItemStack(Items.COOKED_BEEF))>0,"safe prepared foods supported");
        check(PetHunger.nutrition(new ItemStack(Items.POISONOUS_POTATO))==0,"poison excluded");
        check(PetHunger.nutrition(new ItemStack(Items.COBBLESTONE))==0,"nonfood excluded");
    }

    private static void savedRouteDetours() {
        java.util.function.ToIntFunction<BlockPos> terrain = pos -> {
            if (pos.getX() < 0 || pos.getX() > 6 || pos.getZ() != 0 || pos.getY() < 0 || pos.getY() > 2) return -1;
            if (pos.getX() >= 2 && pos.getX() <= 4 && pos.getY() < 2) return -1; // Lava plus safety clearance.
            return pos.getY() == 0 ? 1 : 5; // Detour has to dig the upper stone layer.
        };
        for (boolean backwards : new boolean[] {true, false}) {
            java.util.List<BlockPos> trail = new java.util.ArrayList<>();
            for (int x = 0; x <= 6; x++) trail.add(new BlockPos(x, 0, 0));
            BlockPos start = new BlockPos(backwards ? 5 : 1, 0, 0);
            int targetIndex = backwards ? 1 : 5, cursor = backwards ? 4 : 2;
            var route = MinerRoutePlanner.find(start, java.util.Map.of(trail.get(targetIndex), targetIndex), 8, 3, terrain);
            check(route != null && route.steps().stream().anyMatch(pos -> pos.getY() == 2), "lava detour digs above obstacle " + backwards);
            int next = MinerRoutePlanner.replaceTrail(trail, cursor, start, route, backwards);
            check(trail.get(0).equals(BlockPos.ZERO) && trail.get(trail.size() - 1).equals(new BlockPos(6, 0, 0)),
                "rerouting keeps chest and mining endpoint " + backwards);
            BlockPos previous = start;
            for (int i = next; i >= 0 && i < trail.size(); i += backwards ? -1 : 1) {
                check(previous.distManhattan(trail.get(i)) <= 1 && terrain.applyAsInt(trail.get(i)) > 0,
                    "remembered detour is adjacent and avoids lava " + backwards);
                previous = trail.get(i);
            }
            for (int i = 1; i < trail.size(); i++) check(trail.get(i - 1).distManhattan(trail.get(i)) == 1,
                "whole trail remains reversible " + backwards);
        }
        var blocked = MinerRoutePlanner.find(BlockPos.ZERO, java.util.Map.of(new BlockPos(4, 0, 0), 4), 5, 0,
            pos -> pos.getY() == 0 && pos.getZ() == 0 && pos.getX() != 2 && pos.getX() >= 0 && pos.getX() <= 4 ? 1 : -1);
        check(blocked == null, "solid unsafe barrier produces no false route");
        var water = MinerRoutePlanner.find(BlockPos.ZERO, java.util.Map.of(new BlockPos(4, 0, 0), 4), 5, 0,
            pos -> pos.getZ() == 0 && pos.getX() >= 0 && pos.getX() <= 4 ? 1 : -1);
        check(water != null && water.steps().size() == 4, "traversable water passage keeps direct return route");
    }

    private static void motivationAndShortcuts() {
        check(WorkMotivation.waitMore(99)==100 && WorkMotivation.waitMore(100)==100,"unfulfilled drive rises and stays bounded");
        check(WorkMotivation.satisfy(80,12)==56 && WorkMotivation.satisfy(10,12)==0,"successful work relieves drive without going negative");
        check(WorkMotivation.ingredientTicks(0)==3 && WorkMotivation.bottleTicks(0)==30,"alchemy ingredient and bottle timing shortened by another quarter");
        check(WorkMotivation.ingredientTicks(3)<WorkMotivation.ingredientTicks(0),"mastery keeps improving accelerated processing");
        java.util.List<BlockPos> trail=java.util.List.of(new BlockPos(0,0,0),new BlockPos(0,0,1),new BlockPos(2,0,1),new BlockPos(2,0,0),new BlockPos(4,0,0));
        check(MinerTravel.shortcutIndex(trail,4,true,trail.get(4),p->true)==0,"return trip skips open exploration bends");
        check(MinerTravel.shortcutIndex(trail,0,false,trail.get(0),p->true)==4,"outward trip also skips open bends");
        check(MinerTravel.shortcutIndex(trail,4,true,trail.get(4),p->p.equals(trail.get(2)))==2,"shortcut stops at last verified reachable point");
        check(MinerTravel.shortcutIndex(trail,4,true,trail.get(4),p->false)==4,"blocked shortcuts retain safe recorded route");
        check(trail.size()==5 && trail.get(0).equals(BlockPos.ZERO),"shortcuts retain both saved endpoints");
        var wheat=Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE,7);
        check(CropCompatibility.mature(wheat) && !CropCompatibility.mature(CropCompatibility.replant(wheat)),"mature crop becomes young after planting");
        check(CropCompatibility.id(Blocks.PUMPKIN.defaultBlockState()).equals("pumpkins"),"pumpkin is a stem fruit harvest type");
        check(CropCompatibility.id(Blocks.MELON.defaultBlockState()).equals("melons"),"melon is a stem fruit harvest type");
        check(CropCompatibility.replant(Blocks.PUMPKIN.defaultBlockState())==null,"harvested fruit must not be replanted as a free pumpkin");
        check(WoodCompatibility.sapling("crimson_stem")==Items.CRIMSON_FUNGUS && WoodCompatibility.sapling("warped_stem")==Items.WARPED_FUNGUS,"nether wood uses fungi rather than nonexistent saplings");
        CourierSource source=new CourierSource(BlockPos.ZERO,BlockPos.ZERO.east(),"example:chest","Example chest (Çift)");
        check(CourierSource.load(source.save()).equals(source),"mod inventory source and both positions survive save");
        check(source.contains(BlockPos.ZERO.east().asLong()) && !source.contains(BlockPos.ZERO.north().asLong()),"double chest addresses refer to one selected source");
    }

    private static void petChestModels() throws Exception {
        java.nio.file.Path assets = project("src/main/resources/assets/pet");
        for (ChestRole role : ChestRole.values()) {
            if (role == ChestRole.FOOD || role == ChestRole.ALCHEMIST_OUTPUT) continue;
            for (ChestType type : ChestType.values()) {
                var model = WorkChestArt.create(role, type).bakeRoot();
                var lid = model.getChild("lid");
                var lock = model.getChild("lock");
                check(lid.y == 9 && lid.z == 1 && lock.y == lid.y && lock.z == lid.z,
                    "new lid and latch keep the shared native hinge " + role + type);
                java.util.List<net.minecraft.client.model.geom.ModelPart.Cube> bottom = new java.util.ArrayList<>();
                model.getChild("bottom").visit(new com.mojang.blaze3d.vertex.PoseStack(),
                    (pose, path, index, cube) -> bottom.add(cube));
                check(bottom.get(0).maxY == lid.y, "body and closed lid meet without overlapping faces " + role + type);
                float expectedMin = type == ChestType.LEFT ? 0 : 1;
                float expectedMax = type == ChestType.RIGHT ? 16 : 15;
                check(bottom.get(0).minX == expectedMin && bottom.get(0).maxX == expectedMax,
                    "double halves meet exactly at their shared edge " + role + type);
                check(bottom.stream().noneMatch(cube -> cube.minX < 8 && cube.maxX > 8 && cube.minY < 5 && cube.maxY > 5 && cube.minZ < 8 && cube.maxZ > 8),
                    "chest center is hollow instead of an opaque slab " + role + type);
                final boolean[] withinBlock = {true};
                model.visit(new com.mojang.blaze3d.vertex.PoseStack(), (pose, path, index, cube) -> {
                    for (float x : new float[] {cube.minX, cube.maxX})
                        for (float y : new float[] {cube.minY, cube.maxY})
                            for (float z : new float[] {cube.minZ, cube.maxZ}) {
                                var point = new org.joml.Vector3f(x / 16F, y / 16F, z / 16F).mulPosition(pose.pose());
                                withinBlock[0] &= point.x() >= 0 && point.x() <= 1 && point.y() >= 0 && point.y() <= 1
                                    && point.z() >= 0 && point.z() <= 1;
                            }
                });
                check(withinBlock[0], "closed ornaments stay within the block " + role + type);
                for (String suffix : new String[] {".png", "_glow.png"}) {
                    var texture = javax.imageio.ImageIO.read(assets.resolve("textures/entity/work_chest/"
                        + role.id + "_" + type.getSerializedName() + suffix).toFile());
                    check(texture != null && texture.getWidth() == 256 && texture.getHeight() == 256,
                        "generated model has a valid matching atlas " + role + type + suffix);
                }
            }
            var item = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                assets.resolve("models/item/" + role.id + ".json"))).getAsJsonObject();
            check(item.get("parent").getAsString().equals("minecraft:item/chest"),
                "new chest retains vanilla small hand and dropped item transforms " + role);
        }
    }

    private static void rosterDurationPersistence() throws Exception {
        UUID id = UUID.randomUUID(), owner = UUID.randomUUID();
        CompoundTag row = new CompoundTag();
        PetCompat.putUUID(row, "Id", id); PetCompat.putUUID(row, "Owner", owner);
        row.putString("Kind", PetKind.MINER.id); row.putString("Dimension", "minecraft:overworld");
        row.put("Position", PetPositions.write(BlockPos.ZERO));
        ListTag pets = new ListTag(); pets.add(row);
        CompoundTag snapshot = new CompoundTag();
        snapshot.putInt("TripMinutes", 10); snapshot.putInt("PendingMinutes", 10);
        CompoundTag cached = new CompoundTag(); PetCompat.putUUID(cached, "Id", id); cached.put("Data", snapshot);
        ListTag miners = new ListTag(); miners.add(cached);
        CompoundTag saved = new CompoundTag(); saved.put("Pets", pets); saved.put("MiningSnapshots", miners);
        var load = PetRosterData.class.getDeclaredMethod("load", CompoundTag.class); load.setAccessible(true);
        PetRosterData roster = (PetRosterData) load.invoke(null, saved);
        check(roster.miningMinutes(id) == 10, "P screen retains custom minutes for unloaded miner");
        CompoundTag roundTrip = roster.save(new CompoundTag(), testRegistries());
        check(roundTrip.getListOrEmpty("MiningSnapshots").getCompoundOrEmpty(0).getCompoundOrEmpty("Data").getIntOr("PendingMinutes", 0) == 10,
            "queued duration survives world save and reload");
        check(((PetRosterData) load.invoke(null, roundTrip)).miningMinutes(id) == 10,
            "cached custom minutes survive repeated loading");
        saved.remove("MiningSnapshots");
        check(((PetRosterData) load.invoke(null, saved)).miningMinutes(id) == 2,
            "old roster without cached minutes defaults to two minutes");
    }

    private static void chestAssignmentPersistence() {
        UUID owner=UUID.randomUUID(), a=UUID.randomUUID(), b=UUID.randomUUID();
        String dim="minecraft:overworld"; BlockPos first=new BlockPos(8,70,8), second=first.east(), other=first.south(8);
        ListTag rows=new ListTag(); rows.add(record(owner,first,second)); rows.add(record(owner,second,first));
        CompoundTag tag=new CompoundTag(); tag.put("Chests",rows); ChestRegistry registry=ChestRegistry.load(tag);
        registry.bind(a,new ChestRegistry.Binding(owner,dim,first,null)); registry.bind(b,new ChestRegistry.Binding(owner,dim,second,null));
        registry.bind(a,new ChestRegistry.Binding(owner,dim,other,null));
        check(registry.hasUsers(dim,registry.group(dim,first)),"one pet moving does not free shared double chest");
        registry.bind(b,new ChestRegistry.Binding(owner,dim,other,null));
        check(!registry.hasUsers(dim,registry.group(dim,second)),"last pet leaving frees both halves");
        registry.bind(a,new ChestRegistry.Binding(owner,dim,first,null));
        registry.bind(b,new ChestRegistry.Binding(owner,dim,second,other));
        check(registry.invalidate(dim,registry.group(dim,first)).size()==2,"breaking either half clears all linked pets");
        check(registry.binding(b).chest()==null && registry.binding(b).ingredient().equals(other),"reset clears only the broken assignment");
        registry.queueRestore(registry.at(dim,second));
        ChestRegistry loaded=ChestRegistry.load(registry.save(new CompoundTag(), testRegistries()));
        check(loaded.binding(a).chest()==null && loaded.binding(b).chest()==null,"unloaded reset persists across world save");
        check(loaded.pendingRestores(dim).size()==1 && loaded.pendingRestores(dim).get(0).pos().equals(second),
            "unloaded remaining half restoration survives save");
        check(!loaded.hasUsers("minecraft:the_nether",Set.of(other)),"same coordinates in another dimension do not count as a binding");
        loaded.removeGroup(dim,Set.of(first,second));
        check(loaded.logicalSources(owner,dim).isEmpty(),"broken double no longer appears as a courier source");
        check(loaded.binding(a)!=null && loaded.binding(a).chest()==null,"null binding tombstone prevents old pet NBT restoring a broken assignment");
    }

    private static void courierFoodTransfers() {
        var depot=new net.minecraft.world.SimpleContainer(54); var cargo=new net.minecraft.world.SimpleContainer(18);
        var basket=new net.minecraft.world.SimpleContainer(36);
        depot.setItem(0,new ItemStack(Items.CARROT,42)); depot.setItem(1,new ItemStack(Items.COAL,64)); depot.setItem(2,new ItemStack(Items.APPLE,31));
        check(CourierFood.move(depot,cargo,64)==64,"courier takes a bounded food shipment");
        check(depot.countItem(Items.COAL)==64 && cargo.countItem(Items.COAL)==0,"non-food cargo never goes to a basket");
        check(CourierFood.move(cargo,basket,192)==64 && cargo.isEmpty(),"food moves once from real cargo to basket");
        check(basket.countItem(Items.CARROT)==42 && basket.countItem(Items.APPLE)==22 && depot.countItem(Items.APPLE)==9,
            "food item totals conserved across depot, cargo and basket");
        for(int i=0;i<36;i++)basket.setItem(i,new ItemStack(Items.STONE,64));
        check(!CourierFood.acceptsFood(basket,depot) && CourierFood.move(depot,basket,64)==0,"full basket cannot consume source food");
        check(depot.countItem(Items.APPLE)==9,"failed delivery preserves source inventory");
        basket.clearContent(); for(int i=0;i<3;i++)basket.setItem(i,new ItemStack(Items.CARROT,64));
        check(CourierFood.acceptsFood(basket,depot),"three food stacks do not prevent filling unused basket slots");
        for(int i=0;i<36;i++)basket.setItem(i,new ItemStack(Items.CARROT,64));
        basket.setItem(35,new ItemStack(Items.CARROT,60));
        depot.clearContent(); depot.setItem(0,new ItemStack(Items.APPLE,64)); depot.setItem(1,new ItemStack(Items.CARROT,12));
        check(CourierFood.takeShipment(depot,cargo,basket)==4 && cargo.countItem(Items.CARROT)==4 && cargo.countItem(Items.APPLE)==0,
            "pickup skips incompatible apple stock and respects the four remaining carrot spaces");
        check(CourierFood.move(cargo,basket,64)==4 && depot.countItem(Items.CARROT)==8 && depot.countItem(Items.APPLE)==64,
            "partial-slot shipment conserves all food");
        check(!CourierFood.acceptsFood(basket,depot),"only actual full capacity stops food delivery");
        check(!FoodSupply.food(new ItemStack(Items.POISONOUS_POTATO)),"poisonous potatoes are not delivered as pet food");
        var pair=new net.minecraft.world.CompoundContainer(new net.minecraft.world.SimpleContainer(27),new net.minecraft.world.SimpleContainer(27));
        for(int i=0;i<53;i++)pair.setItem(i,new ItemStack(Items.STONE,64));
        var automation=new HopperChestContainer(pair);
        ItemStack remainder=net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null,automation,new ItemStack(Items.DIAMOND,4),Direction.WEST);
        check(remainder.isEmpty() && pair.getItem(53).getCount()==4,"native hopper insertion reaches the second half inventory");
        check(automation.removeItem(53,1).getCount()==1 && pair.getItem(53).getCount()==3,"hopper extraction changes actual second half storage");
    }

    private static void survivalChestLoot() throws Exception {
        for(ChestRole role:ChestRole.values()) {
            if(role==ChestRole.FOOD || role==ChestRole.ALCHEMIST_OUTPUT)continue;
            var table=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(project(
                "src/main/resources/data/pet/loot_table/blocks/"+role.id+".json"))).getAsJsonObject();
            String item=table.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString();
            check(item.equals("minecraft:chest"),"job chest drops only a normal survival chest "+role);
        }
    }


    private static void concentratedExperienceRolls() {
        for (long seed : new long[] {0, 1, 31927, Long.MAX_VALUE}) {
            var expectedRandom = net.minecraft.util.RandomSource.create(seed);
            var actualRandom = net.minecraft.util.RandomSource.create(seed);
            int expected = 0;
            for (int i = 0; i < 9; i++) {
                expected += 3 + expectedRandom.nextInt(5) + expectedRandom.nextInt(5);
            }
            int actual = ConcentratedExperienceBottleItem.rollExperience(actualRandom);
            check(actual == expected, "concentrated bottle equals nine vanilla XP rolls");
            check(actual >= 27 && actual <= 99, "concentrated bottle respects XP bounds");
            check(actualRandom.nextInt() == expectedRandom.nextInt(), "exactly eighteen random draws");
        }
    }

    private static void alchemyBatches() {
        var source = new net.minecraft.world.SimpleContainer(27);
        var cargo = new net.minecraft.world.SimpleContainer(18);
        for (int i = 0; i < 9; i++) source.setItem(i, new ItemStack(Items.OAK_LOG, 64));
        ItemStack named = source.getItem(4); named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Keep tags"));
        source.setItem(9, new ItemStack(Items.DIAMOND, 64));
        check(AlchemyBatch.takeRow(source, cargo) == 576, "one batch loads all nine full stacks");
        check(source.getItem(9).getCount() == 64 && source.getItem(0).isEmpty(), "only one source row is taken");
        check(cargo.getItem(4).getHoverName().getString().equals("Keep tags"), "batch pickup preserves stack tags");
        check(AlchemyBatch.takeRow(source, cargo) == 0 && source.getItem(9).getCount() == 64, "cannot overwrite an unfinished batch");
        check(AlchemyBatch.storeBottle(cargo) && cargo.getItem(9).is(Items.EXPERIENCE_BOTTLE), "finished bottles use separate cargo slots");
        check(cargo.getItem(0).getCount() == 64, "bottling does not overwrite ingredients");
        for (int i = 9; i < 18; i++) cargo.setItem(i, new ItemStack(Items.EXPERIENCE_BOTTLE, 64));
        check(AlchemyBatch.outputFull(cargo) && !AlchemyBatch.storeBottle(cargo), "full output triggers delivery without losing a bottle");
        cargo.clearContent();
        check(AlchemyBatch.takeRow(source, cargo) == 64 && cargo.getItem(0).is(Items.DIAMOND), "next source row starts after batch delivery");
        cargo.clearContent(); source.clearContent();
        source.setItem(23, new ItemStack(Items.COBBLESTONE, 17));
        check(AlchemyBatch.takeRow(source, cargo) == 17 && cargo.getItem(5).getCount() == 17, "sparse final source row also works");
        check(AlchemyBatch.ingredientSlot(cargo) == 5 && !AlchemyBatch.hasOutput(cargo), "ingredients and output remain distinct");
        CompoundTag saved = new CompoundTag();
        var items = net.minecraft.core.NonNullList.withSize(18, ItemStack.EMPTY);
        for (int i = 0; i < 18; i++) items.set(i, cargo.getItem(i));
        saveItems(saved, items);
        var reloaded = net.minecraft.core.NonNullList.withSize(18, ItemStack.EMPTY);
        loadItems(saved, reloaded);
        check(reloaded.get(5).getCount() == 17, "in-progress ingredients survive saved cargo reload");
    }

    private static void miningSurvey() {
        BlockPos first = new BlockPos(-256, -59, -256), second = new BlockPos(255, 80, 255);
        Set<Integer> ys = new HashSet<>(), zs = new HashSet<>();
        int count = 0;
        for (BlockPos target; (target = MiningSurvey.target(first, second, count)) != null; count++) {
            if (target.getX() < -256 || target.getX() > 255 || target.getZ() < -256 || target.getZ() > 255
                || target.getY() < -59 || target.getY() > 80) throw new AssertionError("survey outside selection");
            ys.add(target.getY()); zs.add(target.getZ());
        }
        check(ys.containsAll(Set.of(16,-24,-54,-59,80)), "survey keeps preferred ore layers and selected top/bottom");
        for(int y=-59;y<=80;y++) {
            final int depth=y;
            if(ys.stream().noneMatch(layer->Math.abs(layer-depth)<=5)) throw new AssertionError("unsensed gap at Y="+y);
        }
        check(true,"every selected height is within five blocks of a survey layer");
        check(zs.contains(-256) && zs.contains(255) && zs.size() == 172, "survey lines span full 512-block selected width");
        check(count == 172 * ys.size() * 5, "survey completes every arm once and terminates");
        check(MiningSurvey.target(first, second, 0).getX() == -256
            && MiningSurvey.target(first, second, 4).getX() == 255, "each survey line reaches both X boundaries");
        check(MiningSurvey.target(first, second, 5).getX()==255
            && MiningSurvey.target(first, second, 9).getX()==-256
            && MiningSurvey.target(first, second, 172*5-1).getY()==16
            && MiningSurvey.target(first, second, 172*5).getY()==-24, "serpentine covers the whole layer before descending");
        check(MiningSurvey.target(second, first, 25).equals(MiningSurvey.target(first, second, 25)), "corner selection order does not change survey");
        check(MiningSurvey.target(new BlockPos(1, 5, 1), new BlockPos(1, 8, 1), 5).getY() == 5
            && MiningSurvey.target(new BlockPos(1, 5, 1), new BlockPos(1, 8, 1), 10) == null,
            "narrow worlds clamp and deduplicate survey layers");
    }

    private static void basketAndStaffModels(WorkChestBlock basket) throws Exception {
        check(basket.getRenderShape(basket.defaultBlockState()) == net.minecraft.world.level.block.RenderShape.MODEL,
            "food basket renders its open model instead of animated chest geometry");
        check(WorkChestBlockEntity.size(basket.defaultBlockState()) == 36, "basket redesign preserves all 36 food slots");
        java.nio.file.Path assets = project("src/main/resources/assets/pet/models");
        for (String name : new String[] {"block/yemek_sepeti.json", "item/alan_araci.json", "item/yemek_cubugu.json", "item/kargocu_asasi.json", "item/insaatci_asasi.json", "item/bekci_asasi.json"}) {
            var model = net.minecraft.client.resources.model.cuboid.CuboidModel.fromStream(
                new java.io.StringReader(java.nio.file.Files.readString(assets.resolve(name))));
            var elements = model.geometry() instanceof net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry geometry
                ? geometry.elements() : java.util.List.<net.minecraft.client.resources.model.cuboid.CuboidModelElement>of();
            check(!elements.isEmpty(), "native JSON model has actual geometry " + name);
            var chain = new java.util.ArrayList<net.minecraft.client.resources.model.cuboid.CuboidModel>();
            boolean generated = false;
            for (var current = model; current != null; ) {
                chain.add(current);
                var parent = current.parent();
                if (parent == null) break;
                if (parent.toString().equals("minecraft:builtin/generated")) { generated = true; break; }
                String resource = "assets/" + parent.getNamespace() + "/models/" + parent.getPath() + ".json";
                try (var input = vanillaResource(resource)) {
                    if (input == null) throw new IllegalStateException("Missing real parent model: " + resource);
                    current = net.minecraft.client.resources.model.cuboid.CuboidModel.fromStream(
                        new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            var ground = transform(chain, net.minecraft.world.item.ItemDisplayContext.GROUND);
            check(ground.scale().x() <= .25F && ground.scale().y() <= .25F && ground.scale().z() <= .25F,
                "dropped model uses small item scale " + name);
            if(name.startsWith("item/")) {
                check(!generated,"3D staff survives real vanilla parent resolution "+name);
                var poses=new com.mojang.blaze3d.vertex.PoseStack();
                // 26.x ItemTransform.apply already ends with the item renderer's translate(-.5,-.5,-.5).
                transform(chain, net.minecraft.world.item.ItemDisplayContext.GUI).apply(false,poses.last());
                boolean inside=true;
                for(var element:elements)for(int x=0;x<2;x++)for(int y=0;y<2;y++)for(int z=0;z<2;z++) {
                    var vertex=new org.joml.Vector4f((x==0?element.from().x():element.to().x())/16,(y==0?element.from().y():element.to().y())/16,(z==0?element.from().z():element.to().z())/16,1).mul(poses.last().pose());
                    inside &= Math.abs(vertex.x())<=.46 && Math.abs(vertex.y())<=.46;
                }
                check(inside,"real vanilla GUI transform keeps entire staff inside its inventory slot "+name);
                for(var context:new net.minecraft.world.item.ItemDisplayContext[]{net.minecraft.world.item.ItemDisplayContext.GUI,net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND,net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND}) {
                    var scale=transform(chain, context).scale();
                    check(scale.x()>0 && scale.y()>0 && scale.z()>0,"visible 3D transform "+context+" "+name);
                }
            }
        }
    }

    private static void depotStorage(WorkChestBlock normal, WorkChestBlock depot) {
        check(WorkChestBlockEntity.size(normal.defaultBlockState()) == 27, "other job chests keep their capacity");
        check(WorkChestBlockEntity.size(depot.defaultBlockState()) == 54, "single depot capacity doubles to 54");
        var storage = new net.minecraft.world.SimpleContainer(108);
        storage.setItem(0, new ItemStack(Items.OAK_LOG, 42));
        storage.setItem(54, new ItemStack(Items.DIAMOND, 7));
        DepotPageContainer page = new DepotPageContainer(storage);
        check(page.pages() == 2 && page.getItem(0).getCount() == 42, "first page shows first half of real depot");
        page.page(1);
        check(page.getItem(0).is(Items.DIAMOND) && page.getItem(0).getCount() == 7, "second page shows second half");
        ItemStack taken = page.removeItem(0, 2);
        check(taken.getCount() == 2 && storage.getItem(54).getCount() == 5, "taking from page removes real storage items once");
        check(storage.getItem(0).getCount() == 42, "taking from page two preserves page one");
        page.setItem(53, new ItemStack(Items.COAL, 32));
        check(storage.getItem(107).getCount() == 32, "last slot of page two writes to final storage slot");
        page.page(100);
        check(page.page() == 1, "page requests cannot exceed storage bounds");
        page.page(-1);
        check(page.page() == 0 && page.getItem(0).getCount() == 42, "returning to first page preserves original stack");
        // Loading pre-update 27-slot NBT into the new 54-slot half must preserve items and tags.
        var old = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        ItemStack named = new ItemStack(Items.IRON_INGOT, 19);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Kept item"));
        old.set(26, named);
        CompoundTag saved = new CompoundTag();
        saveItems(saved, old);
        var grown = net.minecraft.core.NonNullList.withSize(54, ItemStack.EMPTY);
        loadItems(saved, grown);
        check(grown.get(26).getCount() == 19 && grown.get(26).getHoverName().getString().equals("Kept item"),
            "capacity migration preserves old item count, slot and custom name");
        check(grown.get(27).isEmpty() && grown.get(53).isEmpty(), "new storage slots start empty");
        CompoundTag updated = new CompoundTag();
        saveItems(updated, grown);
        var loaded = net.minecraft.core.NonNullList.withSize(54, ItemStack.EMPTY);
        loadItems(updated, loaded);
        check(loaded.get(26).getCount() == 19, "expanded depot survives save and reload");
    }

    private static void doubleChestStates(WorkChestBlock block) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var left = block.defaultBlockState().setValue(WorkChestBlock.FACING, facing).setValue(WorkChestBlock.TYPE, ChestType.LEFT);
            var right = left.setValue(WorkChestBlock.TYPE, ChestType.RIGHT);
            Direction connection = WorkChestBlock.connectedDirection(left);
            check(connection == ChestBlock.getConnectedDirection(Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, facing).setValue(ChestBlock.TYPE, ChestType.LEFT)), "native double orientation " + facing);
            check(WorkChestBlock.connectedDirection(right) == connection.getOpposite(), "reciprocal pair " + facing);
            check(block.updateShape(left, null, null, BlockPos.ZERO, connection, BlockPos.ZERO.relative(connection), right, null) == left,
                "connected half retained " + facing);
            check(block.updateShape(left, null, null, BlockPos.ZERO, connection,
                BlockPos.ZERO.relative(connection), Blocks.AIR.defaultBlockState(), null).getValue(WorkChestBlock.TYPE) == ChestType.SINGLE, "broken partner becomes single " + facing);
            check(block.updateShape(block.defaultBlockState().setValue(WorkChestBlock.FACING, facing), null, null,
                BlockPos.ZERO, connection, BlockPos.ZERO.relative(connection), right, null).getValue(WorkChestBlock.TYPE) == ChestType.LEFT,
                "second half joins a newly placed double " + facing);
        }
    }

    private static void doubleChestRecords() {
        UUID owner = UUID.randomUUID();
        BlockPos first = new BlockPos(-76, 96, -31), second = first.north();
        ListTag entries = new ListTag();
        entries.add(record(owner, first, second));
        entries.add(record(owner, second, first));
        CompoundTag saved = new CompoundTag();
        saved.put("Chests", entries);
        ChestRegistry registry = ChestRegistry.load(saved);
        var sources = registry.logicalSources(owner, "minecraft:overworld");
        check(sources.size() == 1, "double inventory has only one courier source");
        var source = sources.get(0);
        check(source.contains(first.asLong()) && source.contains(second.asLong()), "either half addresses the same source");
        Set<Long> legacySelection = new HashSet<>(Set.of(first.asLong(), second.asLong()));
        PetRosterData.toggleSource(legacySelection, source);
        check(legacySelection.isEmpty(), "one toggle clears both pre-update selections");
        PetRosterData.toggleSource(legacySelection, source);
        check(legacySelection.size() == 1 && legacySelection.contains(source.pos().asLong()), "selection stores one canonical key");
        check(ChestRegistry.load(registry.save(new CompoundTag(), testRegistries())).logicalSources(owner, "minecraft:overworld").size() == 1,
            "pair survives save and reload, even when chunks are unloaded");
        check(registry.logicalSources(UUID.randomUUID(), "minecraft:overworld").isEmpty(), "other owners cannot see sources");
        check(registry.logicalSources(owner, "minecraft:the_nether").isEmpty(), "sources stay in their own dimension");
        entries.getCompoundOrEmpty(1).remove("Partner");
        check(ChestRegistry.load(saved).logicalSources(owner, "minecraft:overworld").size() == 2, "nonreciprocal records are not silently merged");
    }

    private static CompoundTag record(UUID owner, BlockPos pos, BlockPos partner) {
        CompoundTag row = new CompoundTag();
        PetCompat.putUUID(row, "Owner", owner);
        row.putString("Role", ChestRole.MINER.id);
        row.putString("Dimension", "minecraft:overworld");
        row.put("Pos", PetPositions.write(pos));
        row.put("Partner", PetPositions.write(partner));
        return row;
    }

    private static void playerTextIsTranslatable() throws Exception {
        var languages = new java.util.LinkedHashMap<String, com.google.gson.JsonObject>();
        for (String language : new String[] {"en_us", "tr_tr", "es_es", "pt_br"}) {
            try (var in = PetJobRegression.class.getResourceAsStream("/assets/pet/lang/" + language + ".json")) {
                check(in != null, language + " language file is on the classpath");
                languages.put(language, com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
            }
        }
        String[][] samples = {
            {"Çalışma süresi 30 dk olarak ayarlandı", "feedback.pet.calisma_suresi_dk_ayarlandi"},
            {"1–1440 arasında tam dakika gir", "label.pet.1_1440_arasinda_tam_dakika_gir"},
            {"15 dk ayarı pet yüklenince uygulanacak", "feedback.pet.dk_ayari_pet_yuklenince_uygulanacak"},
            {"Çalışma durduruldu isteği alındı; pet yüklenince uygulanacak", "feedback.pet.istek_alindi_pet_yuklenince_uygulanacak"},
            {"Görev sıfırlandı", "label.pet.gorev_sifirlandi"},
            {"Kaynak sandık seçildi: 1, 64, -3", "feedback.pet.kaynak_sandik_secildi_konum"},
            {"Bir satır malzeme aldı: 12 eşya", "label.pet.bir_satir_malzeme_aldi_esya"},
            {"Kazı noktasına döndü; yeni 20 dakika başladı", "label.pet.kazi_noktasina_dondu_yeni_dakika"},
            {"Enerji geliştirmesi 3 açıldı", "label.pet.enerji_gelistirmesi_acildi_seviye"},
            {"Ustalık: yakındaki 4 işi birlikte tamamladı", "label.pet.ustalik_yakindaki_isi_birlikte_tamamladi"},
            {"Alanda wheat var; ekin ayarı carrot", "label.pet.alanda_var_ekin_ayari"},
            {"Ustalık: yere düşen meyveyi topladı: yaklaşıyor", "label.pet.durum_yaklasiyor"},
            {"Chunk 2, -5 seçildi (3/9)", "feedback.pet.chunk_secildi_sayac"},
            {"Chunk -1, 7 kaldırıldı (2/9)", "feedback.pet.chunk_kaldirildi_sayac"},
            {"Chunk hakkı dolu: 4/4; 8 elmas → 6 chunk", "feedback.pet.chunk_hakki_dolu_sayac"},
            {"Son kademe: 9 chunk (3×3)", "label.pet.son_kademe_9_chunk"},
            {"Madenci alanının X ve Z kenarları en fazla 512 blok olabilir; derinlik otomatik belirlenir.", "feedback.pet.madenci_alani_kenar_siniri"},
            {"Maden Kuşu 1, 64, -3 konumundaki sandığına geri çağrıldı", "feedback.pet.madenci_sandigina_geri_cagrildi"},
            {"Bu blok şemaya aktarılamıyor: Stone", "feedback.pet.bu_blok_semaya_aktarilamiyor"},
            {"Geçersiz şema paleti", "feedback.pet.gecersiz_sema_paleti"},
            {"Pet kesesi dolu: 4/4", "feedback.pet.pet_kesesi_dolu"},
            {"Yemek sepetine 6 yiyecek bıraktı", "label.pet.yemek_sepetine_birakti"},
            {"Ana depo (Çift)", "feedback.pet.ana_depo"},
            {"Oduncu", "label.pet.oduncu"},
        };
        for (String[] sample : samples) {
            var text = PetText.component(sample[0]);
            check(text != null && text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable
                && translatable.getKey().equals(sample[1]), "player text is translatable: " + sample[0]);
            for (var language : languages.entrySet())
                check(language.getValue().has(sample[1]), language.getKey() + " has " + sample[1]);
        }
        var full = PetText.component("Chunk hakkı dolu: 4/4; 8 elmas → 6 chunk");
        var args = ((net.minecraft.network.chat.contents.TranslatableContents) full.getContents()).getArgs();
        check(args.length == 3 && args[2] instanceof net.minecraft.network.chat.Component nested
            && nested.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents upgrade
            && upgrade.getKey().equals("label.pet.chunk_gelistirme_elmas"), "nested keeper upgrade text is translated too");
        check(PetText.component("Unknown player name") == null && PetText.text("Unknown player name").getString().equals("Unknown player name"),
            "unknown text stays literal");
        check(PetText.component("") == null && PetText.component(null) == null && PetText.label(null) == null, "empty text is ignored");
        var en = languages.get("en_us");
        for (var language : languages.entrySet())
            for (String key : en.keySet())
                check(language.getValue().has(key), language.getKey() + " is missing " + key);
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++;
    }

    /** Old BlockModel.getTransforms(): each display context falls back to the nearest parent that defines it. */
    private static net.minecraft.client.resources.model.cuboid.ItemTransform transform(
            java.util.List<net.minecraft.client.resources.model.cuboid.CuboidModel> chain, net.minecraft.world.item.ItemDisplayContext context) {
        for (var model : chain) {
            if (model.transforms() == null) continue;
            var transform = model.transforms().getTransform(context);
            if (transform != net.minecraft.client.resources.model.cuboid.ItemTransform.NO_TRANSFORM) return transform;
        }
        return net.minecraft.client.resources.model.cuboid.ItemTransform.NO_TRANSFORM;
    }

    private static void saveItems(CompoundTag tag, net.minecraft.core.NonNullList<ItemStack> items) {
        var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, testRegistries());
        net.minecraft.world.ContainerHelper.saveAllItems(output, items);
        tag.merge(output.buildResult());
    }

    private static void loadItems(CompoundTag tag, net.minecraft.core.NonNullList<ItemStack> items) {
        net.minecraft.world.ContainerHelper.loadAllItems(
            net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, testRegistries(), tag), items);
    }

    private static net.minecraft.core.RegistryAccess testRegistries() {
        return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
            net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    }
}
