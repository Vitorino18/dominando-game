package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.controller.PartidaSoloController;
import br.com.dominando.modos.solo.dto.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PartidaSoloCompletaTest {

    private PartidaSoloController controller;

    @BeforeEach
    void setUp() {

        controller = new PartidaSoloController("Vitor");
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.MINUTES)
    void deveDisputarCompeticaoCompletaOffline()
            throws InterruptedException {

        controller.iniciar();

        Set<Integer> lojasVisitadas = new HashSet<>();

        int quantidadeJogadas = 0;
        int quantidadeCompras = 0;
        int quantidadePassagens = 0;
        int petiscosComprados = 0;
        int petiscosUtilizados = 0;

        boolean comprouNoTurno = false;

        while (true) {

            controller.atualizar();

            EstadoPartidaSolo estado =
                    controller.consultarEstado();

            validarEstado(estado);

            if (estado.competicaoEncerrada()) {
                break;
            }

            switch (estado.fase()) {

                case LOJA_PETISCOS -> {

                    lojasVisitadas.add(
                            estado.numeroRodada()
                    );

                    comprouNoTurno = false;

                    if (!estado.jaCompreiNestaLoja()
                            && !estado.petiscosDisponiveis()
                            .isEmpty()) {

                        TipoPetiscos tipo =
                                estado.petiscosDisponiveis()
                                        .getFirst();

                        ResultadoPetiscosLoja resultado =
                                controller.comprarPetisco(tipo);

                        if (resultado ==
                                ResultadoPetiscosLoja
                                        .COMPRA_REALIZADA) {

                            petiscosComprados++;
                        }
                    }

                    Thread.sleep(100);
                }

                case PREPARACAO_RODADA -> {

                    comprouNoTurno = false;

                    if (!estado.estouPreparado()) {

                        if (estado.meuPetisco()
                                == TipoPetiscos.TORRESMO

                                && estado.possoUtilizarPetisco()) {

                            UsoPetisco uso =
                                    controller.utilizarPetisco(
                                            TipoPetiscos.TORRESMO,
                                            null
                                    );

                            if (uso.sucesso()) {
                                petiscosUtilizados++;
                            }
                        }

                        EstadoPartidaSolo atualizado =
                                controller.consultarEstado();

                        if (atualizado.fase()
                                == FasePartida.PREPARACAO_RODADA

                                && !atualizado.estouPreparado()) {

                            controller.confirmarPreparacao();
                        }
                    }

                    Thread.sleep(100);
                }

                case EM_ANDAMENTO -> {

                    if (estado.vezDoBot()) {

                        comprouNoTurno = false;

                        Thread.sleep(20);

                        continue;
                    }

                    assertTrue(estado.minhaVez());

                    if (estado.possoUtilizarPetisco()) {

                        TipoPetiscos tipo =
                                estado.meuPetisco();

                        if (tipo == TipoPetiscos.OVO_COLORIDO
                                || tipo == TipoPetiscos.COXINHA) {

                            Integer indice =
                                    tipo == TipoPetiscos.COXINHA
                                            ? escolherPecaMaisPesada(
                                            estado
                                    )
                                            : null;

                            UsoPetisco uso =
                                    controller.utilizarPetisco(
                                            tipo,
                                            indice
                                    );

                            if (uso.sucesso()) {
                                petiscosUtilizados++;
                            }

                            estado =
                                    controller.consultarEstado();
                        }
                    }

                    JogadaHumana jogada =
                            encontrarJogadaValida(estado);

                    ResultadoJogada resultado;

                    if (jogada != null) {

                        resultado = controller.jogarPeca(
                                jogada.indice(),
                                jogada.lado()
                        );

                        assertTrue(
                                resultado ==
                                        ResultadoJogada.JOGADA_VALIDA

                                        || resultado ==
                                        ResultadoJogada.PARTIDA_ENCERRADA,

                                "Resultado inesperado: "
                                        + resultado
                        );

                        quantidadeJogadas++;

                        comprouNoTurno = false;

                    } else if (!comprouNoTurno
                            && estado.pecasBaralho() > 0) {

                        resultado =
                                controller.comprarPeca();

                        assertEquals(
                                ResultadoJogada.COMPRA_REALIZADA,
                                resultado
                        );

                        quantidadeCompras++;

                        EstadoPartidaSolo depois =
                                controller.consultarEstado();

                        comprouNoTurno =
                                depois.fase()
                                        == FasePartida.EM_ANDAMENTO

                                        && depois.numeroRodada()
                                        == estado.numeroRodada()

                                        && depois.minhaVez();

                    } else {

                        resultado =
                                controller.passarVez();

                        assertTrue(
                                resultado ==
                                        ResultadoJogada.VEZ_PASSADA

                                        || resultado ==
                                        ResultadoJogada.PARTIDA_ENCERRADA,

                                "Resultado inesperado: "
                                        + resultado
                        );

                        quantidadePassagens++;

                        comprouNoTurno = false;
                    }
                }

                case NAO_INICIADA -> fail(
                        "A competição não deveria estar "
                                + "aguardando início."
                );

                case ENCERRADA -> fail(
                        "Fase encerrada sem confirmação "
                                + "do encerramento."
                );
            }
        }

        EstadoPartidaSolo estadoFinal =
                controller.consultarEstado();

        validarEncerramento(estadoFinal);

        assertTrue(quantidadeJogadas > 0);

        assertFalse(lojasVisitadas.isEmpty());

        System.out.println(
                "\n========== COMPETICAO SOLO =========="
        );

        System.out.println(
                "Campeão: " + estadoFinal.campeao()
        );

        System.out.println(
                "Vitórias humano: "
                        + estadoFinal.jogador().vitorias()
        );

        System.out.println(
                "Vitórias bot: "
                        + estadoFinal.bot().vitorias()
        );

        System.out.println(
                "Jogadas humanas: " + quantidadeJogadas
        );

        System.out.println(
                "Compras de peças: " + quantidadeCompras
        );

        System.out.println(
                "Passagens de vez: " + quantidadePassagens
        );

        System.out.println(
                "Lojas visitadas: " + lojasVisitadas.size()
        );

        System.out.println(
                "Petiscos comprados: " + petiscosComprados
        );

        System.out.println(
                "Petiscos utilizados: " + petiscosUtilizados
        );

        System.out.println(
                "Gatos humano: "
                        + estadoFinal.jogador().gatos()
        );

        System.out.println(
                "Gatos bot: "
                        + estadoFinal.bot().gatos()
        );

        System.out.println(
                "====================================="
        );

        validarBloqueioAposEncerramento(estadoFinal);
    }

    // =========================
    // VALIDACOES
    // =========================

    private void validarEstado(
            EstadoPartidaSolo estado
    ) {

        assertNotNull(estado);

        assertTrue(
                estado.jogador().vitorias() <= 5
        );

        assertTrue(
                estado.bot().vitorias() <= 5
        );

        assertTrue(
                estado.jogador().pontosPetiscos() >= 0
        );

        assertTrue(
                estado.bot().pontosPetiscos() >= 0
        );

        assertEquals(0, estado.bot().gatos());

        assertEquals(0, estado.jogador().gatos());

        if (estado.fase() == FasePartida.EM_ANDAMENTO
                || estado.fase()
                == FasePartida.PREPARACAO_RODADA) {

            assertEquals(
                    estado.jogador().quantidadePecas(),
                    estado.minhaMao().size()
            );

            int totalPecas =
                    estado.jogador().quantidadePecas()
                            + estado.bot().quantidadePecas()
                            + estado.pecasMesa().size()
                            + estado.pecasBaralho();

            assertEquals(
                    28,
                    totalPecas,
                    "Houve perda ou duplicação de peças."
            );

            validarPecasVisiveis(estado);

            validarEncaixesDaMesa(estado);
        }

        if (estado.fase() == FasePartida.EM_ANDAMENTO) {

            assertNotEquals(
                    estado.minhaVez(),
                    estado.vezDoBot()
            );
        }

        if (estado.fase() == FasePartida.LOJA_PETISCOS
                || estado.fase()
                == FasePartida.PREPARACAO_RODADA) {

            assertFalse(estado.minhaVez());

            assertFalse(estado.vezDoBot());

            assertFalse(estado.botPensando());
        }
    }

    private void validarPecasVisiveis(
            EstadoPartidaSolo estado
    ) {

        Set<String> pecas = new HashSet<>();

        for (EstadoPecaSolo peca : estado.minhaMao()) {

            assertTrue(
                    pecas.add(identificarPeca(peca)),
                    "Peça duplicada na mão."
            );
        }

        for (EstadoPecaSolo peca : estado.pecasMesa()) {

            assertTrue(
                    pecas.add(identificarPeca(peca)),
                    "Peça duplicada entre mão e mesa."
            );
        }
    }

    private String identificarPeca(
            EstadoPecaSolo peca
    ) {

        assertTrue(
                peca.ladoA() >= 0 && peca.ladoA() <= 6
        );

        assertTrue(
                peca.ladoB() >= 0 && peca.ladoB() <= 6
        );

        int menor = Math.min(
                peca.ladoA(),
                peca.ladoB()
        );

        int maior = Math.max(
                peca.ladoA(),
                peca.ladoB()
        );

        return menor + ":" + maior;
    }

    private void validarEncaixesDaMesa(
            EstadoPartidaSolo estado
    ) {

        for (int i = 1;
             i < estado.pecasMesa().size();
             i++) {

            EstadoPecaSolo anterior =
                    estado.pecasMesa().get(i - 1);

            EstadoPecaSolo atual =
                    estado.pecasMesa().get(i);

            assertEquals(
                    anterior.ladoB(),
                    atual.ladoA(),
                    "Encaixe inválido na mesa."
            );
        }
    }

    private void validarEncerramento(
            EstadoPartidaSolo estado
    ) {

        assertTrue(estado.competicaoEncerrada());

        assertEquals(
                FasePartida.ENCERRADA,
                estado.fase()
        );

        assertEquals(
                MotivoEncerramento.VITORIA_NORMAL,
                estado.motivoEncerramento()
        );

        assertNotNull(estado.campeao());

        assertFalse(estado.minhaVez());

        assertFalse(estado.vezDoBot());

        assertFalse(estado.botPensando());

        assertFalse(estado.possoUtilizarPetisco());

        assertTrue(
                estado.petiscosDisponiveis().isEmpty()
        );

        int vitoriasHumano =
                estado.jogador().vitorias();

        int vitoriasBot =
                estado.bot().vitorias();

        assertEquals(
                5,
                Math.max(vitoriasHumano, vitoriasBot)
        );

        assertTrue(
                Math.min(vitoriasHumano, vitoriasBot) < 5
        );

        String campeaoEsperado =
                vitoriasHumano == 5
                        ? estado.jogador().nome()
                        : estado.bot().nome();

        assertEquals(
                campeaoEsperado,
                estado.campeao()
        );

        int totalVitorias =
                vitoriasHumano + vitoriasBot;

        assertTrue(
                totalVitorias >= 5
                        && totalVitorias <= 9
        );
    }

    private void validarBloqueioAposEncerramento(
            EstadoPartidaSolo estadoFinal
    ) {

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

        assertThrows(
                IllegalStateException.class,
                controller::iniciar
        );

        assertNotEquals(
                ResultadoPetiscosLoja.COMPRA_REALIZADA,
                controller.comprarPetisco(
                        TipoPetiscos.COXINHA
                )
        );

        assertFalse(
                controller.utilizarPetisco(
                        TipoPetiscos.OVO_COLORIDO,
                        null
                ).sucesso()
        );

        for (int i = 0; i < 100; i++) {
            controller.atualizar();
        }

        assertEquals(
                estadoFinal,
                controller.consultarEstado()
        );
    }

    // =========================
    // ESTRATEGIA DO HUMANO
    // =========================

    private JogadaHumana encontrarJogadaValida(
            EstadoPartidaSolo estado
    ) {

        if (estado.minhaMao().isEmpty()) {
            return null;
        }

        if (estado.pecasMesa().isEmpty()) {

            if (estado.numeroRodada() != 1) {

                return new JogadaHumana(
                        escolherPecaMaisPesada(estado),
                        LadoMesa.DIREITA
                );
            }

            int indiceBucha = -1;
            int maiorBucha = -1;

            for (int i = 0;
                 i < estado.minhaMao().size();
                 i++) {

                EstadoPecaSolo peca =
                        estado.minhaMao().get(i);

                if (peca.ladoA() == peca.ladoB()
                        && peca.ladoA() > maiorBucha) {

                    maiorBucha = peca.ladoA();

                    indiceBucha = i;
                }
            }

            int indice = indiceBucha >= 0
                    ? indiceBucha
                    : escolherPecaMaisPesada(estado);

            return new JogadaHumana(
                    indice,
                    LadoMesa.DIREITA
            );
        }

        int esquerda =
                estado.pecasMesa().getFirst().ladoA();

        int direita =
                estado.pecasMesa().getLast().ladoB();

        JogadaHumana melhorJogada = null;

        int maiorValor = -1;

        for (int i = 0;
             i < estado.minhaMao().size();
             i++) {

            EstadoPecaSolo peca =
                    estado.minhaMao().get(i);

            int valor =
                    peca.ladoA() + peca.ladoB();

            if (valor <= maiorValor) {
                continue;
            }

            if (peca.ladoA() == esquerda
                    || peca.ladoB() == esquerda) {

                melhorJogada = new JogadaHumana(
                        i,
                        LadoMesa.ESQUERDA
                );

                maiorValor = valor;

            } else if (peca.ladoA() == direita
                    || peca.ladoB() == direita) {

                melhorJogada = new JogadaHumana(
                        i,
                        LadoMesa.DIREITA
                );

                maiorValor = valor;
            }
        }

        return melhorJogada;
    }

    private int escolherPecaMaisPesada(
            EstadoPartidaSolo estado
    ) {

        int indice = -1;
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

                indice = i;
            }
        }

        return indice;
    }

    private record JogadaHumana(
            int indice,
            LadoMesa lado
    ) {
    }
}