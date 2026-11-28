package server;

import br.com.dominando.grpc.*;

import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;
import java.util.concurrent.*;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(
        named = "desceuma.online",
        matches = "true"
)
@Timeout(value = 10, unit = TimeUnit.MINUTES)
public class DesceUmaPetiscosOnlineTest {

    private static final String HOST =
            "glaring-surging-saga.ngrok-free.dev";

    private static final int PORTA = 443;

    private static final String VITOR = "Vitor";
    private static final String YAGO = "Yago";

    private static final int INTERVALO_ACOES_MS = 150;

    private ManagedChannel canalVitor;
    private ManagedChannel canalYago;

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubVitor;
    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubYago;

    private String codigoSala;
    private String tokenVitor;
    private String tokenYago;

    // CONFIGURAÇÃO DOS CLIENTES //

    @BeforeEach
    void configurar() {

        canalVitor = criarCanal();
        canalYago = criarCanal();

        stubVitor = DesceUmaServiceGrpc
                .newBlockingStub(canalVitor);

        stubYago = DesceUmaServiceGrpc
                .newBlockingStub(canalYago);

        CriarSalaResponse criacao = stubDe(VITOR).criarSala(
                CriarSalaRequest.newBuilder()
                        .setNomeCriador(VITOR)
                        .build()
        );

        codigoSala = criacao.getCodigoSala();
        tokenVitor = criacao.getTokenJogador();

        EntrarSalaResponse entrada = stubDe(YAGO).entrarSala(
                EntrarSalaRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setNomeJogador(YAGO)
                        .build()
        );

        tokenYago = entrada.getTokenJogador();

        assertFalse(codigoSala.isBlank());
        assertFalse(tokenVitor.isBlank());
        assertFalse(tokenYago.isBlank());

        IniciarPartidaResponse inicio = stubDe(VITOR)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(tokenVitor)
                                .build()
                );

        assertTrue(inicio.getIniciada());

