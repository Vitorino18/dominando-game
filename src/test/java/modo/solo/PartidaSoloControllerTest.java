package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.controller.PartidaSoloController;
import br.com.dominando.modos.solo.dto.EstadoPartidaSolo;
import br.com.dominando.modos.solo.dto.EstadoPecaSolo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PartidaSoloControllerTest {

    private PartidaSoloController controller;

    @BeforeEach
    void setUp() {

        controller = new PartidaSoloController("Vitor");
    }

    @Test
    void deveCriarControllerComNomeDoJogador() {

        EstadoPartidaSolo estado =
                controller.consultarEstado();

        assertEquals("Vitor", estado.jogador().nome());

        assertEquals("Bot", estado.bot().nome());

        assertEquals(
                FasePartida.NAO_INICIADA,
                estado.fase()
        );
    }

    @Test
    void deveRejeitarNomeInvalido() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSoloController(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSoloController("")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new PartidaSoloController("   ")
        );
    }

    @Test
    void deveIniciarCompeticao() {

        controller.iniciar();

        EstadoPartidaSolo estado =
                controller.consultarEstado();

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                estado.fase()
        );

        assertEquals(1, estado.numeroRodada());

        assertEquals(7, estado.minhaMao().size());

        assertEquals(7, estado.bot().quantidadePecas());

        assertEquals(14, estado.pecasBaralho());
    }

    @Test
    void naoDeveIniciarCompeticaoDuasVezes() {

        controller.iniciar();

        assertThrows(
                IllegalStateException.class,
                controller::iniciar
        );
    }

    @Test
    void deveConsultarEstadoSemAlterarCompeticao() {

        controller.iniciar();

        EstadoPartidaSolo estadoAntes =
                controller.consultarEstado();

        for (int i = 0; i < 100; i++) {

            assertEquals(
                    estadoAntes,
                    controller.consultarEstado()
            );
        }
    }

    @Test
    void deveInformarCorretamenteTurnoDoJogador() {

        controller.iniciar();

        EstadoPartidaSolo estado =
                controller.consultarEstado();

        assertEquals(
                estado.minhaVez(),
                controller.isVezDoJogador()
        );

        assertNotEquals(
                estado.minhaVez(),
                estado.vezDoBot()
        );
    }

    @Test
    void naoDevePermitirAcoesAntesDeIniciar() {

        assertThrows(
                IllegalStateException.class,
                () -> controller.jogarPeca(
                        0,
                        LadoMesa.DIREITA
                )
        );

        assertThrows(
                IllegalStateException.class,
                controller::comprarPeca
        );

        assertThrows(
                IllegalStateException.class,
                controller::passarVez
        );
    }

    @Test
    void deveEncaminharJogadaDoHumano()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo antes =
                controller.consultarEstado();

        ResultadoJogada resultado =
                executarAcaoHumana();

        EstadoPartidaSolo depois =
                controller.consultarEstado();

        if (resultado == ResultadoJogada.JOGADA_VALIDA) {

            assertEquals(
                    antes.minhaMao().size() - 1,
                    depois.minhaMao().size()
            );

            assertEquals(
                    antes.pecasMesa().size() + 1,
                    depois.pecasMesa().size()
            );

            assertTrue(depois.vezDoBot());

        } else {

            assertEquals(
                    ResultadoJogada.COMPRA_REALIZADA,
                    resultado
            );

            assertEquals(
                    antes.minhaMao().size() + 1,
                    depois.minhaMao().size()
            );

            assertEquals(
                    antes.pecasBaralho() - 1,
                    depois.pecasBaralho()
            );

            assertTrue(depois.minhaVez());
        }

        assertEquals(
                antes.jogador().gatos(),
                depois.jogador().gatos()
        );
    }

    @Test
    void deveAtualizarTurnoAutomaticoDoBot()
            throws InterruptedException {

        controller.iniciar();

        if (controller.isVezDoJogador()) {

            ResultadoJogada resultado =
                    executarAcaoHumana();

            assertEquals(
                    ResultadoJogada.JOGADA_VALIDA,
                    resultado
            );
        }

        EstadoPartidaSolo antes =
                controller.consultarEstado();

        assertTrue(antes.vezDoBot());

        assertTrue(antes.botPensando());

        aguardarTurnoHumano();

        EstadoPartidaSolo depois =
                controller.consultarEstado();

        assertTrue(depois.minhaVez());

        assertFalse(depois.vezDoBot());

        assertFalse(depois.botPensando());

        assertEquals(
                antes.bot().gatos(),
                depois.bot().gatos()
        );
    }

    @Test
    void deveRejeitarCompraDePetiscoForaDaLoja() {

        controller.iniciar();

        assertEquals(
                ResultadoPetiscosLoja.LOJA_FECHADA,
                controller.comprarPetisco(
                        TipoPetiscos.COXINHA
                )
        );
    }

    @Test
    void deveRejeitarUsoDePetiscoSemInventario()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        UsoPetisco resultado =
                controller.utilizarPetisco(
                        TipoPetiscos.OVO_COLORIDO,
                        null
                );

        assertFalse(resultado.sucesso());

        assertNull(
                controller.consultarEstado().meuPetisco()
        );
    }

    @Test
    void deveProtegerListasDoEstado() {

        controller.iniciar();

        EstadoPartidaSolo estado =
                controller.consultarEstado();

        assertThrows(
                UnsupportedOperationException.class,
                () -> estado.minhaMao().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> estado.pecasMesa().add(
                        new EstadoPecaSolo(6, 6)
                )
        );

        assertEquals(
                7,
                controller.consultarEstado()
                        .minhaMao().size()
        );
    }

    @Test
    void deveManterControllersIndependentes() {

        PartidaSoloController outroController =
                new PartidaSoloController("Outro");

        controller.iniciar();

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                controller.consultarEstado().fase()
        );

        assertEquals(
                FasePartida.NAO_INICIADA,
                outroController.consultarEstado().fase()
        );

        assertEquals(
                "Outro",
                outroController.consultarEstado()
                        .jogador().nome()
        );
    }

    // =========================
    // METODOS AUXILIARES
    // =========================

    private void iniciarComHumanoNaVez()
            throws InterruptedException {

        controller.iniciar();

        aguardarTurnoHumano();
    }

    private void aguardarTurnoHumano()
            throws InterruptedException {

        long inicio = System.nanoTime();

        long limite =
                TimeUnit.SECONDS.toNanos(5);

        while (!controller.isVezDoJogador()) {

            if (System.nanoTime() - inicio >= limite) {

                fail(
                        "O bot não concluiu o turno "
                                + "dentro do tempo esperado."
                );
            }

            controller.atualizar();

            Thread.sleep(20);
        }
    }

    private ResultadoJogada executarAcaoHumana() {

        EstadoPartidaSolo estado =
                controller.consultarEstado();

        if (estado.pecasMesa().isEmpty()) {

            int indiceMaiorBucha = -1;
            int maiorBucha = -1;

            int indiceMaiorPeca = -1;
            int maiorValor = -1;

            for (int i = 0;
                 i < estado.minhaMao().size();
                 i++) {

                EstadoPecaSolo peca =
                        estado.minhaMao().get(i);

                int valor =
                        peca.ladoA() + peca.ladoB();

                if (valor > maiorValor) {

                    maiorValor = valor;
                    indiceMaiorPeca = i;
                }

                if (peca.ladoA() == peca.ladoB()
                        && valor > maiorBucha) {

                    maiorBucha = valor;
                    indiceMaiorBucha = i;
                }
            }

            int indice = indiceMaiorBucha >= 0
                    ? indiceMaiorBucha
                    : indiceMaiorPeca;

            return controller.jogarPeca(
                    indice,
                    LadoMesa.DIREITA
            );
        }

        int esquerda =
                estado.pecasMesa()
                        .getFirst()
                        .ladoA();

        int direita =
                estado.pecasMesa()
                        .getLast()
                        .ladoB();

        for (int i = 0;
             i < estado.minhaMao().size();
             i++) {

            EstadoPecaSolo peca =
                    estado.minhaMao().get(i);

            if (peca.ladoA() == esquerda
                    || peca.ladoB() == esquerda) {

                return controller.jogarPeca(
                        i,
                        LadoMesa.ESQUERDA
                );
            }

            if (peca.ladoA() == direita
                    || peca.ladoB() == direita) {

                return controller.jogarPeca(
                        i,
                        LadoMesa.DIREITA
                );
            }
        }

        return controller.comprarPeca();
    }
}
