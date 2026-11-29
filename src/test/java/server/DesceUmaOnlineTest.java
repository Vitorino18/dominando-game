package server;

import br.com.dominando.grpc.*;

import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;

import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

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

    @AfterEach
    void finalizar() throws InterruptedException {

        canal1.shutdownNow();
        canal2.shutdownNow();

        canal1.awaitTermination(5, TimeUnit.SECONDS);
        canal2.awaitTermination(5, TimeUnit.SECONDS);
    }

    // ==========================================
    // TESTE 1 - CRIAR SALA
    // ==========================================

    @Test
    void deveCriarSalaPelaInternet() {

        criarSala();

        assertFalse(codigoSala.isBlank());
        assertFalse(token1.isBlank());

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
    void deveIniciarPartidaPelaInternet() {

        prepararPartida();

        System.out.println(
                "[ONLINE] Partida iniciada com sucesso."
        );
    }

    // ==========================================
    // TESTE 4 - CONSULTAR ESTADO
    // ==========================================

    @Test
    void deveConsultarEstadoPelaInternet() {

        prepararPartida();

        EstadoJogoResponse estado1 =
                consultarEstado(cliente1, token1);

        EstadoJogoResponse estado2 =
                consultarEstado(cliente2, token2);

        assertNotNull(estado1);
        assertNotNull(estado2);

        assertEquals(2, estado1.getJogadoresCount());
        assertEquals(2, estado2.getJogadoresCount());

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

        System.out.println(
                "[ONLINE] Ambos receberam o estado do jogo."
        );
    }

    // ==========================================
    // TESTE 5 - STREAMING
    // ==========================================

    @Test
    void deveReceberStreamingPelaInternet()
            throws Exception {

        prepararPartida();

        ObservadorEstado jogador1 =
                new ObservadorEstado();

        ObservadorEstado jogador2 =
                new ObservadorEstado();

        try {

            jogador1.iniciar(
                    async1,
                    criarRequest(token1)
            );

            jogador2.iniciar(
                    async2,
                    criarRequest(token2)
            );

            assertTrue(jogador1.aguardarPrimeiroEstado());
            assertTrue(jogador2.aguardarPrimeiroEstado());

            aguardarPresenca(true, true);

            assertNull(jogador1.erro);
            assertNull(jogador2.erro);

            assertNotNull(jogador1.ultimoEstado);
            assertNotNull(jogador2.ultimoEstado);

            System.out.println(
                    "[ONLINE] Streaming funcionando."
            );

        } finally {

            jogador1.cancelar();
            jogador2.cancelar();
        }
    }

    // ==========================================
    // TESTE 6 - DESCONEXÃO E RECONEXÃO
    // ==========================================

    @Test
    void deveReconectarJogadorPelaInternet()
            throws Exception {

        prepararPartida();

        ObservadorEstado jogador1 =
                new ObservadorEstado();

        ObservadorEstado jogador2 =
                new ObservadorEstado();

        ObservadorEstado reconexao =
                new ObservadorEstado();

        try {

            jogador1.iniciar(
                    async1,
                    criarRequest(token1)
            );

            jogador2.iniciar(
                    async2,
                    criarRequest(token2)
            );

            assertTrue(jogador1.aguardarPrimeiroEstado());
            assertTrue(jogador2.aguardarPrimeiroEstado());

            aguardarPresenca(true, true);

            jogador1.cancelar();

            aguardarPresenca(false, true);

            System.out.println(
                    "[ONLINE] Jogador desconectado."
            );

            reconexao.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(reconexao.aguardarPrimeiroEstado());

            aguardarPresenca(true, true);

            assertNull(reconexao.erro);

            System.out.println(
                    "[ONLINE] Jogador reconectado."
            );

        } finally {

            jogador1.cancelar();
            jogador2.cancelar();
            reconexao.cancelar();
        }
    }

    // ==========================================
    // TESTE 7 - RATE LIMITING
    // ==========================================

    @Test
    void deveBloquearExcessoDeRequisicoesPelaInternet()
            throws Exception {

        prepararPartida();

        ExecutorService executor =
                Executors.newFixedThreadPool(20);

        CountDownLatch inicio = new CountDownLatch(1);

        int permitidas = 0;
        int bloqueadas = 0;

        java.util.List<Future<Boolean>> resultados =
                new java.util.ArrayList<>();

        try {

            for (int i = 0; i < 60; i++) {

                resultados.add(executor.submit(() -> {

                    inicio.await();

                    try {

                        consultarEstado(cliente1, token1);

                        return true;

                    } catch (StatusRuntimeException e) {

                        System.err.println("[ONLINE] Codigo: " + e.getStatus().getCode());

                        System.err.println("[ONLINE] Descricao: " + e.getStatus().getDescription());

                        if (e.getCause() != null) {
                            System.err.println("[ONLINE] Causa: " + e.getCause());
                        }
                        assertEquals(Status.Code.RESOURCE_EXHAUSTED, e.getStatus().getCode(), e.getStatus().getDescription());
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

            assertTrue(permitidas > 0);
            assertTrue(
                    bloqueadas > 0,
                    "Nenhuma requisicao foi bloqueada."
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

            // Aguarda a recuperação da cota.

            Thread.sleep(1100);

            assertDoesNotThrow(() ->
                    consultarEstado(cliente1, token1)
            );

            System.out.println(
                    "[ONLINE] Rate Limiting funcionando."
            );

        } finally {

            executor.shutdownNow();
        }
    }

    // ==========================================
    // TESTE 8 - LIMITE DE STREAMS
    // ==========================================

    @Test
    void deveBloquearTerceiroStreamPelaInternet()
            throws Exception {

        prepararPartida();

        ObservadorEstado primeiro =
                new ObservadorEstado();

        ObservadorEstado segundo =
                new ObservadorEstado();

        ObservadorEstado terceiro =
                new ObservadorEstado();

        ObservadorEstado outroJogador =
                new ObservadorEstado();

        try {

            primeiro.iniciar(
                    async1,
                    criarRequest(token1)
            );

            segundo.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(primeiro.aguardarPrimeiroEstado());
            assertTrue(segundo.aguardarPrimeiroEstado());

            terceiro.iniciar(
                    async1,
                    criarRequest(token1)
            );

            assertTrue(terceiro.aguardarEncerramento());

            assertNotNull(terceiro.erro);

            assertEquals(
                    Status.Code.RESOURCE_EXHAUSTED,
                    Status.fromThrowable(
                            terceiro.erro
                    ).getCode()
            );

            assertNull(primeiro.erro);
            assertNull(segundo.erro);

            // O outro jogador ainda pode abrir seu stream.

            outroJogador.iniciar(
                    async2,
                    criarRequest(token2)
            );

            assertTrue(
                    outroJogador.aguardarPrimeiroEstado()
            );

            assertNull(outroJogador.erro);

            System.out.println(
                    "[ONLINE] Terceiro stream bloqueado."
            );

            System.out.println(
                    "[ONLINE] Outro jogador nao foi afetado."
            );

        } finally {

            primeiro.cancelar();
            segundo.cancelar();
            terceiro.cancelar();
            outroJogador.cancelar();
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

    private void prepararPartida() {

        criarSala();
        entrarNaSala();

        IniciarPartidaResponse resposta = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(token1)
                                .build()
                );

        assertTrue(resposta.getIniciada());
    }

    private EstadoJogoRequest criarRequest(String token) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(token)
                .build();
    }

    private EstadoJogoResponse consultarEstado(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub cliente,
            String token
    ) {

        return cliente
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .consultarEstadoJogo(
                        criarRequest(token)
                );
    }

    private void aguardarPresenca(
            boolean esperado1,
            boolean esperado2
    ) throws InterruptedException {

        long inicio = System.nanoTime();

        long limite = TimeUnit.SECONDS.toNanos(15);

        while (System.nanoTime() - inicio < limite) {

            EstadoJogoResponse estado =
                    consultarEstado(cliente2, token2);

            boolean conectado1 = estado.getJogadoresList()
                    .stream()
                    .filter(j -> j.getNome().equals("Vitor"))
                    .anyMatch(JogadorMensagem::getConectado);

            boolean conectado2 = estado.getJogadoresList()
                    .stream()
                    .filter(j -> j.getNome().equals("Yago"))
                    .anyMatch(JogadorMensagem::getConectado);

            if (conectado1 == esperado1
                    && conectado2 == esperado2) {

                return;
            }

            Thread.sleep(250);
        }

        fail("O estado de conexao esperado nao foi recebido.");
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
                EstadoJogoRequest request
        ) {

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