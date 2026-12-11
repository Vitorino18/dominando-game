package br.com.dominando.frontend.match;

import br.com.dominando.frontend.match.LocalDominoRound.Player;
import br.com.dominando.frontend.match.LocalDominoRound.Side;

public final class TutorialScenarios {

    public enum Lesson {
        OPENING,
        MATCHING,
        DRAWING,
        PASSING,
        LAST_STONE
    }

    private TutorialScenarios() {
    }

    public static LocalDominoRound create(Lesson lesson) {
        if (lesson == null) {
            throw new IllegalArgumentException("Informe a etapa do tutorial.");
        }

        int[][] human;

        switch (lesson) {
            case DRAWING:
            case PASSING:
                human = new int[][] {{6, 6}, {0, 0}};
                break;

            case LAST_STONE:
                human = new int[][] {{6, 6}, {2, 5}};
                break;

            default:
                human = new int[][] {{6, 6}, {2, 5}, {0, 0}};
                break;
        }

        int[][] opponent = {{6, 5}, {1, 1}};

        boolean emptyStock = lesson == Lesson.PASSING || lesson == Lesson.LAST_STONE;

        int[][] stock = emptyStock ? new int[0][] : new int[][] {{0, 5}};

        LocalDominoRound round = LocalDominoRound.createPractice(human, opponent, stock, Player.HUMAN);

        if (lesson != Lesson.OPENING) {
            prepareBoard(round);
        }

        return round;
    }

    private static void prepareBoard(LocalDominoRound round) {
        if (round.play(round.hand(Player.HUMAN).get(0), Side.LEFT) == null) {
            throw new IllegalStateException("Não foi possível preparar a abertura do treino.");
        }

        if (round.play(round.hand(Player.OPPONENT).get(0), Side.RIGHT) == null) {
            throw new IllegalStateException("Não foi possível preparar a resposta do treino.");
        }
    }
}