        System.out.println(
                "\n[ONLINE] Sala criada: " + codigoSala
        );
    }

    @AfterEach
    void encerrar() throws InterruptedException {

        if (canalVitor != null) {
            canalVitor.shutdownNow();
            canalVitor.awaitTermination(5, TimeUnit.SECONDS);
        }

        if (canalYago != null) {
            canalYago.shutdownNow();
            canalYago.awaitTermination(5, TimeUnit.SECONDS);
        }

        System.out.println("[ONLINE] Clientes encerrados.");
    }

    private ManagedChannel criarCanal() {

        return ManagedChannelBuilder
                .forAddress(HOST, PORTA)
                .useTransportSecurity()
                .build();
    }

    // MÉTODOS AUXILIARES DE COMUNICAÇÃO //

    private String tokenDe(String nome) {
        return nome.equals(VITOR) ? tokenVitor : tokenYago;
    }

    private String adversarioDe(String nome) {
        return nome.equals(VITOR) ? YAGO : VITOR;
    }

    private ManagedChannel canalDe(String nome) {
        return nome.equals(VITOR) ? canalVitor : canalYago;
    }

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub
    stubDe(String nome) {

        return (nome.equals(VITOR) ? stubVitor : stubYago)
                .withDeadlineAfter(10, TimeUnit.SECONDS);
    }

    private EstadoJogoRequest criarRequest(String nome) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDe(nome))
                .build();
    }

    private AcaoSimplesRequest criarAcao(String nome) {

        return AcaoSimplesRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDe(nome))
                .build();
    }

    private EstadoJogoResponse consultarEstado(String nome) {

        return stubDe(nome).consultarEstadoJogo(
                criarRequest(nome)
        );
    }

    private JogadorMensagem buscarJogador(
            EstadoJogoResponse estado,
            String nome) {

        return estado.getJogadoresList()
                .stream()
                .filter(j -> j.getNome().equals(nome))
                .findFirst()
                .orElseThrow();
    }

    private int saldo(String nome) {

        return buscarJogador(
                consultarEstado(nome), nome
        ).getPontosPetiscos();
    }

    private AcaoJogoResponse jogarPeca(
            String nome,
            int indice,
            LadoJogada lado) {

        return stubDe(nome).jogarPeca(
                JogarPecaRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setIndicePeca(indice)
                        .setLado(lado)
                        .build()
        );
    }

    private ComprarPetiscoResponse comprarPetisco(
            String nome,
            TipoPetiscoMensagem tipo) {

        return stubDe(nome).comprarPetisco(
                ComprarPetiscoRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setTipo(tipo)
                        .build()
        );
    }

    private UtilizarPetiscoResponse utilizarPetisco(
            String nome,
            TipoPetiscoMensagem tipo,
            Integer indice) {

        UtilizarPetiscoRequest.Builder request =
                UtilizarPetiscoRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setTipo(tipo);

        if (indice != null) {
            request.setIndicePeca(indice);
        }

        return stubDe(nome).utilizarPetisco(request.build());
    }

    // AUTOMAÇÃO DAS JOGADAS //

    private record Jogada(
            int indice,
            LadoJogada lado) {
    }

    private int indiceMaiorBucha(List<PecaMensagem> mao) {

        int indiceMaior = -1;
        int maiorValor = -1;

        for (int i = 0; i < mao.size(); i++) {

            PecaMensagem peca = mao.get(i);

            if (peca.getLadoA() == peca.getLadoB()
                    && peca.getLadoA() > maiorValor) {

                maiorValor = peca.getLadoA();
                indiceMaior = i;
            }
        }

        if (indiceMaior != -1) {
            return indiceMaior;
        }

        for (int i = 0; i < mao.size(); i++) {

            PecaMensagem peca = mao.get(i);

            int valor = peca.getLadoA() + peca.getLadoB();

            if (valor > maiorValor) {
                maiorValor = valor;
                indiceMaior = i;
            }
        }

        return indiceMaior;
    }

    private Jogada encontrarJogada(
            EstadoJogoResponse estado) {

        List<PecaMensagem> mao = estado.getMinhaMaoList();
        List<PecaMensagem> mesa = estado.getPecasMesaList();

        if (mao.isEmpty()) {
            return null;
        }

        if (mesa.isEmpty()) {

            return new Jogada(
                    indiceMaiorBucha(mao),
                    LadoJogada.ESQUERDA
            );
        }

        int pontaEsquerda = mesa.getFirst().getLadoA();
        int pontaDireita = mesa.getLast().getLadoB();

        for (int i = 0; i < mao.size(); i++) {

            PecaMensagem peca = mao.get(i);

            if (peca.getLadoA() == pontaEsquerda
                    || peca.getLadoB() == pontaEsquerda) {

                return new Jogada(i, LadoJogada.ESQUERDA);
            }

            if (peca.getLadoA() == pontaDireita
                    || peca.getLadoB() == pontaDireita) {

                return new Jogada(i, LadoJogada.DIREITA);
            }
        }

        return null;
    }

    private void validarResultado(
            AcaoJogoResponse resposta,
            String... resultadosEsperados) {

        assertTrue(
                List.of(resultadosEsperados)
                        .contains(resposta.getResultado()),

                "Resultado inesperado: "
                        + resposta.getResultado()
        );
    }

    private boolean mudouRodada(
            EstadoJogoResponse antes,
            EstadoJogoResponse depois) {

        return antes.getNumeroRodada()
                != depois.getNumeroRodada()

                || depois.getFase()
                != FasePartidaMensagem.EM_ANDAMENTO;
    }

    private void executarTurno(
            EstadoJogoResponse estado)
            throws InterruptedException {

        String nome = estado.getJogadorDaVez();

        assertTrue(
                nome.equals(VITOR) || nome.equals(YAGO)
        );

        EstadoJogoResponse estadoJogador =
                consultarEstado(nome);

        Jogada jogada = encontrarJogada(estadoJogador);

        if (jogada != null) {

            validarResultado(
                    jogarPeca(
                            nome,
                            jogada.indice(),
                            jogada.lado()
                    ),
                    "JOGADA_VALIDA",
                    "PARTIDA_ENCERRADA"
            );

            Thread.sleep(INTERVALO_ACOES_MS);
            return;
        }

        // Não existe peça compatível.

        if (estadoJogador.getPecasBaralho() > 0) {

            validarResultado(
                    stubDe(nome).comprarPeca(criarAcao(nome)),
                    "COMPRA_REALIZADA"
            );

            EstadoJogoResponse depoisCompra =
                    consultarEstado(nome);

            // A compra pode provocar o fim da rodada.

            if (mudouRodada(estadoJogador, depoisCompra)) {
                return;
            }

            // Detecta possível reinício de rodada empatada.

            if (depoisCompra.getPecasMesaCount()
                    < estadoJogador.getPecasMesaCount()) {
                return;
            }

            jogada = encontrarJogada(depoisCompra);

            if (jogada != null) {

                validarResultado(
                        jogarPeca(
                                nome,
                                jogada.indice(),
                                jogada.lado()
                        ),
                        "JOGADA_VALIDA",
                        "PARTIDA_ENCERRADA"
                );

                Thread.sleep(INTERVALO_ACOES_MS);
                return;
            }
        }

        validarResultado(
                stubDe(nome).passarVez(criarAcao(nome)),
                "VEZ_PASSADA",
                "PARTIDA_ENCERRADA"
        );

        Thread.sleep(INTERVALO_ACOES_MS);
    }

    // AVANÇAR ATÉ UMA LOJA //

    private EstadoJogoResponse disputarAteLoja(
            int rodadaDesejada) throws InterruptedException {

        for (int i = 0; i < 1000; i++) {

            EstadoJogoResponse estado =
                    consultarEstado(VITOR);

            assertFalse(
                    estado.getCompeticaoEncerrada(),
                    "Competição terminou antes da loja esperada."
            );

            if (estado.getFase()
                    == FasePartidaMensagem.LOJA_PETISCOS) {

                if (estado.getNumeroRodada()
                        == rodadaDesejada) {

                    System.out.println(
                            "[ONLINE] Loja aberta após rodada "
                                    + rodadaDesejada
                    );

                    return estado;
                }

                assertTrue(
                        estado.getNumeroRodada() < rodadaDesejada
                );

                aguardarFase(
                        FasePartidaMensagem.EM_ANDAMENTO,
                        40
                );

                continue;
            }

            assertEquals(
                    FasePartidaMensagem.EM_ANDAMENTO,
                    estado.getFase()
            );

            executarTurno(estado);
        }

        return fail(
                "Limite de turnos atingido antes da loja."
        );
    }

    private EstadoJogoResponse abrirPrimeiraLoja()
            throws InterruptedException {

        EstadoJogoResponse estado = disputarAteLoja(2);

        assertEquals(2, estado.getNumeroRodada());
        assertEquals(3, estado.getPetiscosLojaCount());

        assertTrue(
                estado.getTempoLojaRestanteSegundos() > 0
        );

        assertTrue(
                estado.getTempoLojaRestanteSegundos() <= 30
        );

        int totalVitorias = estado.getJogadoresList()
                .stream()
                .mapToInt(JogadorMensagem::getVitorias)
                .sum();

        assertEquals(2, totalVitorias);

        for (JogadorMensagem jogador :
                estado.getJogadoresList()) {

            assertEquals(
                    jogador.getVitorias() * 2,
                    jogador.getPontosPetiscos()
            );
        }

        return estado;
    }

    private String jogadorComMaiorSaldo(
            EstadoJogoResponse estado) {

        return estado.getJogadoresList()
                .stream()
                .max((a, b) -> Integer.compare(
                        a.getPontosPetiscos(),
                        b.getPontosPetiscos()
                ))
                .orElseThrow()
                .getNome();
    }

    private String abrirLojaComSaldoSuficiente(
            int custo) throws InterruptedException {

        EstadoJogoResponse estado = abrirPrimeiraLoja();

        String nome = jogadorComMaiorSaldo(estado);

        if (buscarJogador(estado, nome)
                .getPontosPetiscos() >= custo) {

            return nome;
        }

        // Nenhum jogador possui saldo suficiente.
        // Aguarda a próxima loja, sem realizar compras.

        estado = disputarAteLoja(4);

        nome = jogadorComMaiorSaldo(estado);

        assertTrue(
                buscarJogador(estado, nome)
                        .getPontosPetiscos() >= custo
        );

        return nome;
    }

    private EstadoJogoResponse aguardarFase(
            FasePartidaMensagem fase,
            int segundos) throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(segundos);

        while (System.nanoTime() < prazo) {

            EstadoJogoResponse estado =
                    consultarEstado(VITOR);

            if (estado.getFase() == fase) {
                return estado;
            }

            Thread.sleep(300);
        }

        return fail(
                "Tempo excedido aguardando fase: " + fase
        );
    }

    private EstadoJogoResponse aguardarTurno(
            String nome,
            int rodada) throws InterruptedException {

        for (int i = 0; i < 100; i++) {

            EstadoJogoResponse estado =
                    consultarEstado(nome);

            assertEquals(rodada, estado.getNumeroRodada());

            assertEquals(
                    FasePartidaMensagem.EM_ANDAMENTO,
                    estado.getFase()
            );

            if (estado.getJogadorDaVez().equals(nome)) {
                return estado;
            }

            executarTurno(estado);
        }

        return fail("Não foi possível alcançar o turno.");
    }

    // TESTE 1 - ABERTURA DA LOJA //

    @Test
    void deveAbrirLojaAposSegundaRodada()
            throws Exception {

        EstadoJogoResponse estado = abrirPrimeiraLoja();

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado.getFase()
        );

        for (PetiscoLojaMensagem petisco :
                estado.getPetiscosLojaList()) {

            int custoEsperado = switch (petisco.getTipo()) {

                case OVO_COLORIDO -> 2;

                case COXINHA, TORRESMO -> 4;

                default -> throw new AssertionError(
                        "Petisco desconhecido."
                );
            };

            assertEquals(
                    custoEsperado,
                    petisco.getCusto()
            );
        }

        System.out.println(
                "[OK] Loja, preços e moedas validados."
        );
    }

    // TESTE 2 - VALIDAÇÕES DA LOJA //

    @Test
    void deveValidarComprasNaLoja()
            throws Exception {

        assertEquals(
                "LOJA_FECHADA",
                comprarPetisco(
                        VITOR,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        EstadoJogoResponse estado = abrirPrimeiraLoja();

        String comprador = jogadorComMaiorSaldo(estado);
        String adversario = adversarioDe(comprador);

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> stubDe(comprador)
                        .passarVez(criarAcao(comprador))
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        // Após duas rodadas, o jogador com menor saldo
        // possui no máximo duas moedas.

        assertEquals(
                "SALDO_INSUFICIENTE",
                comprarPetisco(
                        adversario,
                        TipoPetiscoMensagem.COXINHA
                ).getResultado()
        );

        int saldoAnterior = saldo(comprador);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        assertEquals(
                saldoAnterior - 2,
                saldo(comprador)
        );

        assertEquals(
                "JA_COMPROU_NESTA_LOJA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.COXINHA
                ).getResultado()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(adversario).getMeuPetisco()
        );

        assertFalse(
                consultarEstado(comprador)
                        .getPossoUtilizarPetisco()
        );

        System.out.println(
                "[OK] Restrições da loja funcionando."
        );
    }

    // TESTE 3 - OVO COLORIDO //

    @Test
    void deveComprarEUtilizarOvoColorido()
            throws Exception {

        String comprador = abrirLojaComSaldoSuficiente(2);
        String adversario = adversarioDe(comprador);

        int saldoAnterior = saldo(comprador);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        assertEquals(
                saldoAnterior - 2,
                saldo(comprador)
        );

        EstadoJogoResponse rodada = aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                40
        );

        aguardarTurno(
                comprador,
                rodada.getNumeroRodada()
        );

        List<PecaMensagem> maoAdversario =
                consultarEstado(adversario).getMinhaMaoList();

        UtilizarPetiscoResponse uso = utilizarPetisco(
                comprador,
                TipoPetiscoMensagem.OVO_COLORIDO,
                null
        );

        assertEquals("PETISCO_UTILIZADO", uso.getResultado());
        assertTrue(uso.hasPecaRevelada());

        assertEquals(
                5,
                uso.getDuracaoRevelacaoSegundos()
        );

        assertTrue(
                maoAdversario.contains(uso.getPecaRevelada())
        );

        assertEquals(
                maoAdversario,
                consultarEstado(adversario).getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(comprador).getMeuPetisco()
        );

        assertEquals(
                "PETISCO_INDISPONIVEL",
                utilizarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO,
                        null
                ).getResultado()
        );

        System.out.println("[OK] Ovo Colorido funcionando.");
    }

    // TESTE 4 - COXINHA //

    @Test
    void deveComprarEUtilizarCoxinha()
            throws Exception {

        String comprador = abrirLojaComSaldoSuficiente(4);
        String adversario = adversarioDe(comprador);

        int saldoAnterior = saldo(comprador);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.COXINHA
                ).getResultado()
        );

        assertEquals(
                saldoAnterior - 4,
                saldo(comprador)
        );

        EstadoJogoResponse rodada = aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                40
        );

        EstadoJogoResponse antes = aguardarTurno(
                comprador,
                rodada.getNumeroRodada()
        );

        PecaMensagem pecaAntiga = antes.getMinhaMao(0);

        List<PecaMensagem> maoAdversario =
                consultarEstado(adversario).getMinhaMaoList();

        assertEquals(
                "PECA_INVALIDA",
                utilizarPetisco(
                        comprador,
                        TipoPetiscoMensagem.COXINHA,
                        null
                ).getResultado()
        );

        assertEquals(
                TipoPetiscoMensagem.COXINHA,
                consultarEstado(comprador).getMeuPetisco()
        );

        UtilizarPetiscoResponse uso = utilizarPetisco(
                comprador,
                TipoPetiscoMensagem.COXINHA,
                0
        );

        assertEquals("PETISCO_UTILIZADO", uso.getResultado());

        EstadoJogoResponse depois =
                consultarEstado(comprador);

        assertNotEquals(
                pecaAntiga,
                depois.getMinhaMao(0)
        );

        assertEquals(
                antes.getMinhaMaoCount(),
                depois.getMinhaMaoCount()
        );

        assertEquals(
                antes.getPecasBaralho(),
                depois.getPecasBaralho()
        );

        assertEquals(
                maoAdversario,
                consultarEstado(adversario).getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertFalse(uso.hasPecaRevelada());

        System.out.println("[OK] Coxinha funcionando.");
    }

    // AUXILIAR PARA OS TESTES DO TORRESMO //

    private String prepararTorresmo()
            throws Exception {

        String comprador = abrirLojaComSaldoSuficiente(4);

        int saldoAnterior = saldo(comprador);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.TORRESMO
                ).getResultado()
        );

        assertEquals(
                saldoAnterior - 4,
                saldo(comprador)
        );

        aguardarFase(
                FasePartidaMensagem.PREPARACAO_RODADA,
                40
        );

        return comprador;
    }

    // TESTE 5 - TORRESMO //

    @Test
    void deveComprarEUtilizarTorresmo()
            throws Exception {

        String comprador = prepararTorresmo();
        String adversario = adversarioDe(comprador);

        EstadoJogoResponse antes =
                consultarEstado(comprador);

        assertFalse(antes.getEstouPreparado());
        assertTrue(antes.getPossoUtilizarPetisco());

        assertTrue(
                consultarEstado(adversario).getEstouPreparado()
        );

        assertTrue(
                antes.getTempoPreparacaoRestanteSegundos() > 0
        );

        assertTrue(
                antes.getTempoPreparacaoRestanteSegundos() <= 15
        );

        List<PecaMensagem> maoAdversario =
                consultarEstado(adversario).getMinhaMaoList();

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> jogarPeca(
                        comprador,
                        0,
                        LadoJogada.ESQUERDA
                )
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        UtilizarPetiscoResponse uso = utilizarPetisco(
                comprador,
                TipoPetiscoMensagem.TORRESMO,
                null
        );

        assertEquals("PETISCO_UTILIZADO", uso.getResultado());

        EstadoJogoResponse depois =
                consultarEstado(comprador);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                depois.getFase()
        );

        assertEquals(7, depois.getMinhaMaoCount());
        assertEquals(14, depois.getPecasBaralho());
        assertEquals(0, depois.getPecasMesaCount());

        assertEquals(
                maoAdversario,
                consultarEstado(adversario).getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertTrue(depois.getEstouPreparado());
        assertFalse(uso.hasPecaRevelada());

        System.out.println("[OK] Torresmo funcionando.");
    }

    // TESTE 6 - TEMPORIZADOR DA PREPARAÇÃO //

    @Test
    void deveEncerrarPreparacaoAutomaticamente()
            throws Exception {

        String comprador = prepararTorresmo();

        System.out.println(
                "[ONLINE] Aguardando fim da preparação..."
        );

        aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                25
        );

        EstadoJogoResponse estado =
                consultarEstado(comprador);

        assertTrue(estado.getEstouPreparado());
        assertFalse(estado.getPossoUtilizarPetisco());

        assertEquals(
                "FASE_INVALIDA",
                utilizarPetisco(
                        comprador,
                        TipoPetiscoMensagem.TORRESMO,
                        null
                ).getResultado()
        );

        System.out.println(
                "[OK] Preparação encerrada automaticamente."
        );
    }

    // TESTE 7 - CONFIRMAR PREPARAÇÃO //

    @Test
    void deveConfirmarPreparacaoSemUsarTorresmo()
            throws Exception {

        String comprador = prepararTorresmo();

        ConfirmarPreparacaoResponse resposta =
                stubDe(comprador).confirmarPreparacao(
                        criarAcao(comprador)
                );

        assertTrue(resposta.getConfirmado());

        EstadoJogoResponse estado =
                consultarEstado(comprador);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                estado.getFase()
        );

        assertTrue(estado.getEstouPreparado());
        assertFalse(estado.getPossoUtilizarPetisco());

        System.out.println(
                "[OK] Preparação confirmada manualmente."
        );
    }

    // TESTE 8 - RECONEXÃO DURANTE A LOJA //

    @Test
    void deveReconectarDuranteLoja()
            throws Exception {

        ObservadorEstado observadorVitor =
                new ObservadorEstado();

        ObservadorEstado observadorYago =
                new ObservadorEstado();

        ObservadorEstado reconexao =
                new ObservadorEstado();

        try {

            observadorVitor.iniciar(
                    canalVitor,
                    criarRequest(VITOR)
            );

            observadorYago.iniciar(
                    canalYago,
                    criarRequest(YAGO)
            );

            observadorVitor.aguardar(
                    this::ambosConectados,
                    15
            );

            observadorYago.aguardar(
                    this::ambosConectados,
                    15
            );

            EstadoJogoResponse loja = abrirPrimeiraLoja();

            String comprador = jogadorComMaiorSaldo(loja);

            int saldoAnterior = saldo(comprador);

            ObservadorEstado observadorComprador =
                    comprador.equals(VITOR)
                            ? observadorVitor
                            : observadorYago;

            ObservadorEstado observadorAdversario =
                    comprador.equals(VITOR)
                            ? observadorYago
                            : observadorVitor;

            assertEquals(
                    "COMPRA_REALIZADA",
                    comprarPetisco(
                            comprador,
                            TipoPetiscoMensagem.OVO_COLORIDO
                    ).getResultado()
            );

            observadorComprador.aguardar(
                    estado -> estado.getJaCompreiNestaLoja()
                            && estado.getMeuPetisco()
                            == TipoPetiscoMensagem.OVO_COLORIDO,
                    10
            );

            observadorComprador.cancelar();

            observadorAdversario.aguardar(
                    estado -> estado.getFase()
                            == FasePartidaMensagem.LOJA_PETISCOS
                            && !buscarJogador(
                            estado, comprador
                    ).getConectado(),
                    10
            );

            reconexao.iniciar(
                    canalDe(comprador),
                    criarRequest(comprador)
            );

            EstadoJogoResponse recuperado =
                    reconexao.aguardar(
                            estado -> estado.getFase()
                                    == FasePartidaMensagem.LOJA_PETISCOS
                                    && estado.getJaCompreiNestaLoja()
                                    && buscarJogador(
                                    estado, comprador
                            ).getConectado(),
                            10
                    );

            assertEquals(
                    TipoPetiscoMensagem.OVO_COLORIDO,
                    recuperado.getMeuPetisco()
            );

            assertEquals(
                    saldoAnterior - 2,
                    buscarJogador(
                            recuperado, comprador
                    ).getPontosPetiscos()
            );

            assertTrue(
                    recuperado.getTempoLojaRestanteSegundos() > 0
            );

            assertTrue(
                    recuperado.getTempoLojaRestanteSegundos()
                            <= loja.getTempoLojaRestanteSegundos()
            );

            System.out.println(
                    "[OK] Reconexão preservou os dados da loja."
            );

        } finally {

            observadorVitor.cancelar();
            observadorYago.cancelar();
            reconexao.cancelar();
        }
    }

    // TESTE 9 - EXPIRAÇÃO E COMPRA CONSECUTIVA //

    @Test
    void deveExpirarPetiscoEBloquearCompraRepetida()
            throws Exception {

        String comprador = abrirLojaComSaldoSuficiente(2);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        // Disputa as rodadas seguintes sem utilizar o Ovo.

        disputarAteLoja(4);

        EstadoJogoResponse estado =
                consultarEstado(comprador);

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                estado.getMeuPetisco()
        );

        assertEquals(
                "PETISCO_REPETIDO",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        System.out.println(
                "[OK] Petisco expirado e repetição bloqueada."
        );
    }

    // TESTE 10 - STREAMING E PRIVACIDADE //

    @Test
    void deveSincronizarPetiscosPreservandoPrivacidade()
            throws Exception {

        ObservadorEstado observadorVitor =
                new ObservadorEstado();

        ObservadorEstado observadorYago =
                new ObservadorEstado();

        try {

            observadorVitor.iniciar(
                    canalVitor,
                    criarRequest(VITOR)
            );

            observadorYago.iniciar(
                    canalYago,
                    criarRequest(YAGO)
            );

            observadorVitor.aguardar(
                    this::ambosConectados,
                    15
            );

            observadorYago.aguardar(
                    this::ambosConectados,
                    15
            );

            EstadoJogoResponse loja = abrirPrimeiraLoja();

            String comprador = jogadorComMaiorSaldo(loja);

            int saldoAnterior = saldo(comprador);

            ObservadorEstado observadorComprador =
                    comprador.equals(VITOR)
                            ? observadorVitor
                            : observadorYago;

            ObservadorEstado observadorAdversario =
                    comprador.equals(VITOR)
                            ? observadorYago
                            : observadorVitor;

            assertEquals(
                    "COMPRA_REALIZADA",
                    comprarPetisco(
                            comprador,
                            TipoPetiscoMensagem.OVO_COLORIDO
                    ).getResultado()
            );

            EstadoJogoResponse estadoComprador =
                    observadorComprador.aguardar(
                            estado -> estado.getJaCompreiNestaLoja()
                                    && estado.getMeuPetisco()
                                    == TipoPetiscoMensagem.OVO_COLORIDO,
                            10
                    );

            EstadoJogoResponse estadoAdversario =
                    observadorAdversario.aguardar(
                            estado -> estado.getFase()
                                    == FasePartidaMensagem.LOJA_PETISCOS
                                    && buscarJogador(
                                    estado, comprador
                            ).getPontosPetiscos()
                                    == saldoAnterior - 2,
                            10
                    );

            assertEquals(
                    TipoPetiscoMensagem.OVO_COLORIDO,
                    estadoComprador.getMeuPetisco()
            );

            assertEquals(
                    TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                    estadoAdversario.getMeuPetisco()
            );

            // Nenhuma consulta é necessária para iniciar
            // a próxima rodada. O servidor deve notificar
            // os clientes automaticamente.

            EstadoJogoResponse novaRodadaComprador =
                    observadorComprador.aguardar(
                            estado -> estado.getNumeroRodada() == 3
                                    && estado.getFase()
                                    == FasePartidaMensagem.EM_ANDAMENTO,
                            40
                    );

            EstadoJogoResponse novaRodadaAdversario =
                    observadorAdversario.aguardar(
                            estado -> estado.getNumeroRodada() == 3
                                    && estado.getFase()
                                    == FasePartidaMensagem.EM_ANDAMENTO,
                            10
                    );

            assertEquals(
                    7,
                    novaRodadaComprador.getMinhaMaoCount()
            );

            assertEquals(
                    7,
                    novaRodadaAdversario.getMinhaMaoCount()
            );

            for (PecaMensagem peca :
                    novaRodadaComprador.getMinhaMaoList()) {

                assertFalse(
                        novaRodadaAdversario.getMinhaMaoList()
                                .stream()
                                .anyMatch(p -> mesmaPeca(p, peca))
                );
            }

            assertEquals(
                    TipoPetiscoMensagem.OVO_COLORIDO,
                    novaRodadaComprador.getMeuPetisco()
            );

            assertEquals(
                    TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                    novaRodadaAdversario.getMeuPetisco()
            );

            System.out.println(
                    "[OK] Streaming e privacidade funcionando."
            );

        } finally {

            observadorVitor.cancelar();
            observadorYago.cancelar();
        }
    }

    private boolean ambosConectados(
            EstadoJogoResponse estado) {

        return estado.getJogadoresCount() == 2
                && estado.getJogadoresList()
                .stream()
                .allMatch(JogadorMensagem::getConectado);
    }

    private boolean mesmaPeca(
            PecaMensagem a,
            PecaMensagem b) {

        return (a.getLadoA() == b.getLadoA()
                && a.getLadoB() == b.getLadoB())

                || (a.getLadoA() == b.getLadoB()
                && a.getLadoB() == b.getLadoA());
    }

    // OBSERVADOR DO STREAMING //

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private final BlockingQueue<EstadoJogoResponse> estados =
                new LinkedBlockingQueue<>();

        private Context.CancellableContext contexto;

        private volatile Throwable erro;

        private volatile boolean encerrado;

        public void iniciar(
                ManagedChannel canal,
                EstadoJogoRequest request) {

            contexto = Context.current().withCancellation();

            contexto.run(() ->
                    DesceUmaServiceGrpc.newStub(canal)
                            .acompanharJogo(request, this)
            );
        }

        @Override
        public void onNext(EstadoJogoResponse estado) {
            estados.offer(estado);
        }

        @Override
        public void onError(Throwable throwable) {
            erro = throwable;
        }

        @Override
        public void onCompleted() {
            encerrado = true;
        }

        public void cancelar() {

            if (contexto != null) {
                contexto.cancel(null);
            }
        }

        public EstadoJogoResponse aguardar(
                Predicate<EstadoJogoResponse> condicao,
                int segundos) throws InterruptedException {

            long prazo = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(segundos);

            while (System.nanoTime() < prazo) {

                if (erro != null) {
                    return fail("Erro no streaming.", erro);
                }

                if (encerrado) {
                    return fail("Streaming encerrado inesperadamente.");
                }

                EstadoJogoResponse estado =
                        estados.poll(
                                200,
                                TimeUnit.MILLISECONDS
                        );

                if (estado != null && condicao.test(estado)) {
                    return estado;
                }
            }

            return fail(
                    "Estado esperado não recebido pelo streaming."
            );
        }
    }
}