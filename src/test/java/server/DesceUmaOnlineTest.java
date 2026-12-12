
package server;

import br.com.dominando.grpc.*;
import br.com.dominando.server.ConfiguracaoServidor;

import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(
        named = "desceuma.online",
        matches = "true"
)
class DesceUmaOnlineTest {

    private static final String HOST = "glaring-surging-saga.ngrok-free.dev";

    private static final int PORTA = 443;

    private ManagedChannel canal1;
    private ManagedChannel canal2;

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente1;
    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente2;

    private DesceUmaServiceGrpc.DesceUmaServiceStub async1;
    private DesceUmaServiceGrpc.DesceUmaServiceStub async2;

    private String codigoSala;
    private String token1;
    private String token2;

    private ObservadorEstado observador1;
    private ObservadorEstado observador2;

    private ScheduledExecutorService executorHeartbeat;

    private volatile boolean heartbeatJogador1 = true;
    private volatile boolean heartbeatJogador2 = true;

    private final AtomicReference<Throwable> erroHeartbeat =
            new AtomicReference<>();

    // CONFIGURAÇÃO DOS CLIENTES //

    @BeforeEach
    void configurar() {

        canal1 = criarCanal();
        canal2 = criarCanal();

        cliente1 = DesceUmaServiceGrpc
                .newBlockingStub(canal1);

        cliente2 = DesceUmaServiceGrpc
                .newBlockingStub(canal2);

        async1 = DesceUmaServiceGrpc.newStub(canal1);
        async2 = DesceUmaServiceGrpc.newStub(canal2);
    }

    // ENCERRAMENTO DOS CLIENTES //

    @AfterEach
    void finalizar() throws InterruptedException {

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

        if (observador1 != null) {
            observador1.cancelar();
        }

        if (observador2 != null) {
            observador2.cancelar();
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

        assertNull(
                erroHeartbeat.get(),
                "Ocorreu uma falha no envio de heartbeat."
        );
    }

    // ==========================================
    // TESTE 1 - CRIAR SALA
    // ==========================================

    @Test
    void deveCriarSalaPelaInternet() {

        criarSala();

        assertNotNull(codigoSala);
        assertNotNull(token1);

        assertFalse(codigoSala.isBlank());
        assertFalse(token1.isBlank());

        assertEquals(6, codigoSala.length());

        System.out.println(
                "[ONLINE] Sala criada: " + codigoSala
        );
    }

    // ==========================================
    // TESTE 2 - ENTRAR NA SALA
    // ==========================================

    @Test
    void deveEntrarNaSalaPelaInternet() {

        criarSala();
        entrarNaSala();

        assertNotNull(token2);

        assertFalse(token2.isBlank());

        assertNotEquals(token1, token2);

        System.out.println(
                "[ONLINE] Segundo jogador entrou na sala."
        );
    }

    // ==========================================
    // TESTE 3 - INICIAR PARTIDA
    // ==========================================

    @Test
    void deveIniciarPartidaPelaInternet()
            throws Exception {

        prepararPartida();

        EstadoJogoResponse estado =
                consultarEstado(cliente1, token1);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                estado.getFase()
        );

        assertEquals(1, estado.getNumeroRodada());

        assertEquals(2, estado.getJogadoresCount());

        assertFalse(estado.getPartidaPausada());

        assertFalse(estado.getCompeticaoEncerrada());

        assertTrue(
                estado.getJogadoresList()
                        .stream()
                        .allMatch(JogadorMensagem::getConectado)
        );

        System.out.println(
                "[ONLINE] Partida iniciada com sucesso."
        );
    }

    // ==========================================
    // TESTE 4 - CONSULTAR ESTADO
    // ==========================================

