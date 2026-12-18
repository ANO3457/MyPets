package com.mayk.sinek;

/** Unfulfilled drive is separate from the short-lived satisfaction of a successful job. */
final class WorkMotivation {
    static int waitMore(int need) { return Math.min(100, need + 1); }
    static int satisfy(int need, int reward) { return Math.max(0, need - Math.max(1,reward) * 2); }
    static int ingredientTicks(int level) { return Math.max(1, Math.max(8,20-level*3)*3/20); }
    static int bottleTicks(int level) { return Math.max(1, Math.max(40,200-level*30)*3/20); }
}
