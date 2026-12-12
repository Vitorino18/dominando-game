package br.com.dominando.mapper;

import br.com.dominando.grpc.*;
import br.com.dominando.model.*;

import java.util.List;
import java.util.function.Predicate;

public final class EstadoJogoMapper {
    private EstadoJogoMapper() {
    }

    public static EstadoJogoResponse converterEstado(PartidaGeral partidaGeral, Jogador meuJogador, List<String> jogadoresDesconectados,
      long tempoReconexaoRestanteSegundos, Predicate<String> jogadorConectado) {

        InventarioPetiscos inventario = meuJogador.getInventarioPetiscos();
        LojaPetiscos loja = partidaGeral.getLojaPetiscos();

        EstadoJogoResponse.Builder resposta = EstadoJogoResponse.newBuilder();

        // Informações gerais da competição //
        resposta.setNumeroRodada(partidaGeral.getNumeroRodada());
        resposta.setFase(GrpcMapper.converterFase(partidaGeral.getFase()));

        // Informações sobre desconexão //
        resposta.setPartidaPausada(partidaGeral.isPausada());
        resposta.addAllJogadoresDesconectados(jogadoresDesconectados);
        resposta.setTempoReconexaoRestanteSegundos(tempoReconexaoRestanteSegundos);

        resposta.setMotivoEncerramento(GrpcMapper.converterMotivoEncerramento(partidaGeral.getMotivoEncerramento()));

        // Informações públicas dos jogadores //
        for (Jogador jogador : partidaGeral.getJogadores()) {
            JogadorMensagem dados = JogadorMensagem.newBuilder().setNome(jogador.getNome()).setQuantidadePecas(jogador.quantidadePecas()).setPontuacao(jogador.getPontuacao())
                    .setVitorias(jogador.getVitorias())
                    .setGatos(jogador.getErros())
                    .setPontosPetiscos(jogador.getPontosPetiscos())
                    .setConectado(jogadorConectado.test(jogador.getNome()))
                    .setPreparado(partidaGeral.isJogadorPreparado(jogador))
                    .build();
            resposta.addJogadores(dados);
        }

        // Verifica se a competição terminou //
        if (partidaGeral.competicaoEncerrada()) {
            resposta.setCompeticaoEncerrada(true);
            Jogador campeao = partidaGeral.getCampeao();

            if (campeao != null) {
                resposta.setCampeao(campeao.getNome());
            }
            return resposta.build();
        }

        // Informações privadas do jogador //
        resposta.setMeuPetisco(GrpcMapper.converterPetisco(inventario.getPetiscoAtual()));
        resposta.setPossoUtilizarPetisco(podeUtilizarPetisco(partidaGeral, meuJogador));
        resposta.setEstouPreparado(partidaGeral.isJogadorPreparado(meuJogador));

        // Informações da loja de petiscos //
        if (partidaGeral.getFase() == FasePartida.LOJA_PETISCOS) {
            resposta.setTempoLojaRestanteSegundos(loja.getTempoRestanteSegundos());
            resposta.setJaCompreiNestaLoja(inventario.comprouNestaLoja(loja.getNumeroLoja()));

            for (TipoPetiscos tipo : TipoPetiscos.values()) {
                String motivo = verificarDisponibilidadeCompra(partidaGeral, meuJogador, tipo);

                PetiscoLojaMensagem petisco = PetiscoLojaMensagem.newBuilder().setTipo(GrpcMapper.converterPetisco(tipo)).setNome(tipo.getNome())
                                .setDescricao(tipo.getDescricao())
                                .setCusto(tipo.getCusto())
                                .setPodeComprar(motivo.isEmpty())
                                .setMotivoIndisponibilidade(motivo)
                                .build();
                resposta.addPetiscosLoja(petisco);
            }

            return resposta.build();
        }

        // Informações da preparação //
        if (partidaGeral.getFase() == FasePartida.PREPARACAO_RODADA) {
            resposta.setTempoPreparacaoRestanteSegundos(partidaGeral.getTempoPreparacaoRestanteSegundos());
        }


        // Informações da rodada //
        Partida partida = partidaGeral.getPartidaAtual();

        if (partida == null) {
            return resposta.build();
        }

        if (partidaGeral.getFase() == FasePartida.EM_ANDAMENTO) {
            resposta.setJogadorDaVez(partida.getJogadorVez().getNome());
        }

        resposta.setPecasBaralho(partida.getBaralho().quantidadePecas());

        // Peças públicas da mesa //
        for (Peca peca : partida.getMesa().getPecasMesa()) {
            resposta.addPecasMesa(GrpcMapper.converterPeca(peca));
        }

        // Peças privadas do jogador //
        for (Peca peca : meuJogador.getMao()) {
            resposta.addMinhaMao(GrpcMapper.converterPeca(peca));
        }

        return resposta.build();
    }


    private static String verificarDisponibilidadeCompra(PartidaGeral partidaGeral, Jogador jogador, TipoPetiscos tipo) {
        if (partidaGeral.isPausada()) {
            return "PARTIDA_PAUSADA";
        }

        LojaPetiscos loja = partidaGeral.getLojaPetiscos();
        InventarioPetiscos inventario = jogador.getInventarioPetiscos();

        if (!partidaGeral.isLojaAberta()) {
            return "LOJA_FECHADA";
        }

        if (inventario.comprouNestaLoja(loja.getNumeroLoja())) {
            return "JA_COMPROU_NESTA_LOJA";
        }

        if (inventario.comprouMesmoPetiscoNaLojaAnterior(tipo, loja.getNumeroLoja())) {
            return "PETISCO_REPETIDO";
        }

        if (inventario.possuiPetisco()) {
            return "JA_POSSUI_PETISCO";
        }

        if (!jogador.possuiSaldo(tipo.getCusto())) {
            return "SALDO_INSUFICIENTE";
        }
        return "";
    }

    private static boolean podeUtilizarPetisco(PartidaGeral partidaGeral, Jogador jogador) {
        if (partidaGeral.isPausada()) {
            return false;
        }

        InventarioPetiscos inventario = jogador.getInventarioPetiscos();
        TipoPetiscos tipo = inventario.getPetiscoAtual();

        if (tipo == null) {
            return false;
        }

        if (!inventario.podeUsarPetisco(tipo, partidaGeral.getNumeroRodada())) {
            return false;
        }

        Partida partida = partidaGeral.getPartidaAtual();

        if (partida == null) {
            return false;
        }

        if (tipo == TipoPetiscos.TORRESMO) {
            return partidaGeral.getFase() == FasePartida.PREPARACAO_RODADA && !partidaGeral.preparacaoExpirada() && !partidaGeral.isJogadorPreparado(jogador)
                    && !partida.primeiraJogadaRealizada()
                    && partida.podeComprar();
        }

        if (partidaGeral.getFase() != FasePartida.EM_ANDAMENTO) {
            return false;
        }

        if (partida.getJogadorVez() != jogador || partida.isTurnoIniciado()) {
            return false;
        }

        if (tipo == TipoPetiscos.COXINHA) {
            return partida.podeComprar() && jogador.quantidadePecas() > 0;
        }
        return partida.getJogadores().stream().anyMatch(j -> j != jogador && j.quantidadePecas() > 0);
    }

}
