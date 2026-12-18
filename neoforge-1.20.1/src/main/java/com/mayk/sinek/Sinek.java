package com.mayk.sinek;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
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

    public Sinek() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        EnergyPetBiomeModifier.SERIALIZERS.register(modBus);
        modBus.addListener(Sinek::onRegister);
        modBus.addListener(Sinek::onAttributes);
        modBus.addListener(Sinek::onSpawnPlacements);
        modBus.addListener(Sinek::onCreativeTabs);
        modBus.addListener(Sinek::onCommonSetup);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SinekClient.register(modBus));

        MinecraftForge.EVENT_BUS.addListener(Sinek::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Sinek::onBlockBreak);
        MinecraftForge.EVENT_BUS.addListener(Sinek::onRightClickBlock);
        MinecraftForge.EVENT_BUS.addListener(Sinek::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(Sinek::onPlayerLogin);
        MinecraftForge.EVENT_BUS.addListener(Sinek::onPlayerLogout);
        MinecraftForge.EVENT_BUS.addListener(PetEggLoot::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(PetEggLoot::onLootTableLoad);
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            FRIDGE = new FridgeBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).strength(2F, 6F).noOcclusion());
            helper.register(id("buzdolabi"), FRIDGE);

            EnergySystem.STATION = new EnergyStationBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                .strength(3F).noOcclusion().lightLevel(state -> state.getValue(EnergyStationBlock.ACTIVE) ? 8 : 0));
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION);

            EnergySystem.CABLE = new EnergyCableBlock(BlockBehaviour.Properties.copy(Blocks.COPPER_BLOCK)
                .strength(1F).noOcclusion());
            helper.register(id("pet_enerji_kablosu"), EnergySystem.CABLE);

            for (ChestRole role : ChestRole.values()) {
                WorkChestBlock block = new WorkChestBlock(role,
                    BlockBehaviour.Properties.copy(Blocks.CHEST).noOcclusion().strength(2.5F));
                WORK_CHESTS.put(role, block);
                helper.register(id(role.id), block);
            }
        });

        event.register(Registries.ENTITY_TYPE, helper -> {
            SINEK_ENTITY = EntityType.Builder.<SinekEntity>of(SinekEntity::new, MobCategory.AMBIENT)
                .sized(0.35f, 0.3f)
                .clientTrackingRange(2)
                .build(id("sinek").toString());
            helper.register(id("sinek"), SINEK_ENTITY);

            for (PetKind kind : PetKind.values()) {
                EntityType<PetEntity> type = EntityType.Builder.<PetEntity>of(
                    (EntityType<PetEntity> entityType, Level level) -> new PetEntity(entityType, level, kind),
                    MobCategory.CREATURE)
                    .sized(kind == PetKind.MINER ? 0.42F : 0.65F, kind == PetKind.MINER ? 0.42F : 0.65F)
                    .clientTrackingRange(EntityType.COW.clientTrackingRange())
                    .build(id(kind.id).toString());
                PET_TYPES.put(kind, type);
                helper.register(id(kind.id), type);
            }
        });

        event.register(Registries.ITEM, helper -> {
            FRIDGE_ITEM = new BlockItem(FRIDGE, new Item.Properties());
            helper.register(id("buzdolabi"), FRIDGE_ITEM);

            EnergySystem.STATION_ITEM = new BlockItem(EnergySystem.STATION, new Item.Properties());
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION_ITEM);

            EnergySystem.CABLE_ITEM = new BlockItem(EnergySystem.CABLE, new Item.Properties());
            helper.register(id("pet_enerji_kablosu"), EnergySystem.CABLE_ITEM);

            SINEK_EGG = new ForgeSpawnEggItem(() -> SINEK_ENTITY, 0x765337, 0xbd2828, new Item.Properties());
            helper.register(id("fly_spawn_egg"), SINEK_EGG);

            SINIR_HARITASI = new SinirHaritasiItem(new Item.Properties().stacksTo(1));
            helper.register(id("sinir_haritasi"), SINIR_HARITASI);

            PET_MEMORY = new PetMemoryItem(new Item.Properties().stacksTo(1));
            helper.register(id("hafiza"), PET_MEMORY);

            COPY_WAND = new CopyWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("kopya_asasi"), COPY_WAND);

            BLUEPRINT = new BlueprintItem(new Item.Properties().stacksTo(1));
            helper.register(id("yapi_semasi"), BLUEPRINT);

            BUILDER_WAND = new BuilderWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("insaatci_asasi"), BUILDER_WAND);

            PET_WAND = new PetWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("alan_araci"), PET_WAND);

            FOOD_WAND = new FoodWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("yemek_cubugu"), FOOD_WAND);

            COURIER_WAND = new CourierWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("kargocu_asasi"), COURIER_WAND);

            KEEPER_WAND = new KeeperWandItem(new Item.Properties().stacksTo(1));
            helper.register(id("bekci_asasi"), KEEPER_WAND);

            PET_POUCH = new PetPouchItem(new Item.Properties().stacksTo(1));
            helper.register(id("pet_kesesi"), PET_POUCH);

            CONCENTRATED_XP_BOTTLE = new ConcentratedExperienceBottleItem(new Item.Properties());
            helper.register(id("yogun_xp_sisesi"), CONCENTRATED_XP_BOTTLE);

            for (ChestRole role : ChestRole.values()) {
                WorkChestBlock block = WORK_CHESTS.get(role);
                Item item = role == ChestRole.FOOD
                    ? new BlockItem(block, new Item.Properties())
                    : new WorkChestBlockItem(block, new Item.Properties());
                helper.register(id(role.id), item);
            }

            for (PetKind kind : PetKind.values()) {
                Item egg = new ForgeSpawnEggItem(() -> PET_TYPES.get(kind), kind.primaryColor, kind.secondaryColor, new Item.Properties()) {
                    @Override
                    public int getColor(int tintIndex) {
                        return 0xFFFFFF;
                    }
                };
                PET_EGGS.put(kind, egg);
                helper.register(id(kind.id + "_spawn_egg"), egg);
            }
        });

        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
            WORK_CHEST_ENTITY = BlockEntityType.Builder.of(WorkChestBlockEntity::new,
                WORK_CHESTS.values().toArray(new Block[0])).build(null);
            helper.register(id("gorev_sandigi_entity"), WORK_CHEST_ENTITY);

            FRIDGE_ENTITY = BlockEntityType.Builder.of(FridgeBlockEntity::new, FRIDGE).build(null);
            helper.register(id("buzdolabi_entity"), FRIDGE_ENTITY);

            EnergySystem.STATION_ENTITY = BlockEntityType.Builder.of(EnergyStationBlockEntity::new, EnergySystem.STATION).build(null);
            helper.register(id("jenerator_istasyonu"), EnergySystem.STATION_ENTITY);

            EnergySystem.CABLE_ENTITY = BlockEntityType.Builder.of(EnergyCableBlockEntity::new, EnergySystem.CABLE).build(null);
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
            SinekNetwork.register();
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

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        InteractionHand hand = event.getHand();
        var hit = event.getHitVec();
        InteractionResult result = EnergySystem.onUseBlock(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = PetWandItem.interact(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = BuilderWandItem.interact(player, level, hand, hit);
        if (result == InteractionResult.PASS) result = CopyWandItem.interact(player, level, hand, hit);
        if (result != InteractionResult.PASS) {
            event.setCanceled(true);
            event.setCancellationResult(result);
            return;
        }
        if (!level.isClientSide && hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).is(Items.BONE_MEAL)) {
            BlockState state = level.getBlockState(hit.getBlockPos());
            if (level instanceof ServerLevel serverLevel && state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                BONE_MEAL_WATCHES.add(new BoneMealWatch(serverLevel, player.getUUID(), hit.getBlockPos().immutable(), crop.getAge(state)));
            }
        }
    }

    private static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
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

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
