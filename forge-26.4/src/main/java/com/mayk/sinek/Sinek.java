package com.mayk.sinek;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(Sinek.MOD_ID)
public class Sinek {
    public static final String MOD_ID = "pet";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static NeuralGraph NEURAL_GRAPH;
    public static final Map<PetKind, EntityType<PetEntity>> PET_TYPES = new EnumMap<>(PetKind.class);
    public static final Map<PetKind, Item> PET_EGGS = new EnumMap<>(PetKind.class);
    public static final Map<ChestRole, WorkChestBlock> WORK_CHESTS = new EnumMap<>(ChestRole.class);
    public static BlockEntityType<WorkChestBlockEntity> WORK_CHEST_ENTITY;
    public static FridgeBlock FRIDGE;
    public static Item FRIDGE_ITEM;
    public static BlockEntityType<FridgeBlockEntity> FRIDGE_ENTITY;
    public static MenuType<DepotMenu> DEPOT_MENU;
    public static MenuType<FoodBasketMenu> FOOD_BASKET_MENU;
    private static final List<BoneMealWatch> BONE_MEAL_WATCHES = new ArrayList<>();
    private record BoneMealWatch(ServerLevel level, UUID player, BlockPos pos, int age) { }

    public static EntityType<SinekEntity> SINEK_ENTITY;
    public static Item SINEK_EGG;
    public static Item SINIR_HARITASI;
    public static Item PET_MEMORY;
    public static Item COPY_WAND;
    public static Item BLUEPRINT;
    public static MenuType<BlueprintCopyMenu> BLUEPRINT_COPY_MENU;
    public static Item BUILDER_WAND;
    public static Item PET_WAND;
    public static Item FOOD_WAND;
    public static Item COURIER_WAND;
    public static Item KEEPER_WAND;
    public static Item PET_POUCH;
    public static Item CONCENTRATED_XP_BOTTLE;
    public static CreativeModeTab SINEK_TAB;

    public Sinek(FMLJavaModLoadingContext context) {
        var modBus = context.getModBusGroup();
        EnergyPetBiomeModifier.SERIALIZERS.register(modBus);
        RegisterEvent.getBus(modBus).addListener(Sinek::onRegister);
        FMLCommonSetupEvent.getBus(modBus).addListener(Sinek::onCommonSetup);
        EntityAttributeCreationEvent.BUS.addListener(Sinek::onAttributes);
        SpawnPlacementRegisterEvent.BUS.addListener(Sinek::onSpawnPlacements);
        BuildCreativeModeTabContentsEvent.BUS.addListener(Sinek::onCreativeTabs);
        SinekNetwork.register();
        if (FMLEnvironment.dist == Dist.CLIENT) SinekClient.register(modBus);

        ChunkEvent.Load.BUS.addListener(Sinek::onChunkLoad);
        // Lowest priority; EventBus 7 does not call it once another listener cancelled the break (like NeoForge's receiveCanceled=false).
        BlockEvent.BreakEvent.BUS.addListener(Priority.LOWEST, Sinek::onBlockBreak);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(Sinek::onRightClickBlock);
        TickEvent.LevelTickEvent.Post.BUS.addListener(Sinek::onLevelTick);
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(Sinek::onPlayerLogin);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(Sinek::onPlayerLogout);
        LootTableLoadEvent.BUS.addListener(PetEggLoot::onLootTableLoad);
    }

    private static ResourceKey<Block> blockKey(String name) { return ResourceKey.create(Registries.BLOCK, id(name)); }
    private static ResourceKey<Item> itemKey(String name) { return ResourceKey.create(Registries.ITEM, id(name)); }
    /** Minecraft 26.x needs the registry key inside item/block properties before construction. */
    private static BlockBehaviour.Properties blockProps(String name, BlockBehaviour.Properties properties) { return properties.setId(blockKey(name)); }
    private static Item.Properties itemProps(String name) { return new Item.Properties().setId(itemKey(name)); }
    /** Keeps the old block.pet.* translation key for the item, like 1.20/1.21 block items. */
    private static BlockItem blockItem(String name, Block block) { return new BlockItem(block, itemProps(name).useBlockDescriptionPrefix()); }
    private static <T extends net.minecraft.world.entity.Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
        return builder.build(ResourceKey.create(Registries.ENTITY_TYPE, id(name)));
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            FRIDGE = new FridgeBlock(blockProps("buzdolabi", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(2F, 6F).noOcclusion()));
            helper.register(id("buzdolabi"), FRIDGE);

