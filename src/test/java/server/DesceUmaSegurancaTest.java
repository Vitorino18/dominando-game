package server;

import br.com.dominando.grpc.*;
import br.com.dominando.server.*;

import br.com.dominando.service.SalaService;
import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class DesceUmaSegurancaTest {

    private SalaService salaService;
    private Server servidor;

    private ManagedChannel canal1;
    private ManagedChannel canal2;

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente1;
    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente2;

    private DesceUmaServiceGrpc.DesceUmaServiceStub async1;
    private DesceUmaServiceGrpc.DesceUmaServiceStub async2;

    private String codigoSala;
    private String token1;
    private String token2;

    private ObservadorEstado observadorPrincipal1;
    private ObservadorEstado observadorPrincipal2;

    private ScheduledExecutorService executorHeartbeat;

    private volatile boolean heartbeatJogador1 = true;
    private volatile boolean heartbeatJogador2 = true;

    private final AtomicReference<Throwable> erroHeartbeat =
            new AtomicReference<>();

    // ==========================================
    // CONFIGURAÇÃO
    // ==========================================

    @BeforeEach
    void configurar() throws Exception {

        salaService = new SalaService();

        servidor = ServerBuilder
                .forPort(0)
                .addService(
                        new DesceUmaGrpcService(salaService)
                )
                .build()
                .start();

        canal1 = ManagedChannelBuilder
                .forAddress("localhost", servidor.getPort())
                .usePlaintext()
                .build();

        canal2 = ManagedChannelBuilder
                .forAddress("localhost", servidor.getPort())
                .usePlaintext()
                .build();

        cliente1 = DesceUmaServiceGrpc.newBlockingStub(canal1);
        cliente2 = DesceUmaServiceGrpc.newBlockingStub(canal2);

        async1 = DesceUmaServiceGrpc.newStub(canal1);
        async2 = DesceUmaServiceGrpc.newStub(canal2);
    }

    @AfterEach
    void finalizar() throws Exception {

        heartbeatJogador1 = false;
        heartbeatJogador2 = false;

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

        if (observadorPrincipal1 != null) {
            observadorPrincipal1.cancelar();
        }

        if (observadorPrincipal2 != null) {
            observadorPrincipal2.cancelar();
        }

        if (salaService != null) {
            salaService.encerrar();
        }

        if (canal1 != null) {

            canal1.shutdownNow();

            canal1.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        if (canal2 != null) {

            canal2.shutdownNow();

            canal2.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        if (servidor != null) {

            servidor.shutdownNow();

            servidor.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        assertNull(
                erroHeartbeat.get(),
                "Erro inesperado durante o heartbeat."
        );
    }

    // ==========================================
    // TESTE 1 - CRIAÇÃO CONCORRENTE
    // ==========================================

    @Test
    void naoDeveUltrapassarLimiteDeSalas()
            throws Exception {

        int limite = ConfiguracaoServidor.MAX_SALAS;
        int tentativas = limite + 20;

        ExecutorService executor =
                Executors.newFixedThreadPool(20);

        CountDownLatch inicio = new CountDownLatch(1);

        List<Future<Boolean>> resultados =
                new ArrayList<>();

        try {

            for (int i = 0; i < tentativas; i++) {

                final int numero = i;

                resultados.add(executor.submit(() -> {

                    inicio.await();

                    try {

                        cliente1
                                .withDeadlineAfter(
                                        10, TimeUnit.SECONDS
                                )
                                .criarSala(
                                        CriarSalaRequest.newBuilder()
                                                .setNomeCriador(
                                                        "Jogador" + numero
                                                )
                                                .build()
                                );

                        return true;

                    } catch (StatusRuntimeException e) {

                        assertEquals(
                                Status.Code.FAILED_PRECONDITION,
                                e.getStatus().getCode()
                        );

                        return false;
                    }
                }));
            }

            inicio.countDown();

            int criadas = 0;
            int recusadas = 0;

            for (Future<Boolean> resultado : resultados) {

                if (resultado.get(15, TimeUnit.SECONDS)) {
                    criadas++;
                } else {
                    recusadas++;
                }
            }

            assertEquals(limite, criadas);
            assertEquals(20, recusadas);

            assertEquals(
                    limite,
                    salaService.quantidadeSalas()
            );

        } finally {

            executor.shutdownNow();
        }
    }

    // ==========================================
    // TESTE 2 - LIMPEZA AUTOMÁTICA
    // ==========================================

    @Test
    void deveExecutarLimpezaAutomaticamente()
            throws Exception {

        CriarSalaResponse resposta = cliente1.criarSala(
                CriarSalaRequest.newBuilder()
                        .setNomeCriador("Vitor")
                        .build()
        );

        Sala sala = salaService.buscarSala(
                resposta.getCodigoSala()
        );

        assertNotNull(sala);

        alterarTempo(
                sala,
                "ultimaAtividade",
                ConfiguracaoServidor
                        .TEMPO_SALA_AGUARDANDO_MINUTOS + 1
        );

        aguardarCondicao(
                () -> salaService.buscarSala(
                        resposta.getCodigoSala()
                ) == null,

                ConfiguracaoServidor
                        .INTERVALO_LIMPEZA_SEGUNDOS + 10
        );

        assertEquals(
                0,
                salaService.quantidadeSalas()
        );
    }

    // ==========================================
    // TESTE 3 - TOKEN INVÁLIDO
    // ==========================================

    @Test
    void deveBloquearTokenInvalido() {

        prepararPartida();

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,

                () -> cliente1.consultarEstadoJogo(
                        criarRequest("token-invalido")
                )
        );

        assertEquals(
                Status.Code.PERMISSION_DENIED,
                erro.getStatus().getCode()
        );
    }

    // ==========================================
    // TESTE 4 - TOKEN DE OUTRA SALA
    // ==========================================

    @Test
    void deveBloquearTokenDeOutraSala() {

        prepararPartida();

        CriarSalaResponse outraSala = cliente2.criarSala(
                CriarSalaRequest.newBuilder()
                        .setNomeCriador("OutroJogador")
                        .build()
        );

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,

                () -> cliente2.consultarEstadoJogo(
                        criarRequest(
                                outraSala.getTokenJogador()
                        )
                )
        );

        assertEquals(
                Status.Code.PERMISSION_DENIED,
                erro.getStatus().getCode()
        );
    }

    // ==========================================
    // TESTE 5 - AMBOS DESCONECTADOS
    // ==========================================

    @Test
    void deveEncerrarPartidaComAmbosDesconectados()
            throws Exception {

        prepararPartida();

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        heartbeatJogador1 = false;
        heartbeatJogador2 = false;

        observadorPrincipal1.cancelar();
        observadorPrincipal2.cancelar();

        aguardarCondicao(
                () -> !jogadorConectado("Vitor")
                        && !jogadorConectado("Yago")
                        && consultarEstado().getPartidaPausada(),
                5
        );

        EstadoJogoResponse estadoPausado =
                consultarEstado();

        assertTrue(
                estadoPausado.getPartidaPausada()
        );

        assertEquals(
                2,
                estadoPausado.getJogadoresDesconectadosCount()
        );

        assertFalse(
                estadoPausado.getCompeticaoEncerrada()
        );

        assertTrue(
                estadoPausado
                        .getTempoReconexaoRestanteSegundos() > 0
        );

        executarLimpeza();

        assertSame(
                sala,
                salaService.buscarSala(codigoSala)
        );

        // Aguarda o prazo real de reconexão.

        aguardarCondicao(
                () -> consultarEstado()
                        .getCompeticaoEncerrada(),

                ConfiguracaoServidor
                        .TEMPO_RECONEXAO_SEGUNDOS + 5
        );

        EstadoJogoResponse estadoFinal =
                consultarEstado();

        assertEquals(
                FasePartidaMensagem.ENCERRADA,
                estadoFinal.getFase()
        );

        assertEquals(
                MotivoEncerramentoMensagem.DESCONEXAO,
                estadoFinal.getMotivoEncerramento()
        );

        assertFalse(
                estadoFinal.getPartidaPausada()
        );

        assertTrue(
                estadoFinal.getCampeao().isEmpty()
        );

        assertEquals(
                0,
                estadoFinal.getTempoReconexaoRestanteSegundos()
        );

        // A sala deve permanecer disponível
        // após o encerramento por desconexão.

        executarLimpeza();

        assertSame(
                sala,
                salaService.buscarSala(codigoSala)
        );

        // Simula a expiração do período de retenção.

        alterarTempo(
                sala,
                "competicaoEncerradaDesde",

                ConfiguracaoServidor
                        .TEMPO_SALA_ENCERRADA_DESCONEXAO_MINUTOS + 1
        );

        executarLimpeza();

        assertNull(
                salaService.buscarSala(codigoSala)
        );
    }

    // ==========================================
    // TESTE 6 - RECONEXÃO
    // ==========================================

    @Test
    void devePreservarSalaQuandoJogadorReconectar()
            throws Exception {

        prepararPartida();

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        EstadoJogoResponse estadoInicial =
                consultarEstado();

        heartbeatJogador1 = false;
        heartbeatJogador2 = false;

        observadorPrincipal1.cancelar();
        observadorPrincipal2.cancelar();

        aguardarCondicao(
                () -> !jogadorConectado("Vitor")
                        && !jogadorConectado("Yago")
                        && consultarEstado().getPartidaPausada(),
                5
        );

        assertTrue(
                consultarEstado().getPartidaPausada()
        );

        // Primeiro jogador retorna.

        enviarHeartbeat(cliente1, token1);

        heartbeatJogador1 = true;

        observadorPrincipal1 = new ObservadorEstado();

        observadorPrincipal1.iniciar(
                async1,
                criarRequest(token1)
        );

        aguardarCondicao(
                () -> jogadorConectado("Vitor"),
                5
        );

        // A partida continua pausada,
        // pois Yago ainda está desconectado.

        assertTrue(
                consultarEstado().getPartidaPausada()
        );

        assertFalse(
                jogadorConectado("Yago")
        );

        executarLimpeza();

        assertSame(
                sala,
                salaService.buscarSala(codigoSala)
        );

        // Segundo jogador retorna.

        enviarHeartbeat(cliente2, token2);

        heartbeatJogador2 = true;

        observadorPrincipal2 = new ObservadorEstado();

        observadorPrincipal2.iniciar(
                async2,
                criarRequest(token2)
        );

        aguardarCondicao(
                () -> jogadorConectado("Vitor")
                        && jogadorConectado("Yago")
                        && !consultarEstado().getPartidaPausada(),
                5
        );

        EstadoJogoResponse estadoFinal =
                consultarEstado();

        assertFalse(
                estadoFinal.getPartidaPausada()
        );

        assertFalse(
                estadoFinal.getCompeticaoEncerrada()
        );

        assertEquals(
                0,
                estadoFinal.getJogadoresDesconectadosCount()
        );

        assertEquals(
                0,
                estadoFinal.getTempoReconexaoRestanteSegundos()
        );

        // Verifica se o estado da partida foi preservado.

        assertEquals(
                estadoInicial.getMinhaMaoList(),
                estadoFinal.getMinhaMaoList()
        );

        assertEquals(
                estadoInicial.getPecasMesaList(),
                estadoFinal.getPecasMesaList()
        );

        assertEquals(
                estadoInicial.getJogadorDaVez(),
                estadoFinal.getJogadorDaVez()
        );

        assertEquals(
                estadoInicial.getNumeroRodada(),
                estadoFinal.getNumeroRodada()
        );

        assertEquals(
                estadoInicial.getPecasBaralho(),
                estadoFinal.getPecasBaralho()
        );

        assertEquals(
                estadoInicial.getJogadoresList(),
                estadoFinal.getJogadoresList()
        );

        assertSame(
                sala,
                salaService.buscarSala(codigoSala)
        );
    }

    // ==========================================
    // TESTE 7 - PARTIDA ATIVA
    // ==========================================

    @Test
    void naoDeveRemoverPartidaAtiva()
            throws Exception {

        prepararPartida();

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        aguardarCondicao(
                () -> jogadorConectado("Vitor")
                        && jogadorConectado("Yago"),
                5
        );

        alterarTempo(
                sala,
                "ultimaAtividade",

                ConfiguracaoServidor
                        .TEMPO_INATIVIDADE_MINUTOS - 1
        );

        executarLimpeza();

        assertSame(
                sala,
                salaService.buscarSala(codigoSala)
        );

        assertFalse(
                sala.deveSerRemovida()
        );

        assertFalse(
                consultarEstado().getPartidaPausada()
        );
    }

    // ==========================================
    // TESTE 8 - ENCERRAMENTO DO STREAMING
    // ==========================================

    @Test
    void deveEncerrarStreamsAoRemoverSala()
            throws Exception {

        prepararPartida();

        assertTrue(
                observadorPrincipal1.aguardarPrimeiroEstado()
        );

        assertTrue(
                observadorPrincipal2.aguardarPrimeiroEstado()
        );

        heartbeatJogador1 = false;
        heartbeatJogador2 = false;

        assertTrue(
                salaService.removerSala(codigoSala)
        );

        assertTrue(
                observadorPrincipal1.aguardarEncerramento()
        );

        assertTrue(
                observadorPrincipal2.aguardarEncerramento()
        );

        assertNotNull(observadorPrincipal1.erro);
        assertNotNull(observadorPrincipal2.erro);

        assertEquals(
                Status.Code.NOT_FOUND,

                Status.fromThrowable(
                        observadorPrincipal1.erro
                ).getCode()
        );

        assertEquals(
                Status.Code.NOT_FOUND,

                Status.fromThrowable(
                        observadorPrincipal2.erro
                ).getCode()
        );

        assertNull(
                salaService.buscarSala(codigoSala)
        );
    }

    // ==========================================
    // TESTE 9 - EXCESSO DE REQUISIÇÕES
    // ==========================================

    @Test
    void deveBloquearExcessoDeRequisicoes() {

        prepararPartida();

        StatusRuntimeException erro =
                excederLimiteRequisicoes();

        assertEquals(
                Status.Code.RESOURCE_EXHAUSTED,
                erro.getStatus().getCode()
        );
    }

    // ==========================================
    // TESTE 10 - RECUPERAÇÃO DA COTA
    // ==========================================

    @Test
    void deveLiberarRequisicoesAposEspera()
            throws InterruptedException {

        prepararPartida();

        StatusRuntimeException erro =
                excederLimiteRequisicoes();

        assertEquals(
                Status.Code.RESOURCE_EXHAUSTED,
                erro.getStatus().getCode()
        );

        Thread.sleep(1100);

        assertDoesNotThrow(() ->
                cliente1
                        .withDeadlineAfter(
                                2, TimeUnit.SECONDS
                        )
                        .consultarEstadoJogo(
                                criarRequest(token1)
                        )
        );
    }

    // ==========================================
    // TESTE 11 - LIMITADORES INDEPENDENTES
    // ==========================================

    @Test
    void naoDeveBloquearOutroJogador() {

        prepararPartida();

        StatusRuntimeException erro =
                excederLimiteRequisicoes();

        assertEquals(
                Status.Code.RESOURCE_EXHAUSTED,
                erro.getStatus().getCode()
        );

        assertDoesNotThrow(() ->
                cliente2
                        .withDeadlineAfter(
                                2, TimeUnit.SECONDS
                        )
                        .consultarEstadoJogo(
                                criarRequest(token2)
                        )
        );
    }

    // ==========================================
    // TESTE 12 - DOIS STREAMS SIMULTÂNEOS
    // ==========================================

    @Test
    void devePermitirDoisStreamsPorJogador()
            throws Exception {

        prepararPartida();

        ObservadorEstado segundo =
                new ObservadorEstado();

        try {

            segundo.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    observadorPrincipal1.aguardarPrimeiroEstado()
            );

            assertTrue(
                    segundo.aguardarPrimeiroEstado()
            );

            assertEquals(
                    2,
                    quantidadeStreams(token1)
            );

            assertNull(observadorPrincipal1.erro);
            assertNull(segundo.erro);

            assertFalse(
                    consultarEstado().getPartidaPausada()
            );

        } finally {

            segundo.cancelar();
        }
    }

    // ==========================================
    // TESTE 13 - BLOQUEIO DO TERCEIRO STREAM
    // ==========================================

    @Test
    void deveBloquearTerceiroStream()
            throws Exception {

        prepararPartida();

        ObservadorEstado segundo =
                new ObservadorEstado();

        ObservadorEstado terceiro =
                new ObservadorEstado();

        try {

            segundo.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    observadorPrincipal1.aguardarPrimeiroEstado()
            );

            assertTrue(
                    segundo.aguardarPrimeiroEstado()
            );

            assertEquals(
                    2,
                    quantidadeStreams(token1)
            );

            terceiro.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    terceiro.aguardarEncerramento()
            );

            assertNotNull(terceiro.erro);

            assertEquals(
                    Status.Code.RESOURCE_EXHAUSTED,

                    Status.fromThrowable(
                            terceiro.erro
                    ).getCode()
            );

            assertEquals(
                    2,
                    quantidadeStreams(token1)
            );

            assertNull(observadorPrincipal1.erro);
            assertNull(segundo.erro);

            assertFalse(
                    consultarEstado().getPartidaPausada()
            );

        } finally {

            segundo.cancelar();
            terceiro.cancelar();
        }
    }

    // ==========================================
    // TESTE 14 - LIBERAÇÃO DE VAGA NO STREAMING
    // ==========================================

    @Test
    void deveLiberarVagaAposCancelarStream()
            throws Exception {

        prepararPartida();

        ObservadorEstado segundo =
                new ObservadorEstado();

        ObservadorEstado reconexao =
                new ObservadorEstado();

        try {

            segundo.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    observadorPrincipal1.aguardarPrimeiroEstado()
            );

            assertTrue(
                    segundo.aguardarPrimeiroEstado()
            );

            assertEquals(
                    2,
                    quantidadeStreams(token1)
            );

            segundo.cancelar();

            aguardarCondicao(
                    () -> quantidadeStreams(token1) == 1,
                    5
            );

            // O primeiro stream continua ativo.
            // Portanto, a partida não deve pausar.

            assertFalse(
                    consultarEstado().getPartidaPausada()
            );

            assertTrue(
                    jogadorConectado("Vitor")
            );

            reconexao.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    reconexao.aguardarPrimeiroEstado()
            );

            assertEquals(
                    2,
                    quantidadeStreams(token1)
            );

            assertNull(reconexao.erro);

            assertFalse(
                    consultarEstado().getPartidaPausada()
            );

        } finally {

            segundo.cancelar();
            reconexao.cancelar();
        }
    }

    // ==========================================
    // TESTE 15 - HEARTBEAT EXPIRADO
    // ==========================================

    @Test
    void deveDetectarHeartbeatExpiradoComStreamAberto()
            throws Exception {

        prepararPartida();

        // Interrompe apenas o heartbeat.
        // O stream permanece aberto inicialmente.

        heartbeatJogador1 = false;

        aguardarCondicao(
                () -> !jogadorConectado("Vitor")
                        && consultarEstado().getPartidaPausada(),

                ConfiguracaoServidor
                        .TEMPO_LIMITE_HEARTBEAT_SEGUNDOS + 5
        );

        EstadoJogoResponse estado =
                consultarEstado();

        assertTrue(
                estado.getPartidaPausada()
        );

        assertTrue(
                estado.getJogadoresDesconectadosList()
                        .contains("Vitor")
        );

        assertFalse(
                estado.getJogadoresDesconectadosList()
                        .contains("Yago")
        );

        assertTrue(
                jogadorConectado("Yago")
        );

        assertEquals(
                0,
                quantidadeStreams(token1)
        );

        assertEquals(
                1,
                quantidadeStreams(token2)
        );

        assertTrue(
                observadorPrincipal1.aguardarEncerramento()
        );

        assertNotNull(
                observadorPrincipal1.erro
        );

        assertEquals(
                Status.Code.UNAVAILABLE,

                Status.fromThrowable(
                        observadorPrincipal1.erro
                ).getCode()
        );

        assertNull(
                observadorPrincipal2.erro
        );

        assertTrue(
                estado.getTempoReconexaoRestanteSegundos() > 0
        );
    }

    // ==========================================
    // TESTE 16 - BLOQUEIO DE AÇÕES DURANTE PAUSA
    // ==========================================

    @Test
    void deveBloquearAcoesDurantePartidaPausada()
            throws Exception {

        prepararPartida();

        EstadoJogoResponse estadoInicial =
                consultarEstado();

        heartbeatJogador2 = false;

        observadorPrincipal2.cancelar();

        aguardarCondicao(
                () -> consultarEstado().getPartidaPausada(),
                5
        );

        AcaoSimplesRequest request =
                AcaoSimplesRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(token1)
                        .build();

        // Tenta passar a vez durante a pausa.

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,

                () -> cliente1.passarVez(request)
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        EstadoJogoResponse estadoFinal =
                consultarEstado();

        assertTrue(
                estadoFinal.getPartidaPausada()
        );

        assertEquals(
                estadoInicial.getMinhaMaoList(),
                estadoFinal.getMinhaMaoList()
        );

        assertEquals(
                estadoInicial.getPecasMesaList(),
                estadoFinal.getPecasMesaList()
        );

        assertEquals(
                estadoInicial.getJogadorDaVez(),
                estadoFinal.getJogadorDaVez()
        );

        assertEquals(
                estadoInicial.getPecasBaralho(),
                estadoFinal.getPecasBaralho()
        );

        assertEquals(
                estadoInicial.getNumeroRodada(),
                estadoFinal.getNumeroRodada()
        );
    }

    // ==========================================
    // TESTE 17 - RECONEXÃO APÓS O PRAZO
    // ==========================================

    @Test
    void naoDeveRetomarCompeticaoAposPrazoReconexao()
            throws Exception {

        prepararPartida();

        heartbeatJogador2 = false;

        observadorPrincipal2.cancelar();

        aguardarCondicao(
                () -> consultarEstado().getPartidaPausada(),
                5
        );

        assertTrue(
                consultarEstado()
                        .getJogadoresDesconectadosList()
                        .contains("Yago")
        );

        // Aguarda o prazo real de reconexão.

        aguardarCondicao(
                () -> consultarEstado()
                        .getCompeticaoEncerrada(),

                ConfiguracaoServidor
                        .TEMPO_RECONEXAO_SEGUNDOS + 5
        );

        EstadoJogoResponse estadoEncerrado =
                consultarEstado();

        assertEquals(
                MotivoEncerramentoMensagem.DESCONEXAO,
                estadoEncerrado.getMotivoEncerramento()
        );

        assertFalse(
                estadoEncerrado.getPartidaPausada()
        );

        // Yago retorna após o prazo.

        enviarHeartbeat(cliente2, token2);

        heartbeatJogador2 = true;

        observadorPrincipal2 = new ObservadorEstado();

        observadorPrincipal2.iniciar(
                async2,
                criarRequest(token2)
        );

        assertTrue(
                observadorPrincipal2.aguardarPrimeiroEstado()
        );

        EstadoJogoResponse estadoFinal = cliente2
                .withDeadlineAfter(
                        2, TimeUnit.SECONDS
                )
                .consultarEstadoJogo(
                        criarRequest(token2)
                );

        assertTrue(
                estadoFinal.getCompeticaoEncerrada()
        );

        assertEquals(
                FasePartidaMensagem.ENCERRADA,
                estadoFinal.getFase()
        );

        assertEquals(
                MotivoEncerramentoMensagem.DESCONEXAO,
                estadoFinal.getMotivoEncerramento()
        );

        assertFalse(
                estadoFinal.getPartidaPausada()
        );

        assertTrue(
                estadoFinal.getCampeao().isEmpty()
        );

        assertEquals(
                0,
                estadoFinal.getTempoReconexaoRestanteSegundos()
        );

        // Ambos devem receber o encerramento.

        EstadoJogoResponse estadoVitor =
                consultarEstado();

        assertTrue(
                estadoVitor.getCompeticaoEncerrada()
        );

        assertEquals(
                MotivoEncerramentoMensagem.DESCONEXAO,
                estadoVitor.getMotivoEncerramento()
        );

        assertNotNull(
                salaService.buscarSala(codigoSala)
        );
    }

    // ==========================================
    // AUXILIAR - PREPARAÇÃO DA PARTIDA
    // ==========================================

    private void prepararPartida() {

        CriarSalaResponse criacao = cliente1.criarSala(
                CriarSalaRequest.newBuilder()
                        .setNomeCriador("Vitor")
                        .build()
        );

        codigoSala = criacao.getCodigoSala();
        token1 = criacao.getTokenJogador();

        EntrarSalaResponse entrada = cliente2.entrarSala(
                EntrarSalaRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setNomeJogador("Yago")
                        .build()
        );

        token2 = entrada.getTokenJogador();

        // Registra os heartbeats iniciais.

        enviarHeartbeat(cliente1, token1);
        enviarHeartbeat(cliente2, token2);

        // Abre os streams antes de iniciar a partida.

        observadorPrincipal1 = new ObservadorEstado();
        observadorPrincipal2 = new ObservadorEstado();

        observadorPrincipal1.iniciar(
                async1,
                criarRequest(token1)
        );

        observadorPrincipal2.iniciar(
                async2,
                criarRequest(token2)
        );

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        try {

            aguardarCondicao(
                    sala::podeIniciar,
                    5
            );

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new AssertionError(
                    "Espera pelas conexões interrompida.",
                    e
            );
        }

        assertTrue(sala.podeIniciar());

        IniciarPartidaResponse resposta =
                cliente1.iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(token1)
                                .build()
                );

        assertTrue(resposta.getIniciada());

        iniciarHeartbeats();

        try {

            assertTrue(
                    observadorPrincipal1.aguardarPrimeiroEstado(),
                    "Vitor não recebeu o estado inicial."
            );

            assertTrue(
                    observadorPrincipal2.aguardarPrimeiroEstado(),
                    "Yago não recebeu o estado inicial."
            );

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new AssertionError(
                    "Espera pelo estado inicial interrompida.",
                    e
            );
        }

        assertEquals(
                1,
                quantidadeStreams(token1)
        );

        assertEquals(
                1,
                quantidadeStreams(token2)
        );

        assertFalse(
                consultarEstado().getPartidaPausada()
        );
    }

    // ==========================================
    // AUXILIAR - CRIAÇÃO DE REQUEST
    // ==========================================

    private EstadoJogoRequest criarRequest(String token) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(token)
                .build();
    }

    // ==========================================
    // AUXILIAR - CONSULTA DE ESTADO
    // ==========================================

    private EstadoJogoResponse consultarEstado() {

        return cliente1
                .withDeadlineAfter(
                        2, TimeUnit.SECONDS
                )
                .consultarEstadoJogo(
                        criarRequest(token1)
                );
    }

    // ==========================================
    // AUXILIAR - VERIFICAR CONEXÃO
    // ==========================================

    private boolean jogadorConectado(String nome) {

        return consultarEstado()
                .getJogadoresList()
                .stream()
                .filter(jogador ->
                        jogador.getNome().equals(nome)
                )
                .anyMatch(
                        JogadorMensagem::getConectado
                );
    }

    // ==========================================
    // AUXILIAR - ENVIAR HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token) {

        HeartbeatResponse resposta = cliente
                .withDeadlineAfter(
                        2, TimeUnit.SECONDS
                )
                .heartbeat(
                        AcaoSimplesRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenJogador(token)
                                .build()
                );

        assertTrue(
                resposta.getRecebido()
        );
    }

    // ==========================================
    // AUXILIAR - HEARTBEAT PERIÓDICO
    // ==========================================

    private void enviarHeartbeatPeriodico(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token) {

        try {

            enviarHeartbeat(cliente, token);

        } catch (StatusRuntimeException e) {

            Status.Code codigo =
                    e.getStatus().getCode();

            // O bloqueio de requisições e a remoção
            // de salas são provocados intencionalmente
            // em determinados testes.

            if (codigo != Status.Code.RESOURCE_EXHAUSTED
                    && codigo != Status.Code.NOT_FOUND) {

                erroHeartbeat.compareAndSet(
                        null,
                        e
                );
            }

        } catch (RuntimeException | AssertionError e) {

            erroHeartbeat.compareAndSet(
                    null,
                    e
            );
        }
    }

    // ==========================================
    // AUXILIAR - INICIAR HEARTBEATS
    // ==========================================

    private void iniciarHeartbeats() {

        executorHeartbeat =
                Executors.newScheduledThreadPool(2);

        executorHeartbeat.scheduleAtFixedRate(
                () -> {

                    if (heartbeatJogador1) {

                        enviarHeartbeatPeriodico(
                                cliente1,
                                token1
                        );
                    }
                },

                ConfiguracaoServidor
                        .INTERVALO_HEARTBEAT_SEGUNDOS,

                ConfiguracaoServidor
                        .INTERVALO_HEARTBEAT_SEGUNDOS,

                TimeUnit.SECONDS
        );

        executorHeartbeat.scheduleAtFixedRate(
                () -> {

                    if (heartbeatJogador2) {

                        enviarHeartbeatPeriodico(
                                cliente2,
                                token2
                        );
                    }
                },

                ConfiguracaoServidor
                        .INTERVALO_HEARTBEAT_SEGUNDOS,

                ConfiguracaoServidor
                        .INTERVALO_HEARTBEAT_SEGUNDOS,

                TimeUnit.SECONDS
        );
    }

    // ==========================================
    // AUXILIAR - ALTERAR TEMPO
    // ==========================================

    private void alterarTempo(
            Sala sala,
            String atributo,
            long minutos
    ) throws Exception {

        Field campo = Sala.class
                .getDeclaredField(atributo);

        campo.setAccessible(true);

        long instante = System.nanoTime()
                - TimeUnit.MINUTES.toNanos(minutos);

        synchronized (sala) {

            campo.set(sala, instante);
        }
    }

    // ==========================================
    // AUXILIAR - EXECUTAR LIMPEZA
    // ==========================================

    private void executarLimpeza()
            throws Exception {

        Method metodo = SalaService.class
                .getDeclaredMethod(
                        "limparSalasExpiradas"
                );

        metodo.setAccessible(true);

        metodo.invoke(salaService);
    }

    // ==========================================
    // AUXILIAR - AGUARDAR CONDIÇÃO
    // ==========================================

    private void aguardarCondicao(
            BooleanSupplier condicao,
            long segundos
    ) throws InterruptedException {

        long inicio = System.nanoTime();

        long limite = TimeUnit.SECONDS
                .toNanos(segundos);

        while (System.nanoTime() - inicio < limite) {

            if (condicao.getAsBoolean()) {

                return;
            }

            Thread.sleep(500);
        }

        assertTrue(
                condicao.getAsBoolean(),
                "A condição não foi atendida dentro do prazo."
        );
    }

    // ==========================================
    // AUXILIAR - EXCEDER LIMITE DE REQUISIÇÕES
    // ==========================================

    private StatusRuntimeException excederLimiteRequisicoes() {

        for (int i = 0; i < 500; i++) {

            try {

                cliente1
                        .withDeadlineAfter(
                                2, TimeUnit.SECONDS
                        )
                        .consultarEstadoJogo(
                                criarRequest(token1)
                        );

            } catch (StatusRuntimeException e) {

                assertEquals(
                        Status.Code.RESOURCE_EXHAUSTED,
                        e.getStatus().getCode()
                );

                return e;
            }
        }

        throw new AssertionError(
                "O servidor não bloqueou o excesso de requisições."
        );
    }

    // ==========================================
    // AUXILIAR - QUANTIDADE DE STREAMS ATIVOS
    // ==========================================

    private long quantidadeStreams(String token) {

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        try {

            Method metodo = Sala.class.getDeclaredMethod(
                    "quantidadeStreamsAtivos",
                    String.class
            );

            metodo.setAccessible(true);

            synchronized (sala) {

                return (Long) metodo.invoke(
                        sala,
                        token
                );
            }

        } catch (ReflectiveOperationException e) {

            throw new AssertionError(
                    "Não foi possível consultar os streams.",
                    e
            );
        }
    }

    // ==========================================
    // OBSERVADOR DO STREAMING
    // ==========================================

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private Context.CancellableContext contexto;

        private final CountDownLatch encerramento =
                new CountDownLatch(1);

        private final CountDownLatch primeiroEstado =
                new CountDownLatch(1);

        private volatile Throwable erro;

        private volatile EstadoJogoResponse ultimoEstado;

        void iniciar(
                DesceUmaServiceGrpc.DesceUmaServiceStub stub,
                EstadoJogoRequest request
        ) {

            contexto = Context.current()
                    .withCancellation();

            contexto.run(
                    () -> stub.acompanharJogo(
                            request,
                            this
                    )
            );
        }

        void cancelar() {

            if (contexto != null) {

                contexto.cancel(null);
            }
        }

        boolean aguardarEncerramento()
                throws InterruptedException {

            return encerramento.await(
                    5,
                    TimeUnit.SECONDS
            );
        }

        boolean aguardarPrimeiroEstado()
                throws InterruptedException {

            return primeiroEstado.await(
                    5,
                    TimeUnit.SECONDS
            );
        }

        EstadoJogoResponse getUltimoEstado() {

            return ultimoEstado;
        }

        @Override
        public void onNext(EstadoJogoResponse estado) {

            ultimoEstado = estado;

            primeiroEstado.countDown();
        }

        @Override
        public void onError(Throwable throwable) {

            erro = throwable;

            encerramento.countDown();
        }

        @Override
        public void onCompleted() {

            encerramento.countDown();
        }
    }
}