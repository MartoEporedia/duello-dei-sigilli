package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class Duel {
    public static final int SIZE = 9;
    public static final int FIRST_SEAL = 2;
    public static final int SECOND_SEAL = 6;
    public static final int STARTING_WALLS = 8;
    public static final int NO_WINNER = -1;
    public static final int DRAW = 2;
    public static final int SIEGE_LIMIT = Trial.SIEGE_LIMIT;
    public static final int SIEGE_WALLS = Trial.SIEGE_WALLS;
    public static final int RUNES_TO_WIN = Trial.RUNES_TO_WIN;
    static final int UNREACHABLE = SIZE * SIZE;
    private static final int ANY_GOAL = 0;
    private static final int LEFT_SEAL = 1 << FIRST_SEAL;
    private static final int RIGHT_SEAL = 1 << SECOND_SEAL;
    private static final int FIXED_SEALS = LEFT_SEAL | RIGHT_SEAL;
    private static final int FULL_ROW = (1 << SIZE) - 1;
    private static final int ANCHORS = SIZE - 1;
    private static final int[][] DIRECTIONS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final ThreadLocal<RouteBuffer> ROUTE_BUFFER = new ThreadLocal<RouteBuffer>() {
        @Override
        protected RouteBuffer initialValue() {
            return new RouteBuffer();
        }
    };

    public enum Mode { CLASSIC, RUNES, GATES, SIEGE, FIXED_SEALS }
    public enum Kind { STEP, HORIZONTAL, VERTICAL, LEVER }
    public enum Error { NONE, FINISHED, OUT_OF_BOUNDS, ILLEGAL_STEP, ILLEGAL_LEVER, NO_WALLS, OVERLAP, NO_PATH }

    public static final class Move {
        public final Kind kind;
        public final int x;
        public final int y;

        public Move(Kind kind, int x, int y) {
            this.kind = kind;
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Move)) {
                return false;
            }
            Move move = (Move) other;
            return kind == move.kind && x == move.x && y == move.y;
        }

        @Override
        public int hashCode() {
            return (kind.ordinal() * SIZE + y) * SIZE + x;
        }

        public int encode() {
            return hashCode();
        }

        public static Move decode(int code) {
            if (code < 0 || code >= Kind.values().length * SIZE * SIZE) {
                throw new IllegalArgumentException("Unknown move");
            }
            return new Move(Kind.values()[code / (SIZE * SIZE)], code % SIZE, code / SIZE % SIZE);
        }
    }

    public static final class State {
        public final int turn;
        public final int winner;
        private final int[] positions;
        private final int[] reserves;
        private final Trial trial;
        private final int goalColumns;
        private final int[] requiredGoals;
        private final long horizontal;
        private final long vertical;
        private final long amberHorizontal;
        private final long amberVertical;

        private State(int turn, int winner, int[] positions, int[] reserves, int goalColumns, int[] requiredGoals,
                      long horizontal, long vertical, long amberHorizontal, long amberVertical, Trial trial) {
            this.turn = turn;
            this.winner = winner;
            this.positions = positions;
            this.trial = trial;
            this.reserves = reserves;
            this.goalColumns = goalColumns;
            this.requiredGoals = requiredGoals;
            this.horizontal = horizontal;
            this.vertical = vertical;
            this.amberHorizontal = amberHorizontal;
            this.amberVertical = amberVertical;
        }

        public int x(int player) {
            return positions[player] % SIZE;
        }

        public int y(int player) {
            return positions[player] / SIZE;
        }

        public int walls(int player) {
            return reserves[player];
        }

        public Mode mode() {
            return trial.mode;
        }

        public boolean hasFixedSeals() {
            return mode() == Mode.FIXED_SEALS;
        }

        public boolean isGoal(int x, int y, int player) {
            if (mode() == Mode.RUNES) return false;
            if (mode() == Mode.SIEGE) return player == siegeAttacker() && isTower(x, y);
            return x >= 0 && x < SIZE && y == goalRow(player) && (goalColumns & (1 << x)) != 0;
        }

        public boolean hasRune(int x, int y) {
            return trial.runesLeft != 0 && inside(x, y, SIZE) && (trial.runesLeft & Trial.runeAt(x, y)) != 0;
        }

        public int collectedRunes(int player) {
            return trial.collected(player);
        }

        public int lever(int x, int y) {
            return mode() == Mode.GATES ? Trial.leverAt(x, y) : 0;
        }

        public int gate(int x, int y) {
            return mode() == Mode.GATES ? Trial.gateAt(x, y) : 0;
        }

        public boolean isGateClosed(int gate) {
            return (trial.closedGates & gate) != 0;
        }

        public int siegeAttacker() {
            return trial.siegeAttacker;
        }

        public int siegeLimit() {
            return trial.siegeLimit();
        }

        public int siegeWallLimit() {
            return trial.siegeWalls();
        }

        public int siegeTurns() {
            return trial.siegeTurns;
        }

        public int firstSiegeResult() {
            return trial.firstSiegeResult;
        }

        public boolean canPlaceWall() {
            return walls(turn) > 0 && (mode() != Mode.SIEGE || turn != siegeAttacker());
        }

        public int wallOwner(Kind kind, int x, int y) {
            if (!inside(x, y, ANCHORS)) {
                return -1;
            }
            long anchor = bit(x, y);
            if (kind == Kind.HORIZONTAL && (horizontal & anchor) != 0) {
                return (amberHorizontal & anchor) != 0 ? 0 : 1;
            }
            if (kind == Kind.VERTICAL && (vertical & anchor) != 0) {
                return (amberVertical & anchor) != 0 ? 0 : 1;
            }
            return -1;
        }
    }

    private Duel() {}

    public static State start() {
        return start(Mode.CLASSIC);
    }

    public static State start(Mode mode) {
        return start(Trial.start(mode));
    }

    private static State start(Trial trial) {
        int goalColumns = trial.mode == Mode.FIXED_SEALS ? FIXED_SEALS : FULL_ROW;
        int[] reserves = trial.mode == Mode.SIEGE
                ? new int[]{trial.siegeAttacker == 0 ? 0 : trial.siegeWalls(),
                            trial.siegeAttacker == 1 ? 0 : trial.siegeWalls()}
                : new int[]{STARTING_WALLS, STARTING_WALLS};
        return new State(trial.siegeAttacker, NO_WINNER, new int[]{index(4, 8), index(4, 0)},
                reserves, goalColumns, trial.mode == Mode.FIXED_SEALS ? new int[]{FIXED_SEALS, FIXED_SEALS}
                        : new int[2], 0, 0, 0, 0, trial);
    }

    private static boolean isTower(int x, int y) {
        return x == Trial.CENTER && y == Trial.CENTER;
    }

    // Retained for callers that need the original sigil locations.
    public static boolean isSeal(int x, int y, int player) {
        return y == goalRow(player) && (x == FIRST_SEAL || x == SECOND_SEAL);
    }

    static int goalRow(int player) {
        return player == 0 ? 0 : SIZE - 1;
    }

    public static List<Move> steps(State state) {
        List<Move> choices = new ArrayList<>(8);
        if (state.winner != NO_WINNER) {
            return choices;
        }
        int player = state.turn;
        int x = state.x(player);
        int y = state.y(player);
        int rivalX = state.x(1 - player);
        int rivalY = state.y(1 - player);
        for (int[] direction : DIRECTIONS) {
            int dx = direction[0];
            int dy = direction[1];
            int nextX = x + dx;
            int nextY = y + dy;
            if (!open(state.horizontal, state.vertical, state.trial.closedGates, x, y, nextX, nextY)) {
                continue;
            }
            if (nextX != rivalX || nextY != rivalY
                    || ((state.hasFixedSeals() || state.mode() == Mode.SIEGE)
                        && state.isGoal(nextX, nextY, player))) {
                choices.add(new Move(Kind.STEP, nextX, nextY));
            } else if (open(state.horizontal, state.vertical, state.trial.closedGates, rivalX, rivalY, rivalX + dx, rivalY + dy)) {
                choices.add(new Move(Kind.STEP, rivalX + dx, rivalY + dy));
            } else {
                addSidestep(state, choices, rivalX, rivalY, rivalX + dy, rivalY + dx);
                addSidestep(state, choices, rivalX, rivalY, rivalX - dy, rivalY - dx);
            }
        }
        return choices;
    }

    private static void addSidestep(State state, List<Move> choices, int fromX, int fromY, int x, int y) {
        if (open(state.horizontal, state.vertical, state.trial.closedGates, fromX, fromY, x, y)) {
            choices.add(new Move(Kind.STEP, x, y));
        }
    }

    public static Error check(State state, Move move) {
        return check(state, move, false);
    }

    private static Error check(State state, Move move, boolean restoring) {
        if (state.winner != NO_WINNER) {
            return Error.FINISHED;
        }
        if (!inside(move.x, move.y, move.kind == Kind.STEP || move.kind == Kind.LEVER ? SIZE : ANCHORS)) {
            return Error.OUT_OF_BOUNDS;
        }
        if (move.kind == Kind.STEP) {
            return steps(state).contains(move) ? Error.NONE : Error.ILLEGAL_STEP;
        }
        if (move.kind == Kind.LEVER) {
            return checkLever(state, move);
        }
        return checkWall(state, move, restoring);
    }

    public static Move leverMove(State state) {
        int x = state.x(state.turn);
        int y = state.y(state.turn);
        return state.winner == NO_WINNER && state.lever(x, y) != 0 ? new Move(Kind.LEVER, x, y) : null;
    }

    private static Error checkLever(State state, Move move) {
        int lever = state.lever(move.x, move.y);
        if (lever == 0 || move.x != state.x(state.turn) || move.y != state.y(state.turn)) {
            return Error.ILLEGAL_LEVER;
        }
        return checkRoutes(state, state.horizontal, state.vertical, state.trial.closedGates ^ lever, false);
    }

    private static Error checkWall(State state, Move move, boolean restoring) {
        if (!state.canPlaceWall()) {
            return Error.NO_WALLS;
        }
        long anchor = bit(move.x, move.y);
        boolean across = move.kind == Kind.HORIZONTAL;
        if (state.mode() == Mode.GATES && across && Trial.wallCoversGate(move.x, move.y)) {
            return Error.OVERLAP;
        }
        long parallel = across ? state.horizontal : state.vertical;
        if (((state.horizontal | state.vertical) & anchor) != 0
                || (across && move.x > 0 && (parallel & bit(move.x - 1, move.y)) != 0)
                || (across && move.x + 1 < ANCHORS && (parallel & bit(move.x + 1, move.y)) != 0)
                || (!across && move.y > 0 && (parallel & bit(move.x, move.y - 1)) != 0)
                || (!across && move.y + 1 < ANCHORS && (parallel & bit(move.x, move.y + 1)) != 0)) {
            return Error.OVERLAP;
        }
        long horizontal = across ? state.horizontal | anchor : state.horizontal;
        long vertical = across ? state.vertical : state.vertical | anchor;
        return checkRoutes(state, horizontal, vertical, state.trial.closedGates, restoring);
    }

    private static Error checkRoutes(State state, long horizontal, long vertical, int gates, boolean restoring) {
        for (int player = 0; player < state.positions.length; player++) {
            int required = state.mode() == Mode.RUNES ? state.trial.runesLeft
                    : restoring ? ANY_GOAL : state.requiredGoals[player];
            if (routeDistance(state, horizontal, vertical, gates, state.positions[player], player,
                    required) == UNREACHABLE) {
                return Error.NO_PATH;
            }
        }
        return Error.NONE;
    }

    static List<Move> legalMoves(State state) {
        List<Move> choices = steps(state);
        Move lever = leverMove(state);
        if (lever != null && checkLever(state, lever) == Error.NONE) choices.add(lever);
        if (state.winner != NO_WINNER || !state.canPlaceWall()) {
            return choices;
        }
        for (int y = 0; y < ANCHORS; y++) {
            for (int x = 0; x < ANCHORS; x++) {
                Move across = new Move(Kind.HORIZONTAL, x, y);
                Move down = new Move(Kind.VERTICAL, x, y);
                if (checkWall(state, across, false) == Error.NONE) {
                    choices.add(across);
                }
                if (checkWall(state, down, false) == Error.NONE) {
                    choices.add(down);
                }
            }
        }
        return choices;
    }

    public static State play(State state, Move move) {
        Error error = check(state, move);
        if (error != Error.NONE) {
            throw new IllegalArgumentException(error.name());
        }
        State result = applyLegal(state, move);
        if (state.mode() != Mode.RUNES && state.mode() != Mode.GATES) return result;

        Trial trial = result.trial.remember(layoutCode(state), changedWallsOrCollectedRune(state, result));
        return new State(result.turn, result.winner, result.positions, result.reserves, result.goalColumns,
                result.requiredGoals, result.horizontal, result.vertical, result.amberHorizontal,
                result.amberVertical, trial);
    }

    private static int layoutCode(State state) {
        return (((state.positions[0] * SIZE * SIZE) + state.positions[1]) * 4 + state.trial.closedGates) * 2
                + state.turn;
    }

    private static boolean changedWallsOrCollectedRune(State before, State after) {
        return before.horizontal != after.horizontal || before.vertical != after.vertical
                || before.trial.runesLeft != after.trial.runesLeft;
    }

    static int repetitions(State before, State after) {
        if (before.trial.recentLayouts.length == 0 || changedWallsOrCollectedRune(before, after)) return 0;
        int layout = layoutCode(after);
        int count = 0;
        for (int earlier : before.trial.recentLayouts) {
            if (earlier == layout) count++;
        }
        return count;
    }

    public static State restore(Move... playedMoves) {
        return restore(Mode.CLASSIC, playedMoves);
    }

    public static State restore(Mode mode, Move... playedMoves) {
        if (mode == Mode.FIXED_SEALS) return restoreFixedSeals(playedMoves);
        return replay(start(mode), playedMoves);
    }

    /** Replays an assault saved before the defender's wall budget was reduced. */
    public static State restoreLegacySiege(Move... playedMoves) {
        return replay(start(Trial.start(Mode.SIEGE, true)), playedMoves);
    }

    private static State replay(State state, Move[] playedMoves) {
        for (Move move : playedMoves) {
            state = play(state, move);
        }
        return state;
    }

    /** Replays a saved match from the versions that used two fixed sigils. */
    public static State restoreFixedSeals(Move... playedMoves) {
        State state = start(Mode.FIXED_SEALS);
        for (Move move : playedMoves) {
            Error error = check(state, move, true);
            if (error != Error.NONE) {
                throw new IllegalArgumentException(error.name());
            }
            state = applyLegal(state, move);
        }

        // A previous version could isolate one seal. Protect every seal still reachable in that save.
        int[] protectedSeals = new int[state.positions.length];
        for (int player = 0; player < protectedSeals.length; player++) {
            int origin = state.positions[player];
            if (routeDistance(state, state.horizontal, state.vertical, 0, origin, player, LEFT_SEAL) != UNREACHABLE) {
                protectedSeals[player] |= LEFT_SEAL;
            }
            if (routeDistance(state, state.horizontal, state.vertical, 0, origin, player, RIGHT_SEAL) != UNREACHABLE) {
                protectedSeals[player] |= RIGHT_SEAL;
            }
        }
        return new State(state.turn, state.winner, state.positions, state.reserves, FIXED_SEALS,
                protectedSeals, state.horizontal, state.vertical, state.amberHorizontal, state.amberVertical, state.trial);
    }

    static State applyLegal(State state, Move move) {
        int player = state.turn;
        int[] positions = state.positions;
        int[] reserves = state.reserves;
        long horizontal = state.horizontal;
        long vertical = state.vertical;
        long amberHorizontal = state.amberHorizontal;
        long amberVertical = state.amberVertical;
        Trial trial = state.trial;
        int winner = NO_WINNER;
        switch (move.kind) {
            case STEP:
                positions = positions.clone();
                int destination = index(move.x, move.y);
                if (positions[1 - player] == destination) {
                    positions[1 - player] = positions[player];
                }
                positions[player] = destination;
                if (trial.mode == Mode.RUNES && state.hasRune(move.x, move.y)) {
                    trial = trial.collect(player, Trial.runeAt(move.x, move.y));
                    if (trial.collected(player) >= Trial.RUNES_TO_WIN) winner = player;
                } else if (trial.mode != Mode.SIEGE && state.isGoal(move.x, move.y, player)) {
                    winner = player;
                }
                break;
            case LEVER:
                trial = trial.toggleGate(state.lever(move.x, move.y));
                break;
            case HORIZONTAL:
            case VERTICAL:
                reserves = reserves.clone();
                reserves[player]--;
                long anchor = bit(move.x, move.y);
                if (move.kind == Kind.HORIZONTAL) {
                    horizontal |= anchor;
                    if (player == 0) amberHorizontal |= anchor;
                } else {
                    vertical |= anchor;
                    if (player == 0) amberVertical |= anchor;
                }
                break;
        }

        if (trial.mode == Mode.SIEGE && player == trial.siegeAttacker) {
            trial = trial.advanceSiege();
            boolean reached = move.kind == Kind.STEP && isTower(move.x, move.y);
            if (reached || trial.siegeTurns == trial.siegeLimit()) {
                int result = reached ? trial.siegeTurns : trial.siegeLimit() + 1;
                if (player == 0) return start(trial.secondSiege(result));
                winner = result < trial.firstSiegeResult ? 1
                        : result > trial.firstSiegeResult ? 0 : DRAW;
            }
        }
        return new State(1 - player, winner, positions, reserves, state.goalColumns, state.requiredGoals,
                horizontal, vertical, amberHorizontal, amberVertical, trial);
    }

    static boolean winsWithStep(State state, Move step) {
        int player = state.turn;
        switch (state.mode()) {
            case RUNES:
                return state.collectedRunes(player) == RUNES_TO_WIN - 1 && state.hasRune(step.x, step.y);
            case SIEGE:
                return state.siegeAttacker() == 1 && player == 1 && isTower(step.x, step.y)
                        && state.siegeTurns() + 1 < state.firstSiegeResult();
            default:
                return state.isGoal(step.x, step.y, player);
        }
    }

    public static int distance(State state, int player) {
        return distanceFrom(state, player, state.x(player), state.y(player));
    }

    static int distanceFrom(State state, int player, int x, int y) {
        return routeDistance(state, state.horizontal, state.vertical, state.trial.closedGates,
                index(x, y), player, ANY_GOAL);
    }

    private static int goalBit(State state, int x, int y, int player) {
        switch (state.mode()) {
            case RUNES: return state.trial.runesLeft & Trial.runeAt(x, y);
            case SIEGE: return isTower(x, y) ? 1 : 0;
            default: return y == goalRow(player) ? state.goalColumns & (1 << x) : 0;
        }
    }

    private static int routeDistance(State state, long horizontal, long vertical, int gates, int start,
                                     int player, int requiredGoals) {
        RouteBuffer buffer = ROUTE_BUFFER.get();
        int[] queue = buffer.queue;
        int[] distances = buffer.distances;
        Arrays.fill(distances, -1);
        int head = 0;
        int tail = 1;
        queue[0] = start;
        distances[start] = 0;
        int remainingGoals = requiredGoals;
        while (head < tail) {
            int cell = queue[head++];
            int x = cell % SIZE;
            int y = cell / SIZE;
            int goal = goalBit(state, x, y, player);
            if (goal != 0) {
                remainingGoals &= ~goal;
                if (remainingGoals == 0) {
                    return distances[cell];
                }
            }
            for (int[] direction : DIRECTIONS) {
                int nextX = x + direction[0];
                int nextY = y + direction[1];
                int next = index(nextX, nextY);
                if (inside(nextX, nextY, SIZE) && distances[next] == -1
                        && open(horizontal, vertical, gates, x, y, nextX, nextY)) {
                    queue[tail++] = next;
                    distances[next] = distances[cell] + 1;
                }
            }
        }
        return UNREACHABLE;
    }

    private static final class RouteBuffer {
        final int[] queue = new int[SIZE * SIZE];
        final int[] distances = new int[SIZE * SIZE];
    }

    private static boolean open(long horizontal, long vertical, int gates, int x, int y, int nextX, int nextY) {
        if (!inside(nextX, nextY, SIZE)) {
            return false;
        }
        if (x == nextX) {
            int edge = Math.min(y, nextY);
            return (gates == 0 || (gates & Trial.gateAt(x, edge)) == 0)
                    && (x == ANCHORS || (horizontal & bit(x, edge)) == 0)
                    && (x == 0 || (horizontal & bit(x - 1, edge)) == 0);
        }
        int edge = Math.min(x, nextX);
        return (y == ANCHORS || (vertical & bit(edge, y)) == 0)
                && (y == 0 || (vertical & bit(edge, y - 1)) == 0);
    }

    private static boolean inside(int x, int y, int bound) {
        return x >= 0 && y >= 0 && x < bound && y < bound;
    }

    private static int index(int x, int y) {
        return y * SIZE + x;
    }

    private static long bit(int x, int y) {
        return 1L << (y * ANCHORS + x);
    }
}
