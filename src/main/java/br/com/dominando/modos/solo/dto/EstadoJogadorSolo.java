package br.com.dominando.modos.solo.dto;

public record EstadoJogadorSolo(String nome, int quantidadePecas, int pontuacao, int vitorias,
                                int gatos, int pontosPetiscos, boolean bot, boolean preparado) {
}
