package com.mayk.sinek;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public class SinekEntity extends PathfinderMob {
    private static final Ingredient FRUIT = Ingredient.of(Items.APPLE, Items.MELON_SLICE,
        Items.SWEET_BERRIES, Items.GLOW_BERRIES);
    private final NeuralBrain brain;
    private double flightTargetY = Double.NaN;
    private float wanderTurn;
    private int nextWanderTick;
    private Vec3 fruitTarget;
    private Vec3 playerThreat;
    private float fruitScent;
    private double flightSpeed = 0.7D;
    private BlockPos ripeBushTarget;
    private int berryMealCooldown;
    private int tasteRewardTicks;
    private float berryPreference = 0.4F;

    public SinekEntity(EntityType<? extends SinekEntity> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 12, true);
        this.setNoGravity(true);
        this.brain = Sinek.NEURAL_GRAPH == null ? null : new NeuralBrain(Sinek.NEURAL_GRAPH);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 2.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.18D)
            .add(Attributes.FLYING_SPEED, 0.32D)
            .add(Attributes.FOLLOW_RANGE, 12.0D);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        if (Sinek.NEURAL_GRAPH == null) {
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Player.class, 3.0F, 1.2D, 1.4D));
            this.goalSelector.addGoal(2, new BerryBushGoal());
            this.goalSelector.addGoal(3, new TemptGoal(this, 1.1D, FRUIT, false));
            this.goalSelector.addGoal(4, new WaterAvoidingRandomFlyingGoal(this, 1.0D));
            this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6.0F));
            this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        if (berryMealCooldown > 0) berryMealCooldown--;
        if (tasteRewardTicks > 0) tasteRewardTicks--;
        if (brain == null) {
            tryEatRipeBerries();
            return;
        }
        this.setNoGravity(true);
        if (Double.isNaN(flightTargetY)) {
            flightTargetY = this.getY() + 1.2D;
            this.setYRot(this.random.nextFloat() * 360.0F);
        }
        if (berryMealCooldown == 0 && this.tickCount % 20 == 1) {
            ripeBushTarget = findNearestRipeBush();
        }
        if (this.tickCount % 5 == 0) {
            senseSurroundings();
        }
        tryEatRipeBerries();

        NeuralBrain.MotorOutput motor = brain.output();
        if (this.tickCount >= nextWanderTick) {
            wanderTurn = (this.random.nextFloat() - 0.5F) * 3.0F;
            nextWanderTick = this.tickCount + 25 + this.random.nextInt(35);
        }
        float neuralTurn = PetCompat.clamp((motor.rightFlight() - motor.leftFlight()) * 0.35F, -4.0F, 4.0F);
        float orientToFruit = fruitTarget == null ? 0.0F :
            PetCompat.clamp(angleTo(fruitTarget) * 0.11F * fruitScent, -5.0F, 5.0F);
        float avoidPlayer = playerThreat == null ? 0.0F :
            PetCompat.clamp(Mth.wrapDegrees(angleTo(playerThreat) + 180.0F) * 0.04F, -3.0F, 3.0F);
        this.setYRot(this.getYRot() + neuralTurn +
            wanderTurn * (fruitTarget == null ? 1.0F : 0.25F) + orientToFruit + avoidPlayer);
        double yaw = Math.toRadians(this.getYRot());
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        if (!this.level().noCollision(this, this.getBoundingBox().move(dx * 0.5D, 0, dz * 0.5D))) {
            this.setYRot(this.getYRot() + 90.0F);
            yaw = Math.toRadians(this.getYRot());
            dx = -Math.sin(yaw);
            dz = Math.cos(yaw);
            flightTargetY += 0.4D;
        }
        updateFlightHeight(dx, dz);
        flightSpeed = 0.7D + Math.min(0.7D, (motor.leftFlight() + motor.rightFlight()) * 0.04D);
        if (fruitTarget != null && this.position().distanceToSqr(fruitTarget) < 4.0D) {
            flightSpeed *= 0.7D;
        }
        if (motor.escape() > 0) flightTargetY += 0.3D;
    }

    private void senseSurroundings() {
        Player player = this.level().getNearestPlayer(this, 8.0D);
        Vec3 visualTarget = player == null ? null : player.position();
        fruitTarget = null;
        playerThreat = null;
        double fruitDistance = 8.0D;
        boolean targetingBush = false;
        if (player != null) {
            double distance = this.distanceTo(player);
            if (FRUIT.test(player.getMainHandItem()) || FRUIT.test(player.getOffhandItem())) {
                fruitTarget = player.position();
                fruitDistance = distance;
            } else if (distance < 2.5D) {
                playerThreat = player.position();
            }
        }
        for (ItemEntity item : this.level().getEntitiesOfClass(ItemEntity.class,
                this.getBoundingBox().inflate(8.0D), entity -> FRUIT.test(entity.getItem()))) {
            double distance = this.distanceTo(item);
            if (distance < fruitDistance) {
                fruitTarget = item.position();
                fruitDistance = distance;
                visualTarget = item.position();
            }
        }
        if (berryMealCooldown == 0 && isRipeBush(ripeBushTarget)) {
            Vec3 berries = Vec3.atCenterOf(ripeBushTarget);
            double distance = berries.distanceTo(this.position());
            double preferredDistance = distance / (1.0D + berryPreference);
            if (preferredDistance < fruitDistance) {
                fruitTarget = berries;
                fruitDistance = distance;
                visualTarget = berries;
                targetingBush = true;
            }
        }
        float leftVision = 0.15F;
        float rightVision = 0.15F;
        if (visualTarget != null) {
            Vec3 relative = visualTarget.subtract(this.position());
            double distance = Math.max(0.1D, relative.horizontalDistance());
            double yaw = Math.toRadians(this.getYRot());
            double side = (-Math.sin(yaw) * relative.z - Math.cos(yaw) * relative.x) / distance;
            float visibility = (float) Math.max(0.0D, 1.0D - distance / 8.0D);
            leftVision += visibility * (float) Math.max(0.0D, 0.5D + side);
            rightVision += visibility * (float) Math.max(0.0D, 0.5D - side);
        }
        fruitScent = fruitTarget == null ? 0.0F :
            (float) Math.max(0.0D, 1.0D - fruitDistance / 8.0D);
        if (targetingBush) {
            fruitScent = Math.min(1.0F, Math.max(0.35F, fruitScent) * (1.0F + berryPreference * 0.5F));
        }
        float taste = Math.max(fruitDistance < 1.5D ? 1.0F : 0.0F,
            tasteRewardTicks > 0 ? 1.4F : 0.0F);
        brain.submit(leftVision, rightVision, fruitScent, taste);
    }

    private BlockPos findNearestRipeBush() {
        BlockPos origin = this.blockPosition();
        BlockPos nearest = null;
        double nearestDistance = 8.0D * 8.0D;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = origin.getY() - 3; y <= origin.getY() + 2; y++) {
            for (int x = origin.getX() - 7; x <= origin.getX() + 7; x++) {
                for (int z = origin.getZ() - 7; z <= origin.getZ() + 7; z++) {
                    cursor.set(x, y, z);
                    double distance = this.distanceToSqr(x + 0.5D, y + 0.5D, z + 0.5D);
                    if (distance < nearestDistance && isRipeBush(cursor)) {
                        nearestDistance = distance;
                        nearest = cursor.immutable();
                    }
                }
            }
        }
        return nearest;
    }

    private boolean isRipeBush(BlockPos pos) {
        if (pos == null || !this.level().hasChunkAt(pos)) return false;
        BlockState state = this.level().getBlockState(pos);
        return state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) == 3;
    }

    private void tryEatRipeBerries() {
        if (berryMealCooldown > 0 || !isRipeBush(ripeBushTarget)) return;
        Vec3 berries = Vec3.atCenterOf(ripeBushTarget);
        double horizontalDistance = this.position().subtract(berries).horizontalDistance();
        if (horizontalDistance > 0.9D || Math.abs(this.getY() - berries.y) > 1.3D) return;
        BlockState picked = this.level().getBlockState(ripeBushTarget).setValue(SweetBerryBushBlock.AGE, 1);
        if (!this.level().setBlock(ripeBushTarget, picked, 3)) return;
        this.level().playSound(null, ripeBushTarget, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES,
            SoundSource.BLOCKS, 0.7F, 1.1F);
        ((ServerLevel) this.level()).sendParticles(ParticleTypes.HEART,
            this.getX(), this.getY() + 0.3D, this.getZ(), 2, 0.15D, 0.12D, 0.15D, 0.01D);
        this.heal(1.0F);
        berryPreference = Math.min(1.0F, berryPreference + 0.2F);
        berryMealCooldown = 240;
        tasteRewardTicks = 30;
        ripeBushTarget = null;
        fruitTarget = null;
    }

    private final class BerryBushGoal extends Goal {
        private BlockPos target;

        private BerryBushGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (berryMealCooldown > 0 || SinekEntity.this.tickCount % 20 != 1) return false;
            target = findNearestRipeBush();
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return berryMealCooldown == 0 && isRipeBush(target);
        }

        @Override
        public void start() {
            ripeBushTarget = target;
            moveToTarget();
        }

        @Override
        public void tick() {
            SinekEntity.this.getLookControl().setLookAt(target.getX() + 0.5D,
                target.getY() + 1.0D, target.getZ() + 0.5D);
            if (SinekEntity.this.tickCount % 10 == 0) moveToTarget();
        }

        @Override
        public void stop() {
            SinekEntity.this.getNavigation().stop();
            ripeBushTarget = null;
            target = null;
        }

        private void moveToTarget() {
            SinekEntity.this.getNavigation().moveTo(target.getX() + 0.5D,
                target.getY() + 1.0D, target.getZ() + 0.5D, 1.1D);
        }
    }

    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.SWEET_BERRY_BUSH)) return false;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat("BerryPreference", berryPreference);
        output.putInt("BerryMealCooldown", berryMealCooldown);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        CompoundTag tag = PetCompat.read(input);
        if (tag.contains("BerryPreference")) {
            berryPreference = PetCompat.clamp(tag.getFloatOr("BerryPreference", 0.0F), 0.0F, 1.0F);
        }
        berryMealCooldown = Math.max(0, tag.getIntOr("BerryMealCooldown", 0));
    }

    private float angleTo(Vec3 target) {
        Vec3 relative = target.subtract(this.position());
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-relative.x, relative.z));
        return Mth.wrapDegrees(desiredYaw - this.getYRot());
    }

    private void updateFlightHeight(double dx, double dz) {
        BlockPos sample = BlockPos.containing(this.getX() + dx, this.getY() - 0.15D, this.getZ() + dz);
        for (int depth = 0; depth < 9; depth++) {
            BlockPos below = sample.below(depth);
            BlockState block = this.level().getBlockState(below);
            if (!block.getCollisionShape(this.level(), below).isEmpty()) {
                double desired = below.getY() + 2.4D;
                flightTargetY += PetCompat.clamp(desired - flightTargetY, -0.06D, 0.12D);
                return;
            }
        }
        // Over a ravine, keep the last supported altitude instead of gliding down.
    }

    public NeuralBrain.MotorOutput neuralOutput() {
        return brain == null ? null : brain.output();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).is(Sinek.SINIR_HARITASI)) {
            if (!this.level().isClientSide()) {
                NeuralBrain.MotorOutput result = neuralOutput();
                net.minecraft.network.chat.MutableComponent detail = result == null ? PetText.message("ui.pet.sinek_basit_yz") :
                    PetText.message("ui.pet.sinek_beyin", result.leftFlight(), result.rightFlight(), result.escape(), result.totalSpikes());
                if (result != null && result.budgetReached()) detail.append(PetText.message("label.pet.hesaplama_siniri"));
                detail.append(PetText.message("ui.pet.sinek_meyve_tercihi", Math.round(berryPreference * 100.0F)));
                if (ripeBushTarget != null) detail.append(PetText.message("ui.pet.sinek_cali_hedefi", ripeBushTarget.toShortString()));
                if (berryMealCooldown != 0) detail.append(PetText.message("ui.pet.sinek_tekrar_yeme", berryMealCooldown / 20 + 1));
                player.sendSystemMessage(detail);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public void travel(net.minecraft.world.phys.Vec3 input) {
        if (this.isInWater()) {
            super.travel(input);
            return;
        }
        if (brain != null && !Double.isNaN(flightTargetY)) {
            if (this.isLocalInstanceAuthoritative()) {
                double yaw = Math.toRadians(this.getYRot());
                double speed = 0.06D * flightSpeed;
                double targetY = flightTargetY + Math.sin(this.tickCount * 0.23D) * 0.08D;
                double targetVy = PetCompat.clamp((targetY - this.getY()) * 0.15D, -0.14D, 0.14D);
                Vec3 velocity = this.getDeltaMovement();
                double vx = velocity.x * 0.65D - Math.sin(yaw) * speed * 0.35D;
                double vz = velocity.z * 0.65D + Math.cos(yaw) * speed * 0.35D;
                double vy = velocity.y * 0.65D + targetVy * 0.35D;
                this.setDeltaMovement(vx, vy, vz);
                this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
            }
            this.calculateEntityAnimation(false);
            return;
        }
        if (this.isLocalInstanceAuthoritative()) {
            this.moveRelative(0.02F, input);
            this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.91D));
        }
        this.calculateEntityAnimation(false);
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }
}
