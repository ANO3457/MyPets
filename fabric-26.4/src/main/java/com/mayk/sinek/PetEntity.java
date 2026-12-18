package com.mayk.sinek;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Server-authoritative flying companions and their profession state. */
public class PetEntity extends TamableAnimal {
    private boolean localOutline;
    public void setLocalOutline(boolean enabled) { localOutline = enabled; }
    @Override public boolean isCurrentlyGlowing() {
        return (level().isClientSide() && localOutline) || super.isCurrentlyGlowing();
    }
    private static final EntityDataAccessor<Boolean> FOLLOW = SynchedEntityData.defineId(PetEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WORK_ENABLED = SynchedEntityData.defineId(PetEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CELEBRATING = SynchedEntityData.defineId(PetEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRYING_CARGO = SynchedEntityData.defineId(PetEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ENERGY_UPGRADE=SynchedEntityData.defineId(PetEntity.class,EntityDataSerializers.INT);
    int energyUpgradeVisual() {return entityData.get(ENERGY_UPGRADE);}
    private static final EntityDataAccessor<Boolean> ENERGY_ACTIVE=SynchedEntityData.defineId(PetEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STONE_GENERATOR=SynchedEntityData.defineId(PetEntity.class,EntityDataSerializers.BOOLEAN);
    boolean stoneGenerator() {return kind==PetKind.MINER && entityData.get(STONE_GENERATOR);}
    void stoneGenerator(boolean value) {entityData.set(STONE_GENERATOR,value);}
    boolean isGeneratingEnergy() {return entityData.get(ENERGY_ACTIVE);}
    void generatingEnergy(boolean value) {entityData.set(ENERGY_ACTIVE,value);}
    private int celebrationEnds;
    public boolean isCelebrating() { return entityData.get(CELEBRATING); }
    public boolean isCarryingCargo() { return entityData.get(CARRYING_CARGO); }

    private final PetKind kind;
    private final BuilderState builder=new BuilderState();
    private final CopierJob copier=new CopierJob();
    CopierJob copier() {return copier;}
    BuilderState builder() {return builder;}
    private final MinerGeneratorState generator=new MinerGeneratorState();
    MinerGeneratorState generator() {return generator;}
    private final EnergyPetState energy=new EnergyPetState();
    EnergyPetState energy() {return energy;}
    private final SimpleContainer inventory = new SimpleContainer(18);
    private final SimpleContainer foodInventory = new SimpleContainer(3);
    private final Set<Long> courierDisabled = new HashSet<>();
    private final Map<Long, Integer> courierReserves = new HashMap<>();
    private final Map<String, Integer> animalLimits = new HashMap<>();
    private final Set<String> protectedAnimals = new HashSet<>();
    private final Map<String, Integer> discoveries = new HashMap<>();
    private final Map<String, Integer> miningMaterials = new HashMap<>();
    private final Map<String, Integer> workRewards = new HashMap<>();
    private final Map<String, Long> growthTicks = new HashMap<>();
    private final Map<String, Integer> growthSamples = new HashMap<>();
    private final Set<String> disabled = new HashSet<>();
    private final Set<Long> miningVisited = new HashSet<>();
    private final Set<Long> miningSkipped = new HashSet<>();
    private final Set<Long> woodPlantingSites = new HashSet<>();
    Set<Long> woodPlantingSites() { return woodPlantingSites; }
    private final List<BlockPos> miningTrail = new ArrayList<>();
    private final Map<Long, Long> plantedAt = new HashMap<>();
    private final Map<Long, net.minecraft.world.level.block.state.BlockState> farmerReplants = new HashMap<>();
    Map<Long, net.minecraft.world.level.block.state.BlockState> farmerReplants() {return farmerReplants;}
    private final NeuralBrain neuralBrain;
    private BlockPos cornerOne;
    private BlockPos cornerTwo;
    private BlockPos chestPos;
    private BlockPos ingredientPos;
    private boolean chestLinksInitialized;
    private BlockPos foodBasketPos;
    private int alchemyPoints;
    private int alchemyHalfRemainder;
    private long alchemyNextTick;
    private boolean ingredientSelection;
    private BlockPos miningMemoryOne;
    private BlockPos miningMemoryTwo;
    private String miningMemoryDimension = "";
    private String priority = "";
    private String crop = "auto";
    private String status = "Bekliyor";
    private int boneMealObservations;
    private int workCursor;
    private int fruitlessMining;
    private int dopamine;
    private int workUrge = 20;
    private String workCraving = "";
    private int cravingStrength;
    private int workExperience;
    private long workEvents;
    long workEvents() { return workEvents; }
    private final ChunkKeeper keeper = new ChunkKeeper();
    ChunkKeeper keeper() { return keeper; }
    private boolean plantSaplings = true;
    private boolean collectLeaves;
    private boolean collectEggs;
    private final Set<String> disabledSaplings = new HashSet<>();
    private final Set<String> knownSaplings = new HashSet<>();
    Set<String> knownSaplings() { return knownSaplings; }
    private final Set<Long> woodLeaves = new HashSet<>();
    Set<Long> woodLeaves() { return woodLeaves; }
    Set<String> disabledSaplings() { return disabledSaplings; }
    boolean collectLeaves() { return collectLeaves; }
    void collectLeaves(boolean value) { collectLeaves=value; }
    boolean collectEggs() { return collectEggs; }
    void collectEggs(boolean value) { collectEggs=value; }
    private boolean slaughter;
    private boolean cookMeat;
    private boolean useLooting = true;
    private int miningTripMode;
    private int miningTripCursor;
    private long miningWorkStarted;
    private long miningLastWorkTick;
    private int miningTripMinutes = 2;
    private int miningSurveyIndex;
    private int miningFloor = Integer.MIN_VALUE;
    int miningFloor() { return Math.max(level().getMinY()+5,miningFloor); }
    void miningFloor(int value) { miningFloor=value; }
    private boolean deathHandled;
    private int miningEmbeddedTicks;
    int miningEmbeddedTicks() { return miningEmbeddedTicks; }
    void miningEmbeddedTicks(int ticks) { miningEmbeddedTicks=ticks; }
    private BlockPos workTarget;
    private int satiety = 100;
    private boolean eatingToFull;
    private long nextMealTick;
    boolean eatingToFull() {return eatingToFull;}
    void eatingToFull(boolean value) {eatingToFull=value;}
    long nextMealTick() {return nextMealTick;}
    void nextMealTick(long value) {nextMealTick=value;}
    private int hungerTicks;
    private int hungerNotice;
    private boolean foodDetour;

    public int satiety() { return satiety; }
    public void satiety(int value) { satiety=PetCompat.clamp(value,0,100); }
    int hungerTicks() { return hungerTicks; }
    void hungerTicks(int value) { hungerTicks=Math.max(0,value); }
    int hungerNotice() { return hungerNotice; }
    void hungerNotice(int value) { hungerNotice=value; }
    boolean foodDetour() { return foodDetour; }
    void foodDetour(boolean value) { foodDetour=value; }
    boolean foodBasketAvailable(ServerLevel level) {
        if(foodBasketPos==null) return false;
        var role=ChestRegistry.get(level.getServer()).at(level,foodBasketPos);
        return role!=null && role.role()==ChestRole.FOOD;
    }
    void clearTransportAssignments() {
        if(kind==PetKind.COPIER) {copier.confirmed=copier.finished=false;copier.origin=null;copier.completed.clear();copier.cursor=copier.placed=0;}
        if(kind.constructor()) builder.resetArea();
        if(kind==PetKind.ENERGY) EnergySystem.unbind(this);
        PetWork.cancelAnimations(this); FoodSupply.cancel(this);
        if(level() instanceof ServerLevel level) PetRosterData.get(level.getServer()).remove(this);
        keeper.clear();
        cornerOne=null;cornerTwo=null;chestPos=null;ingredientPos=null;foodBasketPos=null;
        miningMemoryOne=null;miningMemoryTwo=null;miningMemoryDimension="";
        resetMiningMemory(); PetWork.clearMiningState(this);
        PetWork.clearFarmerState(this); PetWork.clearWoodState(this);
        courierReserves.clear();courierDisabled.clear();plantedAt.clear();farmerReplants.clear();
        woodLeaves.clear();
        workCursor=0;workTarget=null;ingredientSelection=false;foodDetour=false;
        status="Yeni konum: alanı ve sandığı tekrar ata";
    }
    void resumeTransportTimers(long capturedAt, long miningElapsed, long alchemyDelay) {
        long now=level().getGameTime();
        alchemyNextTick=now+Math.max(0,alchemyDelay);
        if(kind==PetKind.MINER && miningWorkStarted>0) {
            miningWorkStarted=now-Math.max(0,miningElapsed);miningLastWorkTick=now;
        }
        long delta=now-capturedAt;
        plantedAt.replaceAll((position,time)->time+delta);
    }

    public PetEntity(EntityType<? extends TamableAnimal> type, Level level, PetKind kind) {
        super(type, level);
        this.kind = kind;
        this.moveControl = kind == PetKind.MINER ? new MinerFlightControl(this) : new WorkerFlightControl(this);
        this.setNoGravity(true);
        if (kind == PetKind.MINER) setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER, 0F);
        this.neuralBrain = Sinek.NEURAL_GRAPH == null ? null : new NeuralBrain(Sinek.NEURAL_GRAPH);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.26D)
            .add(Attributes.FLYING_SPEED, 0.34D)
            .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override protected int decreaseAirSupply(int air) { return kind == PetKind.MINER ? air : super.decreaseAirSupply(air); }
    @Override public boolean isFood(ItemStack stack) { return false; }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor access,
        net.minecraft.world.DifficultyInstance difficulty,net.minecraft.world.entity.EntitySpawnReason reason,
        net.minecraft.world.entity.SpawnGroupData group) {
        var result=super.finalizeSpawn(access,difficulty,reason,group);
        if(reason==net.minecraft.world.entity.EntitySpawnReason.NATURAL) PetSpawning.recordNaturalSpawn(this);
        return result;
    }
    @Override public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return (kind==PetKind.MINER || kind==PetKind.WOODCUTTER || isTame() && workEnabled() && hasWorkLocation() && miningEmbeddedTicks()>0)
                && source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
            || kind==PetKind.FARMER && workLevel()>=1 && source.is(FarmerSafety.DAMAGE)
            || super.isInvulnerableTo(level, source);
    }
    @Override public boolean addEffect(net.minecraft.world.effect.MobEffectInstance effect,net.minecraft.world.entity.Entity cause) {
        if(kind==PetKind.FARMER && workLevel()>=1 && cause==null
            && (effect.getEffect()==net.minecraft.world.effect.MobEffects.POISON || effect.getEffect()==net.minecraft.world.effect.MobEffects.WITHER)
            && FarmerSafety.touching(this)) return false;
        return super.addEffect(effect,cause);
    }
    @Override public boolean isPushedByFluid() { return kind != PetKind.MINER && !PetFlightPath.active(this) && super.isPushedByFluid(); }
    @Override protected float getFlyingSpeed() {
        // LivingEntity otherwise caps unmounted air acceleration at 0.02, regardless of navigation speed.
        if(isTame() && shouldFollowOwner() && !getNavigation().isDone())
            return Math.max(super.getFlyingSpeed(),Math.min(.055F,getSpeed()*.042F));
        return super.getFlyingSpeed();
    }
    @Override public void travel(Vec3 input) {
        if (kind == PetKind.MINER && isInWater()) {
            if (isLocalInstanceAuthoritative()) {
                moveRelative(0.05F, input);
                move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(0.85D));
            }
            calculateEntityAnimation(false);
        } else super.travel(input);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FOLLOW, true);
        data.define(WORK_ENABLED, true);
        data.define(CELEBRATING, false);
        data.define(CARRYING_CARGO, false);
        data.define(ENERGY_UPGRADE,0);
        data.define(ENERGY_ACTIVE,false);
        data.define(STONE_GENERATOR,false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanFloat(true);
        return navigation;
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public Animal getBreedOffspring(ServerLevel level, net.minecraft.world.entity.AgeableMob other) {
        return null;
    }

    // Wild pets are passive animals too: unloading saves them, distance never deletes them.
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }

    public PetKind kind() { return kind; }
    public boolean follows() { return entityData.get(FOLLOW); }
    public boolean workEnabled() { return entityData.get(WORK_ENABLED); }
    public boolean hasWorkLocation() {
        if(kind==PetKind.ENERGY) return energy.here(this);
        return kind == PetKind.LOADER ? !keeper.chunks.isEmpty() : chestPos != null && (!kind.requiresWorkArea() || areaVolume() > 0);
    }
    public boolean shouldFollowOwner() {
        return follows() && (!workEnabled() || !hasWorkLocation());
    }
    public SimpleContainer inventory() { return inventory; }
    public SimpleContainer foodInventory() { return foodInventory; }
    public Set<Long> courierDisabled() { return courierDisabled; }
    public int courierReserve(long source) {
        int reserve = courierReserves.getOrDefault(source, 0);
        if (level() instanceof ServerLevel level) {
            ChestRegistry.Entry entry = ChestRegistry.get(level.getServer()).at(level, BlockPos.of(source));
            if (entry != null && entry.partner() != null)
                reserve = Math.max(reserve, courierReserves.getOrDefault(entry.partner().asLong(), 0));
        }
        return reserve;
    }
    public void cycleCourierReserve(long source) {
        int current = courierReserve(source);
        if (level() instanceof ServerLevel level) {
            ChestRegistry.Entry entry = ChestRegistry.get(level.getServer()).at(level, BlockPos.of(source));
            if (entry != null && entry.partner() != null) courierReserves.remove(entry.partner().asLong());
        }
        courierReserves.put(source, current == 0 ? 16 : current == 16 ? 32 : current == 32 ? 64 : 0);
    }
    public int animalLimit(String species) { return animalLimits.getOrDefault(species, 8); }
    public void animalLimit(String species, int limit) { animalLimits.put(species, PetCompat.clamp(limit, 0, 64)); }
    public boolean speciesSlaughter(String species) {return !protectedAnimals.contains(species);}
    public void speciesSlaughter(String species,boolean value) {if(value) protectedAnimals.remove(species);else protectedAnimals.add(species);}
    public BlockPos ingredientPos() { return ingredientPos; }
    public BlockPos foodBasketPos() { return foodBasketPos; }
    public int alchemyPoints() { return alchemyPoints; }
    public void alchemyPoints(int value) { alchemyPoints = Math.max(0, value); }
    int alchemyHalfRemainder() {return alchemyHalfRemainder;}
    void addAlchemyHalfUnits(int units) {
        long total=Math.max(0,units)+(long)alchemyHalfRemainder;
        alchemyPoints=(int)Math.min(Integer.MAX_VALUE,(long)alchemyPoints+total/2);
        alchemyHalfRemainder=(int)(total%2);
    }
    public long alchemyNextTick() { return alchemyNextTick; }
    public void alchemyNextTick(long value) { alchemyNextTick = value; }
    public boolean ingredientSelection() { return ingredientSelection; }
    public void ingredientSelection(boolean value) { ingredientSelection = value; }
    public Map<String, Integer> discoveries() { return discoveries; }
    public Map<String, Integer> miningMaterials() { return miningMaterials; }
    public Set<String> disabled() { return disabled; }
    public String priority() { return priority; }
    public String crop() { return crop; }
    public String status() { return status; }
    public BlockPos cornerOne() { return cornerOne; }
    public BlockPos cornerTwo() { return cornerTwo; }
    public BlockPos chestPos() { return chestPos; }
    public boolean knowsBoneMeal() { return boneMealObservations >= 3; }
    public int boneMealObservations() { return boneMealObservations; }
    public int workCursor() { return workCursor; }
    public void workCursor(int value) { workCursor = value; }
    public int fruitlessMining() { return fruitlessMining; }
    public void fruitlessMining(int value) { fruitlessMining = value; }
    public int dopamine() { return dopamine; }
    public int workUrge() { return workUrge; }
    public double cravingBonus(String key) { return workCraving.equals(key) ? workUrge * .25 : 0; }
    public int workExperience() { return workExperience; }
    public boolean plantSaplings() { return plantSaplings; }
    public void plantSaplings(boolean value) { plantSaplings = value; }
    public boolean slaughter() { return slaughter; }
    public void slaughter(boolean value) { slaughter = value; }
    public boolean cookMeat() { return cookMeat; }
    public void cookMeat(boolean value) { cookMeat = value; }
    public boolean useLooting() { return useLooting; }
    public void useLooting(boolean value) { useLooting = value; }
    public int workLevel() {
        return PetMastery.fromExperience(kind,workExperience);
    }
    public int workReward(String key) { return workRewards.getOrDefault(key, 0); }
    public void rewardWork(String key, int amount) {
        if (amount <= 0) return;
        workEvents++;
        int reward = Math.min(amount, 32);int previousLevel=workLevel();
        dopamine = Math.min(100, dopamine + reward);
        workUrge = WorkMotivation.satisfy(workUrge, reward);
        if ((key.startsWith("ore:") || key.startsWith("wood:") || key.startsWith("crop:")) && reward >= cravingStrength) {
            workCraving = key; cravingStrength = reward;
        }
        workExperience = Math.min(1_000_000, workExperience + reward);
        if(workLevel()>previousLevel) ChestMastery.sync(this);
        workRewards.merge(key, reward, (oldValue, added) -> Math.min(10_000, oldValue + added));
        if (!level().isClientSide()) {
            celebrationEnds = tickCount + 24;
            entityData.set(CELEBRATING, true);
        }
    }
    public int workInterval() {
        int base = kind == PetKind.MINER ? 3 : 10;
        if (workLevel() >= 1) base--;
        if (workLevel() >= 2 && kind != PetKind.MINER) base--;
        if (workLevel() >= 3 && kind != PetKind.MINER) base--;
        if (dopamine >= 20) base--;
        if (dopamine >= 60 && kind != PetKind.MINER) base--;
        return Math.max(kind == PetKind.MINER ? 2 : 6, base);
    }
    public void status(String value) { status = value; }
    public BlockPos workTarget() { return workTarget; }
    public void workTarget(BlockPos pos) { workTarget = pos; }
    public Map<Long, Long> plantedAt() { return plantedAt; }
    public Set<Long> miningVisited() { return miningVisited; }
    public Set<Long> miningSkipped() { return miningSkipped; }
    public List<BlockPos> miningTrail() { return miningTrail; }
    public int miningTripMode() { return miningTripMode; }
    public void miningTripMode(int value) { miningTripMode = value; }
    public int miningTripCursor() { return miningTripCursor; }
    public void miningTripCursor(int value) { miningTripCursor = value; }
    public long miningWorkStarted() { return miningWorkStarted; }
    public int miningTripMinutes() { return miningTripMinutes; }
    public int miningSurveyIndex() { return miningSurveyIndex; }
    public void miningSurveyIndex(int value) { miningSurveyIndex = Math.max(0, value); }
    public long miningTripTicks() { return miningTripMinutes * 1200L; }
    public void setMiningTripMinutes(int minutes) {
        miningTripMinutes = PetCompat.clamp(minutes, 1, PetJobRules.MAX_MINING_MINUTES);
        if (miningTripMode == 0 && !level().isClientSide()) {
            miningWorkStarted = level().getGameTime();
            miningLastWorkTick = level().getGameTime();
        }
    }
    public boolean miningClockActive() {
        return workEnabled() && hasWorkLocation() && satiety>0 && !foodDetour && miningTripMode == 0 && miningLastWorkTick > 0
            && level().getGameTime() - miningLastWorkTick <= 20;
    }
    public int remainingMiningSeconds() {
        long elapsed = miningWorkStarted <= 0 ? 0 : Math.max(0L,
            (miningClockActive() ? level().getGameTime() : miningLastWorkTick) - miningWorkStarted);
        return PetJobRules.remainingMiningSeconds(miningTripMinutes, elapsed);
    }
    public void miningWorkStarted(long value) { miningWorkStarted = value; }
    public long miningLastWorkTick() { return miningLastWorkTick; }
    public void miningLastWorkTick(long value) { miningLastWorkTick = value; }
    public void resetMiningTrip() {
        miningTrail.clear();
        miningTripMode = 0;
        miningTripCursor = 0;
        miningWorkStarted = 0;
        miningLastWorkTick = 0;
    }
    public void resetMiningMemory() {
        miningSurveyIndex = 0;
        miningFloor=Integer.MIN_VALUE;
        miningVisited.clear();
        miningSkipped.clear();
        resetMiningTrip();
    }
    public long averageGrowth(String cropId) { return growthTicks.getOrDefault(cropId, 0L); }
    public double flightSpeed() {
        double rewardBoost = dopamine * 0.0015D;
        double speed = 1.1D + rewardBoost;
        if (neuralBrain != null) {
            NeuralBrain.MotorOutput motor = neuralBrain.output();
            speed += PetCompat.clamp((motor.leftFlight() + motor.rightFlight()) * 0.004D, 0.0D, 0.25D);
        }
        if(kind()==PetKind.COPIER)return speed*new double[]{1,1.15,1.35,1.65}[workLevel()];
        return kind() == PetKind.MINER ? speed * 1.85D : speed;
    }
    double followSpeed(Player owner) {
        double distance=distanceToSqr(owner);
        return distance>12*12?3.6D:distance>6*6?2.8D:1.7D;
    }

    // 26.x stores the owner as an EntityReference; keep the old UUID accessors used across the mod.
    public java.util.@org.jspecify.annotations.Nullable UUID getOwnerUUID() {
        var owner = getOwnerReference();
        return owner == null ? null : owner.getUUID();
    }
    public void setOwnerUUID(java.util.@org.jspecify.annotations.Nullable UUID id) {
        setOwnerReference(id == null ? null : net.minecraft.world.entity.EntityReference.of(id));
    }
    public net.minecraft.world.entity.item.@org.jspecify.annotations.Nullable ItemEntity spawnAtLocation(ItemStack stack) {
        return level() instanceof ServerLevel server ? spawnAtLocation(server, stack) : null;
    }

    /** Old LivingEntity.swing(hand): animate for watching players. */
    public void swing(net.minecraft.world.InteractionHand hand) {
        swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
    }

    public boolean ownedBy(Player player) {
        return isTame() && getOwnerUUID() != null && getOwnerUUID().equals(player.getUUID());
    }

    public void setFollowing(boolean value) { entityData.set(FOLLOW, value); }
    public void setWorkEnabled(boolean value) {
        boolean changed=workEnabled()!=value;
        entityData.set(WORK_ENABLED, value);
        if(changed && !level().isClientSide()) {getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);}
        if (value && kind == PetKind.ALCHEMIST && hasWorkLocation() && !level().isClientSide())
            getNavigation().stop(); // Drop any previous owner-follow path immediately.
        if (!value && !level().isClientSide()) {
            getNavigation().stop();getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);setDeltaMovement(Vec3.ZERO);
            PetWorkChunks.forget(this);
            PetWork.cancelAnimations(this);
            FoodSupply.cancel(this);
            if (kind == PetKind.MINER && miningTripMode == 0) {
                miningWorkStarted = 0;
                miningLastWorkTick = 0;
            }
        }
    }
    public void setCrop(String value) { crop = value; }
    public void setPriority(String value) { priority = value; }

    public void releaseFromRoster() {
        if (!(level() instanceof ServerLevel serverLevel)) return;
        if(kind==PetKind.ENERGY) EnergySystem.unbind(this);
        PetRosterData.get(serverLevel.getServer()).remove(this);
        setTame(false, true);
        setOwnerUUID(null);
        setFollowing(false);
        setWorkEnabled(false);
        getNavigation().stop();
    }

    public void killFromRoster() {
        if (level().isClientSide() || deathHandled) return;
        setHealth(0.0F);
        die(damageSources().generic());
    }

    public void setArea(BlockPos one, BlockPos two) {
        if(kind.constructor()) builder.resetArea();
        areaRevision++;
        WorkerRoutes.invalidate(this);
        farmerReplants.clear();
        if (!level().isClientSide()) PetWork.cancelAnimations(this);
        if (kind == PetKind.FARMER && !level().isClientSide()) PetWork.clearFarmerState(this);
        if (kind == PetKind.FARMER && !level().isClientSide()) FarmerSettings.clear(this);
        if (kind == PetKind.WOODCUTTER && !level().isClientSide()) PetWork.clearWoodState(this);
        if (kind == PetKind.MINER && !stoneGenerator()) {
            int bottom = Math.min(Math.min(one.getY(), two.getY()), level().getMinY() + 5);
            if (bottom < Math.min(one.getY(), two.getY())) {
                if (one.getY() <= two.getY()) one = new BlockPos(one.getX(), bottom, one.getZ());
                else two = new BlockPos(two.getX(), bottom, two.getZ());
            }
        }
        if (kind == PetKind.MINER) {
            if (!sameMiningArea(one, two, miningMemoryOne, miningMemoryTwo)
                && !extendsMiningArea(one, two, miningMemoryOne, miningMemoryTwo)) resetMiningMemory();
            miningMemoryOne = one.immutable();
            miningMemoryTwo = two.immutable();
            miningMemoryDimension = level().dimension().identifier().toString();
            PetWork.clearMiningState(this);
        }
        cornerOne = one.immutable();
        cornerTwo = two.immutable();
        workCursor = 0;
        workTarget = null;
        status = "Alan belirlendi";
    }

    private int areaRevision;
    int areaRevision() { return areaRevision; }

    /** Reset assignments, never progression, carried goods or the shared food link. */
    void resetAssignment(boolean wholeJob) {
        if(kind==PetKind.COPIER) {copier.confirmed=copier.finished=false;copier.completed.clear();copier.cursor=copier.placed=0;}
        if(kind.constructor()) builder.resetArea();
        if(!wholeJob && !kind.requiresWorkArea() && kind!=PetKind.LOADER) return;
        areaRevision++;
        PetWork.cancelAnimations(this);FoodSupply.cancel(this);CaretakerEggs.clear(this);
        WorkerRoutes.invalidate(this);getNavigation().stop();setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        cornerOne=null;cornerTwo=null;keeper.clear();workCursor=0;workTarget=null;
        miningMemoryOne=null;miningMemoryTwo=null;miningMemoryDimension="";
        plantedAt.clear();farmerReplants.clear();PetWork.clearFarmerState(this);FarmerSettings.clear(this);
        PetWork.clearWoodState(this);resetMiningMemory();resetMiningTrip();PetWork.clearMiningState(this);
        if(wholeJob) {
            if(kind==PetKind.ENERGY) EnergySystem.unbind(this);
            setWorkEnabled(false);applyChestAssignments(null,null);ingredientSelection=false;
            courierReserves.clear();courierDisabled.clear();
            if(level() instanceof ServerLevel server) {
                ChestLifecycle.detach(server.getServer(),getUUID());
                PetRosterData.get(server.getServer()).clearJobSelections(getUUID());
            }
        }
        PetWorkChunks.forget(this);
        status=kind==PetKind.LOADER?"Chunk seçimi sıfırlandı; yeni chunk seç":wholeJob?"Görev sıfırlandı; görev bağlantılarını tekrar ata":"Alan sıfırlandı; yeni alan seç";
        if(level() instanceof ServerLevel server && isTame()) PetRosterData.get(server.getServer()).track(this);
    }

    // A selection on the barn floor includes the animals standing above it.
    // Applied to old saves too; the roof never blocks area discovery.
    int areaMaxY() {
        if(cornerOne==null || cornerTwo==null) return 0;
        int max=Math.max(cornerOne.getY(),cornerTwo.getY());
        return kind==PetKind.CARETAKER?Math.max(max,Math.min(cornerOne.getY(),cornerTwo.getY())+4):max;
    }
    net.minecraft.world.phys.AABB workAreaBox() {
        return new net.minecraft.world.phys.AABB(Math.min(cornerOne.getX(),cornerTwo.getX()),Math.min(cornerOne.getY(),cornerTwo.getY()),Math.min(cornerOne.getZ(),cornerTwo.getZ()),
            Math.max(cornerOne.getX(),cornerTwo.getX())+1,areaMaxY()+1,Math.max(cornerOne.getZ(),cornerTwo.getZ())+1);
    }

    public void setChest(BlockPos pos) {
        if(level() instanceof ServerLevel server && !ChestMastery.canAssign(server,pos,workLevel())) {status="Sandığın ustalık kademesi bu petten yüksek";return;}
        BlockPos previous = chestPos;
        applyChestAssignments(pos.immutable(), ingredientPos);
        ChestLifecycle.assigned(this, previous);
        status = "Sandık belirlendi";
    }

    public void setIngredientChest(BlockPos pos) {
        if(level() instanceof ServerLevel server && !ChestMastery.canAssign(server,pos,workLevel())) {status="Sandığın ustalık kademesi bu petten yüksek";return;}
        BlockPos previous = ingredientPos;
        applyChestAssignments(chestPos, pos.immutable());
        ChestLifecycle.assigned(this, previous);
        status = "Simya malzeme sandığı belirlendi";
    }
    void applyChestAssignments(BlockPos main, BlockPos input) {
        if (java.util.Objects.equals(chestPos, main) && java.util.Objects.equals(ingredientPos, input)) return;
        if (!level().isClientSide()) {
            PetWork.cancelAnimations(this);
            getNavigation().stop();
            workTarget = null;
            if (kind == PetKind.MINER && !java.util.Objects.equals(chestPos, main)) {
                resetMiningTrip();
                PetWork.clearMiningState(this);
            }
            if (kind == PetKind.WOODCUTTER) PetWork.clearWoodState(this);
            if (kind == PetKind.FARMER) PetWork.clearFarmerState(this);
        }
        chestPos = main;
        ingredientPos = input;
        if (main == null) status = "Sandık seçilmedi; tekrar ata";
        else if (kind == PetKind.ALCHEMIST && input == null) status = "Simya malzeme sandığını tekrar ata";
    }
    public void setFoodBasket(BlockPos pos) {
        if (!level().isClientSide()) FoodSupply.cancel(this);
        foodBasketPos = pos.immutable();
        if(level() instanceof ServerLevel server && isTame()) PetRosterData.get(server.getServer()).track(this);
    }

    public boolean inArea(BlockPos pos) {
        if (cornerOne == null || cornerTwo == null) return false;
        return pos.getX() >= Math.min(cornerOne.getX(), cornerTwo.getX())
            && pos.getX() <= Math.max(cornerOne.getX(), cornerTwo.getX())
            && pos.getY() >= Math.min(cornerOne.getY(), cornerTwo.getY())
            && pos.getY() <= areaMaxY()
            && pos.getZ() >= Math.min(cornerOne.getZ(), cornerTwo.getZ())
            && pos.getZ() <= Math.max(cornerOne.getZ(), cornerTwo.getZ());
    }

    public BlockPos areaAt(int index) {
        if (cornerOne == null || cornerTwo == null) return null;
        int minX = Math.min(cornerOne.getX(), cornerTwo.getX());
        int minY = Math.min(cornerOne.getY(), cornerTwo.getY());
        int minZ = Math.min(cornerOne.getZ(), cornerTwo.getZ());
        int sx = Math.abs(cornerOne.getX() - cornerTwo.getX()) + 1;
        int sy = Math.abs(cornerOne.getY() - cornerTwo.getY()) + 1;
        int sz = Math.abs(cornerOne.getZ() - cornerTwo.getZ()) + 1;
        int volume = sx * sy * sz;
        if (volume == 0) return null;
        int wrapped = Math.floorMod(index, volume);
        return new BlockPos(minX + wrapped % sx, minY + (wrapped / sx) % sy, minZ + wrapped / (sx * sy));
    }

    public int areaVolume() {
        if (cornerOne == null || cornerTwo == null) return 0;
        return (Math.abs(cornerOne.getX() - cornerTwo.getX()) + 1)
            * (Math.abs(cornerOne.getY() - cornerTwo.getY()) + 1)
            * (Math.abs(cornerOne.getZ() - cornerTwo.getZ()) + 1);
    }

    public Container chest() {
        if (chestPos == null || !level().hasChunkAt(chestPos)) return null;
        if (level() instanceof ServerLevel serverLevel) {
            ChestRegistry.Entry entry = ChestRegistry.get(serverLevel.getServer()).at(serverLevel, chestPos);
            ChestRole expected = kind == PetKind.ALCHEMIST
                ? ChestRole.ALCHEMIST_OUTPUT : ChestRole.forPet(kind);
            if (level().getBlockState(chestPos).getBlock() instanceof WorkChestBlock && entry == null) return null;
            if (entry != null && (entry.role() != expected || !entry.owner().equals(getOwnerUUID()))) return null;
            return WorkChestAccess.at(serverLevel, chestPos);
        }
        BlockEntity blockEntity = level().getBlockEntity(chestPos);
        return blockEntity instanceof Container container ? container : null;
    }
    public Container ingredientChest() {
        if (ingredientPos == null || !(level() instanceof ServerLevel serverLevel)) return null;
        ChestRegistry.Entry entry = ChestRegistry.get(serverLevel.getServer()).at(serverLevel, ingredientPos);
        return entry != null && entry.role() == ChestRole.ALCHEMIST
            && entry.owner().equals(getOwnerUUID()) ? WorkChestAccess.at(serverLevel, ingredientPos) : null;
    }

    public void discover(String id) {
        discoveries.merge(id, 1, Integer::sum);
    }

    public void sawBoneMeal() {
        if (kind == PetKind.FARMER) boneMealObservations = Math.min(3, boneMealObservations + 1);
    }

    public void recordGrowth(String id, long ticks) {
        if (ticks < 20 || ticks > 240000) return;
        int count = growthSamples.getOrDefault(id, 0);
        long old = growthTicks.getOrDefault(id, ticks);
        growthTicks.put(id, (old * Math.min(count, 19) + ticks) / (Math.min(count, 19) + 1));
        growthSamples.put(id, Math.min(count + 1, 20));
    }

    @Override
    public void tick() {
        boolean recovering=(kind==PetKind.MINER || kind==PetKind.WOODCUTTER || isTame() && workEnabled() && hasWorkLocation())
            && level() instanceof ServerLevel server && MinerSafety.tick(this,server);
        super.tick();
        this.setNoGravity(true);
        if (!chestLinksInitialized && level() instanceof ServerLevel && isTame()) {
            ChestLifecycle.sync(this);
            chestLinksInitialized = true;
        }
        if (level() instanceof ServerLevel serverLevel && isTame() && tickCount % 20 == 0) {
            PetRosterData roster = PetRosterData.get(serverLevel.getServer());
            if (roster.applyPending(this)) return;
            roster.track(this);
        }
        if (level().isClientSide()) {
            if(kind==PetKind.ENERGY && isGeneratingEnergy() && tickCount%4==0) {
                double yaw=Math.toRadians(getYRot());
                for(int side:new int[]{-1,1})level().addParticle(EnergyParticles.ARC,
                    getX()+Math.cos(yaw)*side*.38,getY()+.68,getZ()+Math.sin(yaw)*side*.38,Math.cos(yaw)*side*.025,.015,Math.sin(yaw)*side*.025);
            }
            return;
        }
        if(kind==PetKind.FARMER && isTame() && tickCount%20==0 && level() instanceof ServerLevel field) FarmerSettings.scan(this,field);
        if (!isTame()) { if(!recovering) PetSpawning.wander(this); return; }
        if(level() instanceof ServerLevel hungerLevel) PetHunger.tick(this,hungerLevel);
        if (entityData.get(CELEBRATING) && tickCount >= celebrationEnds) entityData.set(CELEBRATING, false);
        if (tickCount % 10 == 0) entityData.set(CARRYING_CARGO, !inventory.isEmpty());
        if(kind==PetKind.ENERGY) {entityData.set(ENERGY_UPGRADE,energy.upgrade);if(energy.station!=null && !energy.here(this)) EnergySystem.unbind(this);}
        if (tickCount % 40 == 0 && dopamine > 0) dopamine--;
        if (tickCount % 60 == 0 && workEnabled() && satiety>0 && hasWorkLocation()
            && (kind != PetKind.MINER || miningTripMode == 0)) workUrge = WorkMotivation.waitMore(workUrge);
        if (!isTame() || !isAlive()) return;
        if(level() instanceof ServerLevel herd && PetCrowdRecovery.tick(this,herd)) return;
        if(recovering) return;
        if (kind == PetKind.MINER && !stoneGenerator() && cornerOne != null && cornerTwo != null
            && level().getMinY() + 5 < Math.min(cornerOne.getY(), cornerTwo.getY())) {
            setArea(cornerOne, cornerTwo);
            if (getOwner() instanceof ServerPlayer owner) {
                owner.sendSystemMessage(PetText.message("text.pet.maden_alani_derin_katlara_genisletildi_yeni_alt", getName(), Math.min(cornerOne.getY(), cornerTwo.getY())));
            }
        }
        boolean needsFood=level() instanceof ServerLevel foodLevel && PetHunger.handleNeed(this,foodLevel);
        if((kind!=PetKind.MINER || stoneGenerator() || foodDetour()) && level() instanceof ServerLevel flightLevel) PetFlightPath.tick(this,flightLevel);
        if (!needsFood && workEnabled() && (kind.constructor() || stoneGenerator() || tickCount % workInterval() == 0 || kind==PetKind.WOODCUTTER && PetWork.woodCutInProgress(this))) PetWork.tick(this);
        if(needsFood) return;
        if (tickCount % 5 != 0) return;
        Player owner = getOwner() instanceof Player player ? player : null;
        if (owner == null || owner.level() != level()) return;
        if (neuralBrain != null && tickCount % 40 == 0) {
            Vec3 direction = owner.position().subtract(position());
            float side = PetCompat.clamp((float) direction.x / 12.0F, -1.0F, 1.0F);
            neuralBrain.submit(Math.max(0, -side), Math.max(0, side),
                shouldFollowOwner() ? 0.4F : 0.0F, 0.0F, dopamine / 100.0F);
        }
        if (shouldFollowOwner()) {
            double distance = distanceToSqr(owner);
            if (distance > 9.0D) {
                if (distance > 32.0D * 32.0D) safeTeleportNear(owner);
                else getNavigation().moveTo(owner.getX(), owner.getY() + 1.5D, owner.getZ(), followSpeed(owner));
            }
            else getNavigation().stop();
        }
    }

    private void safeTeleportNear(Player owner) {
        for (int i = 0; i < 12; i++) {
            double x = owner.getX() + random.nextInt(7) - 3;
            double y = owner.getY() + 1 + random.nextInt(3);
            double z = owner.getZ() + random.nextInt(7) - 3;
            BlockPos pos = BlockPos.containing(x, y, z);
            if (!level().hasChunkAt(pos) || !level().getBlockState(pos).isAir()
                || !level().getBlockState(pos.above()).isAir()) continue;
            teleportTo(x, y, z);
            return;
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Sinek.KEEPER_WAND)) return KeeperWandItem.bind(this, player, held);
        if (kind == PetKind.LOADER && ownedBy(player) && (held.is(Items.DIAMOND) || held.is(Items.NETHERITE_INGOT))) {
            if (player instanceof ServerPlayer owner) {
                if (keeper.upgrade(this,player,held)) WorkFeedback.success(owner,PetText.message("feedback.pet.bolge_bekcisi_gelistirildi_chunk_secebilirsin", keeper.capacity()));
                else WorkFeedback.error(owner,PetText.message("feedback.pet.gerekli_miktari_elinde_tut", PetText.text(keeper.upgradeDescription())));
            }
            return InteractionResult.SUCCESS;
        }
        if(held.is(Sinek.COPY_WAND)) return CopyWandItem.bind(this,player,held);
        if(kind==PetKind.COPIER && ownedBy(player) && held.is(Sinek.BLUEPRINT)) return copier.attach(this,player,held);
        if (held.is(Sinek.BUILDER_WAND)) return BuilderWandItem.bind(this,player,held);
        if (held.is(Sinek.PET_WAND)) return PetWandItem.bind(this, player, held);
        if (held.is(Sinek.FOOD_WAND)) return FoodWandItem.bind(this, player, held);
        if (held.is(Sinek.COURIER_WAND)) return CourierWandItem.bind(this, player, held);
        if (held.is(Sinek.PET_POUCH)) return PetPouchItem.capture(this,player,held);
        if (held.is(Sinek.PET_MEMORY)) {
            if (!ownedBy(player)) return InteractionResult.PASS;
            if (!level().isClientSide()) {
                CompoundTag tag = PetItemData.nullable(held);
                if (tag == null || !kind.id.equals(tag.getStringOr("Kind", ""))) {
                    player.sendSystemMessage(PetText.message("text.pet.bu_hafiza_yalnizca_ayni_tur_pete_takilabilir"));
                } else {
                    readExperience(tag.getCompoundOrEmpty("Experience"));
                    if (!player.getAbilities().instabuild) held.shrink(1);
                    player.sendSystemMessage(PetText.message("text.pet.hafiza_aktarildi"));
                }
            }
            return InteractionResult.SUCCESS;
        }
        if(kind==PetKind.BUILDER && ownedBy(player) && builder.selecting && !held.isEmpty()) return BuilderWork.select(this,player,held);
        if(kind==PetKind.MINER && ownedBy(player) && held.is(Items.GOLDEN_APPLE) && !generator.unlocked()) {
            if(player instanceof ServerPlayer owner)generator.feed(this,owner,held);
            return InteractionResult.SUCCESS;
        }
        if (isTamingFood(held)) {
            if (isTame() && !ownedBy(player)) return InteractionResult.PASS;
            if (!level().isClientSide()) {
                int foodValue=PetHunger.nutrition(held);
                if (!player.getAbilities().instabuild) held.shrink(1);
                if (!isTame() && random.nextInt(3) == 0) {
                    tame(player);
                    setFollowing(true);
                    PetRosterData.get(((ServerLevel) level()).getServer()).track(this);
                    level().broadcastEntityEvent(this, (byte) 7);
                } else if (isTame() && ownedBy(player)) {
                    heal(3.0F);
                } else if (!isTame()) {
                    level().broadcastEntityEvent(this, (byte) 6);
                }
                if(isTame() && ownedBy(player)) satiety(satiety+foodValue);
            }
            return InteractionResult.SUCCESS;
        }
        if (held.is(Items.NAME_TAG) || held.is(Items.LEAD)) return super.mobInteract(player, hand);
        if (ownedBy(player)) {
            if (!level().isClientSide() && player instanceof ServerPlayer serverPlayer) PetPackets.open(serverPlayer, this);
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    private boolean isTamingFood(ItemStack stack) {
        return stack.is(Items.WHEAT) || FoodSupply.food(stack) || stack.is(Items.APPLE) || stack.is(Items.CARROT) || stack.is(Items.POTATO)
            || stack.is(Items.BEETROOT) || stack.is(Items.MELON_SLICE)
            || stack.is(Items.SWEET_BERRIES) || stack.is(Items.GLOW_BERRIES)
            || stack.is(Items.CHORUS_FRUIT) || stack.is(Items.POISONOUS_POTATO)
            || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)
            || stack.is(Items.GOLDEN_CARROT) || stack.is(Items.PUMPKIN);
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide() && !deathHandled) {
            deathHandled = true;
            PetWork.cancelAnimations(this);
            FoodSupply.cancel(this);
            PetRosterData.get(((ServerLevel) level()).getServer()).died(this);
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.removeItemNoUpdate(slot);
                if (!stack.isEmpty()) spawnAtLocation(stack);
            }
            for (int slot = 0; slot < foodInventory.getContainerSize(); slot++) {
                ItemStack stack = foodInventory.removeItemNoUpdate(slot);
                if (!stack.isEmpty()) spawnAtLocation(stack);
            }
            if(kind==PetKind.COPIER && !copier.sheet.isEmpty()) {spawnAtLocation(copier.sheet.copy());copier.sheet=ItemStack.EMPTY;}
            if(kind==PetKind.ENERGY) {EnergySystem.unbind(this);for(int slot=0;slot<3;slot++) {var material=energy.materials.removeItemNoUpdate(slot);if(!material.isEmpty()) spawnAtLocation(material);}}
            ItemStack memory = new ItemStack(Sinek.PET_MEMORY);
            CompoundTag tag = PetItemData.read(memory);
            tag.putString("Kind", kind.id);
            tag.putString("PetName", getName().getString());
            tag.put("Experience", writeExperience());
            PetItemData.write(memory,tag);
            spawnAtLocation(memory);
            if (getOwnerUUID() != null && level() instanceof ServerLevel serverLevel) {
                ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(getOwnerUUID());
                if (owner != null) {
                    Component message = PetText.message("text.pet.oyuncunun", owner.getGameProfile().name())
                        .append(Component.literal(getName().getString()).withStyle(ChatFormatting.RED))
                        .append(PetText.message("text.pet.adli_peti_konumunda", blockPosition().getX(), blockPosition().getY(), blockPosition().getZ(), ((source.getEntity() == null ? PetText.message("text.pet.oldu") : PetText.message("text.pet.tarafindan_olduruldu", source.getEntity().getName())))));
                    serverLevel.getServer().getPlayerList().broadcastSystemMessage(message, false);
                }
            }
        }
        super.die(source);
    }

    @Override public void remove(net.minecraft.world.entity.Entity.RemovalReason reason) {
        if(reason.shouldDestroy() && level() instanceof ServerLevel server) PetRosterData.get(server.getServer()).forgetFood(getUUID());
        if (reason != net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK)
            PetWorkChunks.forget(this);
        super.remove(reason);
    }

    private CompoundTag writeExperience() {
        CompoundTag data = new CompoundTag();
        CompoundTag found = new CompoundTag();
        discoveries.forEach(found::putInt);
        data.put("Found", found);
        CompoundTag materials = new CompoundTag();
        miningMaterials.forEach(materials::putInt);
        data.put("MiningMaterials", materials);
        CompoundTag times = new CompoundTag();
        growthTicks.forEach(times::putLong);
        data.put("Growth", times);
        CompoundTag samples = new CompoundTag();
        growthSamples.forEach(samples::putInt);
        data.put("GrowthSamples", samples);
        ListTag excluded = new ListTag();
        disabled.forEach(id -> excluded.add(StringTag.valueOf(id)));
        data.put("Disabled", excluded);
        data.putString("Priority", priority);
        data.putInt("BoneMealObservations", boneMealObservations);
        data.putInt("FruitlessMining", fruitlessMining);
        data.putInt("WorkExperience", workExperience);
        data.putInt("MasteryFormat",3);
        data.putString("WorkCraving", workCraving);
        data.putInt("CravingStrength", cravingStrength);
        CompoundTag rewards = new CompoundTag();
        workRewards.forEach(rewards::putInt);
        data.put("WorkRewards", rewards);
        if (kind == PetKind.MINER) {
            data.putLongArray("MiningVisited", miningVisited.stream().mapToLong(Long::longValue).toArray());
            data.putLongArray("MiningSkipped", miningSkipped.stream().mapToLong(Long::longValue).toArray());
            data.putInt("MiningSurveyIndex", miningSurveyIndex);
            data.putInt("MiningSurveyVersion", 3);
            if (miningMemoryOne != null) data.put("MiningAreaOne", PetPositions.write(miningMemoryOne));
            if (miningMemoryTwo != null) data.put("MiningAreaTwo", PetPositions.write(miningMemoryTwo));
            data.putString("MiningDimension", miningMemoryDimension);
        }
        if(kind==PetKind.ENERGY) {var power=new CompoundTag();power.putInt("Upgrade",energy.upgrade);power.putLong("TotalGenerated",energy.totalGenerated);data.put("EnergyProgress",power);}
        return data;
    }

    private void readExperience(CompoundTag data) {
        if(kind==PetKind.ENERGY && data.contains("EnergyProgress")) {
            energy.upgrade=Math.max(0,Math.min(3,data.getCompoundOrEmpty("EnergyProgress").getIntOr("Upgrade", 0)));
            energy.totalGenerated=Math.max(0,data.getCompoundOrEmpty("EnergyProgress").getLongOr("TotalGenerated", 0L));
        }
        discoveries.clear();
        CompoundTag found = data.getCompoundOrEmpty("Found");
        found.keySet().forEach(id -> discoveries.put(id, found.getIntOr(id, 0)));
        miningMaterials.clear();
        CompoundTag materials = data.getCompoundOrEmpty("MiningMaterials");
        materials.keySet().forEach(id -> miningMaterials.put(id, Math.max(0, materials.getIntOr(id, 0))));
        growthTicks.clear();
        CompoundTag times = data.getCompoundOrEmpty("Growth");
        times.keySet().forEach(id -> growthTicks.put(id, times.getLongOr(id, 0L)));
        growthSamples.clear();
        CompoundTag samples = data.getCompoundOrEmpty("GrowthSamples");
        samples.keySet().forEach(id -> growthSamples.put(id, samples.getIntOr(id, 0)));
        disabled.clear();
        ListTag excluded = data.getListOrEmpty("Disabled");
        for (int i = 0; i < excluded.size(); i++) disabled.add(excluded.getStringOr(i, ""));
        priority = data.getStringOr("Priority", "");
        boneMealObservations = data.getIntOr("BoneMealObservations", 0);
        fruitlessMining = data.getIntOr("FruitlessMining", 0);
        workExperience = PetCompat.clamp(data.getIntOr("WorkExperience", 0), 0, 1_000_000);
        if(data.getIntOr("MasteryFormat", 0)<2) workExperience=PetMastery.migrateExperience(kind,workExperience);
        else if(data.getIntOr("MasteryFormat", 0)<3) workExperience=PetMastery.migrateVersionTwoExperience(kind,workExperience);
        workCraving = data.getStringOr("WorkCraving", "");
        cravingStrength = PetCompat.clamp(data.getIntOr("CravingStrength", 0),0,32);
        workRewards.clear();
        CompoundTag rewards = data.getCompoundOrEmpty("WorkRewards");
        rewards.keySet().stream().limit(64).forEach(key ->
            workRewards.put(key, PetCompat.clamp(rewards.getIntOr(key, 0), 0, 10_000)));
        if (kind == PetKind.MINER) {
            miningMemoryOne = data.contains("MiningAreaOne")
                ? PetPositions.read(data.getCompoundOrEmpty("MiningAreaOne")) : null;
            miningMemoryTwo = data.contains("MiningAreaTwo")
                ? PetPositions.read(data.getCompoundOrEmpty("MiningAreaTwo")) : null;
            miningMemoryDimension = data.getStringOr("MiningDimension", "");
            miningVisited.clear();
            miningSurveyIndex = data.getIntOr("MiningSurveyVersion", 0)>=3 ? Math.max(0, data.getIntOr("MiningSurveyIndex", 0)) : 0;
            for (long point : data.getLongArray("MiningVisited").orElseGet(() -> new long[0])) miningVisited.add(point);
            miningSkipped.clear();
            for (long point : data.getLongArray("MiningSkipped").orElseGet(() -> new long[0])) miningSkipped.add(point);
            if (cornerOne != null && cornerTwo != null
                && !sameMiningArea(cornerOne, cornerTwo, miningMemoryOne, miningMemoryTwo)) resetMiningMemory();
        }
    }

    private boolean sameMiningArea(BlockPos a, BlockPos b, BlockPos c, BlockPos d) {
        return a != null && b != null && c != null && d != null
            && miningMemoryDimension.equals(level().dimension().identifier().toString())
            && ((a.equals(c) && b.equals(d)) || (a.equals(d) && b.equals(c)));
    }

    private boolean extendsMiningArea(BlockPos a, BlockPos b, BlockPos c, BlockPos d) {
        return a != null && b != null && c != null && d != null
            && miningMemoryDimension.equals(level().dimension().identifier().toString())
            && Math.min(a.getX(), b.getX()) == Math.min(c.getX(), d.getX())
            && Math.max(a.getX(), b.getX()) == Math.max(c.getX(), d.getX())
            && Math.min(a.getZ(), b.getZ()) == Math.min(c.getZ(), d.getZ())
            && Math.max(a.getZ(), b.getZ()) == Math.max(c.getZ(), d.getZ())
            && Math.max(a.getY(), b.getY()) == Math.max(c.getY(), d.getY())
            && Math.min(a.getY(), b.getY()) < Math.min(c.getY(), d.getY());
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        CompoundTag tag = new CompoundTag();
        if(kind==PetKind.COPIER) tag.put("Copier",copier.save(registryAccess()));
        if(kind.constructor()) {var construction=new CompoundTag();builder.save(construction, registryAccess());if(workTarget!=null)construction.put("Target",PetPositions.write(workTarget));tag.put("Builder",construction);}
        if(kind==PetKind.MINER) {var stone=new CompoundTag();generator.save(this,stone);tag.put("StoneGenerator",stone);}
        if(kind==PetKind.ENERGY) {var power=new CompoundTag();energy.save(power, registryAccess());tag.put("EnergyPet",power);}
        tag.putBoolean("Follow", follows());
        tag.putBoolean("WorkEnabled", workEnabled());
        tag.putInt("AreaRevision",areaRevision);
        tag.putString("Crop", crop);
        if (kind == PetKind.FARMER) tag.putInt("CropModeVersion", 1);
        if (cornerOne != null) tag.put("CornerOne", PetPositions.write(cornerOne));
        if (cornerTwo != null) tag.put("CornerTwo", PetPositions.write(cornerTwo));
        if (chestPos != null) tag.put("Chest", PetPositions.write(chestPos));
        if (ingredientPos != null) tag.put("IngredientChest", PetPositions.write(ingredientPos));
        if (foodBasketPos != null) tag.put("FoodBasket", PetPositions.write(foodBasketPos));
        tag.putInt("AlchemyPoints", alchemyPoints);
        tag.putInt("AlchemyHalfRemainder", alchemyHalfRemainder);
        tag.putLong("AlchemyNextTick", alchemyNextTick);
        tag.putBoolean("IngredientSelection", ingredientSelection);
        tag.putLongArray("CourierDisabled", courierDisabled.stream().mapToLong(Long::longValue).toArray());
        ListTag reserves = new ListTag();
        courierReserves.forEach((pos, count) -> {
            CompoundTag row = new CompoundTag();
            row.putLong("Pos", pos);
            row.putInt("Count", count);
            reserves.add(row);
        });
        tag.put("CourierReserves", reserves);
        CompoundTag limits = new CompoundTag();
        animalLimits.forEach(limits::putInt);
        tag.put("AnimalLimits", limits);
        ListTag protection=new ListTag();protectedAnimals.stream().sorted().forEach(key->protection.add(StringTag.valueOf(key)));tag.put("ProtectedAnimals",protection);
        keeper.save(tag);
        tag.putBoolean("PlantSaplings", plantSaplings);
        tag.putBoolean("EatingToFull",eatingToFull);
        tag.putBoolean("CollectLeaves",collectLeaves);
        tag.putBoolean("CollectEggs",collectEggs);
        ListTag saplingFilters=new ListTag();disabledSaplings.stream().sorted().limit(4096).forEach(key->saplingFilters.add(StringTag.valueOf(key)));
        tag.put("DisabledSaplings",saplingFilters);
        ListTag saplingNames=new ListTag();knownSaplings.stream().sorted().limit(4096).forEach(key->saplingNames.add(StringTag.valueOf(key)));
        tag.put("KnownSaplings",saplingNames);
        tag.putLongArray("WoodLeaves",woodLeaves.stream().limit(4096).mapToLong(Long::longValue).toArray());
        tag.putLongArray("WoodPlantingSites", woodPlantingSites.stream().limit(4096).mapToLong(Long::longValue).toArray());
        tag.putBoolean("Slaughter", slaughter);
        tag.putBoolean("CookMeat", cookMeat);
        tag.putBoolean("UseLooting", useLooting);
        tag.put("Experience", writeExperience());
        tag.putInt("Dopamine", dopamine);
        tag.putInt("WorkUrge", workUrge);
        tag.putInt("Satiety",satiety);
        tag.putInt("HungerTicks",hungerTicks);
        tag.putInt("HungerNotice",hungerNotice);
        tag.putBoolean("FoodDetour",foodDetour);
        if (kind == PetKind.MINER) {
            tag.putLongArray("MiningTrail", miningTrail.stream().mapToLong(BlockPos::asLong).toArray());
            tag.putInt("MiningTripMode", miningTripMode);
            tag.putInt("MiningTripCursor", miningTripCursor);
            tag.putLong("MiningWorkStarted", miningWorkStarted);
            tag.putLong("MiningLastWorkTick", miningLastWorkTick);
            tag.putInt("MiningTripMinutes", miningTripMinutes);
            tag.putInt("MiningFloor", miningFloor);
        }
        ListTag items = new ListTag();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                PetCompat.saveStack(registryAccess(), stack, entry);
                items.add(entry);
            }
        }
        tag.put("Items", items);
        tag.put("FoodItems", PetCompat.containerTag(registryAccess(), foodInventory));
        ListTag planting = new ListTag();
        plantedAt.forEach((position, time) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Position", position);
            entry.putLong("Time", time);
            planting.add(entry);
        });
        tag.put("PlantedAt", planting);
        ListTag pending=new ListTag();
        farmerReplants.forEach((position,state)-> {
            CompoundTag row=new CompoundTag();row.putLong("Position",position);row.put("State",NbtUtils.writeBlockState(state));pending.add(row);
        });
        tag.put("FarmerReplants",pending);
        PetCompat.write(output, tag);
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        CompoundTag tag = PetCompat.read(input);
        if(kind.constructor()) builder.load(tag.getCompoundOrEmpty("Builder"), registryAccess());
        if(kind==PetKind.COPIER) copier.load(tag.getCompoundOrEmpty("Copier"), registryAccess());
        if(kind==PetKind.MINER) generator.load(this,tag.getCompoundOrEmpty("StoneGenerator"));
        areaRevision=tag.getIntOr("AreaRevision", 0);
        setFollowing(!tag.contains("Follow") || tag.getBooleanOr("Follow", false));
        setWorkEnabled(!tag.contains("WorkEnabled") || tag.getBooleanOr("WorkEnabled", false));
        if (kind == PetKind.FARMER && !tag.contains("CropModeVersion")) crop = "auto";
        else if (tag.contains("Crop")) crop = tag.getStringOr("Crop", "");
        cornerOne = tag.contains("CornerOne") ? PetPositions.read(tag.getCompoundOrEmpty("CornerOne")) : null;
        cornerTwo = tag.contains("CornerTwo") ? PetPositions.read(tag.getCompoundOrEmpty("CornerTwo")) : null;
        chestPos = tag.contains("Chest") ? PetPositions.read(tag.getCompoundOrEmpty("Chest")) : null;
        ingredientPos = tag.contains("IngredientChest") ? PetPositions.read(tag.getCompoundOrEmpty("IngredientChest")) : null;
        chestLinksInitialized = false;
        foodBasketPos = tag.contains("FoodBasket") ? PetPositions.read(tag.getCompoundOrEmpty("FoodBasket")) : null;
        alchemyPoints = Math.max(0, tag.getIntOr("AlchemyPoints", 0));
        alchemyHalfRemainder=Math.floorMod(tag.getIntOr("AlchemyHalfRemainder", 0),2);
        alchemyNextTick = tag.getLongOr("AlchemyNextTick", 0L);
        ingredientSelection = tag.getBooleanOr("IngredientSelection", false);
        courierDisabled.clear();
        for (long value : tag.getLongArray("CourierDisabled").orElseGet(() -> new long[0])) courierDisabled.add(value);
        courierReserves.clear();
        ListTag reserves = tag.getListOrEmpty("CourierReserves");
        for (int i = 0; i < reserves.size(); i++) {
            CompoundTag row = reserves.getCompoundOrEmpty(i);
            courierReserves.put(row.getLongOr("Pos", 0L), PetCompat.clamp(row.getIntOr("Count", 0), 0, 64));
        }
        animalLimits.clear();
        CompoundTag limits = tag.getCompoundOrEmpty("AnimalLimits");
        for (String key : limits.keySet()) animalLimit(key, limits.getIntOr(key, 0));
        protectedAnimals.clear();var protection=tag.getListOrEmpty("ProtectedAnimals");
        for(int i=0;i<protection.size();i++) if(CaretakerSettings.SPECIES.contains(protection.getStringOr(i, ""))) protectedAnimals.add(protection.getStringOr(i, ""));
        keeper.load(tag);
        plantSaplings = !tag.contains("PlantSaplings") || tag.getBooleanOr("PlantSaplings", false);
        eatingToFull=tag.getBooleanOr("EatingToFull", false);nextMealTick=0;
        collectLeaves=tag.getBooleanOr("CollectLeaves", false);collectEggs=tag.getBooleanOr("CollectEggs", false);
        disabledSaplings.clear();var saplingFilters=tag.getListOrEmpty("DisabledSaplings");
        for(int i=0;i<Math.min(4096,saplingFilters.size());i++) disabledSaplings.add(saplingFilters.getStringOr(i, ""));
        knownSaplings.clear();var saplingNames=tag.getListOrEmpty("KnownSaplings");
        for(int i=0;i<Math.min(4096,saplingNames.size());i++) knownSaplings.add(saplingNames.getStringOr(i, ""));
        if(kind==PetKind.WOODCUTTER) WoodSaplings.migrate(this);
        woodLeaves.clear();java.util.Arrays.stream(tag.getLongArray("WoodLeaves").orElseGet(() -> new long[0])).limit(4096).forEach(woodLeaves::add);
        woodPlantingSites.clear();
        java.util.Arrays.stream(tag.getLongArray("WoodPlantingSites").orElseGet(() -> new long[0])).limit(4096).forEach(woodPlantingSites::add);
        slaughter = tag.getBooleanOr("Slaughter", false);
        cookMeat = tag.getBooleanOr("CookMeat", false);
        useLooting = !tag.contains("UseLooting") || tag.getBooleanOr("UseLooting", false);
        readExperience(tag.getCompoundOrEmpty("Experience"));
        if(kind==PetKind.ENERGY) energy.load(tag.getCompoundOrEmpty("EnergyPet"), registryAccess());
        dopamine = PetCompat.clamp(tag.getIntOr("Dopamine", 0), 0, 100);
        workUrge = tag.contains("WorkUrge") ? PetCompat.clamp(tag.getIntOr("WorkUrge", 0),0,100) : 20;
        satiety=tag.contains("Satiety") ? PetCompat.clamp(tag.getIntOr("Satiety", 0),0,100) : 100;
        hungerTicks=PetCompat.clamp(tag.getIntOr("HungerTicks", 0),0,1200);
        hungerNotice=PetCompat.clamp(tag.getIntOr("HungerNotice", 0),0,2);
        foodDetour=tag.getBooleanOr("FoodDetour", false);
        if (kind == PetKind.MINER) {
            miningFloor=tag.contains("MiningFloor") ? Math.min(level().getMaxY()+1-1,tag.getIntOr("MiningFloor", 0)) : Integer.MIN_VALUE;
            miningTrail.clear();
            for (long point : tag.getLongArray("MiningTrail").orElseGet(() -> new long[0])) {
                if (miningTrail.size() >= 8192) break;
                miningTrail.add(BlockPos.of(point));
            }
            miningTripMode = Math.max(0, Math.min(2, tag.getIntOr("MiningTripMode", 0)));
            miningTripCursor = tag.getIntOr("MiningTripCursor", 0);
            miningWorkStarted = tag.contains("MiningWorkStarted")
                ? tag.getLongOr("MiningWorkStarted", 0L) : tag.getLongOr("MiningLastDeposit", 0L);
            miningLastWorkTick = tag.getLongOr("MiningLastWorkTick", 0L);
            miningTripMinutes = tag.contains("MiningTripMinutes")
                ? PetCompat.clamp(tag.getIntOr("MiningTripMinutes", 0), 1, PetJobRules.MAX_MINING_MINUTES) : 2;
            if (!tag.contains("MiningLastWorkTick") && miningTripMode == 0) miningWorkStarted = 0;
            if (miningTrail.isEmpty() && miningTripMode != 1) miningTripMode = 0;
        }
        inventory.clearContent();
        PetCompat.containerFromTag(registryAccess(), foodInventory, tag.getListOrEmpty("FoodItems"));
        ListTag items = tag.getListOrEmpty("Items");
        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompoundOrEmpty(i);
            int slot = entry.getByteOr("Slot", (byte)0) & 255;
            if (slot < inventory.getContainerSize()) inventory.setItem(slot, PetCompat.parseStack(registryAccess(), entry));
        }
        plantedAt.clear();
        farmerReplants.clear();
        ListTag pending=tag.getListOrEmpty("FarmerReplants");
        for(int i=0;i<Math.min(4096,pending.size());i++) {
            CompoundTag row=pending.getCompoundOrEmpty(i);
            var state=NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK,row.getCompoundOrEmpty("State"));
            if(!state.isAir()) farmerReplants.put(row.getLongOr("Position", 0L),state);
        }
        ListTag planting = tag.getListOrEmpty("PlantedAt");
        for (int i = 0; i < planting.size(); i++) {
            CompoundTag entry = planting.getCompoundOrEmpty(i);
            plantedAt.put(entry.getLongOr("Position", 0L), entry.getLongOr("Time", 0L));
        }
        if(kind.constructor()) {
            workTarget=null;BuilderEscape.clear(this);PetFlightPath.clear(this);
            if(builder.started && !builder.done && tag.getCompoundOrEmpty("Builder").contains("Target")) {
                var target=PetPositions.read(tag.getCompoundOrEmpty("Builder").getCompoundOrEmpty("Target"));
                if(cornerOne!=null && cornerTwo!=null && inArea(target)) {workTarget=target;builder.targetSince=level().getGameTime();}
            }
        }
    }
}
