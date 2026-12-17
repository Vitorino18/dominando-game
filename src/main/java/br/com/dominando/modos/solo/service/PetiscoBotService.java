package br.com.dominando.modos.solo.service;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.bot.JogadaBot;
import java.util.HashSet;
import java.util.Set;

import java.util.List;

public class PetiscoBotService {
    private final BotService botService;

    public PetiscoBotService(BotService botService) {
        this.botService = botService;
    }

    public void comprarPetisco(PartidaGeral competicao, Jogador bot) {
        if (!competicao.isLojaAberta()) {
            return;
        }

        InventarioPetiscos inventario = bot.getInventarioPetiscos();

        int numeroLoja = competicao.getLojaPetiscos().getNumeroLoja();

        if (inventario.comprouNestaLoja(numeroLoja) || inventario.possuiPetisco()) {
            return;
        }

        List<TipoPetiscos> preferencias = List.of(TipoPetiscos.COXINHA, TipoPetiscos.TORRESMO, TipoPetiscos.OVO_COLORIDO);

        for (TipoPetiscos tipo : preferencias) {
            if (!bot.possuiSaldo(tipo.getCusto())) {
                continue;
            }
            if (inventario.comprouMesmoPetiscoNaLojaAnterior(tipo, numeroLoja)) {
                continue;
            }

            ResultadoPetiscosLoja resultado = competicao.comprarPetisco(bot, tipo);
            if (resultado == ResultadoPetiscosLoja.COMPRA_REALIZADA) {
                return;
            }
        }
    }

     // avalia se vale a pena utilizar o torresmo //
    private boolean maoDesfavoravel(Jogador bot) {
        List<Peca> mao = bot.getMao();

        if (mao.isEmpty()) {
            return false;
        }

        int quantidadeBuchas = 0;

        Set<Integer> numerosDiferentes = new HashSet<>();

        for (Peca peca : mao) {
            numerosDiferentes.add(peca.getLadoA());
            numerosDiferentes.add(peca.getLadoB());

            if (peca.bucha()) {
                quantidadeBuchas++;
            }
        }

        double media = (double) bot.valorTotalMao() / mao.size();

        return media >= 8 || numerosDiferentes.size() <= 3 || quantidadeBuchas >= 4;
    }


    public void prepararRodada(PartidaGeral competicao, Jogador bot) {
        if (competicao.isPausada() || competicao.getFase() != FasePartida.PREPARACAO_RODADA) {
            return;
        }

        if (competicao.isJogadorPreparado(bot) || competicao.preparacaoExpirada()) {
            return;
        }

        InventarioPetiscos inventario = bot.getInventarioPetiscos();
        boolean possuiTorresmo = inventario.podeUsarPetisco(TipoPetiscos.TORRESMO, competicao.getNumeroRodada());

        if (possuiTorresmo && maoDesfavoravel(bot)) {
            UsoPetisco uso = competicao.utilizarPetisco(bot, TipoPetiscos.TORRESMO, null);
            if (uso.sucesso()) {
                return;
            }
        }
        competicao.confirmarPreparacao(bot);
    }

    // da coxinha //
    private int escolherPecaParaTroca(Jogador bot) {
        List<Peca> mao = bot.getMao();

        int indiceEscolhido = -1;
        int maiorValor = -1;

        for (int i = 0; i < mao.size(); i++) {
            int valor = mao.get(i).valorTotal();

            if (valor > maiorValor) {
                maiorValor = valor;
                indiceEscolhido = i;
            }
        }
        return indiceEscolhido;
    }

    // quando usar a coxinha //
    private void utilizarCoxinha(PartidaGeral competicao, Jogador bot) {
        Partida partida = competicao.getPartidaAtual();

        if (!partida.podeComprar()) {
            return;
        }

        List<JogadaBot> jogadas = botService.identificarJogadas(partida, bot);

        if (!jogadas.isEmpty()) {
            return;
        }

        int indice = escolherPecaParaTroca(bot);

        if (indice >= 0) {
            competicao.utilizarPetisco(bot, TipoPetiscos.COXINHA, indice);
        }
    }

    private Peca utilizarOvoColorido(PartidaGeral competicao, Jogador bot) {
        UsoPetisco uso = competicao.utilizarPetisco(bot, TipoPetiscos.OVO_COLORIDO, null);

        if (uso.sucesso()) {
            return uso.pecaRevelada();
        }
        return null;
    }


    public Peca utilizarPetiscoNoTurno(PartidaGeral competicao, Jogador bot) {
        if (!competicao.podeRealizarJogadas()) {
            return null;
        }
        Partida partida = competicao.getPartidaAtual();

        if (partida == null || partida.terminouRodada() || partida.rodadaTravada() || partida.getJogadorVez() != bot || partida.isTurnoIniciado()) {
            return null;
        }

        InventarioPetiscos inventario = bot.getInventarioPetiscos();
        TipoPetiscos tipo = inventario.getPetiscoAtual();

        if (!inventario.podeUsarPetisco(tipo, competicao.getNumeroRodada())) {
            return null;
        }

        switch (tipo) {
            case COXINHA: utilizarCoxinha(competicao, bot);
                break;
            case OVO_COLORIDO:
                if (!botService.identificarJogadas(partida, bot).isEmpty()) {
                    return utilizarOvoColorido(competicao, bot);
                }
                break;
            case TORRESMO:
                break;
        }
        return null;
    }

    
}
