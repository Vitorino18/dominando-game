package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.bot.EstrategiaMediana;

import br.com.dominando.modos.solo.service.BotService;
import br.com.dominando.modos.solo.service.PetiscoBotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PetiscoBotServiceTest {

    private PetiscoBotService petiscoBotService;

    private PartidaGeral competicao;

    private Jogador humano;
    private Jogador bot;

    @BeforeEach
    void setUp() {

        BotService botService = new BotService(
                new EstrategiaMediana()
        );

        petiscoBotService = new PetiscoBotService(
                botService
        );

        competicao = new PartidaGeral(
                List.of("Humano", "Bot")
        );

        humano = competicao.getJogadores().get(0);
        bot = competicao.getJogadores().get(1);

        competicao.inicioCompeticao();
    }

    // =========================
    // TESTES DE COMPRA
    // =========================

    @Test
    void naoDeveComprarForaDaLoja() {

        bot.registrarVitoria();
        bot.registrarVitoria();

        int saldoAntes = bot.getPontosPetiscos();

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        assertFalse(
                bot.getInventarioPetiscos().possuiPetisco()
        );

        assertEquals(
                saldoAntes,
                bot.getPontosPetiscos()
        );
    }

    @Test
    void naoDeveComprarSemSaldo() {

        abrirPrimeiraLoja();

        assertEquals(0, bot.getPontosPetiscos());

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        assertFalse(
                bot.getInventarioPetiscos().possuiPetisco()
        );

        assertEquals(0, bot.getPontosPetiscos());
    }

    @Test
    void deveComprarOvoComDuasMoedas() {

        abrirPrimeiraLoja();

        bot.registrarVitoria();

        assertEquals(2, bot.getPontosPetiscos());

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        assertEquals(
                TipoPetiscos.OVO_COLORIDO,
                bot.getInventarioPetiscos()
                        .getPetiscoAtual()
        );

        assertEquals(0, bot.getPontosPetiscos());
    }

    @Test
    void devePriorizarCoxinhaComQuatroMoedas() {

        abrirPrimeiraLoja();

        bot.registrarVitoria();
        bot.registrarVitoria();

        assertEquals(4, bot.getPontosPetiscos());

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        assertEquals(
                TipoPetiscos.COXINHA,
                bot.getInventarioPetiscos()
                        .getPetiscoAtual()
        );

        assertEquals(0, bot.getPontosPetiscos());
    }

    @Test
    void naoDeveComprarMaisDeUmaVezNaMesmaLoja() {

        abrirPrimeiraLoja();

        for (int i = 0; i < 4; i++) {
            bot.registrarVitoria();
        }

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        int saldoAposCompra =
                bot.getPontosPetiscos();

        TipoPetiscos petiscoComprado =
                bot.getInventarioPetiscos()
                        .getPetiscoAtual();

        petiscoBotService.comprarPetisco(
                competicao, bot
        );

        assertEquals(
                saldoAposCompra,
                bot.getPontosPetiscos()
        );

        assertEquals(
                petiscoComprado,
                bot.getInventarioPetiscos()
                        .getPetiscoAtual()
        );
    }

    @Test
    void deveEscolherTorresmoQuandoCoxinhaEstiverBloqueada() {

        PartidaGeral geral = mock(PartidaGeral.class);

        LojaPetiscos loja = new LojaPetiscos();
        loja.abrir(2);
        loja.fechar();
        loja.abrir(4);

        int numeroLoja = loja.getNumeroLoja();

        when(geral.isLojaAberta())
                .thenReturn(true);

        when(geral.getLojaPetiscos())
                .thenReturn(loja);

        bot.registrarVitoria();
        bot.registrarVitoria();

        InventarioPetiscos inventario =
                bot.getInventarioPetiscos();

        inventario.registrarCompra(
                TipoPetiscos.COXINHA,
                numeroLoja - 1,
                3
        );

        inventario.expirarPetisco(3);

        when(geral.comprarPetisco(
                bot, TipoPetiscos.TORRESMO
        )).thenAnswer(invocacao -> {

            bot.gastarPontosPetiscos(
                    TipoPetiscos.TORRESMO.getCusto()
            );

            inventario.registrarCompra(
                    TipoPetiscos.TORRESMO,
                    numeroLoja,
                    5
            );

            return ResultadoPetiscosLoja.COMPRA_REALIZADA;
        });

        petiscoBotService.comprarPetisco(
                geral, bot
        );

        verify(geral, never()).comprarPetisco(
                bot, TipoPetiscos.COXINHA
        );

        verify(geral).comprarPetisco(
                bot, TipoPetiscos.TORRESMO
        );

        assertEquals(
                TipoPetiscos.TORRESMO,
                inventario.getPetiscoAtual()
        );

        assertEquals(0, bot.getPontosPetiscos());
    }

    // =========================
    // TESTES DO TORRESMO
    // =========================

    @Test
    void deveUtilizarTorresmoComMaoDesfavoravel() {

        PartidaGeral geral =
                criarCenarioPreparacao();

        definirMao(bot,
                new Peca(6, 6),
                new Peca(5, 6),
                new Peca(4, 6),
                new Peca(5, 5),
                new Peca(4, 5),
                new Peca(3, 6),
                new Peca(4, 4)
        );

        when(geral.utilizarPetisco(
                bot,
                TipoPetiscos.TORRESMO,
                null
        )).thenReturn(
                UsoPetisco.resultado(
                        ResultadoUsoPetisco.PETISCO_UTILIZADO
                )
        );

        petiscoBotService.prepararRodada(
                geral, bot
        );

        verify(geral).utilizarPetisco(
                bot,
                TipoPetiscos.TORRESMO,
                null
        );

        verify(geral, never())
                .confirmarPreparacao(bot);
    }

    @Test
    void devePreservarMaoFavoravel() {

        PartidaGeral geral =
                criarCenarioPreparacao();

        definirMao(bot,
                new Peca(0, 1),
                new Peca(1, 3),
                new Peca(2, 4),
                new Peca(3, 5),
                new Peca(0, 6),
                new Peca(2, 2),
                new Peca(1, 5)
        );

        List<Peca> maoAntes =
                List.copyOf(bot.getMao());

        petiscoBotService.prepararRodada(
                geral, bot
        );

        verify(geral, never()).utilizarPetisco(
                bot,
                TipoPetiscos.TORRESMO,
                null
        );

        verify(geral)
                .confirmarPreparacao(bot);

        assertEquals(maoAntes, bot.getMao());
    }

    @Test
    void naoDevePrepararNovamenteSeJaEstiverPreparado() {

        PartidaGeral geral =
                criarCenarioPreparacao();

        when(geral.isJogadorPreparado(bot))
                .thenReturn(true);

        petiscoBotService.prepararRodada(
                geral, bot
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        verify(geral, never())
                .confirmarPreparacao(bot);
    }

    @Test
    void naoDevePrepararComTempoExpirado() {

        PartidaGeral geral =
                criarCenarioPreparacao();

        when(geral.preparacaoExpirada())
                .thenReturn(true);

        petiscoBotService.prepararRodada(
                geral, bot
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        verify(geral, never())
                .confirmarPreparacao(bot);
    }

    // =========================
    // TESTES DA COXINHA
    // =========================

    @Test
    void deveUtilizarCoxinhaSemJogadaValida() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.COXINHA
                );

        definirMao(bot,
                new Peca(6, 6),
                new Peca(0, 0),
                new Peca(1, 1)
        );

        Partida partida = geral.getPartidaAtual();

        int quantidadeAntes =
                bot.quantidadePecas();

        int baralhoAntes =
                partida.getBaralho().quantidadePecas();

        Peca revelada =
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                );

        assertNull(revelada);

        verify(geral).utilizarPetisco(
                bot,
                TipoPetiscos.COXINHA,
                0
        );

        assertFalse(
                bot.getInventarioPetiscos().possuiPetisco()
        );

        assertFalse(
                bot.possuiPeca(new Peca(6, 6))
        );

        assertEquals(
                quantidadeAntes,
                bot.quantidadePecas()
        );

        assertEquals(
                baralhoAntes,
                partida.getBaralho().quantidadePecas()
        );

        assertSame(bot, partida.getJogadorVez());
    }

    @Test
    void deveGuardarCoxinhaQuandoPossuirJogadaValida() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.COXINHA
                );

        definirMao(bot,
                new Peca(2, 6),
                new Peca(0, 0)
        );

        petiscoBotService.utilizarPetiscoNoTurno(
                geral, bot
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        assertEquals(
                TipoPetiscos.COXINHA,
                bot.getInventarioPetiscos()
                        .getPetiscoAtual()
        );
    }

    @Test
    void naoDeveUtilizarCoxinhaComBaralhoVazio() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.COXINHA
                );

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        Baralho baralho =
                geral.getPartidaAtual().getBaralho();

        while (baralho.quantidadePecas() > 0) {
            baralho.comprarPeca();
        }

        petiscoBotService.utilizarPetiscoNoTurno(
                geral, bot
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        assertTrue(
                bot.getInventarioPetiscos().possuiPetisco()
        );
    }

    // =========================
    // TESTES DO OVO COLORIDO
    // =========================

    @Test
    void deveRevelarPecaDoAdversario() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.OVO_COLORIDO
                );

        definirMao(bot,
                new Peca(2, 6),
                new Peca(0, 0)
        );

        definirMao(humano,
                new Peca(3, 4)
        );

        Peca revelada =
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                );

        assertNotNull(revelada);

        assertEquals(
                new Peca(3, 4),
                revelada
        );

        assertNotSame(
                humano.getMao().getFirst(),
                revelada
        );

        assertFalse(
                bot.getInventarioPetiscos().possuiPetisco()
        );

        assertEquals(1, humano.quantidadePecas());
        assertEquals(2, bot.quantidadePecas());
    }

    @Test
    void deveGuardarOvoQuandoNaoPossuirJogadaValida() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.OVO_COLORIDO
                );

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        Peca revelada =
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                );

        assertNull(revelada);

        assertTrue(
                bot.getInventarioPetiscos().possuiPetisco()
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );
    }

    // =========================
    // VALIDACAO DAS FASES
    // =========================

    @Test
    void naoDeveUtilizarPetiscoDuranteLoja() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.OVO_COLORIDO
                );

        when(geral.podeRealizarJogadas())
                .thenReturn(false);

        when(geral.getFase())
                .thenReturn(FasePartida.LOJA_PETISCOS);

        assertNull(
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                )
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        assertTrue(
                bot.getInventarioPetiscos().possuiPetisco()
        );
    }

    @Test
    void naoDeveUtilizarPetiscoDuranteTurnoHumano() {

        PartidaGeral geral =
                criarCenarioTurno(
                        TipoPetiscos.OVO_COLORIDO
                );

        Partida partida = geral.getPartidaAtual();

        Peca peca = bot.getMao().getFirst();

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                partida.jogar(
                        peca, LadoMesa.ESQUERDA
                )
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );

        assertNull(
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                )
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );

        assertTrue(
                bot.getInventarioPetiscos().possuiPetisco()
        );
    }

    @Test
    void naoDeveUtilizarPetiscoSemInventario() {

        PartidaGeral geral =
                criarCenarioTurno(null);

        assertNull(
                petiscoBotService.utilizarPetiscoNoTurno(
                        geral, bot
                )
        );

        verify(geral, never()).utilizarPetisco(
                any(), any(), any()
        );
    }

    // =========================
    // METODOS AUXILIARES
    // =========================

    private void abrirPrimeiraLoja() {

        for (int i = 0; i < 2; i++) {

            humano.limparMao();

            competicao.verificarFimPartida();
        }

        assertEquals(
                FasePartida.LOJA_PETISCOS,
                competicao.getFase()
        );

        assertTrue(competicao.isLojaAberta());
    }

    private PartidaGeral criarCenarioPreparacao() {

        PartidaGeral geral =
                mock(PartidaGeral.class);

        when(geral.getFase())
                .thenReturn(
                        FasePartida.PREPARACAO_RODADA
                );

        when(geral.getNumeroRodada())
                .thenReturn(3);

        when(geral.isPausada())
                .thenReturn(false);

        when(geral.isJogadorPreparado(bot))
                .thenReturn(false);

        when(geral.preparacaoExpirada())
                .thenReturn(false);

        bot.getInventarioPetiscos()
                .registrarCompra(
                        TipoPetiscos.TORRESMO,
                        1,
                        3
                );

        return geral;
    }

    private PartidaGeral criarCenarioTurno(
            TipoPetiscos tipo
    ) {

        PartidaGeral geral =
                mock(PartidaGeral.class);

        Partida partida = new Partida(
                List.of(humano, bot),
                bot
        );

        partida.iniciarPartida();

        definirMao(bot,
                new Peca(2, 6),
                new Peca(0, 0)
        );

        definirMao(humano,
                new Peca(5, 3),
                new Peca(4, 4)
        );

        partida.getMesa()
                .getListaInterna()
                .clear();

        partida.getMesa()
                .getListaInterna()
                .add(new Peca(2, 5));

        Baralho baralho = partida.getBaralho();

        while (baralho.quantidadePecas() > 0) {
            baralho.comprarPeca();
        }

        baralho.devolverPecas(
                List.of(new Peca(2, 4))
        );

        if (tipo != null) {

            bot.getInventarioPetiscos()
                    .registrarCompra(
                            tipo,
                            1,
                            3
                    );
        }

        when(geral.getPartidaAtual())
                .thenReturn(partida);

        when(geral.getNumeroRodada())
                .thenReturn(3);

        when(geral.getFase())
                .thenReturn(FasePartida.EM_ANDAMENTO);

        when(geral.podeRealizarJogadas())
                .thenReturn(true);

        br.com.dominando.service.PetiscoService
                petiscoService =
                new br.com.dominando.service.PetiscoService();

        when(geral.utilizarPetisco(
                any(Jogador.class),
                any(TipoPetiscos.class),
                nullable(Integer.class)
        )).thenAnswer(invocacao ->

                petiscoService.utilizarPetisco(
                        partida,
                        invocacao.getArgument(0),
                        invocacao.getArgument(1),
                        3,
                        FasePartida.EM_ANDAMENTO,
                        invocacao.getArgument(2)
                )
        );

        return geral;
    }

    private void definirMao(
            Jogador jogador,
            Peca... pecas
    ) {

        jogador.limparMao();

        for (Peca peca : pecas) {
            jogador.adicionarPeca(peca);
        }
    }
}