package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Bot {
    private static final int WIN = 100_000;
    private static final int MAX_DEPTH = 7;
    private static final int MAX_EXPANSIONS = 550;
    private static final long THINK_TIME_NANOS = 450_000_000L;
    private static final int ROOT_WALLS = 20;
    private static final int REPLY_WALLS = 8;
    private static final int STEP_VALUE = 32;

    private Bot() {}

    public static Duel.Move choose(Duel.State state) {
        if (state.winner != Duel.NO_WINNER || Thread.currentThread().isInterrupted()) {
            return null;
        }
        Duel.Move winningMove = winningStep(state);
        if (winningMove != null) {
            return winningMove;
        }
        Search search = new Search();
        Position root = new Position(state, null);
        search.expand(root, ROOT_WALLS);
        if (root.children.isEmpty()) {
            return null;
        }

        Position best = root.children.get(0);
        for (int depth = 1; depth <= MAX_DEPTH; depth++) {
            int result = search.score(root, depth, -WIN, WIN, 0);
            if (search.exhausted) {
                break;
            }
            best = root.preferred;
            if (Math.abs(result) >= WIN - 2) {
                break;
            }
        }
        return Thread.currentThread().isInterrupted() ? null : best.move;
    }

    private static Duel.Move winningStep(Duel.State state) {
        int goalRow = state.turn == 0 ? 0 : Duel.SIZE - 1;
        if (Math.abs(state.y(state.turn) - goalRow) <= 2) {
            for (Duel.Move step : Duel.steps(state)) {
                if (Duel.isSeal(step.x, step.y, state.turn)) {
                    return step;
                }
            }
        }
        return null;
    }

    private static int evaluate(Duel.State state) {
        int player = state.turn;
        int rival = 1 - player;
        int playerDistance = Duel.distance(state, player);
        int rivalDistance = Duel.distance(state, rival);
        int separation = Math.abs(state.x(player) - state.x(rival))
                + Math.abs(state.y(player) - state.y(rival));
        if (separation == 1) {
            for (Duel.Move step : Duel.steps(state)) {
                int withStep = 1 + Duel.distanceFrom(state, player, step.x, step.y);
                playerDistance = Math.min(playerDistance, withStep);
            }
        }
        return STEP_VALUE * (rivalDistance - playerDistance)
                + wallValue(state.walls(player)) - wallValue(state.walls(rival));
    }

    private static int wallValue(int walls) {
        // A spare wall is most valuable when there are few defensive options left.
        return 18 * walls + 8 * Math.min(walls, 2);
    }

    private static final class Search {
        private final long deadline = System.nanoTime() + THINK_TIME_NANOS;
        private int expansions;
        private boolean exhausted;

        int score(Position position, int depth, int alpha, int beta, int ply) {
            if (Thread.currentThread().isInterrupted()) {
                exhausted = true;
                return 0;
            }
            if (position.state.winner != Duel.NO_WINNER) {
                return -WIN + ply;
            }
            if (position.winningStep) {
                return WIN - ply - 1;
            }
            if (depth == 0) {
                return position.value;
            }
            if (position.children == null) {
                if (expansions >= MAX_EXPANSIONS || System.nanoTime() >= deadline) {
                    exhausted = true;
                    return 0;
                }
                expand(position, REPLY_WALLS);
            }
            if (position.children.isEmpty()) {
                return position.value;
            }

            // Search the best reply from the previous iteration first for earlier cutoffs.
            Position preferred = position.preferred;
            Position best = preferred;
            int bestScore = -WIN;
            if (preferred != null) {
                bestScore = -score(preferred, depth - 1, -beta, -alpha, ply + 1);
                if (exhausted) {
                    return 0;
                }
                alpha = Math.max(alpha, bestScore);
            }
            if (alpha < beta) {
                for (Position child : position.children) {
                    if (child == preferred) {
                        continue;
                    }
                    int result = -score(child, depth - 1, -beta, -alpha, ply + 1);
                    if (exhausted) {
                        return 0;
                    }
                    if (result > bestScore) {
                        best = child;
                        bestScore = result;
                    }
                    alpha = Math.max(alpha, result);
                    if (alpha >= beta) {
                        break;
                    }
                }
            }
            position.preferred = best;
            return bestScore;
        }

        void expand(Position position, int wallLimit) {
            expansions++;
            List<Position> choices = new ArrayList<>();
            for (Duel.Move move : Duel.legalMoves(position.state)) {
                choices.add(new Position(Duel.applyLegal(position.state, move), move));
            }
            Collections.sort(choices, (first, second) -> {
                int score = Integer.compare(first.order(), second.order());
                return score == 0 ? Integer.compare(first.wallDistance(), second.wallDistance()) : score;
            });
            position.children = new ArrayList<>();
            int walls = 0;
            for (Position choice : choices) {
                if (choice.move.kind == Duel.Kind.STEP || walls < wallLimit) {
                    position.children.add(choice);
                    if (choice.move.kind != Duel.Kind.STEP) {
                        walls++;
                    }
                }
            }
        }
    }

    private static final class Position {
        final Duel.State state;
        final Duel.Move move;
        final boolean winningStep;
        final int value;
        List<Position> children;
        Position preferred;

        Position(Duel.State state, Duel.Move move) {
            this.state = state;
            this.move = move;
            winningStep = state.winner == Duel.NO_WINNER && winningStep(state) != null;
            value = state.winner == Duel.NO_WINNER && !winningStep ? evaluate(state) : 0;
        }

        int wallDistance() {
            if (move.kind == Duel.Kind.STEP) {
                return -1;
            }
            return Math.abs(2 * state.x(state.turn) - 2 * move.x - 1)
                    + Math.abs(2 * state.y(state.turn) - 2 * move.y - 1);
        }

        int order() {
            if (state.winner != Duel.NO_WINNER) {
                return -WIN;
            }
            return winningStep ? WIN : value;
        }
    }
}
