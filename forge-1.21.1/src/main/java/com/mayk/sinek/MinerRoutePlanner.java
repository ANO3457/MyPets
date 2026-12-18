package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Bounded A* reconnects to a safe part of the saved trail, including routes that need digging. */
final class MinerRoutePlanner {
    record Route(int targetIndex, List<BlockPos> steps) { }
    private record Node(BlockPos pos, int cost, int score) { }
    private MinerRoutePlanner() { }

    static Route find(BlockPos start, Map<BlockPos, Integer> goals, int horizontalRadius, int verticalRadius,
                      ToIntFunction<BlockPos> stepCost) {
        return find(start, goals, horizontalRadius, verticalRadius, stepCost, (from, to) -> true);
    }

    static Route find(BlockPos start, Map<BlockPos, Integer> goals, int horizontalRadius, int verticalRadius,
                      ToIntFunction<BlockPos> stepCost, BiPredicate<BlockPos, BlockPos> canMove) {
        if (goals.isEmpty()) return null;
        // Equal f-scores describe many equally short paths in open air. Expand the
        // one nearer its goal first, instead of flooding an entire 3D diagonal box
        // and exhausting the bounded search before reaching a perfectly clear home.
        PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingInt(Node::score)
            .thenComparing(Comparator.comparingInt(Node::cost).reversed()));
        Map<BlockPos, Integer> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        queue.add(new Node(start, 0, heuristic(start, goals)));
        costs.put(start, 0);
        while (!queue.isEmpty() && costs.size() <= 4096) {
            Node node = queue.poll();
            if (node.cost() != costs.getOrDefault(node.pos(), Integer.MAX_VALUE)) continue;
            Integer target = goals.get(node.pos());
            if (target != null) {
                List<BlockPos> steps = new ArrayList<>();
                for (BlockPos pos = node.pos(); !start.equals(pos); pos = parents.get(pos)) {
                    if (pos == null || steps.size() >= 4096) return null;
                    steps.add(pos);
                }
                Collections.reverse(steps);
                return new Route(target, steps);
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = node.pos().relative(direction);
                if (Math.abs(next.getX() - start.getX()) > horizontalRadius
                    || Math.abs(next.getZ() - start.getZ()) > horizontalRadius
                    || Math.abs(next.getY() - start.getY()) > verticalRadius) continue;
                if (!canMove.test(node.pos(), next)) continue;
                int step = stepCost.applyAsInt(next);
                if (step < 1) continue;
                int cost = node.cost() + step;
                if (cost >= costs.getOrDefault(next, Integer.MAX_VALUE)) continue;
                costs.put(next, cost);
                parents.put(next, node.pos());
                queue.add(new Node(next, cost, cost + heuristic(next, goals)));
            }
        }
        return null;
    }

    private static int heuristic(BlockPos pos, Map<BlockPos, Integer> goals) {
        int nearest = Integer.MAX_VALUE;
        for (BlockPos goal : goals.keySet()) nearest = Math.min(nearest, pos.distManhattan(goal));
        return nearest;
    }

    /** Replace just the blocked section; keep the chest end and the last mining position. */
    static int replaceTrail(List<BlockPos> trail, int cursor, BlockPos start, Route route, boolean backwards) {
        if (route.steps().isEmpty()) return cursor;
        List<BlockPos> replacement = new ArrayList<>(route.steps());
        replacement.remove(replacement.size() - 1); // Existing target remains in the trail.
        if (backwards) {
            Collections.reverse(replacement);
            if (cursor + 1 < trail.size() && !start.equals(trail.get(cursor + 1))) replacement.add(start.immutable());
            trail.subList(route.targetIndex() + 1, cursor + 1).clear();
            trail.addAll(route.targetIndex() + 1, replacement);
            return route.targetIndex() + replacement.size();
        }
        if (cursor > 0 && !start.equals(trail.get(cursor - 1))) replacement.add(0, start.immutable());
        trail.subList(cursor, route.targetIndex()).clear();
        trail.addAll(cursor, replacement);
        return cursor;
    }
}
