package com.mayk.sinek;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Flights over fences use the real collision shape, including the fence's 1.5-block height. */
final class PetFlightPath {
    private static final WeakHashMap<PetEntity, Plan> PLANS=new WeakHashMap<>();
    private static final class Plan {
        BlockPos target,waypoint,movingTo;final ArrayDeque<BlockPos> route=new ArrayDeque<>();long requested,nextRetry;
        double best=Double.POSITIVE_INFINITY,arrival=9;int stalls;boolean escapingWater,chest,deposit,aligning;
        WorkerRoutes.Search search;
        String lastFailure="";
        Vec3 steeringTarget;
    }
    static boolean completeRoutes(PetEntity pet) {return pet.stoneGenerator() || pet.kind().constructor() || pet.kind()==PetKind.ALCHEMIST || pet.kind()==PetKind.COURIER || pet.kind()==PetKind.CARETAKER || pet.kind()==PetKind.FARMER || pet.kind()==PetKind.LOADER
        || pet.kind()==PetKind.MINER && pet.foodDetour();}
    static boolean failed(PetEntity pet) {var plan=PLANS.get(pet);return plan!=null && plan.route.isEmpty() && plan.search==null && plan.nextRetry>pet.level().getGameTime();}
    static void clear(PetEntity pet) {PLANS.remove(pet);}
    static boolean active(PetEntity pet) {return PLANS.containsKey(pet);}
    static BlockPos chunkTarget(PetEntity pet) {
        var plan=PLANS.get(pet);return plan==null?null:plan.waypoint;
    }
    static String debug(PetEntity pet) {
        var plan=PLANS.get(pet);return plan==null?"no flight plan":"goal="+plan.target+" next="+plan.route.peekFirst()+" steering="+plan.steeringTarget+" remaining="+plan.route.size()+" stalls="+plan.stalls+" search="+(plan.search==null?"none":plan.search.debug())+" lastFailure="+plan.lastFailure;
    }
    static void approach(PetEntity pet,ServerLevel level,BlockPos target) {
        to(pet,level,target.above(),9,true);
    }
    static double depositRangeSquared(PetEntity pet) {
        double previous=pet.kind()==PetKind.MINER || pet.kind()==PetKind.FARMER || pet.kind()==PetKind.WOODCUTTER?Math.sqrt(12):3;
        return (previous+1)*(previous+1);
    }
    static boolean depositReachableAt(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos chest,double range) {
        return chest!=null && level.hasChunkAt(chest)
            && feet.distanceToSqr(new Vec3(chest.getX()+.5,chest.getY()+1,chest.getZ()+.5))<=range;
    }
    static boolean readyToDeposit(PetEntity pet,ServerLevel level,BlockPos chest) {
        if(!depositReachableAt(pet,level,pet.position(),chest,depositRangeSquared(pet)))return false;
        clear(pet);pet.getNavigation().stop();pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        pet.setDeltaMovement(Vec3.ZERO);return true;
    }
    static void approachDeposit(PetEntity pet,ServerLevel level,BlockPos target) {
        to(pet,level,target.above(),depositRangeSquared(pet),true,true);
    }
    static void to(PetEntity pet,ServerLevel level,BlockPos target,double arrival) {
        to(pet,level,target,arrival,false);
    }
    private static void to(PetEntity pet,ServerLevel level,BlockPos target,double arrival,boolean chest) {
        to(pet,level,target,arrival,chest,false);
    }
    private static void to(PetEntity pet,ServerLevel level,BlockPos target,double arrival,boolean chest,boolean deposit) {
        Plan plan=PLANS.computeIfAbsent(pet,p->new Plan());
        if(!target.equals(plan.target) || chest!=plan.chest || deposit!=plan.deposit) {plan.target=target.immutable();plan.route.clear();plan.search=null;plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;plan.nextRetry=0;}
        plan.arrival=arrival;plan.chest=chest;plan.deposit=deposit;plan.requested=level.getGameTime();tick(pet,level);
    }
    static void tick(PetEntity pet,ServerLevel level) {
        Plan plan=PLANS.get(pet);if(plan==null) return;
        if(!pet.isTame() || !pet.workEnabled() || !pet.hasWorkLocation() || level.getGameTime()-plan.requested>30) {clear(pet);return;}
        Vec3 goal=new Vec3(plan.target.getX()+.5,plan.target.getY()+.18,plan.target.getZ()+.5);
        if(pet.kind().constructor() && !plan.chest) {
            var raised=anchor(pet,level,plan.target);if(raised!=null)goal=raised;
        }
        if(plan.chest ? (plan.deposit?depositReachableAt(pet,level,pet.position(),plan.target.below(),plan.arrival):chestReachableAt(pet,level,pet.position(),plan.target.below(),plan.arrival))
            : pet.position().distanceToSqr(goal)<=plan.arrival && (!completeRoutes(pet)
                || targetReachableAt(pet,level,pet.position(),plan.target,plan.arrival))) {pet.getNavigation().stop();clear(pet);return;}
        boolean wet=wet(pet,level);
        if(wet && !plan.escapingWater) {plan.route.clear();plan.search=null;plan.nextRetry=0;plan.escapingWater=true;}
        if(!wet) plan.escapingWater=false;
        if(plan.route.isEmpty() && completeRoutes(pet) && !wet) {
            if(level.getGameTime()<plan.nextRetry) return;
            if(plan.search==null) {
                var recalled=WorkerRoutes.recalled(pet,level,plan.target,plan.arrival,plan.chest,plan.deposit);
                if(recalled!=null) plan.route.addAll(recalled);
                else plan.search=new WorkerRoutes.Search(pet,plan.target,plan.arrival,plan.chest,plan.deposit);
            }
            if(plan.search!=null) {
                plan.search.advance(pet,level);plan.waypoint=plan.search.pendingChunk();
                if(!plan.search.finished) {pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);return;}
                if(plan.search.result==null || plan.search.result.isEmpty()) {
                    plan.lastFailure=plan.search.debug();
                    plan.search=null;plan.nextRetry=level.getGameTime()+100;WorkerRoutes.invalidate(pet);
                    pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);return;
                }
                var remembered=new java.util.ArrayList<BlockPos>();remembered.add(pet.blockPosition().immutable());remembered.addAll(plan.search.result);
                WorkerRoutes.remember(pet,remembered);plan.route.addAll(plan.search.result);plan.search=null;
            }
            plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;
        }
        if(plan.route.isEmpty()) {
            if(level.getGameTime()<plan.nextRetry) return;
            plan.nextRetry=level.getGameTime()+40;var start=pet.blockPosition();
            double factor=Math.min(1,12D/Math.max(1,start.distManhattan(plan.target)));
            var waypoint=start.offset((int)Math.round((goal.x-start.getX()-.5)*factor),(int)Math.round((goal.y-start.getY()-.18)*factor),(int)Math.round((goal.z-start.getZ()-.5)*factor));
            plan.waypoint=waypoint.immutable();
            var goals=new HashMap<BlockPos,Integer>();
            if(wet) {
                // A new stream can flood the pet's current position. Find dry air first,
                // then resume its chest trip, instead of rejecting every escape step.
                for(var direction:net.minecraft.core.Direction.values()) for(int d=1;d<=8;d++) {
                    var cell=start.relative(direction,d);
                    if(free(pet,level,cell) && dryBody(pet,level,bodyAt(pet,cell))) goals.put(cell.immutable(),0);
                }
                plan.waypoint=start.above(8);
            } else for(BlockPos cell:BlockPos.betweenClosed(waypoint.offset(-1,-1,-1),waypoint.offset(1,1,1)))
                if(!cell.equals(start) && free(pet,level,cell) && cell.distManhattan(plan.target)<start.distManhattan(plan.target)
                    && (factor<1 || new Vec3(cell.getX()+.5,cell.getY()+.18,cell.getZ()+.5).distanceToSqr(goal)<=plan.arrival)) goals.put(cell.immutable(),0);
            var route=MinerRoutePlanner.find(start,goals,16,12,cell->free(pet,level,cell)?1:-1);
            // The straight intermediate point may be inside a wall, a fluid column or
            // a cave formation. Try clearance above/below and on either side instead.
            // Detours may temporarily move away from the final chest.
            if(route==null && !wet) {
                goals.clear();
                for(int offset:new int[]{2,4,6,8}) {
                    for(BlockPos cell:new BlockPos[]{waypoint.above(offset),waypoint.below(offset),
                        waypoint.east(offset),waypoint.west(offset),waypoint.north(offset),waypoint.south(offset)})
                        if(!cell.equals(start) && free(pet,level,cell)
                            && Math.abs(cell.getX()-start.getX())<=16 && Math.abs(cell.getZ()-start.getZ())<=16
                            && Math.abs(cell.getY()-start.getY())<=12) goals.put(cell.immutable(),0);
                }
                route=MinerRoutePlanner.find(start,goals,16,12,cell->free(pet,level,cell)?1:-1);
            }
            if(route==null) return;
            plan.route.addAll(route.steps());plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;
        }
        // Skip stops along open straight legs, but never cut through a collision shape
        // or a hazardous fluid between nodes. Rechecked each tick when the world changes.
        BlockPos shortcut=null;int inspected=0;
        for(BlockPos cell:plan.aligning?java.util.List.<BlockPos>of():plan.route) {
            if(++inspected>10) break;
            if(clearLeg(pet,level,cell)) shortcut=cell;
        }
        if(shortcut!=null) while(!shortcut.equals(plan.route.peekFirst())) plan.route.removeFirst();
        var next=plan.route.peekFirst();if(next==null) return;plan.waypoint=next;
        if(!next.equals(plan.movingTo)) {plan.movingTo=next;plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;}
        if(level.getChunkSource().getChunkNow(next.getX()>>4,next.getZ()>>4)==null) return;
        var endpoint=anchor(pet,level,next);
        var steering=endpoint==null?null:FlightClearance.steering(pet,level,pet.position(),endpoint);
        // Flight can arrive slightly off the voxel centre. At a tight corner,
        // align inside the current safe cell before discarding a valid learned path.
        if(endpoint!=null && steering==null) {
            BlockPos alignment=null;double score=Double.POSITIVE_INFINITY;
            for(var candidate:BlockPos.betweenClosed(pet.blockPosition().offset(-1,-1,-1),pet.blockPosition().offset(1,1,1))) {
                var candidateFeet=anchor(pet,level,candidate);
                if(candidateFeet==null)continue;
                double candidateScore=candidateFeet.distanceToSqr(endpoint);
                if(candidate.equals(next) || candidateScore>=score || !free(pet,level,candidate) || !clearLeg(pet,level,candidate)
                    || !clearLegFrom(pet,level,candidateFeet,next)
                    || pet.position().distanceToSqr(candidateFeet)<=.06*.06) continue;
                alignment=candidate.immutable();score=candidateScore;
            }
            if(alignment!=null) {
                plan.route.addFirst(alignment);plan.aligning=true;plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;pet.setDeltaMovement(Vec3.ZERO);return;
            }
        }
        if(steering==null) {plan.route.clear();plan.search=null;plan.nextRetry=0;WorkerRoutes.invalidate(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);return;}
        Vec3 target=steering;double distance=pet.position().distanceToSqr(target);
        if(plan.steeringTarget==null || plan.steeringTarget.distanceToSqr(target)>.000001) {plan.steeringTarget=target;plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;}
        if(distance<.005*.005) {
            if(target.distanceToSqr(endpoint)<.000001) {plan.route.removeFirst();plan.aligning=false;}
            plan.best=Double.POSITIVE_INFINITY;plan.stalls=0;pet.setDeltaMovement(Vec3.ZERO);return;
        }
        if(distance<plan.best-.01) {plan.best=distance;plan.stalls=0;} else plan.stalls++;
        if(plan.stalls>40) {plan.route.clear();plan.search=null;plan.nextRetry=0;WorkerRoutes.invalidate(pet);pet.getNavigation().stop();return;}
        pet.getNavigation().stop();
        if(target.distanceToSqr(endpoint)>.000001)pet.setDeltaMovement(Vec3.ZERO);
        if(target.subtract(pet.position()).dot(pet.getDeltaMovement())<0 || distance<1) pet.setDeltaMovement(pet.getDeltaMovement().scale(.5));
        pet.getMoveControl().setWantedPosition(target.x,target.y,target.z,pet.flightSpeed()*net.minecraft.util.Mth.clamp(Math.sqrt(distance),.25,1));
    }
    static boolean clearLeg(PetEntity pet,ServerLevel level,BlockPos pos) {return clearLegFrom(pet,level,pet.position(),pos);}
    static boolean clearLegFrom(PetEntity pet,ServerLevel level,Vec3 from,BlockPos pos) {
        var to=anchor(pet,level,pos);
        return to!=null && clearBetween(pet,level,from,to);
    }
    static boolean clearBetween(PetEntity pet,ServerLevel level,Vec3 from,Vec3 to) {
        Vec3 delta=to.subtract(from);
        var bodyAtStart = pet.getBoundingBox().move(from.subtract(pet.position())).deflate(.00001);
        if (!FlightClearance.clearSlope(pet, level, from, to, bodyAtStart)) return false;
        int steps=Math.max(1,(int)Math.ceil(delta.length()*4));
        for(int i=0;i<=steps;i++) {
            var body=pet.getBoundingBox().move(from.subtract(pet.position()).add(delta.scale(i/(double)steps)));
            if(!safeTransit(pet,level,body) || !level.noCollision(pet,body.deflate(.00001))) return false;
            if(pet.kind()==PetKind.FARMER && FarmerSafety.avoids(pet,level.getBlockState(BlockPos.containing(body.getCenter())))) return false;
        }
        return true;
    }
    static boolean chestReachableAt(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos chest,double range) {
        if(visibleChestFace(pet,level,feet,chest,range)) return true;
        var partner=WorkChestAccess.partner(level,chest);
        if(partner==null)return false;
        var registry=ChestRegistry.get(level.getServer());var first=registry.at(level,chest);var second=registry.at(level,partner);
        if(first==null ? second!=null : second==null || !first.owner().equals(second.owner()) || first.role()!=second.role())return false;
        return visibleChestFace(pet,level,feet,partner,range);
    }
    private static boolean visibleChestFace(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos chest,double range) {
        if(!level.hasChunkAt(chest) || feet.distanceToSqr(new Vec3(chest.getX()+.5,chest.getY()+1,chest.getZ()+.5))>range) return false;
        var eye=feet.add(0,pet.getBbHeight()*.5,0);
        if(visible(pet,level,eye,Vec3.atCenterOf(chest),chest)) return true;
        var shape=level.getBlockState(chest).getCollisionShape(level,chest,net.minecraft.world.phys.shapes.CollisionContext.of(pet));
        if(shape.isEmpty())return false;
        var box=shape.bounds();double top=chest.getY()+Math.min(1,box.maxY)-.01;
        for(double x:new double[]{.5,.12,.88}) for(double z:new double[]{.5,.12,.88})
            if(visible(pet,level,eye,new Vec3(chest.getX()+x,top,chest.getZ()+z),chest))return true;
        return false;
    }
    private static boolean visible(PetEntity pet,ServerLevel level,Vec3 from,Vec3 to,BlockPos target) {
        var hit=level.clip(new net.minecraft.world.level.ClipContext(from,to,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,pet));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }
    static boolean targetReachableAt(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos target,double range) {
        Vec3 targetFeet=WorkerRoutes.feet(target);
        if(pet.kind().constructor()) {var raised=anchor(pet,level,target);if(raised!=null)targetFeet=raised;}
        if(feet.distanceToSqr(targetFeet)>range) return false;
        var hit=level.clip(new net.minecraft.world.level.ClipContext(feet.add(0,pet.getBbHeight()*.5,0),Vec3.atCenterOf(target),
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,pet));
        if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(target))return true;
        // Construction can reach any exposed face. A center-only ray can graze
        // a neighbouring floor edge, changing visibility with subpixel flight drift.
        if(pet.kind().constructor()) {
            var eye=feet.add(0,pet.getBbHeight()*.5,0);
            for(var face:net.minecraft.core.Direction.values())
                if(visible(pet,level,eye,Vec3.atCenterOf(target).add(face.getStepX()*.45,face.getStepY()*.45,face.getStepZ()*.45),target))return true;
        }
        return false;
    }
    static boolean free(PetEntity pet,ServerLevel level,BlockPos pos) {
        return anchor(pet,level,pos)!=null;
    }
    static Vec3 anchor(PetEntity pet,ServerLevel level,BlockPos pos) {return FlightClearance.feet(pet,level,pos);}
    static boolean safeFeet(PetEntity pet,ServerLevel level,Vec3 feet) {
        var body=pet.getBoundingBox().move(feet.subtract(pet.position()));
        return safeTransit(pet,level,body) && !(pet.kind()==PetKind.FARMER && FarmerSafety.avoids(pet,level.getBlockState(BlockPos.containing(feet)))) && level.noCollision(pet,body.deflate(.00001));
    }
    private static net.minecraft.world.phys.AABB bodyAt(PetEntity pet,BlockPos pos) {
        var feet=anchor(pet,(ServerLevel)pet.level(),pos);
        return pet.getBoundingBox().move((feet==null?WorkerRoutes.feet(pos):feet).subtract(pet.position()));
    }
    private static boolean wet(PetEntity pet,ServerLevel level) {
        return pet.isInWater() || level.getFluidState(pet.blockPosition()).is(net.minecraft.tags.FluidTags.WATER);
    }
    private static boolean safeTransit(PetEntity pet,ServerLevel level,net.minecraft.world.phys.AABB body) {
        return safeTransit(pet,level,body,wet(pet,level));
    }
    static boolean dryBody(PetEntity pet,ServerLevel level,net.minecraft.world.phys.AABB body) {
        return safeTransit(pet,level,body,false);
    }
    private static boolean safeTransit(PetEntity pet,ServerLevel level,net.minecraft.world.phys.AABB body,boolean allowWater) {
        if(PetSpawning.safeBody(level,body)) return true;
        for(BlockPos pos:BlockPos.betweenClosed(BlockPos.containing(body.minX,body.minY,body.minZ),BlockPos.containing(body.maxX,body.maxY,body.maxZ))) {
            if(body.maxX<=pos.getX()+.000001 || body.minX>=pos.getX()+1-.000001
                || body.maxZ<=pos.getZ()+.000001 || body.minZ>=pos.getZ()+1-.000001
                || body.maxY<=pos.getY()+.000001 || body.minY>=pos.getY()+1-.000001)continue;
            if(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) return false;
            var fluid=level.getFluidState(pos);
            // A source with air above is only 8/9 blocks high. Feet on farmland can be dry
            // while their voxel touches a waterlogged trapdoor; reject actual fluid contact only.
            if(!fluid.isEmpty() && (!fluid.is(net.minecraft.tags.FluidTags.WATER)
                || body.minY<pos.getY()+fluid.getHeight(level,pos)-.000001 && !allowWater))return false;
            var state=level.getBlockState(pos);
            if(state.is(net.minecraft.world.level.block.Blocks.FIRE)||state.is(net.minecraft.world.level.block.Blocks.SOUL_FIRE)
                ||state.is(net.minecraft.world.level.block.Blocks.CACTUS)||state.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                ||state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) return false;
        }
        return true;
    }
}
