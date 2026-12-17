package br.com.dominando.modos.solo.mapper;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.dto.*;
import br.com.dominando.modos.solo.model.PartidaSolo;

import java.util.List;

public final class EstadoSoloMapper {
    private EstadoSoloMapper() {
    }

    public static EstadoPartidaSolo converterEstado(PartidaSolo solo, boolean botPensando) {
        PartidaGeral geral = solo.getPartidaGeral();
        Partida partida = geral.getPartidaAtual();

        Jogador humano = solo.getJogadorHumano();
        Jogador bot = solo.getBot();

        InventarioPetiscos inventario = humano.getInventarioPetiscos();

        LojaPetiscos loja = geral.getLojaPetiscos();
        FasePartida fase = geral.getFase();

        boolean emAndamento = fase == FasePartida.EM_ANDAMENTO;
        boolean naLoja = fase == FasePartida.LOJA_PETISCOS;
        boolean emPreparacao = fase == FasePartida.PREPARACAO_RODADA;
        boolean mostrarPecas = partida != null && (emAndamento || emPreparacao);
        boolean minhaVez = emAndamento && geral.podeRealizarJogadas() && partida != null && !partida.terminouRodada() && !partida.rodadaTravada() && partida.getJogadorVez() == humano;
        boolean vezDoBot = solo.isVezDoBot();

        List<EstadoPecaSolo> minhaMao = mostrarPecas ? converterPecas(humano.getMao()) : List.of();
        List<EstadoPecaSolo> pecasMesa = mostrarPecas ? converterPecas(partida.getMesa().getPecasMesa()) : List.of();

        int pecasBaralho = mostrarPecas ? partida.getBaralho().quantidadePecas() : 0;

        String jogadorDaVez = emAndamento && partida != null ? partida.getJogadorVez().getNome() : null;
        String campeao = geral.getCampeao() != null ? geral.getCampeao().getNome() : null;

        return new EstadoPartidaSolo(geral.getNumeroRodada(), fase, converterJogador(geral, humano, false), converterJogador(geral, bot, true),
                minhaMao,
                pecasMesa,

                pecasBaralho,
                jogadorDaVez,

                minhaVez,
                vezDoBot,
                vezDoBot && botPensando,

                geral.competicaoEncerrada(), campeao, geral.getMotivoEncerramento(),

                naLoja ? loja.getTempoRestanteSegundos() : 0,

                emPreparacao ? geral.getTempoPreparacaoRestanteSegundos() : 0,

                geral.competicaoEncerrada() ? null : inventario.getPetiscoAtual(),

                podeUtilizarPetisco(geral, humano),

                naLoja && inventario.comprouNestaLoja(loja.getNumeroLoja()),

                geral.isJogadorPreparado(humano),

                obterPetiscosDisponiveis(geral, humano));
    }

    private static EstadoJogadorSolo converterJogador(PartidaGeral geral, Jogador jogador, boolean bot) {
        return new EstadoJogadorSolo(jogador.getNome(), jogador.quantidadePecas(), jogador.getPontuacao(), jogador.getVitorias(), jogador.getErros(),
                jogador.getPontosPetiscos(), bot, geral.isJogadorPreparado(jogador));
    }


    private static List<EstadoPecaSolo> converterPecas(List<Peca> pecas) {
        return pecas.stream()
                .map(peca -> new EstadoPecaSolo(
                        peca.getLadoA(),
                        peca.getLadoB()
                ))
                .toList();
    }

    private static List<TipoPetiscos> obterPetiscosDisponiveis(PartidaGeral geral, Jogador jogador) {
        if (!geral.isLojaAberta()) {
            return List.of();
        }

        InventarioPetiscos inventario = jogador.getInventarioPetiscos();

        int numeroLoja = geral.getLojaPetiscos().getNumeroLoja();

        if (inventario.possuiPetisco() || inventario.comprouNestaLoja(numeroLoja)) {
            return List.of();
        }
        return geral.getLojaPetiscos().getPetiscosDisponiveis().stream().filter(tipo -> jogador.possuiSaldo(tipo.getCusto()))
                .filter(tipo -> !inventario.comprouMesmoPetiscoNaLojaAnterior(tipo, numeroLoja)).toList();
    }


    private static boolean podeUtilizarPetisco(PartidaGeral geral, Jogador jogador) {
        if (geral.isPausada() || geral.competicaoEncerrada()) {
            return false;
        }

        InventarioPetiscos inventario = jogador.getInventarioPetiscos();
        TipoPetiscos tipo = inventario.getPetiscoAtual();

        if (tipo == null || !inventario.podeUsarPetisco(tipo, geral.getNumeroRodada())) {
            return false;
        }

        Partida partida = geral.getPartidaAtual();

        if (partida == null) {
            return false;
        }

        if (tipo == TipoPetiscos.TORRESMO) {
            return geral.getFase() == FasePartida.PREPARACAO_RODADA && !geral.preparacaoExpirada()
                    && !geral.isJogadorPreparado(jogador)
                    && !partida.primeiraJogadaRealizada()
                    && partida.podeComprar();
        }

        if (!geral.podeRealizarJogadas() || partida.terminouRodada() || partida.rodadaTravada() || partida.getJogadorVez() != jogador || partida.isTurnoIniciado()) {
            return false;
        }
        if (tipo == TipoPetiscos.COXINHA) {
            return partida.podeComprar() && jogador.quantidadePecas() > 0;
        }

        return partida.getJogadores().stream().anyMatch(adversario -> adversario != jogador && adversario.quantidadePecas() > 0);
    }

    
}



