package br.com.dominando.modos.solo.bot;

import br.com.dominando.model.Peca;
import br.com.dominando.model.LadoMesa;
import java.util.List;

public interface EstrategiaBot {
    int avaliarJogada(Peca peca, LadoMesa lado, List<Peca> mao, List<Peca> mesa, Peca pecaRevelada);
}
