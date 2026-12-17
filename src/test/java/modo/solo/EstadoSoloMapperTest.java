package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.dto.*;
import br.com.dominando.modos.solo.mapper.EstadoSoloMapper;
import br.com.dominando.modos.solo.model.PartidaSolo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EstadoSoloMapperTest {

    private PartidaSolo solo;
    private PartidaGeral geral;
    private Jogador humano;
    private Jogador bot;

    @BeforeEach
    void setUp() {

        solo = new PartidaSolo("Vitor");

        geral = solo.getPartidaGeral();

        humano = solo.getJogadorHumano();

        bot = solo.getBot();
    }

    @Test
    void deveConverterEstadoAntesDeIniciar() {

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                FasePartida.NAO_INICIADA,
                estado.fase()
        );

        assertEquals("Vitor", estado.jogador().nome());

        assertEquals("Bot", estado.bot().nome());

        assertTrue(estado.minhaMao().isEmpty());

        assertTrue(estado.pecasMesa().isEmpty());

        assertEquals(0, estado.pecasBaralho());

        assertNull(estado.jogadorDaVez());

        assertFalse(estado.minhaVez());

        assertFalse(estado.vezDoBot());

        assertFalse(estado.botPensando());

        assertFalse(estado.competicaoEncerrada());
    }

    @Test
    void deveConverterEstadoAposIniciar() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(1, estado.numeroRodada());

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                estado.fase()
        );

        assertEquals(7, estado.minhaMao().size());

        assertEquals(
                7,
                estado.jogador().quantidadePecas()
        );

        assertEquals(
                7,
                estado.bot().quantidadePecas()
        );

        assertEquals(14, estado.pecasBaralho());

        assertTrue(estado.pecasMesa().isEmpty());

        assertNotNull(estado.jogadorDaVez());
    }

    @Test
    void deveIdentificarJogadorHumanoEBot() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        assertFalse(estado.jogador().bot());

        assertTrue(estado.bot().bot());

        assertEquals(
                humano.getNome(),
                estado.jogador().nome()
        );

        assertEquals(
                bot.getNome(),
                estado.bot().nome()
        );
    }

    @Test
    void deveConverterApenasMaoDoHumano() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        List<EstadoPecaSolo> maoEsperada =
                humano.getMao()
                        .stream()
                        .map(peca -> new EstadoPecaSolo(
                                peca.getLadoA(),
                                peca.getLadoB()
                        ))
                        .toList();

        assertEquals(
                maoEsperada,
                estado.minhaMao()
        );

        for (Peca pecaBot : bot.getMao()) {

            assertFalse(
                    estado.minhaMao()
                            .stream()
                            .anyMatch(peca ->
                                    corresponde(
                                            peca,
                                            pecaBot
                                    )
                            )
            );
        }

        assertEquals(
                bot.quantidadePecas(),
                estado.bot().quantidadePecas()
        );
    }

    @Test
    void deveConverterPecasDaMesa() {

        solo.iniciar();

        Partida partida = geral.getPartidaAtual();

        partida.getMesa()
                .getListaInterna()
                .add(new Peca(2, 5));

        partida.getMesa()
                .getListaInterna()
                .add(new Peca(5, 6));

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                List.of(
                        new EstadoPecaSolo(2, 5),
                        new EstadoPecaSolo(5, 6)
                ),
                estado.pecasMesa()
        );
    }

    @Test
    void deveIdentificarTurnoCorretamente() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        Jogador jogadorDaVez =
                geral.getPartidaAtual()
                        .getJogadorVez();

        assertEquals(
                jogadorDaVez.getNome(),
                estado.jogadorDaVez()
        );

        assertEquals(
                jogadorDaVez == humano,
                estado.minhaVez()
        );

        assertEquals(
                jogadorDaVez == bot,
                estado.vezDoBot()
        );

        assertNotEquals(
                estado.minhaVez(),
                estado.vezDoBot()
        );
    }

    @Test
    void deveInformarQuandoBotEstiverPensando() {

        iniciarComBotNaVez();

        EstadoPartidaSolo estado = EstadoSoloMapper.converterEstado(solo, true);

        assertTrue(estado.vezDoBot());

        assertTrue(estado.botPensando());

        assertFalse(estado.minhaVez());
    }

    @Test
    void naoDeveInformarBotPensandoDuranteTurnoHumano() {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estado =
                EstadoSoloMapper.converterEstado(
                        solo, true
                );

        assertTrue(estado.minhaVez());

        assertFalse(estado.vezDoBot());

        assertFalse(estado.botPensando());
    }

    @Test
    void deveConverterPontuacaoEVitorias() {

        solo.iniciar();

        humano.limparMao();

        solo.atualizarCompeticao();

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                humano.getPontuacao(),
                estado.jogador().pontuacao()
        );

        assertEquals(
                1,
                estado.jogador().vitorias()
        );

        assertEquals(
                2,
                estado.jogador().pontosPetiscos()
        );

        assertEquals(
                0,
                estado.bot().vitorias()
        );

        assertEquals(
                0,
                estado.bot().pontosPetiscos()
        );
    }

    @Test
    void deveConverterEstadoDaLoja() {

        abrirLoja();

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                FasePartida.LOJA_PETISCOS,
                estado.fase()
        );

        assertTrue(
                estado.tempoLojaRestanteSegundos() > 0
        );

        assertTrue(
                estado.tempoLojaRestanteSegundos() <= 30
        );

        assertEquals(
                0,
                estado.tempoPreparacaoRestanteSegundos()
        );

        assertFalse(estado.minhaVez());

        assertFalse(estado.vezDoBot());

        assertFalse(estado.botPensando());

        assertNull(estado.jogadorDaVez());

        assertTrue(estado.minhaMao().isEmpty());

        assertTrue(estado.pecasMesa().isEmpty());
    }

    @Test
    void deveDisponibilizarPetiscosConformeSaldo() {

        abrirLoja();

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                4,
                estado.jogador().pontosPetiscos()
        );

        assertTrue(
                estado.petiscosDisponiveis()
                        .contains(TipoPetiscos.COXINHA)
        );

        assertTrue(
                estado.petiscosDisponiveis()
                        .contains(TipoPetiscos.TORRESMO)
        );

        assertTrue(
                estado.petiscosDisponiveis()
                        .contains(TipoPetiscos.OVO_COLORIDO)
        );

        assertFalse(estado.jaCompreiNestaLoja());
    }

    @Test
    void deveAtualizarEstadoAposCompraDePetisco() {

        abrirLoja();

        ResultadoPetiscosLoja resultado =
                geral.comprarPetisco(
                        humano,
                        TipoPetiscos.OVO_COLORIDO
                );

        assertEquals(
                ResultadoPetiscosLoja.COMPRA_REALIZADA,
                resultado
        );

        EstadoPartidaSolo estado = consultarEstado();

        assertEquals(
                TipoPetiscos.OVO_COLORIDO,
                estado.meuPetisco()
        );

        assertEquals(
                2,
                estado.jogador().pontosPetiscos()
        );

        assertTrue(estado.jaCompreiNestaLoja());

        assertFalse(estado.possoUtilizarPetisco());

        assertTrue(
                estado.petiscosDisponiveis().isEmpty()
        );
    }

    @Test
    void naoDeveDisponibilizarPetiscosForaDaLoja() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        assertTrue(
                estado.petiscosDisponiveis().isEmpty()
        );

        assertFalse(estado.jaCompreiNestaLoja());

        assertEquals(
                0,
                estado.tempoLojaRestanteSegundos()
        );
    }

    @Test
    void deveRetornarListasImutaveis() {

        solo.iniciar();

        EstadoPartidaSolo estado = consultarEstado();

        assertThrows(
                UnsupportedOperationException.class,
                () -> estado.minhaMao().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> estado.pecasMesa().add(
                        new EstadoPecaSolo(1, 1)
                )
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> estado.petiscosDisponiveis().add(
                        TipoPetiscos.COXINHA
                )
        );

        assertEquals(7, humano.quantidadePecas());
    }

    @Test
    void devePreservarEstadoAnteriorAposAlteracaoDaMao() {

        solo.iniciar();

        EstadoPartidaSolo estadoAnterior =
                consultarEstado();

        humano.limparMao();

        assertEquals(
                7,
                estadoAnterior.minhaMao().size()
        );

        assertEquals(
                7,
                estadoAnterior.jogador().quantidadePecas()
        );

        assertEquals(
                0,
                humano.quantidadePecas()
        );
    }

    @Test
    void devePreservarEstadoAposInversaoDePeca() {
        solo.iniciar();

        Peca peca = new Peca(2, 5);

        humano.limparMao();

        humano.adicionarPeca(peca);

        EstadoPartidaSolo estadoAnterior =
                consultarEstado();

        Peca pecaInvertida = peca.inverter();

        humano.limparMao();

        humano.adicionarPeca(pecaInvertida);

        EstadoPartidaSolo estadoAtual =
                consultarEstado();

        EstadoPecaSolo pecaAnterior =
                estadoAnterior.minhaMao().getFirst();

        EstadoPecaSolo pecaAtual =
                estadoAtual.minhaMao().getFirst();

        // Verifica se o estado anterior foi preservado.
        assertEquals(2, pecaAnterior.ladoA());
        assertEquals(5, pecaAnterior.ladoB());

        // Verifica se o novo estado possui a peça invertida.
        assertEquals(5, pecaAtual.ladoA());
        assertEquals(2, pecaAtual.ladoB());

        // Verifica a imutabilidade da peça original.
        assertEquals(2, peca.getLadoA());
        assertEquals(5, peca.getLadoB());

        assertNotSame(peca, pecaInvertida);
    }

    @Test
    void naoDeveAlterarCompeticaoDuranteConsulta() {

        iniciarComBotNaVez();

        Partida partida = geral.getPartidaAtual();

        int quantidadeBot =
                bot.quantidadePecas();

        int quantidadeHumano =
                humano.quantidadePecas();

        int quantidadeMesa =
                partida.getMesa().quantidadePecasMesa();

        int quantidadeBaralho =
                partida.getBaralho().quantidadePecas();

        for (int i = 0; i < 100; i++) {

            consultarEstado();
        }

        assertEquals(
                quantidadeBot,
                bot.quantidadePecas()
        );

        assertEquals(
                quantidadeHumano,
                humano.quantidadePecas()
        );

        assertEquals(
                quantidadeMesa,
                partida.getMesa().quantidadePecasMesa()
        );

        assertEquals(
                quantidadeBaralho,
                partida.getBaralho().quantidadePecas()
        );

        assertSame(
                bot,
                partida.getJogadorVez()
        );
    }

    @Test
    void deveBloquearIndicadoresDeTurnoDurantePausa() {

        iniciarComBotNaVez();

        geral.pausarCompeticao();

        EstadoPartidaSolo estado =
                EstadoSoloMapper.converterEstado(
                        solo, true
                );

        assertFalse(estado.minhaVez());

        assertFalse(estado.vezDoBot());

        assertFalse(estado.botPensando());

        assertFalse(estado.possoUtilizarPetisco());
    }

    // =========================
    // METODOS AUXILIARES
    // =========================

    private EstadoPartidaSolo consultarEstado() {

        return EstadoSoloMapper.converterEstado(
                solo, false
        );
    }

    private void abrirLoja() {

        solo.iniciar();

        for (int i = 0; i < 2; i++) {

            humano.limparMao();

            solo.atualizarCompeticao();
        }

        assertTrue(geral.isLojaAberta());
    }

    private void iniciarComBotNaVez() {

        solo.iniciar();

        if (!solo.isVezDoBot()) {

            bot.limparMao();

            solo.atualizarCompeticao();
        }

        assertTrue(solo.isVezDoBot());
    }

    private void iniciarComHumanoNaVez() {

        solo.iniciar();

        if (solo.isVezDoBot()) {

            humano.limparMao();

            solo.atualizarCompeticao();
        }

        assertSame(
                humano,
                geral.getPartidaAtual().getJogadorVez()
        );
    }

    private boolean corresponde(
            EstadoPecaSolo dto,
            Peca peca
    ) {

        return (dto.ladoA() == peca.getLadoA()
                && dto.ladoB() == peca.getLadoB())

                || (dto.ladoA() == peca.getLadoB()
                && dto.ladoB() == peca.getLadoA());
    }
}
