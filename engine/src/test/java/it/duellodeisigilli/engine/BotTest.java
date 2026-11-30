package it.duellodeisigilli.engine;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public final class BotTest {
    @Test
    public void deeperDifficultiesDefendAgainstAForcedWinThatEasyMisses() {
        // Move.encode() transcript from a duel that exposed the shallow search.
        int[] transcript = {150, 13, 77, 86, 68, 22, 96, 31, 59, 40, 50, 39, 128, 48,
                41, 49, 130, 50, 203, 32, 23, 33, 113, 81, 186, 32, 184, 14, 13, 12, 4};
        Duel.State position = Duel.restoreFixedSeals();
        for (int encoded : transcript) {
            position = Duel.play(position, Duel.Move.decode(encoded));
        }

        Duel.Move easy = Bot.choose(position, Bot.Difficulty.EASY);
        assertNotNull(easy);
        assertTrue(opponentCanForceWinWithinTwoTurns(Duel.play(position, easy)));

        for (Bot.Difficulty difficulty : new Bot.Difficulty[]{Bot.Difficulty.MEDIUM, Bot.Difficulty.HARD}) {
            Duel.Move defense = Bot.choose(position, difficulty);
            assertNotNull(defense);
            assertEquals(Duel.Error.NONE, Duel.check(position, defense));
            assertFalse(opponentCanForceWinWithinTwoTurns(Duel.play(position, defense)));
        }
    }

    private static boolean opponentCanForceWinWithinTwoTurns(Duel.State position) {
        int opponent = position.turn;
        for (Duel.Move attack : Duel.legalMoves(position)) {
            Duel.State defense = Duel.play(position, attack);
            if (defense.winner == opponent) {
                return true;
            }
            boolean canEscape = false;
            for (Duel.Move reply : Duel.legalMoves(defense)) {
                Duel.State next = Duel.play(defense, reply);
                if (next.winner != Duel.NO_WINNER || !canTakeSeal(next)) {
                    canEscape = true;
                    break;
                }
            }
            if (!canEscape) {
                return true;
            }
        }
        return false;
    }

    private static boolean canTakeSeal(Duel.State position) {
        for (Duel.Move step : Duel.steps(position)) {
            if (position.isGoal(step.x, step.y, position.turn)) {
                return true;
            }
        }
        return false;
    }
}
