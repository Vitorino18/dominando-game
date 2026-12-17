package br.com.dominando.modos.solo.service;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.model.PartidaSolo;
import br.com.dominando.modos.solo.dto.EstadoPartidaSolo;
import br.com.dominando.modos.solo.mapper.EstadoSoloMapper;


import java.util.concurrent.TimeUnit;

public class PartidaSoloService {
    private final PartidaSolo partidaSolo;

    private static final long TEMPO_BOT_NANOS =
            TimeUnit.MILLISECONDS.toNanos(1500);

    private long inicioEsperaBot;
    private boolean aguardandoBot;

    public PartidaSoloService(String nomeJogador) {
        this.partidaSolo = new PartidaSolo(nomeJogador);
    }

    public void iniciar() {
        if (partidaSolo.getPartidaGeral().getFase() != FasePartida.NAO_INICIADA) {
            throw new IllegalStateException("A competição já foi iniciada.");
        }

        partidaSolo.iniciar();
        atualizar();
    }

    public void atualizar() {
        partidaSolo.atualizarCompeticao();

        if (!partidaSolo.isVezDoBot()) {
            aguardandoBot = false;
            return;
        }

        long agora = System.nanoTime();

        if (!aguardandoBot) {
            inicioEsperaBot = agora;
            aguardandoBot = true;
            return;
        }

        if (agora - inicioEsperaBot >= TEMPO_BOT_NANOS) {
            aguardandoBot = false;
            partidaSolo.executarTurnoBot();
        }
    }

    public boolean isVezDoJogador() {
        PartidaGeral competicao = partidaSolo.getPartidaGeral();

        if (competicao.competicaoEncerrada() || competicao.isPausada() || competicao.getFase() != FasePartida.EM_ANDAMENTO) {
            return false;
        }
        Partida partida = competicao.getPartidaAtual();

        return partida != null && !partida.terminouRodada() && !partida.rodadaTravada() && partida.getJogadorVez() == partidaSolo.getJogadorHumano();
    }

    private Partida obterPartidaDoJogador() {
        if (!isVezDoJogador()) {
            throw new IllegalStateException("O jogador não pode agir neste momento.");
        }

        return partidaSolo.getPartidaGeral().getPartidaAtual();
    }

    public ResultadoJogada jogarPeca(int indicePeca, LadoMesa lado) {
        Partida partida = obterPartidaDoJogador();
        Jogador jogador = partidaSolo.getJogadorHumano();

        if (indicePeca < 0 || indicePeca >= jogador.getMao().size()) {
            return ResultadoJogada.NAO_POSSUI_PECA;
        }

        if (lado == null) {
            throw new IllegalArgumentException("Informe o lado da mesa.");
        }

        Peca peca = jogador.getMao().get(indicePeca);
        ResultadoJogada resultado = partida.jogar(peca, lado);

        atualizar();
        return resultado;
    }

    public ResultadoJogada comprarPeca() {
        Partida partida = obterPartidaDoJogador();
        ResultadoJogada resultado = partida.comprarPeca();

        atualizar();
        return resultado;
    }

    public ResultadoJogada passarVez() {
        Partida partida = obterPartidaDoJogador();
        ResultadoJogada resultado = partida.passarVez();

        atualizar();
        return resultado;
    }

    public ResultadoPetiscosLoja comprarPetisco(TipoPetiscos tipo) {
        ResultadoPetiscosLoja resultado = partidaSolo.getPartidaGeral().comprarPetisco(partidaSolo.getJogadorHumano(), tipo);

        atualizar();
        return resultado;
    }

    public UsoPetisco utilizarPetisco(TipoPetiscos tipo, Integer indicePeca) {
        UsoPetisco resultado = partidaSolo.getPartidaGeral().utilizarPetisco(partidaSolo.getJogadorHumano(), tipo, indicePeca);

        atualizar();
        return resultado;
    }

    public void confirmarPreparacao() {
        partidaSolo.getPartidaGeral().confirmarPreparacao(partidaSolo.getJogadorHumano());
        atualizar();
    }

    public EstadoPartidaSolo consultarEstado() {
        return EstadoSoloMapper.converterEstado(partidaSolo, aguardandoBot);
    }


}
