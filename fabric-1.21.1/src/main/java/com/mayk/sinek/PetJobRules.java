package com.mayk.sinek;

/** Small server rules shared by packet validation and work planning. */
final class PetJobRules {
    static final int MINER_AREA_EDGE = 512;
    static final int MAX_MINING_MINUTES = 1440;

    private PetJobRules() { }

    static boolean animalLimitCommand(String command) {
        if (command == null || command.length() < 2 || (command.charAt(0) != '+' && command.charAt(0) != '-')) return false;
        return switch (command.substring(1)) {
            case "cow", "sheep", "pig", "chicken" -> true;
            default -> false;
        };
    }

    static int courierTransferCount(int count, int reserve) {
        return Math.min(64, Math.max(0, count - Math.max(0, reserve)));
    }

    static boolean minerAreaFits(int x, int z) {
        return x > 0 && z > 0 && x <= MINER_AREA_EDGE && z <= MINER_AREA_EDGE;
    }

    static int parseMiningMinutes(String input) {
        if (input == null || !input.matches("[0-9]{1,4}")) return -1;
        int minutes = Integer.parseInt(input);
        return minutes >= 1 && minutes <= MAX_MINING_MINUTES ? minutes : -1;
    }

    static int remainingMiningSeconds(int minutes, long elapsedTicks) {
        long duration = minutes * 1200L;
        return (int) Math.max(0L, (duration - Math.max(0L, elapsedTicks) + 19L) / 20L);
    }
}
