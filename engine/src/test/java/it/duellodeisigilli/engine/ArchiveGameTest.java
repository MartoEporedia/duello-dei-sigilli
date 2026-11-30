package it.duellodeisigilli.engine;

import org.junit.Test;

import static it.duellodeisigilli.engine.ArchiveGame.*;
import static org.junit.Assert.*;

public final class ArchiveGameTest {
    @Test public void circleCapturesByJumping() {
        State state = start(Game.CIRCLE);
        state = play(state, new Move(20, 15, -1));
        state = play(state, new Move(1, 6, -1));
        state = play(state, new Move(15, 10, -1));
        state = play(state, new Move(6, 11, -1));
        state = play(state, new Move(10, 12, 11));
        assertEquals(-1, state.ownerAt(11));
        assertEquals(0, state.ownerAt(12));
    }

    @Test public void circleNeedsTheSameTwoSigilsAfterTheReply() {
        State state = movesFrom(Game.CIRCLE, new Move(20, 15, -1), new Move(0, 5, -1),
                new Move(15, 10, -1), new Move(5, 0, -1), new Move(22, 17, -1),
                new Move(0, 5, -1), new Move(17, 12, -1));
        assertEquals(2, state.objectives(0));
        assertEquals(NO_WINNER, state.winner);
        assertEquals(0, play(state, new Move(5, 0, -1)).winner);
        assertEquals(NO_WINNER, play(state, new Move(5, 15, 10)).winner);
    }

    @Test public void twoAdjacentForgesCanBeChosenAndMustBeHeld() {
        State state = movesFrom(Game.FORGES, new Move(-1, 5, -1), new Move(-1, 20, -1),
                new Move(-1, 6, -1), new Move(-1, 22, -1));
        assertTrue(moves(state).contains(new Move(-1, 7, 0)));
        assertTrue(moves(state).contains(new Move(-1, 7, 1)));
        state = play(state, new Move(-1, 7, 0));
        assertEquals(0, state.targetOwner(10));
        state = play(state, new Move(-1, 24, -1));
        state = play(state, new Move(-1, 8, 1));
        assertEquals(NO_WINNER, state.winner);
        assertEquals(0, play(state, new Move(-1, 23, -1)).winner);
    }

    @Test public void exileAlternatesTheOpenGateAndReversesRolesAfterTheFirstRound() {
        State state = start(Game.EXILE);
        assertEquals(0, state.openExit());
        state = play(state, new Move(17, 12, -1));
        assertEquals(4, state.openExit());
        assertEquals(1, state.escortTurns);
        for (int i = 0; i < ESCORT_LIMIT * 2 && state.escort == 0; i++) {
            state = play(state, moves(state).get(0));
        }
        assertEquals(1, state.escort);
        assertEquals(1, state.turn);
        assertEquals(0, state.escortTurns);
        assertEquals(MESSENGER, state.valueAt(17));
        assertTrue(state.firstEscortResult > 0);
    }

    @Test public void embersWrapAroundAndLightAThresholdBrazier() {
        State state = movesFrom(Game.EMBERS, new Move(7, 7, -1));
        assertEquals(0, state.valueAt(7));
        assertEquals(3, state.valueAt(0));
        assertEquals(3, state.valueAt(1));
        assertEquals(0, state.targetOwner(1));
        int sum = 0;
        for (int tile = 0; tile < 8; tile++) sum += state.valueAt(tile);
        assertEquals(16, sum);
    }

    @Test public void cloisterCanCaptureByApproachOrWithdrawal() {
        State approach = movesFrom(Game.CLOISTER, new Move(22, 17, -1), new Move(1, 6, -1),
                new Move(17, 16, -1), new Move(0, 5, -1), new Move(16, 11, 0));
        assertEquals(-1, approach.ownerAt(6));

        State withdrawal = movesFrom(Game.CLOISTER, new Move(22, 17, -1), new Move(2, 7, -1),
                new Move(17, 18, -1), new Move(7, 12, -1), new Move(18, 17, -1),
                new Move(0, 5, -1), new Move(17, 22, 1));
        assertEquals(-1, withdrawal.ownerAt(12));
    }

    @Test public void allFiveBotsCanPlayAndTranscriptsRestoreTheirMoves() {
        for (Game game : Game.values()) {
            State state = start(game);
            StringBuilder transcript = new StringBuilder();
            for (int ply = 0; ply < 4 && state.winner == NO_WINNER; ply++) {
                Move choice = botMove(state);
                assertNotNull(choice);
                assertTrue(moves(state).contains(choice));
                transcript.append((char) ('A' + choice.encode()));
                state = play(state, choice);
            }
            State restored = restore(game, transcript);
            assertEquals(state.turns, restored.turns);
            assertEquals(state.winner, restored.winner);
            assertEquals(moves(state), moves(restored));
            for (int i = 0; i < (game == Game.EMBERS ? 8 : 25); i++) {
                assertEquals(state.valueAt(i), restored.valueAt(i));
            }
        }
    }

    private static State movesFrom(Game game, Move... moves) {
        State state = start(game);
        for (Move move : moves) state = play(state, move);
        return state;
    }
}
