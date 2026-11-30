package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ArchiveGame {
    public enum Game { CIRCLE, FORGES, EXILE, EMBERS, CLOISTER }

    public static final int NO_WINNER = -1;
    public static final int DRAW = 2;
    public static final int BOARD_SIZE = 5;
    public static final int MESSENGER = 3;
    public static final int ESCORT_LIMIT = 12;
    public static final int TURN_LIMIT = 120;
    private static final int CELLS = BOARD_SIZE * BOARD_SIZE;
    private static final int MOVE_BASE = CELLS + 1;
    private static final int[] OBJECTIVES = {10, 12, 14};
    private static final int[] BRAZIERS = {1, 4, 6};
    private static final int[] TEMPERATURES = {3, 5, 6};
    private static final int[] EXITS = {0, 4};
    private static final int[][] STRAIGHT = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final int[][] DIAGONAL = {{1, -1}, {1, 1}, {-1, 1}, {-1, -1}};

    public static final class Move {
        public final int from;
        public final int to;
        public final int choice;

        public Move(int from, int to, int choice) {
            this.from = from;
            this.to = to;
            this.choice = choice;
        }

        public int encode() {
            return ((from + 1) * MOVE_BASE + to) * MOVE_BASE + choice + 1;
        }

        public static Move decode(int encoded) {
            if (encoded < 0 || encoded >= MOVE_BASE * MOVE_BASE * MOVE_BASE) {
                throw new IllegalArgumentException("Invalid archive move");
            }
            return new Move(encoded / (MOVE_BASE * MOVE_BASE) - 1, encoded / MOVE_BASE % MOVE_BASE,
                    encoded % MOVE_BASE - 1);
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Move)) return false;
            Move move = (Move) other;
            return from == move.from && to == move.to && choice == move.choice;
        }

        @Override public int hashCode() {
            return encode();
        }
    }

    public static final class State {
        public final Game game;
        public final int turn;
        public final int winner;
        public final int turns;
        public final int escort;
        public final int escortTurns;
        public final int firstEscortResult;
        public final int secondEscortResult;
        private final int openExit;
        private final int[] board;
        private final int[] stock;
        private final int[] control;
        private final int[] held;

        private State(Game game, int turn, int winner, int turns, int escort, int escortTurns,
                      int firstEscortResult, int secondEscortResult, int openExit, int[] board,
                      int[] stock, int[] control, int[] held) {
            this.game = game;
            this.turn = turn;
            this.winner = winner;
            this.turns = turns;
            this.escort = escort;
            this.escortTurns = escortTurns;
            this.firstEscortResult = firstEscortResult;
            this.secondEscortResult = secondEscortResult;
            this.openExit = openExit;
            this.board = board;
            this.stock = stock;
            this.control = control;
            this.held = held;
        }

        public int valueAt(int tile) {
            return board[tile];
        }

        public int ownerAt(int tile) {
            if (game == Game.EMBERS) return tile < 4 ? 1 : 0;
            int value = board[tile];
            return value == MESSENGER ? escort : value - 1;
        }

        public int stock(int player) {
            return stock[player];
        }

        public int openExit() {
            return EXITS[openExit];
        }

        public boolean isExit(int tile) {
            return game == Game.EXILE && (tile == EXITS[0] || tile == EXITS[1]);
        }

        public int target(int tile) {
            if (game == Game.EXILE) return -1;
            return find(game == Game.EMBERS ? BRAZIERS : OBJECTIVES, tile);
        }

        public int targetOwner(int tile) {
            int target = target(tile);
            return target < 0 ? -1 : objectiveOwner(target);
        }

        public int temperature(int tile) {
            int target = find(BRAZIERS, tile);
            return game == Game.EMBERS && target >= 0 ? TEMPERATURES[target] : 0;
        }

        public int objectives(int player) {
            int count = 0;
            for (int i = 0; i < OBJECTIVES.length; i++) {
                if (objectiveOwner(i) == player) count++;
            }
            return count;
        }

        private int objectiveOwner(int index) {
            switch (game) {
                case FORGES:
                case EMBERS: return control[index] - 1;
                case EXILE: return -1;
                default: return ownerAt(OBJECTIVES[index]);
            }
        }
    }

    private ArchiveGame() {}

    public static State start(Game game) {
        if (game == Game.EXILE) return startEscort(0, 0, 0);
        int[] stock = game == Game.FORGES ? new int[]{5, 5} : new int[2];
        int[] board = game == Game.EMBERS ? new int[8] : new int[CELLS];
        if (game == Game.EMBERS) {
            Arrays.fill(board, 2);
        } else if (game != Game.FORGES) {
            Arrays.fill(board, 0, 5, 2);
            Arrays.fill(board, 20, 25, 1);
        }
        return new State(game, 0, NO_WINNER, 0, 0, 0, 0, 0, 0, board, stock, new int[3], new int[2]);
    }

    private static State startEscort(int escort, int firstResult, int turns) {
        int[] board = new int[CELLS];
        int defender = escort + 1;
        int attacker = 2 - escort;
        for (int tile : new int[]{2, 6, 8, 10, 14}) board[tile] = attacker;
        board[17] = MESSENGER;
        board[16] = defender;
        board[18] = defender;
        return new State(Game.EXILE, escort, NO_WINNER, turns, escort, 0, firstResult, 0, 0,
                board, new int[2], new int[3], new int[2]);
    }

    public static State restore(Game game, CharSequence record) {
        State state = start(game);
        for (int i = 0; i < record.length(); i++) state = play(state, Move.decode(record.charAt(i) - 'A'));
        return state;
    }

    public static List<Move> moves(State state) {
        if (state.winner != NO_WINNER) return Collections.emptyList();
        return generateMoves(state);
    }

    private static List<Move> generateMoves(State state) {
        List<Move> moves = new ArrayList<>();
        if (state.game == Game.EMBERS) {
            for (int tile = 0; tile < state.board.length; tile++) {
                if (state.ownerAt(tile) == state.turn && state.board[tile] > 0) moves.add(new Move(tile, tile, -1));
            }
            return moves;
        }
        if (state.game == Game.FORGES && state.stock(state.turn) > 0) {
            for (int to = 0; to < CELLS; to++) {
                if (state.board[to] == 0) addForgeMoves(state, -1, to, moves);
            }
        }
        for (int from = 0; from < CELLS; from++) {
            if (state.ownerAt(from) != state.turn) continue;
            addDirections(state, from, STRAIGHT, moves);
            if (state.game != Game.EXILE && isJunction(from)) addDirections(state, from, DIAGONAL, moves);
        }
        return moves;
    }

    public static boolean isJunction(int tile) {
        return (tile % BOARD_SIZE + tile / BOARD_SIZE) % 2 == 0;
    }

    private static void addDirections(State state, int from, int[][] directions, List<Move> moves) {
        for (int[] direction : directions) {
            int dx = direction[0];
            int dy = direction[1];
            int to = offset(from, dx, dy);
            if (to < 0) continue;
            if (state.game == Game.EXILE) {
                while (to >= 0 && state.board[to] == 0) {
                    boolean openForMessenger = state.board[from] == MESSENGER && to == state.openExit();
                    if (!state.isExit(to) || openForMessenger) moves.add(new Move(from, to, -1));
                    to = offset(to, dx, dy);
                }
            } else if (state.board[to] == 0) {
                if (state.game == Game.FORGES) addForgeMoves(state, from, to, moves);
                else if (state.game == Game.CLOISTER) addCloisterMoves(state, from, to, dx, dy, moves);
                else moves.add(new Move(from, to, -1));
            } else if (state.game == Game.CIRCLE && state.ownerAt(to) == 1 - state.turn) {
                int landing = offset(to, dx, dy);
                if (landing >= 0 && state.board[landing] == 0) moves.add(new Move(from, landing, to));
            }
        }
    }

    private static void addCloisterMoves(State state, int from, int to, int dx, int dy, List<Move> moves) {
        int approach = offset(to, dx, dy);
        int withdrawal = offset(from, -dx, -dy);
        boolean takeAhead = approach >= 0 && state.ownerAt(approach) == 1 - state.turn;
        boolean takeBehind = withdrawal >= 0 && state.ownerAt(withdrawal) == 1 - state.turn;
        if (takeAhead) moves.add(new Move(from, to, 0));
        if (takeBehind) moves.add(new Move(from, to, 1));
        if (!takeAhead && !takeBehind) moves.add(new Move(from, to, -1));
    }

    private static void addForgeMoves(State state, int from, int to, List<Move> moves) {
        int targets = 0;
        for (int axis = 0; axis <= 1; axis++) {
            for (int start = -2; start <= 0; start++) {
                int aligned = 0;
                int nearby = 0;
                for (int shift = start; shift < start + 3; shift++) {
                    int tile = axis == 0 ? offset(to, shift, 0) : offset(to, 0, shift);
                    if (tile < 0 || (tile != to && (tile == from || state.ownerAt(tile) != state.turn))) break;
                    aligned++;
                    for (int i = 0; i < OBJECTIVES.length; i++) {
                        if (state.control[i] != state.turn + 1 && distance(tile, OBJECTIVES[i]) <= 1) nearby |= 1 << i;
                    }
                }
                if (aligned == 3) targets |= nearby;
            }
        }
        if (targets == 0) moves.add(new Move(from, to, -1));
        for (int i = 0; i < OBJECTIVES.length; i++) {
            if ((targets & (1 << i)) != 0) moves.add(new Move(from, to, i));
        }
    }

    public static State play(State state, Move move) {
        if (!moves(state).contains(move)) throw new IllegalArgumentException("Illegal archive move");
        return apply(state, move);
    }

    private static State apply(State state, Move move) {
        int[] board = state.board.clone();
        int[] control = state.control;
        int[] stock = state.stock;
        int turns = state.turns + 1;
        if (state.game == Game.EMBERS) {
            int landing = sow(board, move.from);
            int brazier = find(BRAZIERS, landing);
            if (brazier >= 0 && board[landing] == TEMPERATURES[brazier]) {
                control = control.clone();
                control[brazier] = state.turn + 1;
            }
        } else {
            board[move.to] = move.from < 0 ? state.turn + 1 : board[move.from];
            if (move.from >= 0) board[move.from] = 0;
            if (state.game == Game.CIRCLE && move.choice >= 0) board[move.choice] = 0;
            if (state.game == Game.CLOISTER && move.choice >= 0) takeLine(board, state, move);
            if (state.game == Game.FORGES) {
                if (move.from < 0) {
                    stock = stock.clone();
                    stock[state.turn]--;
                }
                if (move.choice >= 0) {
                    control = control.clone();
                    control[move.choice] = state.turn + 1;
                }
            }
            if (state.game == Game.EXILE) return escortMove(state, move, board, turns);
        }
        int next = 1 - state.turn;
        State after = new State(state.game, next, NO_WINNER, turns, 0, 0, 0, 0, 0, board, stock, control, state.held);
        if (state.game == Game.EMBERS) {
            if (after.objectives(state.turn) >= 2) return finish(after, state.turn);
            if (generateMoves(after).isEmpty()) return finish(after, compareObjectives(after));
        } else {
            if (Integer.bitCount(state.held[next] & objectiveMask(after, next)) >= 2) return finish(after, next);
            if (generateMoves(after).isEmpty()) return finish(after, state.turn);
            int[] held = state.held.clone();
            held[state.turn] = objectiveMask(after, state.turn);
            after = new State(state.game, next, NO_WINNER, turns, 0, 0, 0, 0, 0, board, stock, control, held);
        }
        return turns >= TURN_LIMIT ? finish(after, DRAW) : after;
    }

    private static int sow(int[] board, int from) {
        int embers = board[from];
        board[from] = 0;
        int tile = from;
        while (embers-- > 0) {
            tile = (tile + 1) % board.length;
            board[tile]++;
        }
        return tile;
    }

    private static void takeLine(int[] board, State state, Move move) {
        int dx = Integer.compare(move.to % BOARD_SIZE, move.from % BOARD_SIZE);
        int dy = Integer.compare(move.to / BOARD_SIZE, move.from / BOARD_SIZE);
        int origin = move.to;
        if (move.choice == 1) {
            origin = move.from;
            dx = -dx;
            dy = -dy;
        }
        for (int tile = offset(origin, dx, dy); tile >= 0 && board[tile] == 2 - state.turn;
             tile = offset(tile, dx, dy)) {
            board[tile] = 0;
        }
    }

    private static State escortMove(State state, Move move, int[] board, int turns) {
        for (int[] direction : STRAIGHT) {
            int victim = offset(move.to, direction[0], direction[1]);
            int ally = offset(move.to, direction[0] * 2, direction[1] * 2);
            if (victim >= 0 && ally >= 0 && board[victim] == 2 - state.turn
                    && ownedBy(board[ally], state.escort, state.turn)) board[victim] = 0;
        }
        int elapsed = state.escortTurns + (state.turn == state.escort ? 1 : 0);
        int messenger = find(board, MESSENGER);
        if (messenger == state.openExit()) return finishEscort(state, board, elapsed, turns, elapsed);
        if (surrounded(board, messenger, state.escort) || elapsed >= ESCORT_LIMIT) {
            return finishEscort(state, board, elapsed, turns, ESCORT_LIMIT + 1);
        }
        int exit = board[move.to] == MESSENGER ? 1 - state.openExit : state.openExit;
        int next = 1 - state.turn;
        State after = new State(Game.EXILE, next, NO_WINNER, turns, state.escort, elapsed,
                state.firstEscortResult, 0, exit, board, state.stock, state.control, state.held);
        if (generateMoves(after).isEmpty()) {
            int result = next == state.escort ? ESCORT_LIMIT + 1 : elapsed;
            return finishEscort(state, board, elapsed, turns, result);
        }
        return after;
    }

    private static boolean ownedBy(int value, int escort, int player) {
        return value == player + 1 || (value == MESSENGER && escort == player);
    }

    private static boolean surrounded(int[] board, int messenger, int escort) {
        for (int[] direction : STRAIGHT) {
            int tile = offset(messenger, direction[0], direction[1]);
            if (tile >= 0 && board[tile] != 2 - escort) return false;
        }
        return true;
    }

    private static State finishEscort(State state, int[] board, int elapsed, int turns, int result) {
        if (state.escort == 0) return startEscort(1, result, turns);
        int winner = result < state.firstEscortResult ? 1 : result > state.firstEscortResult ? 0 : DRAW;
        return new State(Game.EXILE, 1 - state.turn, winner, turns, 1, elapsed, state.firstEscortResult,
                result, state.openExit, board, state.stock, state.control, state.held);
    }

    private static State finish(State state, int winner) {
        return new State(state.game, state.turn, winner, state.turns, state.escort, state.escortTurns,
                state.firstEscortResult, state.secondEscortResult, state.openExit, state.board,
                state.stock, state.control, state.held);
    }

    private static int compareObjectives(State state) {
        int comparison = Integer.compare(state.objectives(0), state.objectives(1));
        return comparison == 0 ? DRAW : comparison > 0 ? 0 : 1;
    }

    private static int objectiveMask(State state, int player) {
        int mask = 0;
        for (int i = 0; i < OBJECTIVES.length; i++) if (state.objectiveOwner(i) == player) mask |= 1 << i;
        return mask;
    }

    private static int offset(int tile, int dx, int dy) {
        int x = tile % BOARD_SIZE + dx;
        int y = tile / BOARD_SIZE + dy;
        return x < 0 || x >= BOARD_SIZE || y < 0 || y >= BOARD_SIZE ? -1 : y * BOARD_SIZE + x;
    }

    private static int find(int[] cells, int value) {
        for (int i = 0; i < cells.length; i++) if (cells[i] == value) return i;
        return -1;
    }

    private static int distance(int first, int second) {
        return Math.abs(first % BOARD_SIZE - second % BOARD_SIZE) + Math.abs(first / BOARD_SIZE - second / BOARD_SIZE);
    }

    public static Move botMove(State state) {
        Move best = null;
        int score = Integer.MIN_VALUE;
        for (Move move : moves(state)) {
            if (Thread.currentThread().isInterrupted()) return null;
            int evaluation = search(apply(state, move), state.turn, 2, score, 10_000);
            if (evaluation > score) {
                best = move;
                score = evaluation;
            }
        }
        return best;
    }

    private static int search(State state, int player, int depth, int alpha, int beta) {
        if (state.winner != NO_WINNER) return state.winner == DRAW ? 0
                : state.winner == player ? 9000 + depth : -9000 - depth;
        if (depth == 0 || Thread.currentThread().isInterrupted()) return evaluate(state, player);
        if (state.turn == player) {
            for (Move move : generateMoves(state)) {
                alpha = Math.max(alpha, search(apply(state, move), player, depth - 1, alpha, beta));
                if (alpha >= beta) break;
            }
            return alpha;
        }
        for (Move move : generateMoves(state)) {
            beta = Math.min(beta, search(apply(state, move), player, depth - 1, alpha, beta));
            if (alpha >= beta) break;
        }
        return beta;
    }

    private static int evaluate(State state, int player) {
        int rival = 1 - player;
        if (state.game == Game.EXILE) {
            int messenger = find(state.board, MESSENGER);
            int remaining = Math.min(distance(messenger, EXITS[0]), distance(messenger, EXITS[1]));
            int target = state.escort == 0 ? ESCORT_LIMIT / 2 : state.firstEscortResult;
            int score = 20 * (target - state.escortTurns - remaining);
            for (int[] direction : STRAIGHT) {
                int adjacent = offset(messenger, direction[0], direction[1]);
                if (adjacent >= 0 && state.ownerAt(adjacent) == 1 - state.escort) score -= 6;
            }
            return player == state.escort ? score : -score;
        }
        int score = 100 * (state.objectives(player) - state.objectives(rival));
        if (state.game == Game.EMBERS) {
            for (int tile = 0; tile < state.board.length; tile++) {
                score += state.ownerAt(tile) == player ? state.board[tile] : -state.board[tile];
            }
            return score;
        }
        for (int tile = 0; tile < CELLS; tile++) {
            int owner = state.ownerAt(tile);
            if (owner < 0) continue;
            int nearest = 8;
            for (int objective : OBJECTIVES) nearest = Math.min(nearest, distance(tile, objective));
            int value = 24 - 3 * nearest;
            score += owner == player ? value : -value;
        }
        return score + 14 * (state.stock(player) - state.stock(rival));
    }
}
