package com.mayk.sinek;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.util.Mth;

/** A miner acts on one adjacent, verified step at a time. Its walked route and trip clock live on the pet. */
final class MinerWork {
    private static final WeakHashMap<PetEntity, Plan> PLANS = new WeakHashMap<>();
    private static final int SEARCH_LIMIT = 1800;
    private static final int TRAIL_LIMIT = 8192;

    private MinerWork() { }

    static BlockPos chunkTarget(PetEntity pet) {
        Plan plan = PLANS.get(pet);
        if (plan != null && plan.homeRoute)
            return plan.movingTo == null ? plan.route.peekFirst() : plan.movingTo;
        int cursor = pet.miningTripCursor();
        if (pet.miningTripMode() != 0 && cursor >= 0 && cursor < pet.miningTrail().size())
            return pet.miningTrail().get(cursor);
        return plan == null ? null : plan.movingTo == null ? plan.route.peekFirst() : plan.movingTo;
    }

    static void clear(PetEntity pet) {
        PLANS.remove(pet);
    }

    static void returnForFood(PetEntity pet, ServerLevel level) {
        var chest=pet.chest();
        if(chest==null) {pet.status("Yemek dönüşü: sandık yüklü değil");return;}
        Plan plan=PLANS.computeIfAbsent(pet,ignored->new Plan());
        if(pet.miningTripMode()!=1) {
            if(pet.miningTripMode()==0) rememberStep(pet,level,pet.blockPosition());
            plan.clearRoute();PetWork.cancelBreak(pet);pet.getNavigation().stop();
            int closest=pet.miningTrail().size()-1;
            double distance=Double.POSITIVE_INFINITY;
            for(int i=0;i<pet.miningTrail().size();i++) {
                double candidate=pet.distanceToSqr(Vec3.atCenterOf(pet.miningTrail().get(i)));
                if(candidate<distance) {closest=i;distance=candidate;}
            }
            pet.miningTripMode(1);pet.miningTripCursor(closest);
        }
        returnToChest(pet,level,chest,plan);
    }

    static void tick(PetEntity pet, ServerLevel level, Container chest) {
        Plan plan = PLANS.computeIfAbsent(pet, ignored -> new Plan());
        long now = level.getGameTime();
        if (pet.miningTripMode() == 1) {
            returnToChest(pet, level, chest, plan);
            return;
        }
        if (pet.miningTripMode() == 2) {
            if (!followTrail(pet, level, plan, false)) return;
            plan.clearRoute();
            pet.miningTripMode(0);
            pet.miningTripCursor(0);
            pet.miningWorkStarted(now);
            pet.miningLastWorkTick(now);
            pet.status("Kazı noktasına döndü; yeni " + pet.miningTripMinutes() + " dakika başladı");
            return;
        }
        if (pet.miningWorkStarted() <= 0 || pet.miningWorkStarted() > now) {
            pet.miningWorkStarted(now);
        } else if (pet.miningLastWorkTick() > 0 && now - pet.miningLastWorkTick() > 20) {
            // Unloaded chunks and disabled work must not consume the two-minute trip.
            pet.miningWorkStarted(Math.min(now,
                pet.miningWorkStarted() + now - pet.miningLastWorkTick() - pet.workInterval()));
        }
        pet.miningLastWorkTick(now);
        rememberStep(pet, level, pet.blockPosition());
        if (now - pet.miningWorkStarted() >= pet.miningTripTicks() || cargoFull(pet)) {
            if (PetWork.hasCargo(pet) && !PetWork.canDeposit(pet, chest)) {
                PetWork.waitForStorage(pet, level, "Madenci sandığı dolu; yer açılmasını bekliyor");
                return;
            }
            plan.clearRoute();
            PetWork.cancelBreak(pet);
            pet.getNavigation().stop();
            pet.miningTripMode(1);
            pet.miningTripCursor(pet.miningTrail().size() - 1);
            pet.status("Çalışma turu bitti; sandığa dönüyor");
            return;
        }
        work(pet, level, plan);
    }

    private static void returnToChest(PetEntity pet, ServerLevel level, Container chest, Plan plan) {
        BlockPos chestPos = pet.chestPos();
        if (!PetFlightPath.readyToDeposit(pet,level,chestPos)) {
            PetWork.closeChest(pet);
            BlockPos approach = chestPos.above();
            long now = level.getGameTime();
            if (plan.canTry(pet.blockPosition(), approach, now) && MinerTravel.clear(pet, level, approach)) {
                if (moveTo(pet, level, plan, approach) || plan.stalls <= Plan.STALL_LIMIT) {
                    pet.status("Açık kestirmeden sandığa dönüyor");
                    return;
                }
                plan.avoidStalledStep(pet, approach, now);
            }
            if(plan.homeRoute) {
                followHomeRoute(pet,level,plan);
                return;
            }
            int cursor=pet.miningTripCursor();
            if(cursor>=0 && cursor<pet.miningTrail().size()) {
                if(!followTrail(pet,level,plan,true)) {
                    if(plan.detourAttempts<3) return;
                }
            }
            // A missing/finished trail must not leave the miner repeatedly asking vanilla
            // navigation for the same impossible flight. Build a fresh dig-capable home route.
            followHomeRoute(pet,level,plan);
            return;
        }
        pet.getNavigation().stop();
        if (PetWork.hasCargo(pet) || plan.unloading) {
            plan.unloading = true;
            if (!PetWork.depositWithAnimation(pet, level, chest)) return;
            plan.unloading = false;
            if (PetWork.hasCargo(pet)) {
                pet.status("Madenci sandığı dolu");
                return;
            }
        }
        plan.clearRoute();
        pet.miningTripMode(2);
        pet.miningTripCursor(0);
        pet.status("Son kazı noktasına dönüyor");
    }

