package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.dto.*;

import br.com.dominando.modos.solo.service.PartidaSoloService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PartidaSoloServiceTest {

    private PartidaSoloService service;

    @BeforeEach
    void setUp() {
        service = new PartidaSoloService("Vitor");
    }

    @Test
    void deveCriarCompeticaoNaoIniciada() {

        EstadoPartidaSolo estado =
                service.consultarEstado();

        assertEquals(
                FasePartida.NAO_INICIADA,
                estado.fase()
        );

        assertFalse(service.isVezDoJogador());

        assertFalse(estado.botPensando());
    }

    @Test
    void deveIniciarCompeticao() {

        service.iniciar();

        EstadoPartidaSolo estado =
                service.consultarEstado();

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                estado.fase()
        );

        assertEquals(1, estado.numeroRodada());

        assertEquals(7, estado.minhaMao().size());

        assertEquals(
                7,
                estado.bot().quantidadePecas()
        );

        assertEquals(14, estado.pecasBaralho());
    }

    @Test
    void naoDeveIniciarCompeticaoDuasVezes() {

        service.iniciar();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        assertThrows(
                IllegalStateException.class,
                service::iniciar
        );

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void naoDeveJogarAntesDeIniciar() {

        assertThrows(
                IllegalStateException.class,
                () -> service.jogarPeca(
                        0,
                        LadoMesa.DIREITA
                )
        );
    }

    @Test
    void naoDeveComprarAntesDeIniciar() {

        assertThrows(
                IllegalStateException.class,
                service::comprarPeca
        );
    }

    @Test
    void naoDevePassarAntesDeIniciar() {

        assertThrows(
                IllegalStateException.class,
                service::passarVez
        );
    }

    @Test
    void deveRejeitarIndiceNegativo() throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        assertEquals(
                ResultadoJogada.NAO_POSSUI_PECA,
                service.jogarPeca(
                        -1,
                        LadoMesa.DIREITA
                )
        );

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void deveRejeitarIndiceForaDaMao() throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        int indiceInvalido =
                estadoAntes.minhaMao().size();

        assertEquals(
                ResultadoJogada.NAO_POSSUI_PECA,
                service.jogarPeca(
                        indiceInvalido,
                        LadoMesa.DIREITA
                )
        );

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void deveRejeitarLadoNulo() throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.jogarPeca(0, null)
        );

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void devePermitirJogadaValidaDoHumano()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        ResultadoJogada resultado =
                executarJogadaValida();

        EstadoPartidaSolo estadoDepois =
                service.consultarEstado();

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                estadoAntes.minhaMao().size() - 1,
                estadoDepois.minhaMao().size()
        );

        assertEquals(
                estadoAntes.pecasMesa().size() + 1,
                estadoDepois.pecasMesa().size()
        );

        assertEquals(
                estadoAntes.jogador().gatos(),
                estadoDepois.jogador().gatos()
        );

        assertTrue(estadoDepois.vezDoBot());

        assertTrue(estadoDepois.botPensando());

        assertFalse(service.isVezDoJogador());
    }

    @Test
    void naoDevePermitirAcoesDuranteTurnoDoBot()
            throws InterruptedException {

        iniciarComBotNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        assertThrows(
                IllegalStateException.class,
                () -> service.jogarPeca(
                        0,
                        LadoMesa.DIREITA
                )
        );

        assertThrows(
                IllegalStateException.class,
                service::comprarPeca
        );

        assertThrows(
                IllegalStateException.class,
                service::passarVez
        );

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void deveAguardarAntesDeExecutarBot()
            throws InterruptedException {

        iniciarComBotNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        assertTrue(estadoAntes.botPensando());

        service.atualizar();

        EstadoPartidaSolo estadoDepois =
                service.consultarEstado();

        assertEquals(
                estadoAntes,
                estadoDepois
        );

        assertTrue(estadoDepois.vezDoBot());

        assertTrue(estadoDepois.botPensando());
    }

    @Test
    void deveExecutarBotAposTempoDeEspera()
            throws InterruptedException {

        iniciarComBotNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        aguardarTurnoHumano();

        EstadoPartidaSolo estadoDepois =
                service.consultarEstado();

        assertTrue(estadoDepois.minhaVez());

        assertFalse(estadoDepois.vezDoBot());

        assertFalse(estadoDepois.botPensando());

        assertEquals(
                estadoAntes.jogador().quantidadePecas(),
                estadoDepois.jogador().quantidadePecas()
        );

        assertEquals(
                estadoAntes.bot().gatos(),
                estadoDepois.bot().gatos()
        );

        boolean jogou =
                estadoDepois.pecasMesa().size()
                        > estadoAntes.pecasMesa().size();

        boolean comprou =
                estadoDepois.pecasBaralho()
                        < estadoAntes.pecasBaralho();

        assertTrue(
                jogou || comprou,
                "O bot deveria jogar ou comprar."
        );
    }

    @Test
    void naoDeveExecutarBotAoConsultarEstado()
            throws InterruptedException {

        iniciarComBotNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        Thread.sleep(1600);

        EstadoPartidaSolo estadoDepois =
                service.consultarEstado();

        assertEquals(
                estadoAntes,
                estadoDepois
        );

        assertTrue(estadoDepois.vezDoBot());

        assertTrue(estadoDepois.botPensando());
    }

    @Test
    void naoDeveAlterarEstadoAoAtualizarDuranteTurnoHumano()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        for (int i = 0; i < 100; i++) {
            service.atualizar();
        }

        assertEquals(
                estadoAntes,
                service.consultarEstado()
        );
    }

    @Test
    void naoDeveComprarPetiscoForaDaLoja() {

        service.iniciar();

        EstadoPartidaSolo estadoAntes =
                service.consultarEstado();

        ResultadoPetiscosLoja resultado =
                service.comprarPetisco(
                        TipoPetiscos.COXINHA
                );

        assertEquals(
                ResultadoPetiscosLoja.LOJA_FECHADA,
                resultado
        );

        EstadoPartidaSolo estadoDepois =
                service.consultarEstado();

        assertNull(estadoDepois.meuPetisco());

        assertEquals(
                estadoAntes.jogador().pontosPetiscos(),
                estadoDepois.jogador().pontosPetiscos()
        );
    }

    @Test
    void naoDeveUtilizarPetiscoSemInventario()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        UsoPetisco resultado =
                service.utilizarPetisco(
                        TipoPetiscos.OVO_COLORIDO,
                        null
                );

        assertFalse(resultado.sucesso());

        assertNull(
                service.consultarEstado().meuPetisco()
        );
    }

    @Test
    void deveManterCompeticoesIndependentes() {

        PartidaSoloService outroService =
                new PartidaSoloService("Outro jogador");

        service.iniciar();

        assertEquals(
                FasePartida.EM_ANDAMENTO,
                service.consultarEstado().fase()
        );

        assertEquals(
                FasePartida.NAO_INICIADA,
                outroService.consultarEstado().fase()
        );

        assertEquals(
                "Outro jogador",
                outroService.consultarEstado()
                        .jogador().nome()
        );

        assertTrue(
                outroService.consultarEstado()
                        .minhaMao().isEmpty()
        );
    }

    // =========================
    // METODOS AUXILIARES
    // =========================

    private void iniciarComHumanoNaVez()
            throws InterruptedException {

        service.iniciar();

        if (!service.isVezDoJogador()) {
            aguardarTurnoHumano();
        }

        assertTrue(service.isVezDoJogador());
    }

    private void iniciarComBotNaVez()
            throws InterruptedException {

        iniciarComHumanoNaVez();

        executarJogadaValida();

        assertTrue(
                service.consultarEstado().vezDoBot()
        );
    }

    private void aguardarTurnoHumano()
            throws InterruptedException {

        long inicio = System.nanoTime();

        long limite =
                TimeUnit.SECONDS.toNanos(5);

        while (!service.isVezDoJogador()) {

            if (System.nanoTime() - inicio >= limite) {

                fail(
                        "O bot não concluiu o turno "
                                + "dentro do tempo esperado."
                );
            }

            service.atualizar();

            Thread.sleep(20);
        }
    }

    private ResultadoJogada executarJogadaValida() {

        EstadoPartidaSolo estado =
                service.consultarEstado();

        if (estado.pecasMesa().isEmpty()) {

            EstadoPecaSolo peca =
                    estado.minhaMao()
                            .stream()
                            .filter(p ->
                                    p.ladoA() == p.ladoB()
                            )
                            .max(
                                    Comparator.comparingInt(
                                            EstadoPecaSolo::ladoA
                                    )
                            )
                            .orElseGet(() ->
                                    estado.minhaMao()
                                            .stream()
                                            .max(
                                                    Comparator.comparingInt(
                                                            p -> p.ladoA()
                                                                    + p.ladoB()
                                                    )
                                            )
                                            .orElseThrow()
                            );

            int indice =
                    estado.minhaMao().indexOf(peca);

            return service.jogarPeca(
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

                return service.jogarPeca(
                        i,
                        LadoMesa.ESQUERDA
                );
            }

            if (peca.ladoA() == direita
                    || peca.ladoB() == direita) {

                return service.jogarPeca(
                        i,
                        LadoMesa.DIREITA
                );
            }
        }

        throw new AssertionError(
                "Não foi encontrada uma jogada válida."
        );
    }
}