            EnergySystem.STATION = new EnergyStationBlock(blockProps("jenerator_istasyonu", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                .strength(3F).noOcclusion().lightLevel(state -> state.getValue(EnergyStationBlock.ACTIVE) ? 8 : 0)));
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION);

            EnergySystem.CABLE = new EnergyCableBlock(blockProps("pet_enerji_kablosu", BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK.weathering().unaffected())
                .strength(1F).noOcclusion()));
            helper.register(id("pet_enerji_kablosu"), EnergySystem.CABLE);

            for (ChestRole role : ChestRole.values()) {
                WorkChestBlock block = new WorkChestBlock(role,
                    blockProps(role.id, BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST).noOcclusion().strength(2.5F)));
                WORK_CHESTS.put(role, block);
                helper.register(id(role.id), block);
            }
        });

        event.register(Registries.ENTITY_TYPE, helper -> {
            // 32 blocks = 2 chunks, the same tracking range as before.
            SINEK_ENTITY = entity("sinek", EntityType.Builder.<SinekEntity>of(SinekEntity::new, MobCategory.AMBIENT)
                .sized(0.35f, 0.3f).clientTrackingRange(2));
            helper.register(id("sinek"), SINEK_ENTITY);

            for (PetKind kind : PetKind.values()) {
                // Cow tracking range (10 chunks), as before.
                EntityType<PetEntity> type = entity(kind.id, EntityType.Builder.<PetEntity>of(
                    (EntityType<PetEntity> entityType, Level level) -> new PetEntity(entityType, level, kind), MobCategory.CREATURE)
                    .sized(kind == PetKind.MINER ? 0.42F : 0.65F, kind == PetKind.MINER ? 0.42F : 0.65F)
                    .clientTrackingRange(10));
                PET_TYPES.put(kind, type);
                helper.register(id(kind.id), type);
            }
        });

        event.register(Registries.ITEM, helper -> {
            FRIDGE_ITEM = blockItem("buzdolabi", FRIDGE);
            helper.register(id("buzdolabi"), FRIDGE_ITEM);

            EnergySystem.STATION_ITEM = blockItem("jenerator_istasyonu", EnergySystem.STATION);
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION_ITEM);

            EnergySystem.CABLE_ITEM = blockItem("pet_enerji_kablosu", EnergySystem.CABLE);
            helper.register(id("pet_enerji_kablosu"), EnergySystem.CABLE_ITEM);

            SINEK_EGG = new SpawnEggItem(itemProps("fly_spawn_egg").spawns(SINEK_ENTITY));
            helper.register(id("fly_spawn_egg"), SINEK_EGG);

            SINIR_HARITASI = new SinirHaritasiItem(itemProps("sinir_haritasi").stacksTo(1));
            helper.register(id("sinir_haritasi"), SINIR_HARITASI);

            PET_MEMORY = new PetMemoryItem(itemProps("hafiza").fireResistant().stacksTo(1));
            helper.register(id("hafiza"), PET_MEMORY);

            COPY_WAND = new CopyWandItem(itemProps("kopya_asasi").stacksTo(1));
            helper.register(id("kopya_asasi"), COPY_WAND);

            BLUEPRINT = new BlueprintItem(itemProps("yapi_semasi").stacksTo(1));
            helper.register(id("yapi_semasi"), BLUEPRINT);

            BUILDER_WAND = new BuilderWandItem(itemProps("insaatci_asasi").stacksTo(1));
            helper.register(id("insaatci_asasi"), BUILDER_WAND);

            PET_WAND = new PetWandItem(itemProps("alan_araci").stacksTo(1));
            helper.register(id("alan_araci"), PET_WAND);

            FOOD_WAND = new FoodWandItem(itemProps("yemek_cubugu").stacksTo(1));
            helper.register(id("yemek_cubugu"), FOOD_WAND);

            COURIER_WAND = new CourierWandItem(itemProps("kargocu_asasi").stacksTo(1));
            helper.register(id("kargocu_asasi"), COURIER_WAND);

            KEEPER_WAND = new KeeperWandItem(itemProps("bekci_asasi").stacksTo(1));
            helper.register(id("bekci_asasi"), KEEPER_WAND);

            PET_POUCH = new PetPouchItem(itemProps("pet_kesesi").fireResistant().stacksTo(1));
            helper.register(id("pet_kesesi"), PET_POUCH);

            CONCENTRATED_XP_BOTTLE = new ConcentratedExperienceBottleItem(itemProps("yogun_xp_sisesi"));
            helper.register(id("yogun_xp_sisesi"), CONCENTRATED_XP_BOTTLE);

            for (ChestRole role : ChestRole.values()) {
                WorkChestBlock block = WORK_CHESTS.get(role);
                Item item = role == ChestRole.FOOD
                    ? blockItem(role.id, block)
                    : new WorkChestBlockItem(block, itemProps(role.id).useBlockDescriptionPrefix());
                helper.register(id(role.id), item);
            }

            for (PetKind kind : PetKind.values()) {
                Item egg = new SpawnEggItem(itemProps(kind.id + "_spawn_egg").spawns(PET_TYPES.get(kind)));
                PET_EGGS.put(kind, egg);
                helper.register(id(kind.id + "_spawn_egg"), egg);
            }
        });

        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
            WORK_CHEST_ENTITY = new BlockEntityType<>(WorkChestBlockEntity::new, java.util.Set.copyOf(WORK_CHESTS.values()));
            helper.register(id("gorev_sandigi_entity"), WORK_CHEST_ENTITY);

            FRIDGE_ENTITY = new BlockEntityType<>(FridgeBlockEntity::new, java.util.Set.of(FRIDGE));
            helper.register(id("buzdolabi_entity"), FRIDGE_ENTITY);

            EnergySystem.STATION_ENTITY = new BlockEntityType<>(EnergyStationBlockEntity::new, java.util.Set.of(EnergySystem.STATION));
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION_ENTITY);

            EnergySystem.CABLE_ENTITY = new BlockEntityType<>(EnergyCableBlockEntity::new, java.util.Set.of(EnergySystem.CABLE));
            helper.register(id("pet_enerji_kablosu"), EnergySystem.CABLE_ENTITY);
        });

        event.register(Registries.MENU, helper -> {
            DEPOT_MENU = new MenuType<>(DepotMenu::new, FeatureFlags.VANILLA_SET);
            helper.register(id("ana_depo_menu"), DEPOT_MENU);

            FOOD_BASKET_MENU = new MenuType<>(FoodBasketMenu::new, FeatureFlags.VANILLA_SET);
            helper.register(id("yemek_sepeti_menu"), FOOD_BASKET_MENU);

            BLUEPRINT_COPY_MENU = new MenuType<>(BlueprintCopyMenu::new, FeatureFlags.VANILLA_SET);
            helper.register(id("blueprint_copy"), BLUEPRINT_COPY_MENU);

            EnergySystem.STATION_MENU = new MenuType<>(EnergyStationMenu::new, FeatureFlags.VANILLA_SET);
            helper.register(id("enerji_istasyonu_menu"), EnergySystem.STATION_MENU);

            EnergySystem.UPGRADE_MENU = new MenuType<>(EnergyUpgradeMenu::new, FeatureFlags.VANILLA_SET);
            helper.register(id("enerji_gelistirme_menu"), EnergySystem.UPGRADE_MENU);
        });

        event.register(Registries.PARTICLE_TYPE, helper -> {
            EnergyParticles.ARC = new SimpleParticleType(false) {};
            helper.register(id("sicak_elektrik"), EnergyParticles.ARC);
        });

        event.register(Registries.TICKET_TYPE, helper -> PetTickets.register(helper));

        event.register(Registries.CREATIVE_MODE_TAB, helper -> {
            SINEK_TAB = CreativeModeTab.builder()
                .title(Component.literal("MyPets"))
                .icon(() -> new ItemStack(PET_EGGS.get(PetKind.BUILDER)))
                .displayItems((parameters, entries) -> {
                    entries.accept(SINEK_EGG);
                    PET_EGGS.values().forEach(entries::accept);
                    for (Item tool : new Item[] {PET_WAND, BUILDER_WAND, COPY_WAND, BLUEPRINT, FOOD_WAND,
                        COURIER_WAND, KEEPER_WAND, PET_POUCH, CONCENTRATED_XP_BOTTLE, PET_MEMORY, SINIR_HARITASI, FRIDGE_ITEM,
                        EnergySystem.STATION_ITEM, EnergySystem.CABLE_ITEM}) {
                        entries.accept(tool);
                    }
                    WORK_CHESTS.values().forEach(entries::accept);
                }).build();
            helper.register(id("mypets"), SINEK_TAB);
        });
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(SINEK_ENTITY, SinekEntity.createAttributes().build());
        for (EntityType<PetEntity> type : PET_TYPES.values()) {
            event.put(type, PetEntity.createAttributes().build());
        }
    }

    private static void onSpawnPlacements(SpawnPlacementRegisterEvent event) {
        PetSpawning.register(event);
    }

    private static void onCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(SINEK_EGG);
            PET_EGGS.values().forEach(event::accept);
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(SINIR_HARITASI);
            event.accept(PET_MEMORY);
            event.accept(PET_WAND);
            event.accept(BUILDER_WAND);
            event.accept(COPY_WAND);
            event.accept(BLUEPRINT);
            event.accept(FOOD_WAND);
            event.accept(COURIER_WAND);
            event.accept(KEEPER_WAND);
            event.accept(PET_POUCH);
            event.accept(CONCENTRATED_XP_BOTTLE);
            event.accept(WORK_CHESTS.get(ChestRole.FOOD));
            event.accept(FRIDGE_ITEM);
            event.accept(EnergySystem.STATION_ITEM);
            event.accept(EnergySystem.CABLE_ITEM);
        }
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            
            NEURAL_GRAPH = NeuralGraph.load();
            LOGGER.info("Meyve sinegi, dokuz pet ve sinir haritasi yuklendi.");
        });
    }

    private static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PetSpawning.loadedChunk(level, event.getChunk().getPos());
        }
    }

    private static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            ChestLifecycle.removed(serverLevel, event.getPos(), event.getState());
        }
    }

    /** Returns true to cancel the click (Forge EventBus 7 cancellation). */
    private static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        InteractionHand hand = event.getHand();
        var hit = event.getHitVec();
        InteractionResult result = EnergySystem.onUseBlock(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = PetWandItem.interact(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = BuilderWandItem.interact(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = CopyWandItem.interact(player, level, hand, hit);
        if (result != InteractionResult.PASS) {
            event.setCancellationResult(result);
            return true;
        }
        if (!level.isClientSide() && hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).is(Items.BONE_MEAL)) {
            BlockState state = level.getBlockState(hit.getBlockPos());
            if (level instanceof ServerLevel serverLevel && state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                BONE_MEAL_WATCHES.add(new BoneMealWatch(serverLevel, player.getUUID(), hit.getBlockPos().immutable(), crop.getAge(state)));
            }
        }
        return false;
    }

    private static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (!(event.level() instanceof ServerLevel level)) return;
        PetWorkChunks.tick(level);
        PetSpawning.tick(level);
        if (level.getGameTime() % 20L == 0L) {
            ChestLifecycle.restorePending(level);
            PetRosterData.get(level.getServer()).pruneSources(level);
        }
        Iterator<BoneMealWatch> iterator = BONE_MEAL_WATCHES.iterator();
        while (iterator.hasNext()) {
            BoneMealWatch watch = iterator.next();
            if (watch.level() != level) continue;
            iterator.remove();
            BlockState grown = level.getBlockState(watch.pos());
            if (!(grown.getBlock() instanceof CropBlock crop) || crop.getAge(grown) <= watch.age()) continue;
            Player player = level.getPlayerByUUID(watch.player());
            if (player == null) continue;
            for (PetEntity pet : level.getEntitiesOfClass(PetEntity.class,
                new AABB(watch.pos()).inflate(8),
                p -> p.kind() == PetKind.FARMER && p.ownedBy(player)
                    && PetWork.inFarmArea(p, watch.pos()) && p.hasLineOfSight(player))) {
                pet.sawBoneMeal();
            }
        }
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PetRosterPackets.sendHighlights(player);
        }
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EnergySystem.onDisconnect(player.getUUID());
            CopySelection.cancel(player);
            BlueprintReset.clear(player);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