    private static void followHomeRoute(PetEntity pet,ServerLevel level,Plan plan) {
        plan.homeRoute=true;
        long now=level.getGameTime();
        if(plan.route.isEmpty()) {
            if(level.getGameTime()<plan.nextDetourRetry) {pet.status("Sandığına yeni dönüş yolu arıyor");return;}
            plan.nextDetourRetry=level.getGameTime()+40;
            BlockPos start=pet.blockPosition(),home=pet.chestPos().above();
            double factor=Math.min(1D,Math.min(60D/Math.max(1,Math.max(Math.abs(home.getX()-start.getX()),Math.abs(home.getZ()-start.getZ()))),44D/Math.max(1,Math.abs(home.getY()-start.getY()))));
            BlockPos waypoint=start.offset((int)Math.round((home.getX()-start.getX())*factor),(int)Math.round((home.getY()-start.getY())*factor),(int)Math.round((home.getZ()-start.getZ())*factor));
            Map<BlockPos,Integer> goals=new HashMap<>();
            if(factor==1 && returnStepCost(pet,level,home)>0) goals.put(home,0);
            else for(BlockPos candidate:BlockPos.betweenClosed(waypoint.offset(-2,-2,-2),waypoint.offset(2,2,2)))
                if(returnStepCost(pet,level,candidate)>0 && candidate.distManhattan(home)<start.distManhattan(home)) goals.put(candidate.immutable(),0);
            var route=MinerRoutePlanner.find(start,goals,64,48,pos->returnStepCost(pet,level,pos),
                (from,to)->plan.canTry(from,to,now));
            if(route==null || route.steps().isEmpty()) {pet.status("Yeni dönüş tüneli için güvenli geçiş arıyor");return;}
            plan.route.addAll(route.steps());plan.movingTo=null;plan.stalls=0;
            pet.getNavigation().stop();PetWork.cancelBreak(pet);
        }
        // A newly planned route needs the same swept-body shortcutting as a
        // recorded trail. Otherwise an airborne return stops at every air cell
        // even when an entire diagonal section is unobstructed.
        if(level.getGameTime()>=plan.nextShortcutCheck) {
            plan.nextShortcutCheck=level.getGameTime()+20;
            int shortcut=MinerTravel.shortcutIndex(new ArrayList<>(plan.route),0,false,
                pet.blockPosition(),candidate->plan.canTry(pet.blockPosition(),candidate,now)
                    && passable(level,candidate) && MinerTravel.clear(pet,level,candidate));
            if(shortcut>0) {
                for(int i=0;i<shortcut;i++) plan.route.removeFirst();
                plan.movingTo=null;plan.stalls=0;pet.getNavigation().stop();
            }
        }
        BlockPos next=plan.route.peekFirst();
        if(returnStepCost(pet,level,next)<1) {plan.route.clear();plan.movingTo=null;pet.status("Yeni engel çıktı; dönüş rotasını yeniliyor");return;}
        if(!passable(level,next)) {
            if(pet.distanceToSqr(Vec3.atCenterOf(next))>3.5*3.5) {plan.route.clear();plan.movingTo=null;return;}
            pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);
            if(PetWork.breakProgress(pet,level,next,2)) dig(pet,level,next,level.getBlockState(next));
            pet.status("Sandığına yeni dönüş tüneli açıyor");return;
        }
        if(moveTo(pet,level,plan,next)) {plan.route.removeFirst();plan.movingTo=null;plan.stalls=0;}
        else if(plan.stalls>8 && clearBodyObstacle(pet,level,next,true)) return;
        else if(plan.stalls>Plan.STALL_LIMIT) {
            plan.avoidStalledStep(pet,next,now);
            plan.route.clear();
            pet.status("Sandığına yeni dönüş yolu arıyor");
            return;
        }
        pet.status("Yeni rotadan sandığına dönüyor");
    }

    private static int returnStepCost(PetEntity pet,ServerLevel level,BlockPos pos) {
        if(!returnArea(pet,pos) || !level.hasChunkAt(pos) || unsafeFluid(level,pos)) return -1;
        if(passable(level,pos)) return MinerTravel.fits(pet,level,pos) ? 1 : -1;
        return diggable(level,pos,true)?5:-1;
    }

    private static boolean returnArea(PetEntity pet,BlockPos pos) {
        BlockPos a=pet.cornerOne(),b=pet.cornerTwo(),home=pet.chestPos();
        if(a==null || b==null || home==null) return false;
        // Knockback, food travel or an old save can put the miner outside its selected field.
        // A return corridor must include its actual starting point, otherwise every first
        // neighbor is rejected and each retry finds the exact same impossible route.
        BlockPos current=pet.blockPosition();
        return pos.getX()>=Math.min(current.getX(),Math.min(home.getX(),Math.min(a.getX(),b.getX())))-4 && pos.getX()<=Math.max(current.getX(),Math.max(home.getX(),Math.max(a.getX(),b.getX())))+4
            && pos.getZ()>=Math.min(current.getZ(),Math.min(home.getZ(),Math.min(a.getZ(),b.getZ())))-4 && pos.getZ()<=Math.max(current.getZ(),Math.max(home.getZ(),Math.max(a.getZ(),b.getZ())))+4
            && pos.getY()>=Math.max(pet.level().getMinBuildHeight(),Math.min(current.getY(),Math.min(home.getY(),Math.min(a.getY(),b.getY())))-4)
            && pos.getY()<=Math.min(pet.level().getMaxBuildHeight()-1,Math.max(current.getY(),Math.max(home.getY(),Math.max(a.getY(),b.getY())))+4);
    }

    private static boolean cargoFull(PetEntity pet) {
        int slots = 0;
        int items = 0;
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            ItemStack stack = pet.inventory().getItem(i);
            if (!stack.isEmpty()) {
                slots++;
                items += stack.getCount();
            }
        }
        return slots >= 16 || items >= 512;
    }

    private static void work(PetEntity pet, ServerLevel level, Plan plan) {
        BlockPos current = pet.blockPosition();
        if (!travelArea(pet, current)) {
            BlockPos entry = entrance(pet, level);
            if (entry == null) {
                pet.status("Seçilen alanda güvenli giriş yok");
                return;
            }
            moveTo(pet, level, plan, entry);
            pet.status("Maden alanına gidiyor");
            return;
        }
        if(level.getGameTime()>=plan.nextBedrockCheck) {
            plan.nextBedrockCheck=level.getGameTime()+40;
            for(int dy=1;dy<=2;dy++) {
                BlockPos below=current.below(dy);
                if(!level.hasChunkAt(below)) continue;
                var bottom=level.getBlockState(below);
                if(bottom.is(Blocks.BEDROCK) || !bottom.isAir() && level.getBlockEntity(below)==null && bottom.getDestroySpeed(level,below)<0) {
                    int floor=Math.min(Math.max(pet.cornerOne().getY(),pet.cornerTwo().getY()),below.getY()+5);
                    if(floor>pet.miningFloor()) {pet.miningFloor(floor);pet.miningSurveyIndex(0);plan.caveSteps=0;plan.clearRoute();pet.status("Kırılmaz taban: birkaç blok yukarıdaki katı araştıracak");}
                }
            }
        }
        if(current.getY()<pet.miningFloor()) {
            if(plan.route.isEmpty()) {
                var rise=surveyRoute(pet,level,current,new BlockPos(current.getX(),pet.miningFloor(),current.getZ()));
                if(rise!=null) {plan.route.addAll(rise);plan.purpose="Tabandan yükselip yatay aramaya geçiyor";}
            }
            if(!plan.route.isEmpty()) followWorkRoute(pet,level,plan);
            else pet.status("Kırılmaz tabanın üstünde güvenli arama katı buluyor");
            return;
        }
        // Finish the selected route before rescanning. Replacing it every 10-20 ticks
        // could alternate the first step and reset all collision/stall progress forever.
        if (plan.route.isEmpty()) {
            plan.lastOreScan = level.getGameTime();
            List<BlockPos> oreRoute = sensedOreRoute(pet, level);
            if((oreRoute==null || oreRoute.isEmpty()) && level.getGameTime()>=plan.nextSightScan) {
                plan.nextSightScan=level.getGameTime()+40;
                oreRoute=visibleOreRoute(pet,level);
            }
            if (oreRoute != null && !oreRoute.isEmpty()) {
                plan.route.clear();
                plan.route.addAll(oreRoute);
                plan.purpose = "Gördüğü cevhere gidiyor";
            }
        }
        if (!plan.route.isEmpty()) {
            followWorkRoute(pet, level, plan);
            return;
        }
        rememberCell(pet, current);
        BlockPos survey = surveyTarget(pet);
        for (int i = 0; i < 8 && survey != null && current.distManhattan(survey) <= 1; i++) {
            pet.miningSurveyIndex(pet.miningSurveyIndex() + 1);
            if (pet.miningSurveyIndex() % 5 == 0) plan.caveSteps = 0;
            survey = surveyTarget(pet);
        }
        if (survey == null) { pet.status("Seçili bölgedeki arama hatlarını tamamladı"); return; }
        boolean seekDeeper = current.getY() > survey.getY() + 12
            && pet.miningVisited().size() >= 24;
        List<BlockPos> cave = plan.caveSteps < 24 ? caveRoute(pet, level, seekDeeper, survey.getY()) : null;
        if (cave != null && !cave.isEmpty()) {
            plan.route.addAll(cave);
            plan.purpose = "Mağarada yeni yolu geziyor";
            followWorkRoute(pet, level, plan);
            return;
        }
        BlockPos nextSurveyCell = current.offset(Integer.signum(survey.getX() - current.getX()),
            Integer.signum(survey.getY() - current.getY()), Integer.signum(survey.getZ() - current.getZ()));
        if (!level.hasChunkAt(nextSurveyCell)) {
            pet.status("Sıradaki arama hattının bölgesi yüklü değil");
            return;
        }
        List<BlockPos> surveyRoute = surveyRoute(pet, level, current, survey);
        if (surveyRoute != null && !surveyRoute.isEmpty()) {
            plan.route.addAll(surveyRoute);
            plan.purpose = current.getY() == survey.getY() ? "Seçili katı yatay hatlarla araştırıyor"
                : "Arama katına geçiş açıyor";
            plan.surveyFailures = 0;
            followWorkRoute(pet, level, plan);
            return;
        }
        if (level.getGameTime() >= plan.nextSurveyRetry) {
            plan.nextSurveyRetry = level.getGameTime() + 40;
            if (++plan.surveyFailures >= 4) {
                pet.miningSurveyIndex(pet.miningSurveyIndex() + 1);
                plan.surveyFailures = 0;
            }
        }
        pet.status("Engelli arama hattı için başka geçit arıyor");
    }

    static BlockPos surveyTarget(PetEntity pet) {
        BlockPos a=pet.cornerOne(),b=pet.cornerTwo();
        int top=Math.max(a.getY(),b.getY()),bottom=Math.min(top,Math.max(Math.min(a.getY(),b.getY()),pet.miningFloor()));
        return MiningSurvey.target(new BlockPos(a.getX(),a.getY()<=b.getY()?bottom:top,a.getZ()),
            new BlockPos(b.getX(),b.getY()<a.getY()?bottom:top,b.getZ()),pet.miningSurveyIndex());
    }

    private static List<BlockPos> surveyRoute(PetEntity pet, ServerLevel level, BlockPos start, BlockPos target) {
        // Plan only the next few blocks, never the entire 512x512 area in one tick.
        for (int length : new int[] {6, 3, 1}) {
            BlockPos goal = start.offset(Mth.clamp(target.getX() - start.getX(), -length, length),
                Mth.clamp(target.getY() - start.getY(), -length, length),
                Mth.clamp(target.getZ() - start.getZ(), -length, length));
            if (!level.hasChunkAt(goal)) continue;
            MinerRoutePlanner.Route path = MinerRoutePlanner.find(start, Map.of(goal, 0), 12, 12, pos -> {
                if (!travelArea(pet, pos) || !level.hasChunkAt(pos) || unsafeFluid(level, pos)
                    || pet.miningSkipped().contains(pos.asLong())) return -1;
                if (passable(level, pos)) return 1;
                if (pet.disabled().contains(oreKey(level.getBlockState(pos)))) return -1;
                return pet.inArea(pos) && diggable(level, pos, true) ? 5 : -1;
            });
            if (path != null) return path.steps();
        }
        return null;
    }

    private static void followWorkRoute(PetEntity pet, ServerLevel level, Plan plan) {
        BlockPos step = plan.route.peekFirst();
        if (step == null) return;
        if (!travelArea(pet, step) || !level.hasChunkAt(step) || unsafeFluid(level, step)) {
            reject(pet, plan, step);
            return;
        }
        BlockState state = level.getBlockState(step);
        if (!passable(level, step)) {
            if (!pet.inArea(step) || !diggable(level, step, true)
                || pet.disabled().contains(oreKey(state))) {
                reject(pet, plan, step);
                return;
            }
            if (pet.distanceToSqr(Vec3.atCenterOf(step)) > 3.5 * 3.5) {
                BlockPos side = openSide(pet, level, step);
                if (side != null) moveTo(pet, level, plan, side);
                pet.status("Kazı yüzüne yaklaşıyor");
                return;
            }
            if (!PetWork.breakProgress(pet, level, step, 2)) {
                pet.status(plan.purpose);
                return;
            }
            dig(pet, level, step, state);
            return;
        }
        if (!moveTo(pet, level, plan, step)) {
            if (plan.stalls > 8 && clearBodyObstacle(pet, level, step, false)) return;
            if (plan.stalls > 36) reject(pet, plan, step);
            else pet.status(plan.purpose);
            return;
        }
        rememberStep(pet, level, step);
        rememberCell(pet, step);
        if (plan.purpose.startsWith("Mağara")) plan.caveSteps++;
        plan.route.removeFirst();
        plan.movingTo = null;
        plan.stalls = 0;
        pet.status(plan.purpose);
    }

    private static void reject(PetEntity pet, Plan plan, BlockPos step) {
        pet.miningSkipped().add(step.asLong());
        plan.clearRoute();
        pet.getNavigation().stop();
        PetWork.cancelBreak(pet);
        pet.status("Güvensiz kazı adımını atladı");
    }

    static List<BlockPos> sensedOreRoute(PetEntity pet, ServerLevel level) {
        BlockPos start = pet.blockPosition();
        if (!level.hasChunkAt(start)) return null;
        BlockPos best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int dx = -5; dx <= 5; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) {
            BlockPos pos = start.offset(dx, dy, dz);
            if (!pet.inArea(pos) || !level.hasChunkAt(pos)
                || pet.miningSkipped().contains(pos.asLong()) || unsafeFluid(level, pos)) continue;
            String ore = oreKey(level.getBlockState(pos));
            if (ore == null || pet.disabled().contains(ore)) continue;
            double score = oreValue(ore) * 5.0 - start.distSqr(pos) * 0.25;
            score += pet.cravingBonus("ore:" + ore);
            if (ore.equals(pet.priority())) score += 1000;
            score += Math.min(25, pet.workReward("ore:" + ore) * 0.1);
            if (score > bestScore) {
                best = pos;
                bestScore = score;
            }
        }
        if (best == null) return null;
        return orePath(pet, level, start, best);
    }

    private static List<BlockPos> visibleOreRoute(PetEntity pet,ServerLevel level) {
        var ores=new ArrayList<>(MinerSight.visibleOres(pet,level));
        ores.sort(Comparator.comparingDouble((BlockPos pos)-> {
            String ore=oreKey(level.getBlockState(pos));
            return (pet.priority().equals(ore)?1000:0)+oreValue(ore)*5-pet.blockPosition().distSqr(pos)*.25;
        }).reversed());
        for(int i=0;i<Math.min(4,ores.size());i++) {
            BlockPos ore=ores.get(i);if(unsafeFluid(level,ore)) continue;
            var route=MinerRoutePlanner.find(pet.blockPosition(),Map.of(ore,0),24,24,pos->{
                if(!travelArea(pet,pos) || !level.hasChunkAt(pos) || unsafeFluid(level,pos) || pet.miningSkipped().contains(pos.asLong())) return -1;
                if(passable(level,pos)) return 1;
                return pet.inArea(pos) && !pet.disabled().contains(oreKey(level.getBlockState(pos))) && diggable(level,pos,true)?5:-1;
            });
            if(route!=null && !route.steps().isEmpty()) return route.steps();
        }
        return null;
    }

    private record RouteNode(BlockPos pos, int cost) { }

    private static List<BlockPos> orePath(PetEntity pet, ServerLevel level, BlockPos start, BlockPos ore) {
        PriorityQueue<RouteNode> queue = new PriorityQueue<>(Comparator.comparingInt(RouteNode::cost));
        Map<Long, Integer> costs = new HashMap<>();
        Map<Long, BlockPos> parent = new HashMap<>();
        queue.add(new RouteNode(start, 0));
        costs.put(start.asLong(), 0);
        int examined = 0;
        while (!queue.isEmpty() && examined++ < SEARCH_LIMIT) {
            RouteNode node = queue.poll();
            BlockPos pos = node.pos();
            if (node.cost() != costs.getOrDefault(pos.asLong(), Integer.MAX_VALUE)) continue;
            if (pos.equals(ore)) return reconstruct(start, ore, parent);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (Math.abs(next.getX() - start.getX()) > 5
                    || Math.abs(next.getY() - start.getY()) > 5
                    || Math.abs(next.getZ() - start.getZ()) > 5
                    || !pet.inArea(next) || !level.hasChunkAt(next)
                    || pet.miningSkipped().contains(next.asLong()) || unsafeFluid(level, next)) continue;
                boolean open = passable(level, next);
                if (!open && (!diggable(level, next, true)
                    || pet.disabled().contains(oreKey(level.getBlockState(next))))) continue;
                int cost = node.cost() + (open ? 1 : 5);
                if (cost >= costs.getOrDefault(next.asLong(), Integer.MAX_VALUE)) continue;
                costs.put(next.asLong(), cost);
                parent.put(next.asLong(), pos);
                queue.add(new RouteNode(next, cost));
            }
        }
        return null;
    }

    private static List<BlockPos> caveRoute(PetEntity pet, ServerLevel level, boolean seekDeeper, int surveyY) {
        BlockPos start = pet.blockPosition();
        if (!level.hasChunkAt(start) || !passable(level, start)) return null;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        Map<Long, BlockPos> parent = new HashMap<>();
        queue.add(start);
        seen.add(start.asLong());
        BlockPos best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        while (!queue.isEmpty() && seen.size() < SEARCH_LIMIT) {
            BlockPos pos = queue.removeFirst();
            int surface = Math.max(pet.cornerOne().getY(), pet.cornerTwo().getY());
            boolean underground = !level.canSeeSky(pos) || pos.getY() < surface - 4;
            if (underground && pet.inArea(pos)
                && (seekDeeper ? pos.getY() < start.getY() && pos.getY()>=surveyY-2 : Math.abs(pos.getY()-surveyY)<=3)
                && !pet.miningVisited().contains(cell(pet, pos))
                && caveWall(level, pos)) {
                double score = -Math.abs(surveyY-pos.getY())*8.0 - start.distSqr(pos)*0.025;
                if (score > bestScore) {
                    best = pos;
                    bestScore = score;
                }
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!travelArea(pet, next) || Math.abs(next.getX() - start.getX()) > 16
                    || Math.abs(next.getZ() - start.getZ()) > 16
                    || Math.abs(next.getY() - start.getY()) > 12
                    || seen.contains(next.asLong()) || !level.hasChunkAt(next)
                    || next.getY()<pet.miningFloor() || !passable(level, next) || unsafeFluid(level, next)) continue;
                seen.add(next.asLong());
                parent.put(next.asLong(), pos);
                queue.addLast(next);
            }
        }
        return best == null ? null : reconstruct(start, best, parent);
    }

    private static boolean caveWall(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            if (level.hasChunkAt(side)
                && (diggable(level, side, true) || oreKey(level.getBlockState(side)) != null)) return true;
        }
        return false;
    }

    private static List<BlockPos> descentRoute(PetEntity pet, ServerLevel level, BlockPos current) {
        BlockPos below = current.below();
        if (pet.inArea(below) && level.hasChunkAt(below) && usableStep(level, below)) {
            return List.of(below);
        }
        PriorityQueue<RouteNode> queue = new PriorityQueue<>(Comparator.comparingInt(RouteNode::cost));
        Map<Long, Integer> costs = new HashMap<>();
        Map<Long, BlockPos> parent = new HashMap<>();
        queue.add(new RouteNode(current, 0));
        costs.put(current.asLong(), 0);
        while (!queue.isEmpty() && costs.size() < 300) {
            RouteNode node = queue.poll();
            BlockPos pos = node.pos();
            if (node.cost() != costs.getOrDefault(pos.asLong(), Integer.MAX_VALUE)) continue;
            BlockPos lower = pos.below();
            if (!pos.equals(current) && pet.inArea(lower) && level.hasChunkAt(lower)
                && usableStep(level, lower)) {
                List<BlockPos> route = reconstruct(current, pos, parent);
                if (route != null) {
                    route.add(lower);
                    return route;
                }
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (!travelArea(pet, next) || Math.abs(next.getX() - current.getX()) > 10
                    || Math.abs(next.getZ() - current.getZ()) > 10
                    || !level.hasChunkAt(next) || !usableStep(level, next)
                    || (!pet.inArea(next) && !passable(level, next))) continue;
                int cost = node.cost() + (passable(level, next) ? 1 : 5);
                if (cost >= costs.getOrDefault(next.asLong(), Integer.MAX_VALUE)) continue;
                costs.put(next.asLong(), cost);
                parent.put(next.asLong(), pos);
                queue.add(new RouteNode(next, cost));
            }
        }
        return null;
    }

    private static BlockPos nextBranch(PetEntity pet, ServerLevel level, BlockPos current) {
        Direction[] directions = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        BlockPos best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < directions.length; i++) {
            BlockPos pos = current.relative(directions[(i + pet.workCursor()) & 3]);
            if (!pet.inArea(pos) || !level.hasChunkAt(pos) || !usableStep(level, pos)
                || passable(level, pos) || pet.miningSkipped().contains(pos.asLong())) continue;
            int score = pet.miningVisited().contains(cell(pet, pos)) ? 0 : 10;
            score += 4 - i;
            if (score > bestScore) {
                best = pos;
                bestScore = score;
            }
        }
        return best;
    }

    private static List<BlockPos> reconstruct(BlockPos start, BlockPos end, Map<Long, BlockPos> parent) {
        ArrayDeque<BlockPos> reversed = new ArrayDeque<>();
        BlockPos pos = end;
        while (!pos.equals(start)) {
            reversed.addFirst(pos);
            pos = parent.get(pos.asLong());
            if (pos == null || reversed.size() > SEARCH_LIMIT) return null;
        }
        return new ArrayList<>(reversed);
    }

    private static boolean followTrail(PetEntity pet, ServerLevel level, Plan plan, boolean backwards) {
        List<BlockPos> trail = pet.miningTrail();
        int cursor = pet.miningTripCursor();
        if (cursor < 0 || cursor >= trail.size()) return true;
        long now = level.getGameTime();
        if (now >= plan.nextShortcutCheck) {
            plan.nextShortcutCheck = level.getGameTime() + 20;
            int shortcut = MinerTravel.shortcutIndex(trail, cursor, backwards, pet.blockPosition(), candidate -> plan.canTry(pet.blockPosition(), candidate, now)
                && MinerTravel.clear(pet, level, candidate));
            if (shortcut != cursor) {
                cursor = shortcut;
                pet.miningTripCursor(cursor);
                plan.movingTo = null; plan.stalls = 0;
                pet.getNavigation().stop();
            }
        }
        BlockPos next = trail.get(cursor);
        if (!level.hasChunkAt(next)) {
            pet.status("Kayıtlı yolun parçası yüklü değil");
            return false;
        }
        if (!plan.canTry(pet.blockPosition(), next, now)
            || passable(level, next) && !MinerTravel.fits(pet, level, next)) {
            if (!replanTrail(pet, level, plan, backwards))
                pet.status("Dar dönüş geçidini dolaşan rota arıyor");
            return false;
        }
        if (unsafeFluid(level, next) || !passable(level, next)) {
            if (!diggable(level, next, true) || unsafeFluid(level, next)) {
                if (!replanTrail(pet, level, plan, backwards))
                    pet.status("Dönüş engelinin çevresinde güvenli tünel arıyor");
                return false;
            }
            if (pet.distanceToSqr(Vec3.atCenterOf(next)) > 3.5 * 3.5) {
                BlockPos side = openSide(pet, level, next);
                if (side != null) moveTo(pet, level, plan, side);
                // A diggable node can be far away behind an unbreakable wall.
                // Waiting to get within digging reach must also have a fallback;
                // otherwise this branch never reaches the usual stall recovery.
                if (side == null || plan.stalls > 20) {
                    if (backwards) {
                        plan.clearRoute();
                        pet.getNavigation().stop();PetWork.cancelBreak(pet);
                        followHomeRoute(pet,level,plan);
                    } else replanTrail(pet,level,plan,false);
                    return false;
                }
                pet.status("Dönüş yolundaki engele yaklaşıyor");
                return false;
            }
            if (!PetWork.breakProgress(pet, level, next, 2)) {
                pet.status("Dönüş yolundaki engeli kırıyor");
                return false;
            }
            dig(pet, level, next, level.getBlockState(next));
            return false;
        }
        if (!moveTo(pet, level, plan, next)) {
            if (plan.stalls > 8) {
                if (clearBodyObstacle(pet, level, next, true)) return false;
                BlockHitResult hit = level.clip(new ClipContext(pet.getEyePosition(),
                    Vec3.atCenterOf(next), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, pet));
                if (hit.getType() == HitResult.Type.BLOCK && level.hasChunkAt(hit.getBlockPos())
                    && diggable(level, hit.getBlockPos(), true)
                    && !unsafeFluid(level, hit.getBlockPos())
                    && pet.distanceToSqr(Vec3.atCenterOf(hit.getBlockPos())) <= 3.5 * 3.5) {
                    BlockPos obstacle = hit.getBlockPos();
                    if (PetWork.breakProgress(pet, level, obstacle, 2))
                        dig(pet, level, obstacle, level.getBlockState(obstacle));
                    pet.status("Dönüş yolundaki engeli açıyor");
                    return false;
                }
            }
            if (plan.stalls > Plan.STALL_LIMIT) {
                plan.avoidStalledStep(pet, next, now);
                if (replanTrail(pet, level, plan, backwards)) return false;
                pet.status("Kayıtlı yola farklı açıdan yaklaşıyor");
            } else pet.status(backwards ? "Sandığa dönüyor" : "Kazı noktasına dönüyor");
            return false;
        }
        pet.miningTripCursor(cursor + (backwards ? -1 : 1));
        plan.movingTo = null;
        plan.stalls = 0;
        pet.status(backwards ? "Kayıtlı yoldan sandığa dönüyor" : "Kayıtlı yoldan kazıya dönüyor");
        return false;
    }

    private static boolean replanTrail(PetEntity pet, ServerLevel level, Plan plan, boolean backwards) {
        long now = level.getGameTime();
        if (now < plan.nextDetourRetry) return false;
        plan.nextDetourRetry = now + 40;
        int radius = Math.min(64, 24 + plan.detourAttempts * 8);
        plan.detourAttempts++;
        BlockPos start = pet.blockPosition();
        Map<BlockPos, Integer> goals = new HashMap<>();
        List<BlockPos> trail = pet.miningTrail();
        int cursor = pet.miningTripCursor();
        for (int i = cursor, checked = 0; i >= 0 && i < trail.size() && checked < 128;
             i += backwards ? -1 : 1, checked++) {
            BlockPos candidate = trail.get(i);
            if (!candidate.equals(start) && Math.abs(candidate.getX() - start.getX()) <= radius
                && Math.abs(candidate.getZ() - start.getZ()) <= radius && Math.abs(candidate.getY() - start.getY()) <= 48
                && passable(level, candidate) && MinerTravel.fits(pet, level, candidate) && !unsafeFluid(level, candidate)) {
                goals.put(candidate, i);
                if (goals.size() >= 24) break;
            }
        }
        MinerRoutePlanner.Route detour = MinerRoutePlanner.find(start, goals, radius, 48, pos -> {
            if (!travelArea(pet, pos) || !level.hasChunkAt(pos) || unsafeFluid(level, pos)) return -1;
            if (passable(level, pos)) return MinerTravel.fits(pet, level, pos) ? 1 : -1;
            return pet.inArea(pos) && diggable(level, pos, true) ? 5 : -1;
        }, (from, to) -> plan.canTry(from, to, now));
        if (detour == null) return false;
        int removed = Math.abs(cursor - detour.targetIndex());
        if (trail.size() - removed + detour.steps().size() > 8192) return false;
        int newCursor = MinerRoutePlanner.replaceTrail(trail, cursor, start, detour, backwards);
        pet.miningTripCursor(newCursor);
        PetWork.cancelBreak(pet);
        pet.getNavigation().stop();
        plan.movingTo = null;
        plan.stalls = 0;
        plan.detourAttempts = 0;
        plan.nextDetourRetry = 0;
        pet.status("Engeli dolaşan yeni dönüş yolunu kaydetti");
        return true;
    }

    private static void rememberStep(PetEntity pet, ServerLevel level, BlockPos pos) {
        if (!travelArea(pet, pos) || !level.hasChunkAt(pos) || !passable(level, pos)) return;
        List<BlockPos> trail = pet.miningTrail();
        if (trail.isEmpty()) {
            trail.add(pos.immutable());
            return;
        }
        if (trail.get(trail.size() - 1).equals(pos)) return;
        for (int i = trail.size() - 2; i >= 0; i--) {
            if (trail.get(i).equals(pos)) {
                trail.subList(i + 1, trail.size()).clear();
                return;
            }
        }
        if (trail.size() < TRAIL_LIMIT) trail.add(pos.immutable());
    }

    private static BlockPos openSide(PetEntity pet, ServerLevel level, BlockPos blocked) {
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Direction direction : Direction.values()) {
            BlockPos side = blocked.relative(direction);
            if (!travelArea(pet, side) || !passable(level, side)
                || unsafeFluid(level, side)) continue;
            double candidate = pet.distanceToSqr(Vec3.atCenterOf(side));
            if (candidate < distance) {
                distance = candidate;
                best = side;
            }
        }
        return best;
    }

    private static void rememberCell(PetEntity pet, BlockPos pos) {
        if (pet.inArea(pos) && pet.miningVisited().size() < 32768)
            pet.miningVisited().add(cell(pet, pos));
    }

    private static long cell(PetEntity pet, BlockPos pos) {
        int x = Math.min(pet.cornerOne().getX(), pet.cornerTwo().getX());
        int y = Math.min(pet.cornerOne().getY(), pet.cornerTwo().getY());
        int z = Math.min(pet.cornerOne().getZ(), pet.cornerTwo().getZ());
        return new BlockPos(x + Math.floorDiv(pos.getX() - x, 3) * 3,
            y + Math.floorDiv(pos.getY() - y, 2) * 2,
            z + Math.floorDiv(pos.getZ() - z, 3) * 3).asLong();
    }

    private static boolean moveTo(PetEntity pet, ServerLevel level, Plan plan, BlockPos pos) {
        Vec3 standard = MinerTravel.feet(pos);
        Vec3 anchor = pet.miningTripMode() == 0 || !passable(level, pos) ? null : MinerTravel.anchor(pet, level, pos);
        Vec3 target = anchor == null ? standard : anchor;
        double x = target.x;
        double y = target.y;
        double z = target.z;
        double distance = pet.distanceToSqr(x, y, z);
        // At the learned floor, a 0.25-block arrival radius could finish just
        // below the next cell (-55.01), then repeat the same ascent forever.
        double arrival = pet.miningTripMode()==0 && pet.getY()<pet.miningFloor()
            && pos.getY()>=pet.miningFloor() ? .10 : .25;
        if (!standard.equals(target)) arrival = .06;
        if (distance <= arrival * arrival) {
            plan.adjustedFlight = !standard.equals(target);
            plan.steeringCorner = null;
            pet.getNavigation().stop();
            pet.setDeltaMovement(pet.getDeltaMovement().scale(.25));
            return true;
        }
        if (!pos.equals(plan.movingTo)) {
            plan.movingTo = pos.immutable();
            plan.steeringCorner = null;
            plan.bestDistance = distance;
            plan.stalls = 0;
            pet.getNavigation().stop();
            pet.setDeltaMovement(pet.getDeltaMovement().scale(.45));
        } else if (distance < plan.bestDistance - 0.04) {
            plan.bestDistance = distance;
            plan.stalls = 0;
        } else plan.stalls++;
        Vec3 steering = target;
        if (anchor != null && (!standard.equals(anchor) || plan.adjustedFlight)) {
            Vec3 from = pet.position();
            Vec3 corner = plan.steeringCorner;
            if (corner != null && from.distanceToSqr(corner) > .06 * .06
                && MinerTravel.clearBetween(pet, level, from, corner)
                && MinerTravel.clearBetween(pet, level, corner, target)) steering = corner;
            else steering = FlightClearance.steering(from, target,
                (start, end) -> MinerTravel.clearBetween(pet, level, start, end));
            plan.steeringCorner = target.equals(steering) ? null : steering;
        }
        boolean tightLeg = anchor != null && (!standard.equals(target) || plan.adjustedFlight);
        if (steering != null && passable(level, pos) && (tightLeg
            || (distance <= 4.0 ? MinerTravel.fits(pet, level, pos) : MinerTravel.clear(pet, level, pos)))) {
            if (!pet.getNavigation().isDone()) pet.getNavigation().stop();
            // Air acceleration ignores much of the vanilla movement-speed reduction.
            // Brake the actual momentum at corners and when it points away from the goal.
            Vec3 remaining=steering.subtract(pet.position());
            if(remaining.dot(pet.getDeltaMovement())<0) pet.setDeltaMovement(pet.getDeltaMovement().scale(.2));
            else if(distance<1) pet.setDeltaMovement(pet.getDeltaMovement().scale(.65));
            if (!steering.equals(target)) pet.setDeltaMovement(Vec3.ZERO);
            double approachSpeed = pet.flightSpeed() * Mth.clamp(remaining.length() / 1.5D, 0.20D, 1D);
            pet.getMoveControl().setWantedPosition(steering.x, steering.y, steering.z, approachSpeed);
        } else if (pet.getNavigation().isDone()) {
            pet.getNavigation().moveTo(x, y, z, pet.flightSpeed());
        }
        return false;
    }

    static boolean clearBodyObstacle(PetEntity pet, ServerLevel level, BlockPos target, boolean returning) {
        BlockPos obstacle = routeObstacle(pet, level, target);
        if (obstacle == null || !diggable(level, obstacle, true) || unsafeFluid(level, obstacle)
            || !(returning?returnArea(pet,obstacle):travelArea(pet, obstacle)) || !returning && (!pet.inArea(obstacle)
                || pet.disabled().contains(oreKey(level.getBlockState(obstacle))))) return false;
        pet.getNavigation().stop();
        pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        pet.setDeltaMovement(Vec3.ZERO);
        if (PetWork.breakProgress(pet, level, obstacle, 2))
            dig(pet, level, obstacle, level.getBlockState(obstacle));
        pet.status(returning ? "Gövdesine takılan dönüş engelini kırıyor" : "Dar geçitteki engeli temizliyor");
        return true;
    }

    static BlockPos routeObstacle(PetEntity pet, ServerLevel level, BlockPos target) {
        Vec3 end = new Vec3(target.getX() + 0.5, target.getY() + 0.18, target.getZ() + 0.5);
        Vec3 delta = end.subtract(pet.position());
        double length = delta.length();
        if (length > 3.5) return null;
        int samples = Math.max(1, (int) Math.ceil(length / 0.15));
        double halfWidth = pet.getBbWidth() / 2.0;
        for (int i = 0; i <= samples; i++) {
            Vec3 feet = pet.position().add(delta.scale((double) i / samples));
            AABB body = new AABB(feet.x - halfWidth, feet.y, feet.z - halfWidth,
                feet.x + halfWidth, feet.y + pet.getBbHeight(), feet.z + halfWidth);
            for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(body.minX), Mth.floor(body.minY), Mth.floor(body.minZ),
                Mth.floor(body.maxX), Mth.floor(body.maxY), Mth.floor(body.maxZ))) {
                if (!level.hasChunkAt(pos)) continue;
                for (AABB shape : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
                    if (shape.move(pos).intersects(body)) return pos.immutable();
                }
            }
        }
        return null;
    }

    private static BlockPos entrance(PetEntity pet, ServerLevel level) {
        int minX = Math.min(pet.cornerOne().getX(), pet.cornerTwo().getX());
        int maxX = Math.max(pet.cornerOne().getX(), pet.cornerTwo().getX());
        int minZ = Math.min(pet.cornerOne().getZ(), pet.cornerTwo().getZ());
        int maxZ = Math.max(pet.cornerOne().getZ(), pet.cornerTwo().getZ());
        int x = Math.max(minX, Math.min(maxX, pet.blockPosition().getX()));
        int z = Math.max(minZ, Math.min(maxZ, pet.blockPosition().getZ()));
        int top = Math.max(pet.cornerOne().getY(), pet.cornerTwo().getY());
        for (int dy = 1; dy <= 4; dy++) {
            BlockPos pos = new BlockPos(x, top + dy, z);
            if (level.hasChunkAt(pos) && passable(level, pos) && !unsafeFluid(level, pos)) return pos;
        }
        return null;
    }

    private static boolean travelArea(PetEntity pet, BlockPos pos) {
        return pos.getX() >= Math.min(pet.cornerOne().getX(), pet.cornerTwo().getX())
            && pos.getX() <= Math.max(pet.cornerOne().getX(), pet.cornerTwo().getX())
            && pos.getZ() >= Math.min(pet.cornerOne().getZ(), pet.cornerTwo().getZ())
            && pos.getZ() <= Math.max(pet.cornerOne().getZ(), pet.cornerTwo().getZ())
            && pos.getY() >= Math.min(pet.cornerOne().getY(), pet.cornerTwo().getY())
            && pos.getY() <= Math.max(pet.cornerOne().getY(), pet.cornerTwo().getY()) + 4;
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && (level.getFluidState(pos).isEmpty() || level.getFluidState(pos).is(FluidTags.WATER))
            && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean usableStep(ServerLevel level, BlockPos pos) {
        return !unsafeFluid(level, pos)
            && (passable(level, pos) || diggable(level, pos, true));
    }

    private static boolean unsafeFluid(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return true;
        if (!level.getFluidState(pos).isEmpty() && !level.getFluidState(pos).is(FluidTags.WATER)) return true;
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            if (level.hasChunkAt(side) && level.getFluidState(side).is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    static boolean diggable(ServerLevel level, BlockPos pos, boolean includeOre) {
        if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) != null) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0) return false;
        if (includeOre && oreKey(state) != null) return true;
        if (state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            Sinek.id("miner_excavatable")))) return true;
        // Common modded stone tags and pickaxe-mined cave formations with partial collision shapes.
        if (state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
            || state.is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER)) return true;
        for (String id : List.of("c:stones", "c:stone", "forge:stone"))
            if (state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                net.minecraft.resources.ResourceLocation.parse(id)))) return true;
        var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!blockId.getNamespace().equals("minecraft") && state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)
            && !state.isCollisionShapeFullBlock(level, pos) && state.getDestroySpeed(level, pos) <= 5) return true;
        return state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
            || state.is(Blocks.TUFF) || state.is(Blocks.ANDESITE)
            || state.is(Blocks.DIORITE) || state.is(Blocks.GRANITE)
            || state.is(Blocks.NETHERRACK) || state.is(Blocks.END_STONE)
            || state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK)
            || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)
            || state.is(Blocks.GRAVEL) || state.is(Blocks.SAND)
            || state.is(Blocks.RED_SAND) || state.is(Blocks.CLAY);
    }

    static void dig(PetEntity pet, ServerLevel level, BlockPos pos, BlockState state) {
        List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos),
            pet, PetMastery.miningTool(pet.workLevel(), level));
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) return;
        level.levelEvent(2001, pos, Block.getId(state));
        String ore = oreKey(state);
        for (ItemStack drop : drops) {
            String material = materialKey(drop);
            if (pet.stoneGenerator() || !pet.disabled().contains(material)) {
                ItemStack left = pet.inventory().addItem(drop.copy());
                int collected = drop.getCount() - left.getCount();
                if (collected > 0) pet.miningMaterials().merge(material, collected, Integer::sum);
                if (!left.isEmpty()) pet.spawnAtLocation(left);
            } else {
                // A forbidden filler can still be dug for a tunnel; its drops stay at the block.
                Block.popResource(level, pos, drop.copy());
            }
        }
        if (ore != null) {
            boolean first = !pet.discoveries().containsKey(ore);
            pet.discover(ore);
            pet.rewardWork("ore:" + ore, Math.min(32, oreValue(ore) + (first ? 5 : 0)));
            pet.fruitlessMining(0);
            pet.status("Cevher topladı: " + ore);
        } else {
            pet.fruitlessMining(pet.fruitlessMining() + 1);
            if (pet.fruitlessMining() % 8 == 0) pet.rewardWork("explore", 1);
        }
    }

    static String oreKey(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.contains("coal_ore")) return "coal";
        if (path.contains("iron_ore")) return "iron";
        if (path.contains("copper_ore")) return "copper";
        if (path.contains("gold_ore")) return "gold";
        if (path.contains("redstone_ore")) return "redstone";
        if (path.contains("lapis_ore")) return "lapis";
        if (path.contains("diamond_ore")) return "diamond";
        if (path.contains("emerald_ore")) return "emerald";
        if (path.equals("nether_quartz_ore")) return "quartz";
        if (path.equals("ancient_debris")) return "ancient_debris";
        return ModdedOres.key(state);
    }

    static String materialKey(ItemStack stack) {
        if (stack.is(Items.COAL)) return "coal";
        if (stack.is(Items.RAW_IRON) || stack.is(Items.IRON_ORE) || stack.is(Items.DEEPSLATE_IRON_ORE)) return "iron";
        if (stack.is(Items.RAW_COPPER)) return "copper";
        if (stack.is(Items.RAW_GOLD) || stack.is(Items.GOLD_NUGGET)) return "gold";
        if (stack.is(Items.REDSTONE)) return "redstone";
        if (stack.is(Items.LAPIS_LAZULI)) return "lapis";
        if (stack.is(Items.DIAMOND)) return "diamond";
        if (stack.is(Items.EMERALD)) return "emerald";
        if (stack.is(Items.QUARTZ)) return "quartz";
        if (stack.is(Items.ANCIENT_DEBRIS)) return "ancient_debris";
        String modded = ModdedOres.materialKey(stack);
        if (modded != null) return modded;
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static int oreValue(String ore) {
        return switch (ore) {
            case "ancient_debris" -> 30;
            case "diamond" -> 25;
            case "emerald" -> 22;
            case "gold" -> 12;
            case "lapis", "redstone" -> 9;
            case "iron" -> 7;
            case "copper", "quartz" -> 5;
            default -> 3;
        };
    }

    private static final class Plan {
        private static final int STALL_LIMIT = 40;
        private static final int STALLED_STEP_RETRY_TICKS = 100;

        final ArrayDeque<BlockPos> route = new ArrayDeque<>();
        String purpose = "Kazıyor";
        BlockPos movingTo;
        Vec3 steeringCorner;
        boolean adjustedFlight;
        double bestDistance = Double.POSITIVE_INFINITY;
        int stalls;
        long lastOreScan;
        long nextSightScan;
        boolean unloading;
        long nextDetourRetry;
        int detourAttempts;
        int caveSteps;
        int surveyFailures;
        long nextSurveyRetry;
        long nextShortcutCheck;
        long nextBedrockCheck;
        boolean homeRoute;
        BlockPos stalledFrom;
        BlockPos stalledTo;
        long retryStalledStepAt;

        boolean canTry(BlockPos from, BlockPos to, long now) {
            return now >= retryStalledStepAt || !from.equals(stalledFrom) || !to.equals(stalledTo);
        }

        void avoidStalledStep(PetEntity pet, BlockPos target, long now) {
            stalledFrom = pet.blockPosition();
            stalledTo = target.immutable();
            retryStalledStepAt = now + STALLED_STEP_RETRY_TICKS;
            movingTo = null;
            stalls = 0;
            pet.getNavigation().stop();
            pet.setDeltaMovement(Vec3.ZERO);
        }

        void clearRoute() {
            homeRoute=false;
            adjustedFlight=false;
            steeringCorner=null;
            route.clear();
            movingTo = null;
            bestDistance = Double.POSITIVE_INFINITY;
            stalls = 0;
            nextShortcutCheck = 0;
        }
    }
}
