package it.duellodeisigilli.engine;

import org.junit.Test;

import static it.duellodeisigilli.engine.Duel.Kind.HORIZONTAL;
import static it.duellodeisigilli.engine.Duel.Kind.STEP;
import static it.duellodeisigilli.engine.Duel.Kind.VERTICAL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

public final class WallPathsTest {
    @Test
    public void cannotIsolateEitherSealOnEitherSideOfTheArena() {
        for (int row : new int[]{0, Duel.SIZE - 2}) {
            for (int seal : new int[]{Duel.FIRST_SEAL, Duel.SECOND_SEAL}) {
                Duel.State position = Duel.restoreFixedSeals();
                position = Duel.play(position, new Duel.Move(HORIZONTAL, seal, row));
                position = Duel.play(position, new Duel.Move(VERTICAL, seal - 1, row));

                Duel.Move closingWall = new Duel.Move(VERTICAL, seal + 1, row);
                assertForbidden(position, closingWall);
            }
        }
    }

    @Test
    public void cannotTrapTheOpponent() {
        Duel.State position = Duel.start();
        position = Duel.play(position, new Duel.Move(HORIZONTAL, 4, 7));
        position = Duel.play(position, new Duel.Move(VERTICAL, 3, 7));
        position = Duel.play(position, new Duel.Move(STEP, 5, 8));

        assertForbidden(position, new Duel.Move(VERTICAL, 5, 7));
    }

    @Test
    public void canBlockTheOldSealColumnsWhenACornerRemainsReachable() {
        for (int row : new int[]{0, Duel.SIZE - 2}) {
            Duel.State position = Duel.play(Duel.start(), new Duel.Move(STEP, 4, 7));
            position = Duel.play(position, new Duel.Move(STEP, 4, 1));
            for (int x = 0; x < Duel.SIZE - 1; x += 2) {
                position = Duel.play(position, new Duel.Move(HORIZONTAL, x, row));
            }
            Duel.Move separateCorner = new Duel.Move(VERTICAL, 7, row);
            assertEquals(Duel.Error.NONE, Duel.check(position, separateCorner));
            Duel.play(position, separateCorner);
        }
    }

    @Test
    public void restoresOldWallsAndProtectsEveryRemainingRoute() {
        Duel.State position = Duel.restoreFixedSeals(new Duel.Move(HORIZONTAL, 2, 0), new Duel.Move(VERTICAL, 1, 0),
                new Duel.Move(VERTICAL, 3, 0));

        assertEquals(0, position.wallOwner(VERTICAL, 3, 0));
        position = Duel.play(position, new Duel.Move(HORIZONTAL, 6, 0));
        position = Duel.play(position, new Duel.Move(VERTICAL, 5, 0));
        assertForbidden(position, new Duel.Move(VERTICAL, 7, 0));
    }

    private static void assertForbidden(Duel.State position, Duel.Move move) {
        assertEquals(Duel.Error.NO_PATH, Duel.check(position, move));
        assertFalse(Duel.legalMoves(position).contains(move));
        assertThrows(IllegalArgumentException.class, () -> Duel.play(position, move));
    }
}