    @Test
    void deveConsultarEstadoPelaInternet()
            throws Exception {

        prepararPartida();

        EstadoJogoResponse estado1 =
                consultarEstado(cliente1, token1);

        EstadoJogoResponse estado2 =
                consultarEstado(cliente2, token2);

        assertNotNull(estado1);
        assertNotNull(estado2);

        assertEquals(2, estado1.getJogadoresCount());
        assertEquals(2, estado2.getJogadoresCount());

        assertEquals(7, estado1.getMinhaMaoCount());
        assertEquals(7, estado2.getMinhaMaoCount());

        assertTrue(
                estado1.getJogadoresList()
                        .stream()
                        .anyMatch(j ->
                                j.getNome().equals("Vitor"))
        );

        assertTrue(
                estado2.getJogadoresList()
                        .stream()
                        .anyMatch(j ->
                                j.getNome().equals("Yago"))
        );

        assertEquals(
                estado1.getJogadorDaVez(),
                estado2.getJogadorDaVez()
        );

        assertEquals(
                estado1.getPecasMesaList(),
                estado2.getPecasMesaList()
        );

        assertEquals(
                estado1.getPecasBaralho(),
                estado2.getPecasBaralho()
        );

        assertFalse(estado1.getPartidaPausada());
        assertFalse(estado2.getPartidaPausada());

        // Verifica a privacidade das mãos.

        for (PecaMensagem peca :
                estado1.getMinhaMaoList()) {

            assertFalse(
                    estado2.getMinhaMaoList()
                            .contains(peca)
            );
        }

        System.out.println(
                "[ONLINE] Ambos receberam o estado do jogo."
        );

        System.out.println(
                "[ONLINE] Estado sincronizado."
        );

        System.out.println(
                "[ONLINE] Privacidade das mãos preservada."
        );
    }

    // ==========================================
    // TESTE 5 - STREAMING
    // ==========================================

    @Test
    void deveReceberStreamingPelaInternet()
            throws Exception {

        prepararPartida();

        assertTrue(
                observador1.aguardarPrimeiroEstado()
        );

        assertTrue(
                observador2.aguardarPrimeiroEstado()
        );

        aguardarPresenca(true, true);

        assertNull(observador1.erro);
        assertNull(observador2.erro);

        assertNotNull(observador1.ultimoEstado);
        assertNotNull(observador2.ultimoEstado);

        EstadoJogoResponse estado1 =
                observador1.aguardarEstado(
                        estado -> !estado.getPartidaPausada()
                                && estado.getJogadoresCount() == 2
                                && estado.getJogadoresList()
                                .stream()
                                .allMatch(JogadorMensagem::getConectado),
                        10
                );

        EstadoJogoResponse estado2 =
                observador2.aguardarEstado(
                        estado -> !estado.getPartidaPausada()
                                && estado.getJogadoresCount() == 2
                                && estado.getJogadoresList()
                                .stream()
                                .allMatch(JogadorMensagem::getConectado),
                        10
                );

        assertEquals(
                estado1.getNumeroRodada(),
                estado2.getNumeroRodada()
        );

        assertEquals(
                estado1.getJogadorDaVez(),
                estado2.getJogadorDaVez()
        );

        assertEquals(
                estado1.getPecasMesaList(),
                estado2.getPecasMesaList()
        );

        assertEquals(7, estado1.getMinhaMaoCount());
        assertEquals(7, estado2.getMinhaMaoCount());

        System.out.println(
                "[ONLINE] Streaming funcionando."
        );

        System.out.println(
                "[ONLINE] Ambos os jogadores sincronizados."
        );
    }

    // ==========================================
    // TESTE 6 - DESCONEXÃO E RECONEXÃO
    // ==========================================

    @Test
    void deveReconectarJogadorPelaInternet()
            throws Exception {

        prepararPartida();

        EstadoJogoResponse antes1 =
                consultarEstado(cliente1, token1);

        EstadoJogoResponse antes2 =
                consultarEstado(cliente2, token2);

        // Interrompe o heartbeat e o streaming
        // do primeiro jogador.

        heartbeatJogador1 = false;

        observador1.cancelar();

        EstadoJogoResponse pausado =
                aguardarPresenca(false, true);

        assertTrue(pausado.getPartidaPausada());

        assertFalse(pausado.getCompeticaoEncerrada());

        assertEquals(
                1,
                pausado.getJogadoresDesconectadosCount()
        );

        assertTrue(
                pausado.getJogadoresDesconectadosList()
                        .contains("Vitor")
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos() > 0
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos()
                        <= ConfiguracaoServidor.TEMPO_RECONEXAO_SEGUNDOS
        );

        System.out.println(
                "[ONLINE] Jogador desconectado."
        );

        System.out.println(
                "[ONLINE] Competição pausada."
        );

        // Confirma que o segundo jogador recebeu
        // a pausa através do streaming.

        observador2.aguardarEstado(
                estado -> estado.getPartidaPausada()
                        && estado.getJogadoresDesconectadosList()
                        .contains("Vitor"),
                10
        );

        // Verifica o bloqueio das ações durante a pausa.

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> cliente2
                        .withDeadlineAfter(
                                10, TimeUnit.SECONDS
                        )
                        .passarVez(
                                AcaoSimplesRequest.newBuilder()
                                        .setCodigoSala(codigoSala)
                                        .setTokenJogador(token2)
                                        .build()
                        )
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );

