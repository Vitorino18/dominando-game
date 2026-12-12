package server;

import br.com.dominando.grpc.*;
import br.com.dominando.server.ConfiguracaoServidor;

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
import java.util.concurrent.atomic.AtomicReference;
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

    private static final int INTERVALO_ACOES_MS = 250;

    private ManagedChannel canalVitor;
    private ManagedChannel canalYago;

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubVitor;
    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubYago;

    private String codigoSala;
    private String tokenVitor;
    private String tokenYago;

    private ObservadorEstado observadorVitor;
    private ObservadorEstado observadorYago;

    private ScheduledExecutorService executorHeartbeat;

    private final AtomicReference<Throwable> erroHeartbeat =
            new AtomicReference<>();

    // ==========================================
    // CONFIGURACAO DOS CLIENTES
    // ==========================================

    @BeforeEach
    void configurar() throws InterruptedException {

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

        iniciarHeartbeats();

        observadorVitor = new ObservadorEstado();
        observadorYago = new ObservadorEstado();

        observadorVitor.iniciar(
                canalVitor,
                criarRequest(VITOR)
        );

        observadorYago.iniciar(
                canalYago,
                criarRequest(YAGO)
        );

        aguardarInicioDisponivel();

        IniciarPartidaResponse inicio = stubDe(VITOR)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(tokenVitor)
                                .build()
                );

        assertTrue(inicio.getIniciada());

        observadorVitor.aguardar(
                this::ambosConectados,
                15
        );

        observadorYago.aguardar(
                this::ambosConectados,
                15
        );

        System.out.println(
                "\n[ONLINE] Sala criada: " + codigoSala
        );

        System.out.println(
                "[ONLINE] Ambos os jogadores conectados."
        );
    }

    @AfterEach
    void encerrar() throws InterruptedException {

        if (executorHeartbeat != null) {

            executorHeartbeat.shutdown();

            if (!executorHeartbeat.awaitTermination(
                    5, TimeUnit.SECONDS)) {

                executorHeartbeat.shutdownNow();

                executorHeartbeat.awaitTermination(
                        5, TimeUnit.SECONDS
                );
            }
        }

        if (observadorVitor != null) {
            observadorVitor.cancelar();
        }

        if (observadorYago != null) {
            observadorYago.cancelar();
        }

        if (canalVitor != null) {

            canalVitor.shutdownNow();

            canalVitor.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        if (canalYago != null) {

            canalYago.shutdownNow();

            canalYago.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        assertNull(
                erroHeartbeat.get(),
                "Falha no envio de heartbeat."
        );

        System.out.println(
                "[ONLINE] Clientes encerrados."
        );
    }

    private ManagedChannel criarCanal() {

        return ManagedChannelBuilder
                .forAddress(HOST, PORTA)
                .useTransportSecurity()
                .build();
    }

    // ==========================================
    // HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(String nome) {

        HeartbeatResponse resposta = stubDe(nome)
                .withDeadlineAfter(3, TimeUnit.SECONDS)
                .heartbeat(criarAcao(nome));

        assertTrue(resposta.getRecebido());
    }

    private void enviarHeartbeatPeriodico(String nome) {

        try {

            enviarHeartbeat(nome);

        } catch (RuntimeException | AssertionError erro) {

            erroHeartbeat.compareAndSet(null, erro);
        }
    }

    private void iniciarHeartbeats() {

        enviarHeartbeat(VITOR);
        enviarHeartbeat(YAGO);

        executorHeartbeat =
                Executors.newScheduledThreadPool(2);

        int intervalo =
                ConfiguracaoServidor.INTERVALO_HEARTBEAT_SEGUNDOS;

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico(VITOR),
                intervalo,
                intervalo,
                TimeUnit.SECONDS
        );

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico(YAGO),
                intervalo,
                intervalo,
                TimeUnit.SECONDS
        );
    }

    // ==========================================
    // AGUARDAR JOGADORES CONECTADOS
    // ==========================================

    private void aguardarInicioDisponivel()
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(15);

        while (System.nanoTime() - prazo < 0) {

            assertNull(observadorVitor.erro);
            assertNull(observadorYago.erro);
            assertNull(erroHeartbeat.get());

            ConsultarSalaResponse resposta = stubDe(VITOR)
                    .consultarSala(
                            ConsultarSalaRequest.newBuilder()
                                    .setCodigoSala(codigoSala)
                                    .setTokenJogador(tokenVitor)
                                    .build()
                    );

            if (resposta.getPodeIniciar()) {
                return;
            }

            Thread.sleep(500);
        }

        fail(
                "Os jogadores nao ficaram disponiveis "
                        + "para iniciar."
        );
    }

    // ==========================================
    // METODOS AUXILIARES DE COMUNICACAO
    // ==========================================

    private String tokenDe(String nome) {

        return nome.equals(VITOR)
                ? tokenVitor
                : tokenYago;
    }

    private String adversarioDe(String nome) {

        return nome.equals(VITOR)
                ? YAGO
                : VITOR;
    }

    private ManagedChannel canalDe(String nome) {

        return nome.equals(VITOR)
                ? canalVitor
                : canalYago;
    }

    private ObservadorEstado observadorDe(String nome) {

        return nome.equals(VITOR)
                ? observadorVitor
                : observadorYago;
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
                consultarEstado(nome),
                nome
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

        return stubDe(nome).utilizarPetisco(
                request.build()
        );
    }

    // ==========================================
    // AUTOMACAO DAS JOGADAS
    // ==========================================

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

            int valor = peca.getLadoA()
                    + peca.getLadoB();

            if (valor > maiorValor) {

                maiorValor = valor;
                indiceMaior = i;
            }
        }

        return indiceMaior;
    }

    private Jogada encontrarJogada(
            EstadoJogoResponse estado) {

        List<PecaMensagem> mao =
                estado.getMinhaMaoList();

        List<PecaMensagem> mesa =
                estado.getPecasMesaList();

        if (mao.isEmpty()) {
            return null;
        }

        if (mesa.isEmpty()) {

            return new Jogada(
                    indiceMaiorBucha(mao),
                    LadoJogada.ESQUERDA
            );
        }

        int pontaEsquerda =
                mesa.getFirst().getLadoA();

        int pontaDireita =
                mesa.getLast().getLadoB();

        for (int i = 0; i < mao.size(); i++) {

            PecaMensagem peca = mao.get(i);

            if (peca.getLadoA() == pontaEsquerda
                    || peca.getLadoB() == pontaEsquerda) {

                return new Jogada(
                        i,
                        LadoJogada.ESQUERDA
                );
            }

            if (peca.getLadoA() == pontaDireita
                    || peca.getLadoB() == pontaDireita) {

                return new Jogada(
                        i,
                        LadoJogada.DIREITA
                );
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

        assertNull(erroHeartbeat.get());

        assertFalse(
                estado.getPartidaPausada(),
                "Partida pausada inesperadamente."
        );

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

        // Nao existe peca compativel.

        if (estadoJogador.getPecasBaralho() > 0) {

            validarResultado(
                    stubDe(nome).comprarPeca(
                            criarAcao(nome)
                    ),
                    "COMPRA_REALIZADA"
            );

            EstadoJogoResponse depoisCompra =
                    consultarEstado(nome);

            // A compra pode provocar o fim da rodada.

            if (mudouRodada(
                    estadoJogador,
                    depoisCompra)) {

                return;
            }

            // Detecta possivel reinicio de rodada empatada.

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
                stubDe(nome).passarVez(
                        criarAcao(nome)
                ),
                "VEZ_PASSADA",
                "PARTIDA_ENCERRADA"
        );

        Thread.sleep(INTERVALO_ACOES_MS);
    }

    // ==========================================
    // AVANCAR ATE UMA LOJA
    // ==========================================

    private EstadoJogoResponse disputarAteLoja(
            int rodadaDesejada)
            throws InterruptedException {

        for (int i = 0; i < 1000; i++) {

            EstadoJogoResponse estado =
                    consultarEstado(VITOR);

            assertNull(erroHeartbeat.get());

            assertFalse(
                    estado.getCompeticaoEncerrada(),
                    "Competicao terminou antes da loja esperada."
            );

            assertFalse(
                    estado.getPartidaPausada(),
                    "Competicao pausada inesperadamente."
            );

            if (estado.getFase()
                    == FasePartidaMensagem.LOJA_PETISCOS) {

                if (estado.getNumeroRodada()
                        == rodadaDesejada) {

                    System.out.println(
                            "[ONLINE] Loja aberta apos rodada "
                                    + rodadaDesejada
                    );

                    return estado;
                }

                assertTrue(
                        estado.getNumeroRodada()
                                < rodadaDesejada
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

        assertFalse(estado.getPartidaPausada());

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
            int custo)
            throws InterruptedException {

        EstadoJogoResponse estado =
                abrirPrimeiraLoja();

        String nome = jogadorComMaiorSaldo(estado);

        if (buscarJogador(estado, nome)
                .getPontosPetiscos() >= custo) {

            return nome;
        }

        // Nenhum jogador possui saldo suficiente.
        // Aguarda a proxima loja sem realizar compras.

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
            int segundos)
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(segundos);

        Thread.sleep(1000);

        while (System.nanoTime() - prazo < 0) {

            assertNull(erroHeartbeat.get());

            EstadoJogoResponse estado =
                    consultarEstado(VITOR);

            assertFalse(
                    estado.getCompeticaoEncerrada(),
                    "Competicao encerrada inesperadamente."
            );

            assertFalse(
                    estado.getPartidaPausada(),
                    "Competicao pausada inesperadamente."
            );

            if (estado.getFase() == fase) {
                return estado;
            }

            Thread.sleep(500);
        }

        return fail(
                "Tempo excedido aguardando fase: " + fase
        );
    }

    private EstadoJogoResponse aguardarTurno(
            String nome,
            int rodada)
            throws InterruptedException {

        for (int i = 0; i < 100; i++) {

            EstadoJogoResponse estado =
                    consultarEstado(nome);

            assertEquals(
                    rodada,
                    estado.getNumeroRodada()
            );

            assertEquals(
                    FasePartidaMensagem.EM_ANDAMENTO,
                    estado.getFase()
            );

            assertFalse(estado.getPartidaPausada());

            if (estado.getJogadorDaVez().equals(nome)) {
                return estado;
            }

            executarTurno(estado);
        }

        return fail(
                "Nao foi possivel alcancar o turno."
        );
    }

    // ==========================================
    // TESTE 1 - ABERTURA DA LOJA
    // ==========================================

    @Test
    void deveAbrirLojaAposSegundaRodada()
            throws Exception {

        EstadoJogoResponse estado =
                abrirPrimeiraLoja();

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
                "[OK] Loja, precos e moedas validados."
        );
    }

    // ==========================================
    // TESTE 2 - VALIDACOES DA LOJA
    // ==========================================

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

        EstadoJogoResponse estado =
                abrirPrimeiraLoja();

        String comprador =
                jogadorComMaiorSaldo(estado);

        String adversario =
                adversarioDe(comprador);

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> stubDe(comprador)
                        .passarVez(criarAcao(comprador))
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        // Apos duas rodadas, o jogador com menor saldo
        // possui no maximo duas moedas.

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
                "[OK] Restricoes da loja funcionando."
        );
    }

    // ==========================================
    // TESTE 3 - OVO COLORIDO
    // ==========================================

    @Test
    void deveComprarEUtilizarOvoColorido()
            throws Exception {

        String comprador =
                abrirLojaComSaldoSuficiente(2);

        String adversario =
                adversarioDe(comprador);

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
                consultarEstado(adversario)
                        .getMinhaMaoList();

        UtilizarPetiscoResponse uso = utilizarPetisco(
                comprador,
                TipoPetiscoMensagem.OVO_COLORIDO,
                null
        );

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

        assertTrue(uso.hasPecaRevelada());

        assertEquals(
                5,
                uso.getDuracaoRevelacaoSegundos()
        );

        assertTrue(
                maoAdversario.contains(
                        uso.getPecaRevelada()
                )
        );

        assertEquals(
                maoAdversario,
                consultarEstado(adversario)
                        .getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(comprador)
                        .getMeuPetisco()
        );

        assertEquals(
                "PETISCO_INDISPONIVEL",
                utilizarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO,
                        null
                ).getResultado()
        );

        System.out.println(
                "[OK] Ovo Colorido funcionando."
        );
    }

    // ==========================================
    // TESTE 4 - COXINHA
    // ==========================================

    @Test
    void deveComprarEUtilizarCoxinha()
            throws Exception {

        String comprador =
                abrirLojaComSaldoSuficiente(4);

        String adversario =
                adversarioDe(comprador);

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

        PecaMensagem pecaAntiga =
                antes.getMinhaMao(0);

        List<PecaMensagem> maoAdversario =
                consultarEstado(adversario)
                        .getMinhaMaoList();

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
                consultarEstado(comprador)
                        .getMeuPetisco()
        );

        UtilizarPetiscoResponse uso = utilizarPetisco(
                comprador,
                TipoPetiscoMensagem.COXINHA,
                0
        );

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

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
                consultarEstado(adversario)
                        .getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertFalse(uso.hasPecaRevelada());

        System.out.println(
                "[OK] Coxinha funcionando."
        );
    }

    // ==========================================
    // AUXILIAR PARA OS TESTES DO TORRESMO
    // ==========================================

    private String prepararTorresmo()
            throws Exception {

        String comprador =
                abrirLojaComSaldoSuficiente(4);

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

    // ==========================================
    // TESTE 5 - TORRESMO
    // ==========================================

    @Test
    void deveComprarEUtilizarTorresmo()
            throws Exception {

        String comprador = prepararTorresmo();

        String adversario =
                adversarioDe(comprador);

        EstadoJogoResponse antes =
                consultarEstado(comprador);

        assertFalse(antes.getEstouPreparado());
        assertTrue(antes.getPossoUtilizarPetisco());

        assertTrue(
                consultarEstado(adversario)
                        .getEstouPreparado()
        );

        assertTrue(
                antes.getTempoPreparacaoRestanteSegundos() > 0
        );

        assertTrue(
                antes.getTempoPreparacaoRestanteSegundos() <= 15
        );

        List<PecaMensagem> maoAdversario =
                consultarEstado(adversario)
                        .getMinhaMaoList();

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

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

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
                consultarEstado(adversario)
                        .getMinhaMaoList()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertTrue(depois.getEstouPreparado());
        assertFalse(uso.hasPecaRevelada());

        System.out.println(
                "[OK] Torresmo funcionando."
        );
    }

    // ==========================================
    // TESTE 6 - TEMPORIZADOR DA PREPARACAO
    // ==========================================

    @Test
    void deveEncerrarPreparacaoAutomaticamente()
            throws Exception {

        String comprador = prepararTorresmo();

        System.out.println(
                "[ONLINE] Aguardando fim da preparacao..."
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
                "[OK] Preparacao encerrada automaticamente."
        );
    }

    // ==========================================
    // TESTE 7 - CONFIRMAR PREPARACAO
    // ==========================================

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
                "[OK] Preparacao confirmada manualmente."
        );
    }

    // ==========================================
    // TESTE 8 - RECONEXAO DURANTE A LOJA
    // ==========================================

    @Test
    void deveReconectarDuranteLoja()
            throws Exception {

        EstadoJogoResponse loja =
                abrirPrimeiraLoja();

        String comprador =
                jogadorComMaiorSaldo(loja);

        String adversario =
                adversarioDe(comprador);

        int saldoAnterior = saldo(comprador);

        ObservadorEstado observadorComprador =
                observadorDe(comprador);

        ObservadorEstado observadorAdversario =
                observadorDe(adversario);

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

        // Cancela o stream principal do comprador.

        observadorComprador.cancelar();

        EstadoJogoResponse pausado =
                observadorAdversario.aguardar(
                        estado -> estado.getFase()
                                == FasePartidaMensagem.LOJA_PETISCOS
                                && estado.getPartidaPausada()
                                && !buscarJogador(
                                estado,
                                comprador
                        ).getConectado(),
                        10
                );

        assertFalse(
                pausado.getCompeticaoEncerrada()
        );

        assertTrue(
                pausado.getJogadoresDesconectadosList()
                        .contains(comprador)
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos() > 0
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos() <= 30
        );

        long tempoLoja =
                pausado.getTempoLojaRestanteSegundos();

        assertTrue(tempoLoja > 0);

        System.out.println(
                "[ONLINE] Jogador desconectado: " + comprador
        );

        System.out.println(
                "[ONLINE] Loja pausada."
        );

        System.out.println(
                "[ONLINE] Tempo congelado: "
                        + tempoLoja + " segundos."
        );

        Thread.sleep(2000);

        EstadoJogoResponse durantePausa =
                consultarEstado(adversario);

        assertTrue(
                durantePausa.getPartidaPausada()
        );

        assertFalse(
                durantePausa.getCompeticaoEncerrada()
        );

        assertEquals(
                tempoLoja,
                durantePausa.getTempoLojaRestanteSegundos()
        );

        // Nenhuma compra pode ocorrer durante a pausa.

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> comprarPetisco(
                        adversario,
                        TipoPetiscoMensagem.OVO_COLORIDO
                )
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        System.out.println(
                "[ONLINE] Temporizador congelado."
        );

        System.out.println(
                "[ONLINE] Compras bloqueadas."
        );

        // Reconecta utilizando a mesma sala e o mesmo token.

        enviarHeartbeat(comprador);

        ObservadorEstado reconexao =
                new ObservadorEstado();

        if (comprador.equals(VITOR)) {

            observadorVitor = reconexao;

        } else {

            observadorYago = reconexao;
        }

        reconexao.iniciar(
                canalDe(comprador),
                criarRequest(comprador)
        );

        EstadoJogoResponse recuperado =
                reconexao.aguardar(
                        estado -> estado.getFase()
                                == FasePartidaMensagem.LOJA_PETISCOS
                                && estado.getJaCompreiNestaLoja()
                                && ambosConectados(estado),
                        15
                );

        assertFalse(
                recuperado.getPartidaPausada()
        );

        assertFalse(
                recuperado.getCompeticaoEncerrada()
        );

        assertEquals(
                0,
                recuperado.getJogadoresDesconectadosCount()
        );

        assertEquals(
                0,
                recuperado.getTempoReconexaoRestanteSegundos()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                recuperado.getMeuPetisco()
        );

        assertEquals(
                saldoAnterior - 2,
                buscarJogador(recuperado, comprador)
                        .getPontosPetiscos()
        );

        assertTrue(
                recuperado.getTempoLojaRestanteSegundos() > 0
        );

        assertTrue(
                recuperado.getTempoLojaRestanteSegundos()
                        <= tempoLoja
        );

        EstadoJogoResponse adversarioRecuperado =
                observadorAdversario.aguardar(
                        estado -> estado.getFase()
                                == FasePartidaMensagem.LOJA_PETISCOS
                                && ambosConectados(estado),
                        15
                );

        assertFalse(
                adversarioRecuperado.getPartidaPausada()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                adversarioRecuperado.getMeuPetisco()
        );

        System.out.println(
                "[ONLINE] Jogador reconectado."
        );

        System.out.println(
                "[ONLINE] Loja retomada."
        );

        // Aguarda o encerramento automatico da loja.

        EstadoJogoResponse novaRodadaComprador =
                reconexao.aguardar(
                        estado -> estado.getNumeroRodada() == 3
                                && estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        40
                );

        EstadoJogoResponse novaRodadaAdversario =
                observadorAdversario.aguardar(
                        estado -> estado.getNumeroRodada() == 3
                                && estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        15
                );

        assertEquals(
                7,
                novaRodadaComprador.getMinhaMaoCount()
        );

        assertEquals(
                7,
                novaRodadaAdversario.getMinhaMaoCount()
        );

        assertEquals(
                14,
                novaRodadaComprador.getPecasBaralho()
        );

        assertEquals(
                14,
                novaRodadaAdversario.getPecasBaralho()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                novaRodadaComprador.getMeuPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                novaRodadaAdversario.getMeuPetisco()
        );

        for (PecaMensagem peca :
                novaRodadaComprador.getMinhaMaoList()) {

            assertFalse(
                    novaRodadaAdversario.getMinhaMaoList()
                            .stream()
                            .anyMatch(p -> mesmaPeca(p, peca))
            );
        }

        assertNull(reconexao.erro);
        assertNull(observadorAdversario.erro);

        System.out.println(
                "[OK] Reconexao preservou os dados da loja."
        );

        System.out.println(
                "[OK] Nova rodada iniciada normalmente."
        );
    }

    // ==========================================
    // TESTE 9 - EXPIRACAO E COMPRA CONSECUTIVA
    // ==========================================

    @Test
    void deveExpirarPetiscoEBloquearCompraRepetida()
            throws Exception {

        String comprador =
                abrirLojaComSaldoSuficiente(2);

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
                "[OK] Petisco expirado e repeticao bloqueada."
        );
    }

    // ==========================================
    // TESTE 10 - STREAMING E PRIVACIDADE
    // ==========================================

    @Test
    void deveSincronizarPetiscosPreservandoPrivacidade()
            throws Exception {

        EstadoJogoResponse loja =
                abrirPrimeiraLoja();

        String comprador =
                jogadorComMaiorSaldo(loja);

        String adversario =
                adversarioDe(comprador);

        int saldoAnterior = saldo(comprador);

        ObservadorEstado observadorComprador =
                observadorDe(comprador);

        ObservadorEstado observadorAdversario =
                observadorDe(adversario);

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
                                == TipoPetiscoMensagem.OVO_COLORIDO
                                && ambosConectados(estado),
                        10
                );

        EstadoJogoResponse estadoAdversario =
                observadorAdversario.aguardar(
                        estado -> estado.getFase()
                                == FasePartidaMensagem.LOJA_PETISCOS
                                && buscarJogador(
                                estado,
                                comprador
                        ).getPontosPetiscos()
                                == saldoAnterior - 2
                                && ambosConectados(estado),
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

        assertFalse(
                estadoComprador.getPartidaPausada()
        );

        assertFalse(
                estadoAdversario.getPartidaPausada()
        );

        // O servidor deve iniciar a proxima rodada
        // automaticamente, sem consultas de estado.

        EstadoJogoResponse novaRodadaComprador =
                observadorComprador.aguardar(
                        estado -> estado.getNumeroRodada() == 3
                                && estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        40
                );

        EstadoJogoResponse novaRodadaAdversario =
                observadorAdversario.aguardar(
                        estado -> estado.getNumeroRodada() == 3
                                && estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        15
                );

        assertEquals(
                7,
                novaRodadaComprador.getMinhaMaoCount()
        );

        assertEquals(
                7,
                novaRodadaAdversario.getMinhaMaoCount()
        );

        assertEquals(
                novaRodadaComprador.getPecasMesaList(),
                novaRodadaAdversario.getPecasMesaList()
        );

        assertEquals(
                novaRodadaComprador.getJogadorDaVez(),
                novaRodadaAdversario.getJogadorDaVez()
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

        assertNull(observadorComprador.erro);
        assertNull(observadorAdversario.erro);

        System.out.println(
                "[OK] Streaming e privacidade funcionando."
        );
    }

    // ==========================================
    // METODOS AUXILIARES
    // ==========================================

    private boolean ambosConectados(
            EstadoJogoResponse estado) {

        return !estado.getPartidaPausada()
                && !estado.getCompeticaoEncerrada()
                && estado.getJogadoresCount() == 2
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

    // ==========================================
    // OBSERVADOR DO STREAMING
    // ==========================================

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

            contexto = Context.current()
                    .withCancellation();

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
            encerrado = true;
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
                int segundos)
                throws InterruptedException {

            long prazo = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(segundos);

            while (System.nanoTime() - prazo < 0) {

                if (erro != null) {

                    return fail(
                            "Erro no streaming.",
                            erro
                    );
                }

                if (encerrado) {

                    return fail(
                            "Streaming encerrado inesperadamente."
                    );
                }

                EstadoJogoResponse estado =
                        estados.poll(
                                200,
                                TimeUnit.MILLISECONDS
                        );

                if (estado != null
                        && condicao.test(estado)) {

                    return estado;
                }
            }

            return fail(
                    "Estado esperado nao recebido pelo streaming."
            );
        }
    }
}