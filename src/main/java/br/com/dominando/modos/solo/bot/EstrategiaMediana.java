package br.com.dominando.modos.solo.bot;

import br.com.dominando.model.*;
import java.util.List;


public class EstrategiaMediana implements EstrategiaBot {

    private static final int PESO_VALOR = 3;
    private static final int BONUS_BUCHA = 4;
    private static final int PESO_FLEXIBILIDADE = 2;
    private static final int BONUS_VITORIA = 1000;
    private static final int BONUS_BLOQUEIO = 8;

    @Override
    public int avaliarJogada(Peca peca, LadoMesa lado, List<Peca> mao, List<Peca> mesa, Peca pecaRevelada) {
        int avaliacao = peca.valorTotal() * PESO_VALOR;

        if (peca.bucha()) {
            avaliacao += BONUS_BUCHA;
        }
        if (mao.size() == 1) {
            avaliacao += BONUS_VITORIA;
        }
        int[] pontas = simularPontas(peca, lado, mesa);
        avaliacao += avaliarFlexibilidade(peca, mao, pontas) * PESO_FLEXIBILIDADE;
        avaliacao += avaliarBloqueio(pecaRevelada, pontas);

        return avaliacao;
    }

    private int[] simularPontas(Peca peca, LadoMesa lado, List<Peca> mesa) {
        if (mesa.isEmpty()) {
            return new int[]{peca.getLadoA(), peca.getLadoB()};
        }

        int esquerda = mesa.get(0).getLadoA();
        int direita = mesa.get(mesa.size() - 1).getLadoB();

        if (lado == LadoMesa.ESQUERDA) {
            esquerda = obterOutraPonta(peca, esquerda);
        } else {
            direita = obterOutraPonta(peca, direita);
        }
        return new int[]{esquerda, direita};
    }


    private int avaliarFlexibilidade(Peca peca, List<Peca> mao, int[] pontas) {
        int flexibilidade = 0;

        for (Peca restante : mao) {
            if (restante.equals(peca)) {
                continue;
            }

            if (restante.combina(pontas[0]) || restante.combina(pontas[1])) {
                flexibilidade++;
            }
        }

        return flexibilidade;
    }

    private int avaliarBloqueio(Peca pecaRevelada, int[] pontas) {
        if (pecaRevelada == null) {
            return 0;
        }
        if (!pecaRevelada.combina(pontas[0]) && !pecaRevelada.combina(pontas[1])) {
            return BONUS_BLOQUEIO;
        }
        return 0;
    }

    private int obterOutraPonta(Peca peca, int pontaAtual) {
        if (peca.getLadoA() == pontaAtual) {
            return peca.getLadoB();
        }
        return peca.getLadoA();
    }
}

