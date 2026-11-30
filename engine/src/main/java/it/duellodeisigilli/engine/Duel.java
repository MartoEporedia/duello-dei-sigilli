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

    public enum Kind { STEP, HORIZONTAL, VERTICAL }
    public enum Error { NONE, FINISHED, OUT_OF_BOUNDS, ILLEGAL_STEP, NO_WALLS, OVERLAP, NO_PATH }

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
        private final int goalColumns;
        private final int[] requiredGoals;
        private final long horizontal;
        private final long vertical;
        private final long amberHorizontal;
        private final long amberVertical;

        private State(int turn, int winner, int[] positions, int[] reserves, int goalColumns, int[] requiredGoals,
                      long horizontal, long vertical, long amberHorizontal, long amberVertical) {
            this.turn = turn;
            this.winner = winner;
            this.positions = positions;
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

        public boolean hasFixedSeals() {
            return goalColumns == FIXED_SEALS;
        }

        public boolean isGoal(int x, int y, int player) {
            return x >= 0 && x < SIZE && y == goalRow(player) && (goalColumns & (1 << x)) != 0;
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
        return start(FULL_ROW);
    }

    private static State start(int goalColumns) {
        return new State(0, NO_WINNER, new int[]{index(4, 8), index(4, 0)},
                new int[]{STARTING_WALLS, STARTING_WALLS}, goalColumns, new int[2], 0, 0, 0, 0);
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
            if (!open(state.horizontal, state.vertical, x, y, nextX, nextY)) {
                continue;
            }
            if (nextX != rivalX || nextY != rivalY
                    || (state.hasFixedSeals() && state.isGoal(nextX, nextY, player))) {
                choices.add(new Move(Kind.STEP, nextX, nextY));
            } else if (open(state.horizontal, state.vertical, rivalX, rivalY, rivalX + dx, rivalY + dy)) {
                choices.add(new Move(Kind.STEP, rivalX + dx, rivalY + dy));
            } else {
                addSidestep(state, choices, rivalX, rivalY, rivalX + dy, rivalY + dx);
                addSidestep(state, choices, rivalX, rivalY, rivalX - dy, rivalY - dx);
            }
        }
        return choices;
    }

    private static void addSidestep(State state, List<Move> choices, int fromX, int fromY, int x, int y) {
        if (open(state.horizontal, state.vertical, fromX, fromY, x, y)) {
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
        if (!inside(move.x, move.y, move.kind == Kind.STEP ? SIZE : ANCHORS)) {
            return Error.OUT_OF_BOUNDS;
        }
        if (move.kind == Kind.STEP) {
            return steps(state).contains(move) ? Error.NONE : Error.ILLEGAL_STEP;
        }
        return checkWall(state, move, restoring);
    }

    private static Error checkWall(State state, Move move, boolean restoring) {
        if (state.walls(state.turn) == 0) {
            return Error.NO_WALLS;
        }
        long anchor = bit(move.x, move.y);
        boolean across = move.kind == Kind.HORIZONTAL;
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
        for (int player = 0; player < state.positions.length; player++) {
            int requiredGoals = restoring ? ANY_GOAL : state.requiredGoals[player];
            if (distance(horizontal, vertical, state.positions[player], player, state.goalColumns,
                    requiredGoals) == UNREACHABLE) {
                return Error.NO_PATH;
            }
        }
        return Error.NONE;
    }

    static List<Move> legalMoves(State state) {
        List<Move> choices = steps(state);
        if (state.winner != NO_WINNER || state.walls(state.turn) == 0) {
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
        return applyLegal(state, move);
    }

    public static State restore(Move... playedMoves) {
        State state = start();
        for (Move move : playedMoves) {
            state = play(state, move);
        }
        return state;
    }

    /** Replays a saved match from the versions that used two fixed sigils. */
    public static State restoreFixedSeals(Move... playedMoves) {
        State state = start(FIXED_SEALS);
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
            if (distance(state.horizontal, state.vertical, origin, player, FIXED_SEALS, LEFT_SEAL) != UNREACHABLE) {
                protectedSeals[player] |= LEFT_SEAL;
            }
            if (distance(state.horizontal, state.vertical, origin, player, FIXED_SEALS, RIGHT_SEAL) != UNREACHABLE) {
                protectedSeals[player] |= RIGHT_SEAL;
            }
        }
        return new State(state.turn, state.winner, state.positions, state.reserves, FIXED_SEALS,
                protectedSeals, state.horizontal, state.vertical, state.amberHorizontal, state.amberVertical);
    }

    static State applyLegal(State state, Move move) {
        int player = state.turn;
        if (move.kind == Kind.STEP) {
            int[] positions = state.positions.clone();
            int destination = index(move.x, move.y);
            if (positions[1 - player] == destination) {
                // Taking an occupied seal pushes its guardian back to the attacker's tile.
                positions[1 - player] = positions[player];
            }
            positions[player] = destination;
            int winner = state.isGoal(move.x, move.y, player) ? player : NO_WINNER;
            return new State(1 - player, winner, positions, state.reserves, state.goalColumns,
                    state.requiredGoals, state.horizontal, state.vertical, state.amberHorizontal, state.amberVertical);
        }
        int[] reserves = state.reserves.clone();
        reserves[player]--;
        long anchor = bit(move.x, move.y);
        long across = move.kind == Kind.HORIZONTAL ? anchor : 0;
        long down = move.kind == Kind.VERTICAL ? anchor : 0;
        return new State(1 - player, NO_WINNER, state.positions, reserves, state.goalColumns,
                state.requiredGoals, state.horizontal | across, state.vertical | down,
                state.amberHorizontal | (player == 0 ? across : 0),
                state.amberVertical | (player == 0 ? down : 0));
    }

    public static int distance(State state, int player) {
        return distance(state.horizontal, state.vertical, state.positions[player], player,
                state.goalColumns, ANY_GOAL);
    }

    static int distanceFrom(State state, int player, int x, int y) {
        return distance(state.horizontal, state.vertical, index(x, y), player, state.goalColumns, ANY_GOAL);
    }

    private static int distance(long horizontal, long vertical, int start, int player, int goalColumns,
                                int requiredGoals) {
        RouteBuffer buffer = ROUTE_BUFFER.get();
        int[] queue = buffer.queue;
        int[] distances = buffer.distances;
        Arrays.fill(distances, -1);
        int head = 0;
        int tail = 1;
        queue[0] = start;
        distances[start] = 0;
        int targetRow = goalRow(player);
        int remainingGoals = requiredGoals;
        while (head < tail) {
            int cell = queue[head++];
            int x = cell % SIZE;
            int y = cell / SIZE;
            if (y == targetRow && (goalColumns & (1 << x)) != 0) {
                remainingGoals &= ~(1 << x);
                if (remainingGoals == 0) {
                    return distances[cell];
                }
            }
            for (int[] direction : DIRECTIONS) {
                int nextX = x + direction[0];
                int nextY = y + direction[1];
                int next = index(nextX, nextY);
                if (inside(nextX, nextY, SIZE) && distances[next] == -1
                        && open(horizontal, vertical, x, y, nextX, nextY)) {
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

    private static boolean open(long horizontal, long vertical, int x, int y, int nextX, int nextY) {
        if (!inside(nextX, nextY, SIZE)) {
            return false;
        }
        if (x == nextX) {
            int edge = Math.min(y, nextY);
            return (x == ANCHORS || (horizontal & bit(x, edge)) == 0)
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
