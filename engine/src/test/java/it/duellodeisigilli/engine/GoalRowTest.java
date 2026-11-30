package it.duellodeisigilli.engine;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import static it.duellodeisigilli.engine.Duel.Kind.STEP;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public final class GoalRowTest {
    @Test
    public void bothPlayersCanWinFromAnOutsideColumn() {
        for (int player = 0; player < 2; player++) {
            int target = Duel.goalRow(player);
            int edge = player == 0 ? 0 : Duel.SIZE - 1;
            List<Duel.Move> moves = walkAlongEdge(player, edge);
            Duel.State beforeArrival = Duel.restore(moves.toArray(new Duel.Move[0]));
            Duel.Move arrival = new Duel.Move(STEP, edge, target);

            assertFalse(beforeArrival.hasFixedSeals());
            assertEquals(player, beforeArrival.turn);
            assertEquals(Duel.NO_WINNER, beforeArrival.winner);
            assertEquals(1, Duel.distance(beforeArrival, player));
            assertEquals(arrival, Bot.choose(beforeArrival));
            assertEquals(player, Duel.play(beforeArrival, arrival).winner);

            moves.add(arrival);
            assertEquals(player, Duel.restore(moves.toArray(new Duel.Move[0])).winner);
            assertEquals(Duel.NO_WINNER, Duel.restoreFixedSeals(moves.toArray(new Duel.Move[0])).winner);
        }
    }

    private static List<Duel.Move> walkAlongEdge(int racer, int edge) {
        List<Duel.Move> moves = new ArrayList<>();
        int home = Duel.goalRow(1 - racer);
        int target = Duel.goalRow(racer);
        int direction = Integer.signum(target - home);
        int rivalColumn = 4;
        int column = 4;
        int row = home;
        int turn = 0;
        while (row != target - direction || turn != racer) {
            if (turn != racer) {
                rivalColumn = rivalColumn == 4 ? 5 : 4;
                moves.add(new Duel.Move(STEP, rivalColumn, target));
            } else {
                if (column != edge) {
                    column += Integer.signum(edge - column);
                } else {
                    row += direction;
                }
                moves.add(new Duel.Move(STEP, column, row));
            }
            turn = 1 - turn;
        }
        return moves;
    }
}
