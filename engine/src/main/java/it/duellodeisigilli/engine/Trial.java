package it.duellodeisigilli.engine;

final class Trial {
    static final int CENTER = Duel.SIZE / 2;
    static final int SIEGE_LIMIT = 16;
    static final int SIEGE_WALLS = 3;
    private static final int LEGACY_SIEGE_LIMIT = 12;
    static final int RUNES_TO_WIN = 3;
    private static final int[][] RUNES = {{2, 2}, {6, 2}, {4, 4}, {2, 6}, {6, 6}};
    private static final int[] RUNE_MASK = new int[Duel.SIZE * Duel.SIZE];

    static {
        for (int i = 0; i < RUNES.length; i++) {
            RUNE_MASK[RUNES[i][1] * Duel.SIZE + RUNES[i][0]] = 1 << i;
        }
    }
    // Each gate blocks the passage below its tile. Its lever is on the center column.
    private static final int[][] GATES = {{3, 3}, {5, 4}};

    final Duel.Mode mode;
    final int runesLeft;
    final int amberRunes;
    final int jadeRunes;
    final int closedGates;
    final int siegeAttacker;
    final int siegeTurns;
    final int firstSiegeResult;
    final int[] recentLayouts;
    final boolean legacySiege;
    private static final int[] EMPTY_HISTORY = new int[0];

    private Trial(Duel.Mode mode, int runesLeft, int amberRunes, int jadeRunes, int closedGates,
                  int siegeAttacker, int siegeTurns, int firstSiegeResult, int[] recentLayouts, boolean legacySiege) {
        this.mode = mode;
        this.runesLeft = runesLeft;
        this.amberRunes = amberRunes;
        this.jadeRunes = jadeRunes;
        this.closedGates = closedGates;
        this.siegeAttacker = siegeAttacker;
        this.siegeTurns = siegeTurns;
        this.firstSiegeResult = firstSiegeResult;
        this.recentLayouts = recentLayouts;
        this.legacySiege = legacySiege;
    }

    static Trial start(Duel.Mode mode) {
        return start(mode, false);
    }

    static Trial start(Duel.Mode mode, boolean legacySiege) {
        return new Trial(mode, mode == Duel.Mode.RUNES ? (1 << RUNES.length) - 1 : 0, 0, 0,
                mode == Duel.Mode.GATES ? (1 << GATES.length) - 1 : 0, 0, 0, 0, EMPTY_HISTORY, legacySiege);
    }

    int siegeLimit() {
        return legacySiege ? LEGACY_SIEGE_LIMIT : SIEGE_LIMIT;
    }

    int siegeWalls() {
        return legacySiege ? Duel.STARTING_WALLS : SIEGE_WALLS;
    }

    int collected(int player) {
        return player == 0 ? amberRunes : jadeRunes;
    }

    Trial collect(int player, int rune) {
        return new Trial(mode, runesLeft & ~rune, amberRunes + (player == 0 ? 1 : 0),
                jadeRunes + (player == 1 ? 1 : 0), closedGates, siegeAttacker, siegeTurns, firstSiegeResult, recentLayouts, legacySiege);
    }

    Trial toggleGate(int lever) {
        return new Trial(mode, runesLeft, amberRunes, jadeRunes, closedGates ^ lever,
                siegeAttacker, siegeTurns, firstSiegeResult, recentLayouts, legacySiege);
    }

    Trial advanceSiege() {
        return new Trial(mode, runesLeft, amberRunes, jadeRunes, closedGates, siegeAttacker,
                siegeTurns + 1, firstSiegeResult, recentLayouts, legacySiege);
    }

    Trial secondSiege(int result) {
        return new Trial(mode, runesLeft, amberRunes, jadeRunes, closedGates, 1, 0, result, recentLayouts, legacySiege);
    }

    Trial remember(int priorLayout, boolean resetHistory) {
        int[] history = EMPTY_HISTORY;
        if (!resetHistory) {
            history = new int[Math.min(12, recentLayouts.length + 1)];
            history[0] = priorLayout;
            System.arraycopy(recentLayouts, 0, history, 1, history.length - 1);
        }
        return new Trial(mode, runesLeft, amberRunes, jadeRunes, closedGates, siegeAttacker,
                siegeTurns, firstSiegeResult, history, legacySiege);
    }

    static int runeAt(int x, int y) {
        return RUNE_MASK[y * Duel.SIZE + x];
    }

    static int leverAt(int x, int y) {
        if (x == CENTER && y == 3) return 1;
        if (x == CENTER && y == 5) return 2;
        return 0;
    }

    static int gateAt(int x, int y) {
        for (int i = 0; i < GATES.length; i++) {
            if (x == GATES[i][0] && y == GATES[i][1]) return 1 << i;
        }
        return 0;
    }

    static boolean wallCoversGate(int x, int y) {
        return gateAt(x, y) != 0 || gateAt(x + 1, y) != 0;
    }
}
