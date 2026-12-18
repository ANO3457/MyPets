package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Complete, time-sliced worker paths: a distant entrance may initially lead away from the destination. */
final class WorkerRoutes {
    private static final int NODE_LIMIT=32768, TICK_BUDGET=128;
    private record Node(BlockPos pos,int cost,int score) { }
    private record Learned(String dimension,List<BlockPos> cells) { }
    private static final WeakHashMap<PetEntity,List<Learned>> MEMORY=new WeakHashMap<>();
    private static final WeakHashMap<PetEntity,Integer> HITS=new WeakHashMap<>();
    private static final WeakHashMap<PetEntity,Integer> CLEARS=new WeakHashMap<>();

    static int cacheHits(PetEntity pet) {return HITS.getOrDefault(pet,0);}
    static String debug(PetEntity pet) {return "cached="+MEMORY.getOrDefault(pet,List.of()).size()+" hits="+cacheHits(pet)+" clears="+CLEARS.getOrDefault(pet,0);}
    static void invalidate(PetEntity pet) {MEMORY.remove(pet);CLEARS.merge(pet,1,Integer::sum);}
    static void remember(PetEntity pet,List<BlockPos> cells) {
        if(!pet.kind().constructor() && pet.kind()!=PetKind.ALCHEMIST && pet.kind()!=PetKind.COURIER && pet.kind()!=PetKind.CARETAKER) return;
        if(cells.size()<2 || cells.size()>4096) return;
        var routes=MEMORY.computeIfAbsent(pet,p->new ArrayList<>());
        if(routes.size()>=6) routes.remove(0);
        routes.add(new Learned(pet.level().dimension().location().toString(),List.copyOf(cells)));
    }
    static List<BlockPos> recalled(PetEntity pet,ServerLevel level,BlockPos target,double arrival,boolean chest,boolean deposit) {
        if(!pet.kind().constructor() && pet.kind()!=PetKind.ALCHEMIST && pet.kind()!=PetKind.COURIER && pet.kind()!=PetKind.CARETAKER) return null;
        for(var learned:MEMORY.getOrDefault(pet,List.of())) {
            if(!learned.dimension().equals(level.dimension().location().toString())) continue;
            var cells=learned.cells();boolean reverse=target.distManhattan(cells.get(0))<=6;
            if(!reverse && target.distManhattan(cells.get(cells.size()-1))>6) continue;
            // Nearby animals can share a route vicinity without sharing a reachable
            // endpoint. Reusing an undershooting route forever prevents a new search.
            var endpoint=cells.get(reverse?0:cells.size()-1);
            if(!PetFlightPath.free(pet,level,endpoint) || !(chest
                ?chestAccess(pet,level,PetFlightPath.anchor(pet,level,endpoint),target.below(),arrival,deposit)
                :PetFlightPath.targetReachableAt(pet,level,PetFlightPath.anchor(pet,level,endpoint),target,arrival*.3))) continue;
            int join=-1;double best=Double.POSITIVE_INFINITY;
            for(int i=0;i<cells.size();i++) {
                var cell=cells.get(i);var point=PetFlightPath.anchor(pet,level,cell);if(point==null)continue;
                double d=pet.position().distanceToSqr(point);
                if(d>16 || d>=best || !PetFlightPath.free(pet,level,cell) || !PetFlightPath.clearLeg(pet,level,cell)) continue;
                join=i;best=d;
            }
            if(join<0) continue;
            var path=new ArrayList<BlockPos>();
            for(int i=join;i>=0 && i<cells.size();i+=reverse?-1:1) path.add(cells.get(i));
            if(path.isEmpty()) continue;
            HITS.merge(pet,1,Integer::sum);return path;
        }
        return null;
    }
    static Vec3 feet(BlockPos pos) {return new Vec3(pos.getX()+.5,pos.getY()+.18,pos.getZ()+.5);}
    private static boolean chestAccess(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos chest,double arrival,boolean deposit) {
        return deposit?PetFlightPath.depositReachableAt(pet,level,feet,chest,Math.pow(Math.max(0,Math.sqrt(arrival)-.5),2))
            :PetFlightPath.chestReachableAt(pet,level,feet,chest,Math.min(6,arrival*.65));
    }

