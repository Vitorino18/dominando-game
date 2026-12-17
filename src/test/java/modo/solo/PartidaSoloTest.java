package modo.solo;

import br.com.dominando.model.*;

import br.com.dominando.modos.solo.model.PartidaSolo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PartidaSoloTest {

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
    void deveCriarCompeticaoComDoisJogadores() {

        assertEquals(2, geral.getJogadores().size());

        assertEquals("Vitor", humano.getNome());

        assertEquals("Bot", bot.getNome());

        assertNotSame(humano, bot);

        assertSame(humano, geral.getJogadores().get(0));

        assertSame(bot, geral.getJogadores().get(1));
    }

    @Test
    void deveRejeitarNomeNulo() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSolo(null)
        );
    }

    @Test
    void deveRejeitarNomeVazio() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSolo("")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSolo("   ")
        );
    }

    @Test
    void deveCriarCompeticaoNaoIniciada() {

        assertEquals(
                FasePartida.NAO_INICIADA,
                geral.getFase()
        );

        assertFalse(solo.isVezDoBot());

        assertFalse(geral.competicaoEncerrada());
    }

    @Test
    void deveIniciarCompeticao() {

        solo.iniciar();

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                geral.getFase()
        );

        assertEquals(1, geral.getNumeroRodada());

        assertNotNull(geral.getPartidaAtual());

        assertEquals(7, humano.quantidadePecas());

        assertEquals(7, bot.quantidadePecas());

        assertEquals(
                14,
                geral.getPartidaAtual()
                        .getBaralho()
                        .quantidadePecas()
        );
    }

    @Test
    void deveIdentificarCorretamenteVezDoBot() {

        solo.iniciar();

        Partida partida = geral.getPartidaAtual();

        assertEquals(
                partida.getJogadorVez() == bot,
                solo.isVezDoBot()
        );
    }

    @Test
    void naoDeveExecutarBotAntesDeIniciar() {

        assertThrows(
                IllegalStateException.class,
                solo::executarTurnoBot
        );
    }

    @Test
    void deveExecutarPrimeiraJogadaDoBot() {

        iniciarComBotNaVez();

        Partida partida = geral.getPartidaAtual();

        int quantidadeAntes = bot.quantidadePecas();

        int mesaAntes =
                partida.getMesa().quantidadePecasMesa();

        ResultadoJogada resultado =
                solo.executarTurnoBot();

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                quantidadeAntes - 1,
                bot.quantidadePecas()
        );

        assertEquals(
                mesaAntes + 1,
                partida.getMesa().quantidadePecasMesa()
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );

        assertFalse(solo.isVezDoBot());

        assertEquals(0, bot.getErros());
    }

    @Test
    void naoDeveExecutarBotDuranteTurnoHumano() {

        iniciarComHumanoNaVez();

        assertFalse(solo.isVezDoBot());

        int quantidadeAntes = bot.quantidadePecas();

        assertThrows(
                IllegalStateException.class,
                solo::executarTurnoBot
        );

        assertEquals(
                quantidadeAntes,
                bot.quantidadePecas()
        );
    }

    @Test
    void deveRegistrarVitoriaDoHumano() {

        solo.iniciar();

        humano.limparMao();

        solo.atualizarCompeticao();

        assertEquals(1, humano.getVitorias());

        assertEquals(2, humano.getPontosPetiscos());

        assertEquals(0, bot.getVitorias());

        assertEquals(2, geral.getNumeroRodada());

        assertSame(
                humano,
                geral.getPartidaAtual().getJogadorVez()
        );

        assertEquals(7, humano.quantidadePecas());

        assertEquals(7, bot.quantidadePecas());
    }

    @Test
    void deveRegistrarVitoriaDoBot() {

        solo.iniciar();

        bot.limparMao();

        solo.atualizarCompeticao();

        assertEquals(1, bot.getVitorias());

        assertEquals(2, bot.getPontosPetiscos());

        assertEquals(0, humano.getVitorias());

        assertEquals(2, geral.getNumeroRodada());

        assertTrue(solo.isVezDoBot());
    }

    @Test
    void deveAbrirLojaDepoisDeDuasRodadas() {

        solo.iniciar();

        for (int i = 0; i < 2; i++) {

            humano.limparMao();

            solo.atualizarCompeticao();
        }

        assertEquals(
                FasePartida.LOJA_PETISCOS,
                geral.getFase()
        );

        assertTrue(geral.isLojaAberta());

        assertFalse(solo.isVezDoBot());

        assertEquals(2, humano.getVitorias());

        assertEquals(4, humano.getPontosPetiscos());
    }

    @Test
    void deveComprarPetiscoAutomaticamenteNaLoja() {

        solo.iniciar();

        for (int i = 0; i < 2; i++) {

            bot.limparMao();

            solo.atualizarCompeticao();
        }

        assertTrue(geral.isLojaAberta());

        assertEquals(4, bot.getPontosPetiscos());

        solo.atualizarCompeticao();

        assertEquals(
                TipoPetiscos.COXINHA,
                bot.getInventarioPetiscos()
                        .getPetiscoAtual()
        );

        assertEquals(0, bot.getPontosPetiscos());
    }

    @Test
    void naoDeveExecutarBotDuranteLoja() {

        solo.iniciar();

        for (int i = 0; i < 2; i++) {

            humano.limparMao();

            solo.atualizarCompeticao();
        }

        assertFalse(solo.isVezDoBot());

        assertThrows(
                IllegalStateException.class,
                solo::executarTurnoBot
        );
    }

    @Test
    void naoDeveExecutarBotDurantePausa() {

        iniciarComBotNaVez();

        geral.pausarCompeticao();

        assertTrue(geral.isPausada());

        assertFalse(solo.isVezDoBot());

        assertThrows(
                IllegalStateException.class,
                solo::executarTurnoBot
        );

        geral.retomarCompeticao();

        assertTrue(solo.isVezDoBot());
    }

    @Test
    void naoDeveAlterarCompeticaoAntesDeIniciar() {

        solo.atualizarCompeticao();

        solo.atualizarCompeticao();

        assertEquals(
                FasePartida.NAO_INICIADA,
                geral.getFase()
        );

        assertEquals(0, humano.getVitorias());

        assertEquals(0, bot.getVitorias());
    }

    // =========================
    // METODOS AUXILIARES
    // =========================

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
}