        System.out.println(
                "[ONLINE] Ações bloqueadas durante a pausa."
        );

        Thread.sleep(1500);

        // Reconecta com o mesmo token e código de sala.

        enviarHeartbeat(cliente1, token1);

        heartbeatJogador1 = true;

        observador1 = new ObservadorEstado();

        observador1.iniciar(
                async1,
                criarRequest(token1)
        );

        assertTrue(
                observador1.aguardarPrimeiroEstado()
        );

        EstadoJogoResponse retomado =
                aguardarPresenca(true, true);

        assertFalse(retomado.getPartidaPausada());

        assertFalse(retomado.getCompeticaoEncerrada());

        assertEquals(
                0,
                retomado.getJogadoresDesconectadosCount()
        );

        assertEquals(
                0L,
                retomado.getTempoReconexaoRestanteSegundos()
        );

        EstadoJogoResponse depois1 =
                observador1.aguardarEstado(
                        estado -> !estado.getPartidaPausada()
                                && estado.getJogadoresCount() == 2
                                && estado.getJogadoresList()
                                .stream()
                                .allMatch(JogadorMensagem::getConectado),
                        10
                );

        EstadoJogoResponse depois2 =
                consultarEstado(cliente2, token2);

        verificarEstadoPreservado(
                antes1,
                depois1
        );

        verificarEstadoPreservado(
                antes2,
                depois2
        );

        assertNull(observador1.erro);
        assertNull(observador2.erro);

        System.out.println(
                "[ONLINE] Jogador reconectado."
        );

        System.out.println(
                "[ONLINE] Competição retomada."
        );

