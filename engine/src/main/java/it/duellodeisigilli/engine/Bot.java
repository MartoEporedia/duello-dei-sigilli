package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Bot {
    private static final int WIN = 100_000;
    private static final int STEP_VALUE = 32;

    public enum Difficulty {
        EASY(1, 45, 100, 8, 4),
        MEDIUM(4, 220, 260, 14, 7),
        HARD(7, 550, 450, 20, 8);

        private final int depth;
        private final int expansions;
        private final long timeNanos;
        private final int rootWalls;
        private final int replyWalls;

        Difficulty(int depth, int expansions, int milliseconds, int rootWalls, int replyWalls) {
            this.depth = depth;
            this.expansions = expansions;
            timeNanos = milliseconds * 1_000_000L;
            this.rootWalls = rootWalls;
            this.replyWalls = replyWalls;
        }
    }

    private Bot() {}

    public static Duel.Move choose(Duel.State state) {
        return choose(state, Difficulty.HARD);
    }

    public static Duel.Move choose(Duel.State state, Difficulty difficulty) {
        if (state.winner != Duel.NO_WINNER || Thread.currentThread().isInterrupted()) {
            return null;
        }
        Duel.Move winningMove = winningStep(state);
        if (winningMove != null) {
            return winningMove;
        }
        Search search = new Search(difficulty);
        Position root = new Position(state, null, 0);
        search.expand(root, difficulty.rootWalls);
        if (root.children.isEmpty()) {
            return null;
        }

        Position best = root.children.get(0);
        for (int depth = 1; depth <= difficulty.depth; depth++) {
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
        if (state.mode() == Duel.Mode.RUNES) {
            if (state.collectedRunes(state.turn) < Duel.RUNES_TO_WIN - 1) return null;
        } else if (state.mode() == Duel.Mode.SIEGE) {
            if (state.siegeAttacker() != 1 || state.turn != 1
                    || Math.abs(state.x(1) - Trial.CENTER) + Math.abs(state.y(1) - Trial.CENTER) > 2) return null;
        } else if (Math.abs(state.y(state.turn) - Duel.goalRow(state.turn)) > 2) {
            return null;
        }

        for (Duel.Move step : Duel.steps(state)) {
            if (Duel.winsWithStep(state, step)) return step;
        }
        return null;
    }

    private static int evaluate(Duel.State state) {
        int player = state.turn;
        int rival = 1 - player;
        if (state.mode() == Duel.Mode.SIEGE) {
            int attacker = state.siegeAttacker();
            int defender = 1 - attacker;
            int projected = state.siegeTurns() + Duel.distance(state, attacker);
            int target = attacker == 0 ? 8 : state.firstSiegeResult();
            int advantage = 48 * (target - projected) - wallValue(state.walls(defender)) / 2;
            return player == attacker ? advantage : -advantage;
        }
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
        int runeAdvantage = 180 * (state.collectedRunes(player) - state.collectedRunes(rival));
        return runeAdvantage + STEP_VALUE * (rivalDistance - playerDistance)
                + wallValue(state.walls(player)) - wallValue(state.walls(rival));
    }

    private static int wallValue(int walls) {
        // A spare wall is most valuable when there are few defensive options left.
        return 18 * walls + 8 * Math.min(walls, 2);
    }

    private static int terminalValue(Duel.State state, int ply) {
        if (state.winner == Duel.DRAW) return 0;
        return state.winner == state.turn ? WIN - ply : -WIN + ply;
    }

    private static final class Search {
        private final Difficulty difficulty;
        private final long deadline;
        private int expansions;
        private boolean exhausted;

        Search(Difficulty difficulty) {
            this.difficulty = difficulty;
            deadline = System.nanoTime() + difficulty.timeNanos;
        }

        int score(Position position, int depth, int alpha, int beta, int ply) {
            if (Thread.currentThread().isInterrupted()) {
                exhausted = true;
                return 0;
            }
            if (position.state.winner != Duel.NO_WINNER) {
                return terminalValue(position.state, ply);
            }
            if (position.winningStep) {
                return WIN - ply - 1;
            }
            if (depth == 0) {
                return position.value;
            }
            if (position.children == null) {
                if (expansions >= difficulty.expansions || System.nanoTime() >= deadline) {
                    exhausted = true;
                    return 0;
                }
                expand(position, difficulty.replyWalls);
            }
            if (position.children.isEmpty()) {
                return position.value;
            }

            // Search the best reply from the previous iteration first for earlier cutoffs.
            Position preferred = position.preferred;
            Position best = preferred;
            int bestScore = -WIN;
            if (preferred != null) {
                bestScore = childScore(preferred, depth, alpha, beta, ply);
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
                    int result = childScore(child, depth, alpha, beta, ply);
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

        private int childScore(Position child, int depth, int alpha, int beta, int ply) {
            int penalty = child.repetitionPenalty;
            int result = -score(child, depth - 1, -beta - penalty, -alpha - penalty, ply + 1);
            return Math.abs(result) < WIN / 2 ? result - penalty : result;
        }

        void expand(Position position, int wallLimit) {
            expansions++;
            List<Position> choices = new ArrayList<>();
            for (Duel.Move move : Duel.legalMoves(position.state)) {
                Duel.State next = Duel.applyLegal(position.state, move);
                int repetitions = position.move == null ? Duel.repetitions(position.state, next) : 0;
                choices.add(new Position(next, move, 56 * repetitions));
            }
            Collections.sort(choices, (first, second) -> {
                int score = Integer.compare(first.order(), second.order());
                return score == 0 ? Integer.compare(first.wallDistance(), second.wallDistance()) : score;
            });
            position.children = new ArrayList<>();
            int walls = 0;
            for (Position choice : choices) {
                boolean wall = isWall(choice.move);
                if (wall && walls >= wallLimit) continue;
                position.children.add(choice);
                if (wall) walls++;
            }
        }
    }

    private static boolean isWall(Duel.Move move) {
        return move.kind == Duel.Kind.HORIZONTAL || move.kind == Duel.Kind.VERTICAL;
    }

    private static final class Position {
        final Duel.State state;
        final Duel.Move move;
        final boolean winningStep;
        final int value;
        final int repetitionPenalty;
        List<Position> children;
        Position preferred;

        Position(Duel.State state, Duel.Move move, int repetitionPenalty) {
            this.state = state;
            this.move = move;
            this.repetitionPenalty = repetitionPenalty;
            winningStep = state.winner == Duel.NO_WINNER && winningStep(state) != null;
            value = state.winner == Duel.NO_WINNER && !winningStep ? evaluate(state) : 0;
        }

        int wallDistance() {
            if (!isWall(move)) {
                return -1;
            }
            return Math.abs(2 * state.x(state.turn) - 2 * move.x - 1)
                    + Math.abs(2 * state.y(state.turn) - 2 * move.y - 1);
        }

        int order() {
            if (state.winner != Duel.NO_WINNER) {
                return terminalValue(state, 0);
            }
            return winningStep ? WIN : value + repetitionPenalty;
        }
    }
}
