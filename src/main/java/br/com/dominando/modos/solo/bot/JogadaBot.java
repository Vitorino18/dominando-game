package br.com.dominando.modos.solo.bot;

import br.com.dominando.model.Peca;
import br.com.dominando.model.LadoMesa;

public record JogadaBot (Peca peca, LadoMesa ladoMesa, int avaliacao) {
}
