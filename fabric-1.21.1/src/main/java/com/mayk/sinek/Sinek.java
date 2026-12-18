package com.mayk.sinek;

import java.util.EnumMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Sinek implements ModInitializer {
	public static final String MOD_ID = "pet";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static NeuralGraph NEURAL_GRAPH;
	public static final Map<PetKind, EntityType<PetEntity>> PET_TYPES = new EnumMap<>(PetKind.class);
	public static final Map<PetKind, Item> PET_EGGS = new EnumMap<>(PetKind.class);
	public static final Map<ChestRole, WorkChestBlock> WORK_CHESTS = new EnumMap<>(ChestRole.class);
	public static final BlockEntityType<WorkChestBlockEntity> WORK_CHEST_ENTITY;
    public static final FridgeBlock FRIDGE=Registry.register(BuiltInRegistries.BLOCK,id("buzdolabi"),
        new FridgeBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(2F,6F).noOcclusion()));
    public static final Item FRIDGE_ITEM=Registry.register(BuiltInRegistries.ITEM,id("buzdolabi"),new BlockItem(FRIDGE,new net.minecraft.world.item.Item.Properties()));
    public static final BlockEntityType<FridgeBlockEntity> FRIDGE_ENTITY=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("buzdolabi_entity"),
        BlockEntityType.Builder.of(FridgeBlockEntity::new,FRIDGE).build(null));
	public static final net.minecraft.world.inventory.MenuType<DepotMenu> DEPOT_MENU = Registry.register(
		BuiltInRegistries.MENU, id("ana_depo_menu"), new net.minecraft.world.inventory.MenuType<>(
			DepotMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    public static final net.minecraft.world.inventory.MenuType<FoodBasketMenu> FOOD_BASKET_MENU=Registry.register(
        BuiltInRegistries.MENU,id("yemek_sepeti_menu"),new net.minecraft.world.inventory.MenuType<>(FoodBasketMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
	private static final List<BoneMealWatch> BONE_MEAL_WATCHES = new ArrayList<>();
	private record BoneMealWatch(ServerLevel level, UUID player, BlockPos pos, int age) { }

	public static final EntityType<SinekEntity> SINEK_ENTITY = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(MOD_ID, "sinek"),
			FabricEntityTypeBuilder.create(MobCategory.AMBIENT, SinekEntity::new)
					.dimensions(EntityDimensions.fixed(0.35f, 0.3f))
					.trackRangeBlocks(32)
					.build()
	);
	public static final Item SINEK_EGG = Registry.register(
		BuiltInRegistries.ITEM, id("fly_spawn_egg"),
		new SpawnEggItem(SINEK_ENTITY, 0x765337, 0xbd2828, new net.minecraft.world.item.Item.Properties())
	);
	public static final Item SINIR_HARITASI = Registry.register(
		BuiltInRegistries.ITEM, id("sinir_haritasi"),
		new SinirHaritasiItem(new net.minecraft.world.item.Item.Properties().stacksTo(1))
	);
	public static final Item PET_MEMORY = Registry.register(
		BuiltInRegistries.ITEM, id("hafiza"), new PetMemoryItem(new net.minecraft.world.item.Item.Properties().fireResistant().stacksTo(1))
	);
	public static final Item COPY_WAND=Registry.register(BuiltInRegistries.ITEM,id("kopya_asasi"),new CopyWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final Item BLUEPRINT=Registry.register(BuiltInRegistries.ITEM,id("yapi_semasi"),new BlueprintItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final net.minecraft.world.inventory.MenuType<BlueprintCopyMenu> BLUEPRINT_COPY_MENU=Registry.register(BuiltInRegistries.MENU,id("blueprint_copy"),new net.minecraft.world.inventory.MenuType<>(BlueprintCopyMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    public static final Item BUILDER_WAND = Registry.register(BuiltInRegistries.ITEM,id("insaatci_asasi"),new BuilderWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
	public static final Item PET_WAND = Registry.register(
		BuiltInRegistries.ITEM, id("alan_araci"), new PetWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1))
	);
	public static final Item FOOD_WAND = Registry.register(
		BuiltInRegistries.ITEM, id("yemek_cubugu"), new FoodWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1))
	);
	public static final Item COURIER_WAND = Registry.register(
		BuiltInRegistries.ITEM, id("kargocu_asasi"), new CourierWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1))
	);
	public static final Item KEEPER_WAND = Registry.register(
        BuiltInRegistries.ITEM, id("bekci_asasi"), new KeeperWandItem(new net.minecraft.world.item.Item.Properties().stacksTo(1))
    );
	public static final Item PET_POUCH = Registry.register(
		BuiltInRegistries.ITEM, id("pet_kesesi"), new PetPouchItem(new net.minecraft.world.item.Item.Properties().fireResistant().stacksTo(1))
	);

    public static final Item CONCENTRATED_XP_BOTTLE = Registry.register(
        BuiltInRegistries.ITEM, id("yogun_xp_sisesi"),
        new ConcentratedExperienceBottleItem(new net.minecraft.world.item.Item.Properties()));

	static {
		for (ChestRole role : ChestRole.values()) {
			WorkChestBlock block = Registry.register(BuiltInRegistries.BLOCK, id(role.id),
				new WorkChestBlock(role, BlockBehaviour.Properties.ofFullCopy(Blocks.CHEST).noOcclusion().strength(2.5F)));
			WORK_CHESTS.put(role, block);
			Registry.register(BuiltInRegistries.ITEM, id(role.id),
				new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
		}
		WORK_CHEST_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("gorev_sandigi_entity"),
			BlockEntityType.Builder.of(WorkChestBlockEntity::new,
				WORK_CHESTS.values().toArray(new Block[0])).build(null));
		for (PetKind kind : PetKind.values()) {
			EntityType<PetEntity> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, id(kind.id),
				FabricEntityTypeBuilder.create(MobCategory.CREATURE,
					(EntityType<PetEntity> entityType, net.minecraft.world.level.Level level) ->
						new PetEntity(entityType, level, kind))
					.dimensions(kind == PetKind.MINER
						? EntityDimensions.fixed(0.42F, 0.42F)
					: EntityDimensions.fixed(0.65F, 0.65F))
                    .trackRangeChunks(EntityType.COW.clientTrackingRange()).build());
			PET_TYPES.put(kind, type);
			PET_EGGS.put(kind, Registry.register(BuiltInRegistries.ITEM, id(kind.id + "_spawn_egg"),
				new SpawnEggItem(type, kind.primaryColor, kind.secondaryColor, new net.minecraft.world.item.Item.Properties())));
		}
	}

	@Override
	public void onInitialize() {
		EnergySystem.register();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,id("mypets"),net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
            .title(net.minecraft.network.chat.Component.literal("MyPets"))
            .icon(()->new net.minecraft.world.item.ItemStack(PET_EGGS.get(PetKind.BUILDER)))
            .displayItems((parameters,entries)->{
                entries.accept(SINEK_EGG);PET_EGGS.values().forEach(entries::accept);
                for(Item tool:new Item[]{PET_WAND,BUILDER_WAND,COPY_WAND,BLUEPRINT,FOOD_WAND,COURIER_WAND,KEEPER_WAND,PET_POUCH,CONCENTRATED_XP_BOTTLE,PET_MEMORY,SINIR_HARITASI,FRIDGE_ITEM,EnergySystem.STATION_ITEM,EnergySystem.CABLE_ITEM}) entries.accept(tool);
                WORK_CHESTS.values().forEach(entries::accept);
            }).build());
		NEURAL_GRAPH = NeuralGraph.load();
		FabricDefaultAttributeRegistry.register(SINEK_ENTITY, SinekEntity.createAttributes());
		for (EntityType<PetEntity> type : PET_TYPES.values()) {
			FabricDefaultAttributeRegistry.register(type, PetEntity.createAttributes());
		}
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(SINEK_EGG));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> PET_EGGS.values().forEach(entries::accept));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(SINIR_HARITASI));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(PET_MEMORY);
			entries.accept(PET_WAND);
            entries.accept(BUILDER_WAND);entries.accept(COPY_WAND);entries.accept(BLUEPRINT);
			entries.accept(FOOD_WAND);
			entries.accept(COURIER_WAND);
            entries.accept(KEEPER_WAND);
			entries.accept(PET_POUCH);
            entries.accept(CONCENTRATED_XP_BOTTLE);
			entries.accept(WORK_CHESTS.get(ChestRole.FOOD));
            entries.accept(FRIDGE_ITEM);
            entries.accept(EnergySystem.STATION_ITEM);
            entries.accept(EnergySystem.CABLE_ITEM);
		});
		PetPayloads.registerClientbound();
		CopierPackets.register();
        PetPackets.register();
		PetRosterPackets.register();
		PetPouchPackets.register();
        ChestSortPackets.register();
		PetSpawning.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((level,chunk)->PetSpawning.loadedChunk(level,chunk.getPos()));
		PetEggLoot.register();
        net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.registerForBlockEntity((fridge,side)-> {
            var storage=fridge.getLevel()==null?fridge:FridgeBlock.inventory(fridge.getLevel(),fridge.getBlockPos());
            return storage==null?null:net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(storage,side);
        },FRIDGE_ENTITY);
        net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.registerForBlockEntity((chest, side) -> {
            if (chest.getLevel() instanceof ServerLevel level) {
                var inventory = WorkChestAccess.at(level, chest.getBlockPos());
                return inventory == null ? null : net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(inventory, side);
            }
            return net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(chest, side);
        }, WORK_CHEST_ENTITY);
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel serverLevel)
                ChestLifecycle.removed(serverLevel, pos, state);
		});
		UseBlockCallback.EVENT.register(PetWandItem::interact);
        UseBlockCallback.EVENT.register(BuilderWandItem::interact);
        UseBlockCallback.EVENT.register(CopyWandItem::interact);
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (!world.isClientSide && hand == InteractionHand.MAIN_HAND
				&& player.getItemInHand(hand).is(Items.BONE_MEAL)) {
				BlockState state = world.getBlockState(hit.getBlockPos());
				if (world instanceof ServerLevel serverLevel
					&& state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
					BONE_MEAL_WATCHES.add(new BoneMealWatch(serverLevel, player.getUUID(),
						hit.getBlockPos().immutable(), crop.getAge(state)));
				}
			}
			return InteractionResult.PASS;
		});
        ServerTickEvents.END_WORLD_TICK.register(level -> {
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
		});
		LOGGER.info("Meyve sinegi, dokuz pet ve sinir haritasi yuklendi.");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
