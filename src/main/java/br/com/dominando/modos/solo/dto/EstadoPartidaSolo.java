package br.com.dominando.modos.solo.dto;

import br.com.dominando.model.FasePartida;
import br.com.dominando.model.TipoPetiscos;
import br.com.dominando.model.MotivoEncerramento;

import java.util.List;

public record EstadoPartidaSolo(int numeroRodada, FasePartida fase, EstadoJogadorSolo jogador, EstadoJogadorSolo bot,
        List<EstadoPecaSolo> minhaMao,
        List<EstadoPecaSolo> pecasMesa,

        int pecasBaralho,
        String jogadorDaVez,

        boolean minhaVez,
        boolean vezDoBot,
        boolean botPensando,

        boolean competicaoEncerrada,
        String campeao,
        MotivoEncerramento motivoEncerramento,

        long tempoLojaRestanteSegundos,
        long tempoPreparacaoRestanteSegundos,

        TipoPetiscos meuPetisco,
        boolean possoUtilizarPetisco,
        boolean jaCompreiNestaLoja,
        boolean estouPreparado,

        List<TipoPetiscos> petiscosDisponiveis) {


    public EstadoPartidaSolo {
        minhaMao = List.copyOf(minhaMao);
        pecasMesa = List.copyOf(pecasMesa);
        petiscosDisponiveis = List.copyOf(petiscosDisponiveis);
    }
}