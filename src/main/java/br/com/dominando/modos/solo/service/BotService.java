package br.com.dominando.modos.solo.service;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.bot.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class BotService {
    private final EstrategiaBot estrategia;

    public BotService(EstrategiaBot estrategia) {
        this.estrategia = estrategia;
    }


    public List<JogadaBot> identificarJogadas(Partida partida, Jogador bot) {
        return identificarJogadas(partida, bot, null);
    }
    public List<JogadaBot> identificarJogadas(Partida partida, Jogador bot, Peca pecaRevelada) {
        List<JogadaBot> jogadas = new ArrayList<>();

        if (partida.getJogadorVez() != bot || partida.terminouRodada() || partida.rodadaTravada()) {
            return jogadas;
        }

        List<Peca> mao = bot.getMao();
        List<Peca> mesa = partida.getMesa().getPecasMesa();

        for (Peca peca : mao) {
            for (LadoMesa lado : LadoMesa.values()) {
                if (partida.podeJogarPeca(peca, lado)) {
                    int avaliacao = estrategia.avaliarJogada(peca, lado, mao, mesa, pecaRevelada);
                    jogadas.add(new JogadaBot(peca, lado, avaliacao));
                }
            }
        }
        return jogadas;
    }


    public Optional<JogadaBot> escolherMelhorJogada(Partida partida, Jogador bot) {
        return escolherMelhorJogada(partida, bot, null);
    }
    public Optional<JogadaBot> escolherMelhorJogada(Partida partida, Jogador bot, Peca pecaRevelada) {
        return identificarJogadas(partida, bot, pecaRevelada).stream().max(Comparator.comparingInt(JogadaBot::avaliacao));
    }


    public ResultadoJogada executarTurno(Partida partida, Jogador bot) {
        return executarTurno(partida, bot, null);
    }
    public ResultadoJogada executarTurno(Partida partida, Jogador bot, Peca pecaRevelada) {
        if (partida.terminouRodada() || partida.rodadaTravada()) {
            return ResultadoJogada.PARTIDA_ENCERRADA;
        }
        if (partida.getJogadorVez() != bot) {
            throw new IllegalStateException("Não é a vez do bot.");
        }

        Optional<JogadaBot> melhorJogada = escolherMelhorJogada(partida, bot, pecaRevelada);

        if (melhorJogada.isPresent()) {
            return executarJogada(partida, melhorJogada.get());
        }

        if (partida.podeComprar()) {
            ResultadoJogada resultadoCompra = partida.comprarPeca();

            if (resultadoCompra == ResultadoJogada.COMPRA_REALIZADA) {
                melhorJogada = escolherMelhorJogada(partida, bot, pecaRevelada);

                if (melhorJogada.isPresent()) {
                    return executarJogada(partida, melhorJogada.get());
                }

            } else if (resultadoCompra != ResultadoJogada.COMPROU_JA_REALIZADA && resultadoCompra != ResultadoJogada.BARALHO_VAZIO) {
                return resultadoCompra;
            }
        }
        if (partida.rodadaTravada()) {
            return ResultadoJogada.PARTIDA_ENCERRADA;
        }
        return partida.passarVez();
    }

    private ResultadoJogada executarJogada(Partida partida, JogadaBot jogada) {
        return partida.jogar(jogada.peca(), jogada.ladoMesa());
    }


}
