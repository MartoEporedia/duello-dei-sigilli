package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import static it.duellodeisigilli.engine.Duel.Kind.HORIZONTAL;
import static it.duellodeisigilli.engine.Duel.Kind.LEVER;
import static it.duellodeisigilli.engine.Duel.Kind.STEP;
import static it.duellodeisigilli.engine.Duel.Kind.VERTICAL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class TrialTest {
    @Test
    public void runesAreConsumedAndTheThirdWins() {
        Duel.State state = Duel.start(Duel.Mode.RUNES);
        int[][] route = {{4, 7}, {3, 7}, {3, 6}, {2, 6}, {3, 6}, {4, 6}, {5, 6},
                {6, 6}, {5, 6}, {4, 6}, {4, 5}};
        for (int[] tile : route) state = playThenWait(state, step(tile[0], tile[1]));
        assertEquals(2, state.collectedRunes(0));
        assertEquals(0, state.collectedRunes(1));
        assertFalse(state.hasRune(2, 6));
        assertEquals(step(4, 4), Bot.choose(state));
        state = Duel.play(state, step(4, 4));
        assertEquals(3, state.collectedRunes(0));
        assertEquals(0, state.winner);
    }

    @Test
    public void wallsCannotSealOffARemainingRune() {
        Duel.State state = Duel.start(Duel.Mode.RUNES);
        state = Duel.play(state, new Duel.Move(HORIZONTAL, 2, 1));
        state = Duel.play(state, new Duel.Move(HORIZONTAL, 2, 2));
        state = Duel.play(state, new Duel.Move(VERTICAL, 1, 1));
        assertEquals(Duel.Error.NO_PATH, Duel.check(state, new Duel.Move(VERTICAL, 3, 1)));
    }

    @Test
    public void repeatedPositionsAreReconstructedForTheBotAfterReloading() {
        Duel.Move[] moves = {step(5, 8), step(5, 0), step(4, 8)};
        Duel.State state = Duel.restore(Duel.Mode.RUNES, moves);
        Duel.State repeated = Duel.applyLegal(state, step(4, 0));
        assertEquals(1, Duel.repetitions(state, repeated));
        Duel.State newPosition = Duel.applyLegal(state, step(5, 1));
        assertEquals(0, Duel.repetitions(state, newPosition));
        Duel.State withNewWall = Duel.applyLegal(state, new Duel.Move(HORIZONTAL, 0, 0));
        assertEquals(0, Duel.repetitions(state, withNewWall));
    }

    @Test
    public void gateChangesMovementAndReplaysFromTheTranscript() {
        Duel.State state = Duel.start(Duel.Mode.GATES);
        List<Duel.Move> moves = new ArrayList<>();
        Duel.Move lever = new Duel.Move(LEVER, 4, 5);
        assertEquals(Duel.Error.ILLEGAL_LEVER, Duel.check(state, lever));
        assertEquals(Duel.Error.OVERLAP, Duel.check(state, new Duel.Move(HORIZONTAL, 4, 4)));
        int[][] route = {{4, 7}, {4, 6}, {5, 6}, {5, 5}, {4, 5}};
        for (int[] tile : route) {
            state = record(state, step(tile[0], tile[1]), moves);
            state = record(state, waitOnHomeRow(state), moves);
            if (tile[0] == 5 && tile[1] == 5) {
                assertEquals(Duel.Error.ILLEGAL_STEP, Duel.check(state, step(5, 4)));
            }
        }
        assertEquals(lever, Duel.leverMove(state));
        assertEquals(lever, Duel.Move.decode(lever.encode()));
        state = record(state, lever, moves);
        assertEquals(1, state.turn);
        assertFalse(state.isGateClosed(state.gate(5, 4)));
        state = record(state, waitOnHomeRow(state), moves);
        state = record(state, step(5, 5), moves);
        state = record(state, waitOnHomeRow(state), moves);
        assertEquals(Duel.Error.NONE, Duel.check(state, step(5, 4)));
        Duel.State replay = Duel.restore(Duel.Mode.GATES, moves.toArray(new Duel.Move[0]));
        assertFalse(replay.isGateClosed(replay.gate(5, 4)));
        assertEquals(state.x(0), replay.x(0));
        assertEquals(state.y(0), replay.y(0));
        assertEquals(Duel.Error.NONE, Duel.check(replay, step(5, 4)));
    }

    @Test
    public void siegeRestoresTheBoardAndComparesTheTwoAttacks() {
        Duel.State state = Duel.start(Duel.Mode.SIEGE);
        assertEquals(Duel.Error.NO_WALLS, Duel.check(state, new Duel.Move(HORIZONTAL, 0, 0)));
        state = Duel.play(state, step(4, 7));
        state = Duel.play(state, new Duel.Move(HORIZONTAL, 0, 0));
        state = playThenWait(state, step(4, 6));
        state = playThenWait(state, step(4, 5));
        state = Duel.play(state, step(4, 4));

        assertEquals(1, state.siegeAttacker());
        assertEquals(1, state.turn);
        assertEquals(4, state.firstSiegeResult());
        assertEquals(0, state.siegeTurns());
        assertEquals(Duel.NO_WINNER, state.winner);
        assertEquals(-1, state.wallOwner(HORIZONTAL, 0, 0));
        assertEquals(Duel.SIEGE_WALLS, state.walls(0));
        assertEquals(0, state.walls(1));

        Duel.State equal = state;
        for (int y = 1; y <= 3; y++) equal = playThenWait(equal, step(4, y));
        assertEquals(Duel.DRAW, Duel.play(equal, step(4, 4)).winner);

        state = playThenWait(state, step(3, 0));
        state = playThenWait(state, step(3, 1));
        state = playThenWait(state, step(4, 1));
        for (int y = 2; y <= 3; y++) state = playThenWait(state, step(4, y));
        assertEquals(0, Duel.play(state, step(4, 4)).winner);
    }

    @Test
    public void siegeTimesOutAndTheSecondAttackerCanWin() {
        Duel.State state = Duel.start(Duel.Mode.SIEGE);
        for (int attempt = 1; attempt <= Duel.SIEGE_LIMIT; attempt++) {
            state = Duel.play(state, waitOnHomeRow(state));
            if (attempt < Duel.SIEGE_LIMIT) state = Duel.play(state, waitOnHomeRow(state));
        }
        assertTrue(state.firstSiegeResult() > Duel.SIEGE_LIMIT);
        assertEquals(1, state.siegeAttacker());
        for (int y = 1; y <= 3; y++) state = playThenWait(state, step(4, y));
        assertEquals(step(4, 4), Bot.choose(state));
        assertEquals(1, Duel.play(state, step(4, 4)).winner);
    }

    @Test
    public void oldSiegeRestoresTheOriginalWallAndTurnLimits() {
        Duel.Move[] playedMoves = {step(4, 7), new Duel.Move(HORIZONTAL, 0, 0)};
        Duel.State legacy = Duel.restoreLegacySiege(playedMoves);
        assertEquals(12, legacy.siegeLimit());
        assertEquals(7, legacy.walls(1));
        assertEquals(Duel.SIEGE_LIMIT, Duel.start(Duel.Mode.SIEGE).siegeLimit());
        assertEquals(Duel.SIEGE_WALLS, Duel.start(Duel.Mode.SIEGE).walls(1));
    }

    @Test
    public void aLegacyAndNewSaveCanReachDifferentRoundsAfterTwelveAttacks() {
        Duel.State state = Duel.start(Duel.Mode.SIEGE);
        List<Duel.Move> moves = new ArrayList<>();
        for (int attempt = 1; attempt <= 12; attempt++) {
            state = record(state, waitOnHomeRow(state), moves);
            if (attempt < 12) state = record(state, waitOnHomeRow(state), moves);
        }

        Duel.Move[] playedMoves = moves.toArray(new Duel.Move[0]);
        Duel.State legacy = Duel.restoreLegacySiege(playedMoves);
        assertEquals(1, legacy.siegeAttacker());
        assertEquals(8, legacy.walls(0));
        assertEquals(13, legacy.firstSiegeResult());

        Duel.State updated = Duel.restore(Duel.Mode.SIEGE, playedMoves);
        assertEquals(0, updated.siegeAttacker());
        assertEquals(12, updated.siegeTurns());
        assertEquals(16, updated.siegeLimit());
    }

    private static Duel.Move step(int x, int y) {
        return new Duel.Move(STEP, x, y);
    }

    private static Duel.Move waitOnHomeRow(Duel.State state) {
        return step(state.x(state.turn) == 4 ? 5 : 4, state.y(state.turn));
    }

    private static Duel.State playThenWait(Duel.State state, Duel.Move move) {
        Duel.State reply = Duel.play(state, move);
        return Duel.play(reply, waitOnHomeRow(reply));
    }

    private static Duel.State record(Duel.State state, Duel.Move move, List<Duel.Move> moves) {
        moves.add(move);
        return Duel.play(state, move);
    }
}