    static final class Search {
        private final BlockPos start,target;
        private final double arrival;
        private final boolean chest,deposit;
        private final boolean reverseFood;
        private final boolean builder;
        private boolean reverse;
        private boolean reversedAfterFailure;
        private net.minecraft.world.phys.AABB prospectiveBlock;
        private final List<BlockPos> goals=new ArrayList<>();
        private final PriorityQueue<Node> open=new PriorityQueue<>(Comparator.comparingInt(Node::score)
            .thenComparing(Comparator.comparingInt(Node::cost).reversed()));
        private final Map<BlockPos,Integer> costs=new HashMap<>();
        private final Map<BlockPos,BlockPos> parents=new HashMap<>();
        private final Map<BlockPos,Boolean> free=new HashMap<>();
        private final Map<BlockPos,Vec3> anchors=new HashMap<>();
        private final Map<BlockPos,Node> waiting=new LinkedHashMap<>();
        private long tick=Long.MIN_VALUE;
        private boolean initialized;
        boolean finished;
        List<BlockPos> result;
        String debug() {return "start="+start+" reverse="+reverse+" reverseFood="+reverseFood+" nodes="+costs.size()+" open="+open.size()+" waiting="+waiting.size()+" goals="+goals.size()+" finished="+finished;}
        Search(PetEntity pet,BlockPos target,double arrival,boolean chest,boolean deposit) {
            this.start=pet.blockPosition().immutable();this.target=target.immutable();this.arrival=arrival;this.chest=chest;this.deposit=deposit;
            this.reverseFood=pet.kind()==PetKind.MINER && pet.foodDetour();
            this.builder=pet.kind().constructor() || pet.stoneGenerator();
            // Search out of a deep depot before exploring the much larger open surface.
            this.reverse=reverseFood || chest && target.getY()<start.getY()-8;
        }
        Search(PetEntity pet,BlockPos target,net.minecraft.world.phys.AABB prospectiveBlock) {
            this(pet,target,9,true,false);this.prospectiveBlock=prospectiveBlock;
        }
        BlockPos pendingChunk() {return waiting.isEmpty()?target:waiting.keySet().iterator().next();}
        private int estimate(BlockPos pos) {return Math.max(0,pos.distManhattan(reverse?start:target)-(reverse?0:5));}
        private boolean allowed(ServerLevel level,BlockPos pos) {
            return pos.getY()>=level.getMinBuildHeight() && pos.getY()<level.getMaxBuildHeight()
                && Math.abs(pos.getX()-start.getX())<=axisRange(start.getX(),target.getX()) && Math.abs(pos.getZ()-start.getZ())<=axisRange(start.getZ(),target.getZ())
                && Math.abs(pos.getY()-start.getY())<=axisRange(start.getY(),target.getY())
                && pos.getX()>=Math.min(start.getX(),target.getX())-48 && pos.getX()<=Math.max(start.getX(),target.getX())+48
                && pos.getZ()>=Math.min(start.getZ(),target.getZ())-48 && pos.getZ()<=Math.max(start.getZ(),target.getZ())+48
                && pos.getY()>=Math.min(start.getY(),target.getY())-64 && pos.getY()<=Math.max(start.getY(),target.getY())+64;
        }
        private int axisRange(int from,int to) {return reverseFood || builder?Math.min(1024,Math.max(192,Math.abs(to-from)+48)):192;}
        private boolean free(PetEntity pet,ServerLevel level,BlockPos pos) {
            var cached=free.get(pos);if(cached!=null)return cached;
            var point=PetFlightPath.anchor(pet,level,pos);
            if(point!=null && prospectiveBlock!=null && pet.getBoundingBox().move(point.subtract(pet.position())).inflate(.03).intersects(prospectiveBlock))point=null;
            var key=pos.immutable();free.put(key,point!=null);
            if(point!=null)anchors.put(key,point);return point!=null;
        }
        void advance(PetEntity pet,ServerLevel level) {
            if(finished || tick==level.getGameTime()) return;tick=level.getGameTime();
            if(!initialized) {
                if(level.getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4)==null) return;
                int radius=deposit?(int)Math.ceil(Math.sqrt(arrival)):3;
                for(var p:BlockPos.betweenClosed(target.offset(-radius,-radius,-radius),target.offset(radius,radius,radius)))
                    // Leave a full block of margin for flight's arrival tolerance.
                    // A node exactly at chest reach could stop just outside reach.
                    if(free(pet,level,p) && (prospectiveBlock==null || prospectiveBlock.clip(anchors.get(p).add(0,pet.getBbHeight()*.5,0),net.minecraft.world.phys.Vec3.atCenterOf(chest?target.below():target)).isEmpty())
                        && (chest?chestAccess(pet,level,anchors.get(p),target.below(),arrival,deposit)
                        :PetFlightPath.targetReachableAt(pet,level,anchors.get(p),target,arrival*.3))) goals.add(p.immutable());
                if(goals.isEmpty()) {finished=true;return;}
                if(reverse) {
                    // A basket inside a closed room has a small search volume. Starting at
                    // its reachable faces finds the actual doorway before exploring open land.
                    for(var root:goals) {open.add(new Node(root,0,estimate(root)));costs.put(root,0);}
                    goals.clear();goals.add(start);
                } else {open.add(new Node(start,0,estimate(start)));costs.put(start,0);}
                initialized=true;
            }
            var iterator=waiting.entrySet().iterator();
            while(iterator.hasNext()) {
                var entry=iterator.next();var p=entry.getKey();
                if(level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null) {open.add(entry.getValue());iterator.remove();}
            }
            int expanded=0;
            int budget=pet.kind()==PetKind.COPIER?512:TICK_BUDGET;
            long deadline=pet.kind()==PetKind.COPIER?System.nanoTime()+3_000_000:Long.MAX_VALUE;
            while(!open.isEmpty() && expanded++<budget && costs.size()<=NODE_LIMIT) {
                if(expanded>16 && (expanded&15)==0 && System.nanoTime()>deadline)break;
                var node=open.poll();if(node.cost()!=costs.getOrDefault(node.pos(),Integer.MAX_VALUE)) continue;
                if(goals.contains(node.pos())) {
                    var path=new ArrayList<BlockPos>();
                    if(reverse) {
                        for(var p=parents.get(node.pos());p!=null;p=parents.get(p)) {if(path.size()>=4096) {finished=true;return;}path.add(p);}
                    } else {
                        for(var p=node.pos();!p.equals(start);p=parents.get(p)) {if(p==null || path.size()>=4096) {finished=true;return;}path.add(p);}
                        java.util.Collections.reverse(path);
                    }
                    result=path;finished=true;return;
                }
                for(var direction:Direction.values()) {
                    var next=node.pos().relative(direction);if(!allowed(level,next)) continue;
                    if(level.getChunkSource().getChunkNow(next.getX()>>4,next.getZ()>>4)==null) {waiting.putIfAbsent(next,node);continue;}
                    int cost=node.cost()+1;if(cost>=costs.getOrDefault(next,Integer.MAX_VALUE) || !free(pet,level,next)) continue;
                    var from=!reverse && node.pos().equals(start)?pet.position():anchors.get(node.pos());
                    if(reverse && next.equals(start)) {if(FlightClearance.steering(pet,level,pet.position(),from)==null)continue;}
                    else if(FlightClearance.steering(pet,level,from,anchors.get(next))==null) continue;
                    costs.put(next,cost);parents.put(next,node.pos());open.add(new Node(next,cost,cost+estimate(next)));
                }
            }
            if(costs.size()>NODE_LIMIT || open.isEmpty() && waiting.isEmpty()) {
                if(!reverse && !reversedAfterFailure) {
                    // A side entrance may be hidden in an enclosed room at the same
                    // height. Retry from its reachable faces, with the same budget.
                    reverse=true;reversedAfterFailure=true;initialized=false;
                    open.clear();costs.clear();parents.clear();waiting.clear();goals.clear();
                } else finished=true;
            }
        }
    }
}
