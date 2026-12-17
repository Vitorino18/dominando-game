package br.com.dominando.modos.solo.model;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.bot.EstrategiaMediana;
import br.com.dominando.modos.solo.service.BotService;

import br.com.dominando.modos.solo.service.PetiscoBotService;
import br.com.dominando.model.Peca;

import java.util.List;

public class PartidaSolo {
    private final PartidaGeral partidaGeral;
    private static final String NOME_BOT = "Bot";

    private final Jogador jogadorHumano;
    private final Jogador bot;

    private final BotService botService;
    private final PetiscoBotService petiscoBotService;

    public PartidaSolo(String nomeJogador) {
        if (nomeJogador == null || nomeJogador.isBlank()) {
            throw new IllegalArgumentException("O nome do jogador não pode ser vazio.");
        }
        this.partidaGeral = new PartidaGeral(List.of(nomeJogador, NOME_BOT));

        this.jogadorHumano = partidaGeral.getJogadores().get(0);
        this.bot = partidaGeral.getJogadores().get(1);
        this.botService = new BotService(new EstrategiaMediana());
        this.petiscoBotService = new PetiscoBotService(botService);
    }


    public void iniciar() {
        partidaGeral.inicioCompeticao();
    }

    public boolean isVezDoBot() {
        if (partidaGeral.competicaoEncerrada() || partidaGeral.isPausada() || partidaGeral.getFase() != FasePartida.EM_ANDAMENTO) {
            return false;
        }

        Partida partida = partidaGeral.getPartidaAtual();
        return partida != null && !partida.terminouRodada() && !partida.rodadaTravada() && partida.getJogadorVez() == bot;
    }

    public ResultadoJogada executarTurnoBot() {
        if (!isVezDoBot()) {
            throw new IllegalStateException("O bot não pode jogar neste momento.");
        }

        Peca pecaRevelada = petiscoBotService.utilizarPetiscoNoTurno(partidaGeral, bot);
        ResultadoJogada resultado = botService.executarTurno(partidaGeral.getPartidaAtual(), bot, pecaRevelada);

        partidaGeral.verificarFimPartida();
        return resultado;
    }


    public void atualizarCompeticao() {
        if (partidaGeral.competicaoEncerrada() || partidaGeral.isPausada()) {
            return;
        }

        switch (partidaGeral.getFase()) {
            case NAO_INICIADA:
                break;
            case LOJA_PETISCOS:
                if (partidaGeral.isLojaAberta()) {
                    petiscoBotService.comprarPetisco(partidaGeral, bot);
                }
                partidaGeral.verificarEncerramentoLoja();
                break;
            case PREPARACAO_RODADA:
                if (partidaGeral.preparacaoExpirada()) {
                    partidaGeral.encerrarPreparacao();
                } else {
                    petiscoBotService.prepararRodada(partidaGeral, bot);
                }
                break;
            case EM_ANDAMENTO:
                partidaGeral.verificarFimPartida();
                break;
            case ENCERRADA:
                break;
        }
    }


    public PartidaGeral getPartidaGeral() {
        return partidaGeral;
    }
    public Jogador getJogadorHumano() {
        return jogadorHumano;
    }
    public Jogador getBot() {
        return bot;
    }
}