        System.out.println(
                "[ONLINE] Estado dos jogadores preservado."
        );
    }

    // ==========================================
    // TESTE 7 - RATE LIMITING
    // ==========================================

    @Test
    void deveBloquearExcessoDeRequisicoesPelaInternet()
            throws Exception {

        prepararPartida();

        ExecutorService executor =
                Executors.newFixedThreadPool(5);

        CountDownLatch inicio =
                new CountDownLatch(1);

        int permitidas = 0;
        int bloqueadas = 0;

        List<Future<Boolean>> resultados =
                new ArrayList<>();

        // Aguarda a janela das requisições
        // utilizadas durante a configuração.

        Thread.sleep(1100);

        try {

            for (int i = 0; i < 60; i++) {

                resultados.add(executor.submit(() -> {

                    inicio.await();

                    try {

                        consultarEstado(cliente1, token1);

                        return true;

                    } catch (StatusRuntimeException e) {

                        System.err.println(
                                "[ONLINE] Código: "
                                        + e.getStatus().getCode()
                        );

                        System.err.println(
                                "[ONLINE] Descrição: "
                                        + e.getStatus().getDescription()
                        );

                        if (e.getCause() != null) {

                            System.err.println(
                                    "[ONLINE] Causa: "
                                            + e.getCause()
                            );
                        }

                        assertEquals(
                                Status.Code.RESOURCE_EXHAUSTED,
                                e.getStatus().getCode(),
                                e.getStatus().getDescription()
                        );

                        return false;
                    }
                }));
            }

            inicio.countDown();

            for (Future<Boolean> resultado : resultados) {

                if (resultado.get(15, TimeUnit.SECONDS)) {

                    permitidas++;

                } else {

                    bloqueadas++;
                }
            }

            assertEquals(
                    60,
                    permitidas + bloqueadas
            );

            assertTrue(permitidas > 0);

            assertTrue(
                    bloqueadas > 0,
                    "Nenhuma requisição foi bloqueada."
            );

            System.out.println(
                    "[ONLINE] Permitidas: " + permitidas
            );

            System.out.println(
                    "[ONLINE] Bloqueadas: " + bloqueadas
            );

            // O segundo jogador não deve ser prejudicado.

            assertDoesNotThrow(() ->
                    consultarEstado(cliente2, token2)
            );

            System.out.println(
                    "[ONLINE] Segundo jogador não foi afetado."
            );

            // Aguarda a recuperação da cota.

            Thread.sleep(1100);

            assertDoesNotThrow(() ->
                    consultarEstado(cliente1, token1)
            );

            // Garante a recuperação do heartbeat
            // caso tenha sido limitado durante a carga.

            enviarHeartbeat(cliente1, token1);

            aguardarPresenca(true, true);

            System.out.println(
                    "[ONLINE] Cota de requisições recuperada."
            );

            System.out.println(
                    "[ONLINE] Rate Limiting funcionando."
            );

        } finally {

            executor.shutdownNow();

            executor.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }
    }

    // ==========================================
    // TESTE 8 - LIMITE DE STREAMS
    // ==========================================

    @Test
    void deveBloquearTerceiroStreamPelaInternet()
            throws Exception {

        prepararPartida();

        // O primeiro stream já está aberto
        // desde a configuração da partida.

        ObservadorEstado segundo =
                new ObservadorEstado();

        ObservadorEstado terceiro =
                new ObservadorEstado();

        try {

            assertTrue(
                    observador1.aguardarPrimeiroEstado()
            );

            // Abre o segundo stream do primeiro jogador.

            segundo.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(
                    segundo.aguardarPrimeiroEstado()
            );

            assertNull(segundo.erro);

            System.out.println(
                    "[ONLINE] Segundo stream permitido."
            );

            // Tenta abrir o terceiro stream.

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

            assertNull(terceiro.ultimoEstado);

            assertNull(observador1.erro);
            assertNull(segundo.erro);

            System.out.println(
                    "[ONLINE] Terceiro stream bloqueado."
            );

            // O segundo jogador já possui
            // seu próprio stream ativo.

            assertTrue(
                    observador2.aguardarPrimeiroEstado()
            );

            assertNull(observador2.erro);

            // Verifica se o segundo jogador também
            // consegue abrir seu segundo stream.

            ObservadorEstado outroJogador =
                    new ObservadorEstado();

            try {

                outroJogador.iniciar(
                        async2,
                        criarRequest(token2)
                );

                assertTrue(
                        outroJogador.aguardarPrimeiroEstado()
                );

                assertNull(outroJogador.erro);

                System.out.println(
                        "[ONLINE] Outro jogador não foi afetado."
                );

            } finally {

                outroJogador.cancelar();
            }

            EstadoJogoResponse estado =
                    aguardarPresenca(true, true);

            assertFalse(estado.getPartidaPausada());

            assertFalse(estado.getCompeticaoEncerrada());

        } finally {

            segundo.cancelar();
            terceiro.cancelar();
        }
    }

    // ==========================================
    // MÉTODOS AUXILIARES
    // ==========================================

    private ManagedChannel criarCanal() {

        return ManagedChannelBuilder
                .forAddress(HOST, PORTA)
                .useTransportSecurity()
                .build();
    }

    private void criarSala() {

        CriarSalaResponse resposta = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .criarSala(
                        CriarSalaRequest.newBuilder()
                                .setNomeCriador("Vitor")
                                .build()
                );

        codigoSala = resposta.getCodigoSala();

        token1 = resposta.getTokenJogador();
    }

    private void entrarNaSala() {

        EntrarSalaResponse resposta = cliente2
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .entrarSala(
                        EntrarSalaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setNomeJogador("Yago")
                                .build()
                );

        token2 = resposta.getTokenJogador();
    }

    // ==========================================
    // HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token) {

        HeartbeatResponse resposta = cliente
                .withDeadlineAfter(3, TimeUnit.SECONDS)
                .heartbeat(
                        AcaoSimplesRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenJogador(token)
                                .build()
                );

        assertTrue(resposta.getRecebido());
    }

    private void enviarHeartbeatPeriodico(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token) {

        try {

            enviarHeartbeat(cliente, token);

        } catch (StatusRuntimeException erro) {

            // Durante o teste de rate limiting,
            // um heartbeat também pode ser limitado.

            if (erro.getStatus().getCode()
                    == Status.Code.RESOURCE_EXHAUSTED) {

                return;
            }

            erroHeartbeat.compareAndSet(null, erro);

        } catch (RuntimeException | AssertionError erro) {

            erroHeartbeat.compareAndSet(null, erro);
        }
    }

    private void iniciarHeartbeats() {

        enviarHeartbeat(cliente1, token1);
        enviarHeartbeat(cliente2, token2);

        executorHeartbeat =
                Executors.newScheduledThreadPool(2);

        int intervalo =
                ConfiguracaoServidor.INTERVALO_HEARTBEAT_SEGUNDOS;

        executorHeartbeat.scheduleAtFixedRate(
                () -> {

                    if (heartbeatJogador1) {

                        enviarHeartbeatPeriodico(
                                cliente1,
                                token1
                        );
                    }
                },
                intervalo,
                intervalo,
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
                intervalo,
                intervalo,
                TimeUnit.SECONDS
        );
    }

    // ==========================================
    // PREPARAÇÃO DA PARTIDA
    // ==========================================

    private void prepararPartida()
            throws InterruptedException {

        criarSala();
        entrarNaSala();

        iniciarHeartbeats();

        observador1 = new ObservadorEstado();
        observador2 = new ObservadorEstado();

        observador1.iniciar(
                async1,
                criarRequest(token1)
        );

        observador2.iniciar(
                async2,
                criarRequest(token2)
        );

        aguardarInicioDisponivel();

        IniciarPartidaResponse resposta = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(token1)
                                .build()
                );

        assertTrue(resposta.getIniciada());

        assertTrue(
                observador1.aguardarPrimeiroEstado(),
                "Primeiro jogador não recebeu o estado inicial."
        );

        assertTrue(
                observador2.aguardarPrimeiroEstado(),
                "Segundo jogador não recebeu o estado inicial."
        );

        aguardarPresenca(true, true);

        System.out.println(
                "[ONLINE] Sala preparada: " + codigoSala
        );

        System.out.println(
                "[ONLINE] Ambos os jogadores conectados."
        );
    }

    private void aguardarInicioDisponivel()
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(15);

        while (System.nanoTime() - prazo < 0) {

            ConsultarSalaResponse resposta = cliente1
                    .withDeadlineAfter(5, TimeUnit.SECONDS)
                    .consultarSala(
                            ConsultarSalaRequest.newBuilder()
                                    .setCodigoSala(codigoSala)
                                    .setTokenJogador(token1)
                                    .build()
                    );

            if (resposta.getPodeIniciar()) {
                return;
            }

            if (observador1.erro != null) {

                fail(
                        "Falha no stream do primeiro jogador.",
                        observador1.erro
                );
            }

            if (observador2.erro != null) {

                fail(
                        "Falha no stream do segundo jogador.",
                        observador2.erro
                );
            }

            Thread.sleep(500);
        }

        fail(
                "Os jogadores não ficaram disponíveis "
                        + "para iniciar a partida."
        );
    }

    // ==========================================
    // CONSULTA DE ESTADO
    // ==========================================

    private EstadoJogoRequest criarRequest(String token) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(token)
                .build();
    }

    private EstadoJogoResponse consultarEstado(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token) {

        return cliente
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .consultarEstadoJogo(
                        criarRequest(token)
                );
    }

    private EstadoJogoResponse aguardarPresenca(
            boolean esperado1,
            boolean esperado2)
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(15);

        EstadoJogoResponse ultimoEstado = null;

        while (System.nanoTime() - prazo < 0) {

            ultimoEstado =
                    consultarEstado(cliente2, token2);

            boolean conectado1 =
                    ultimoEstado.getJogadoresList()
                            .stream()
                            .filter(j ->
                                    j.getNome().equals("Vitor"))
                            .anyMatch(
                                    JogadorMensagem::getConectado
                            );

            boolean conectado2 =
                    ultimoEstado.getJogadoresList()
                            .stream()
                            .filter(j ->
                                    j.getNome().equals("Yago"))
                            .anyMatch(
                                    JogadorMensagem::getConectado
                            );

            boolean deveEstarPausada =
                    !esperado1 || !esperado2;

            if (conectado1 == esperado1
                    && conectado2 == esperado2
                    && ultimoEstado.getPartidaPausada()
                    == deveEstarPausada
                    && !ultimoEstado.getCompeticaoEncerrada()) {

                return ultimoEstado;
            }

            Thread.sleep(500);
        }

        fail(
                "O estado de conexão esperado não foi recebido."
                        + "\nÚltimo estado: " + ultimoEstado
        );

        return null;
    }

    // ==========================================
    // PRESERVAÇÃO DO ESTADO
    // ==========================================

    private void verificarEstadoPreservado(
            EstadoJogoResponse antes,
            EstadoJogoResponse depois) {

        assertEquals(
                antes.getNumeroRodada(),
                depois.getNumeroRodada()
        );

        assertEquals(
                antes.getFase(),
                depois.getFase()
        );

        assertEquals(
                antes.getMinhaMaoList(),
                depois.getMinhaMaoList()
        );

        assertEquals(
                antes.getPecasMesaList(),
                depois.getPecasMesaList()
        );

        assertEquals(
                antes.getPecasBaralho(),
                depois.getPecasBaralho()
        );

        assertEquals(
                antes.getJogadorDaVez(),
                depois.getJogadorDaVez()
        );

        assertEquals(
                antes.getMeuPetisco(),
                depois.getMeuPetisco()
        );

        assertEquals(
                antes.getJogadoresCount(),
                depois.getJogadoresCount()
        );

        for (JogadorMensagem jogadorAntes :
                antes.getJogadoresList()) {

            JogadorMensagem jogadorDepois =
                    depois.getJogadoresList()
                            .stream()
                            .filter(j ->
                                    j.getNome().equals(
                                            jogadorAntes.getNome()
                                    ))
                            .findFirst()
                            .orElseThrow();

            assertEquals(
                    jogadorAntes.getPontuacao(),
                    jogadorDepois.getPontuacao()
            );

            assertEquals(
                    jogadorAntes.getVitorias(),
                    jogadorDepois.getVitorias()
            );

            assertEquals(
                    jogadorAntes.getGatos(),
                    jogadorDepois.getGatos()
            );

            assertEquals(
                    jogadorAntes.getPontosPetiscos(),
                    jogadorDepois.getPontosPetiscos()
            );

            assertEquals(
                    jogadorAntes.getQuantidadePecas(),
                    jogadorDepois.getQuantidadePecas()
            );
        }
    }

    // ==========================================
    // OBSERVADOR DO STREAMING
    // ==========================================

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private Context.CancellableContext contexto;

        private final CountDownLatch primeiroEstado =
                new CountDownLatch(1);

        private final CountDownLatch encerramento =
                new CountDownLatch(1);

        private volatile EstadoJogoResponse ultimoEstado;

        private volatile Throwable erro;

        void iniciar(
                DesceUmaServiceGrpc.DesceUmaServiceStub stub,
                EstadoJogoRequest request) {

            contexto = Context.current()
                    .withCancellation();

            contexto.run(() ->
                    stub.acompanharJogo(request, this)
            );
        }

        void cancelar() {

            if (contexto != null) {

                contexto.cancel(null);
            }
        }

        boolean aguardarPrimeiroEstado()
                throws InterruptedException {

            return primeiroEstado.await(
                    15, TimeUnit.SECONDS
            );
        }

        boolean aguardarEncerramento()
                throws InterruptedException {

            return encerramento.await(
                    15, TimeUnit.SECONDS
            );
        }

        EstadoJogoResponse aguardarEstado(
                Predicate<EstadoJogoResponse> condicao,
                int segundos)
                throws InterruptedException {

            long prazo = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(segundos);

            while (System.nanoTime() - prazo < 0) {

                if (erro != null) {

                    fail(
                            "Erro no streaming.",
                            erro
                    );
                }

                EstadoJogoResponse estado = ultimoEstado;

                if (estado != null
                        && condicao.test(estado)) {

                    return estado;
                }

                Thread.sleep(100);
            }

            fail(
                    "Estado esperado não recebido pelo streaming."
            );

            return null;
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
