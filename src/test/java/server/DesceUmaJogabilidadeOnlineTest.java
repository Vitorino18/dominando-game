package server;

import br.com.dominando.grpc.*;
import br.com.dominando.server.ConfiguracaoServidor;

import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(
        named = "desceuma.online",
        matches = "true"
)
class DesceUmaJogabilidadeOnlineTest {

    private static final String HOST =
            "glaring-surging-saga.ngrok-free.dev";

    private static final int PORTA = 443;

    private static final int INTERVALO_ACOES_MS = 250;
    private static final int MAX_ITERACOES_BUSCA = 500;
    private static final int TEMPO_MAXIMO_BUSCA_MINUTOS = 5;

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

    private final AtomicReference<Throwable> erroHeartbeat =
            new AtomicReference<>();

    // ==========================================
    // CONFIGURACAO
    // ==========================================

    @BeforeEach
    void configurar() throws Exception {

        canal1 = criarCanal();
        canal2 = criarCanal();

        cliente1 = DesceUmaServiceGrpc.newBlockingStub(canal1);
        cliente2 = DesceUmaServiceGrpc.newBlockingStub(canal2);

        async1 = DesceUmaServiceGrpc.newStub(canal1);
        async2 = DesceUmaServiceGrpc.newStub(canal2);

        prepararPartida();
    }

    @AfterEach
    void finalizar() throws InterruptedException {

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
    // TESTE 1 - DISTRIBUICAO DE PECAS
    // ==========================================

    @Test
    void deveDistribuirSetePecasParaCadaJogador() {

        EstadoJogoResponse estado1 = consultarEstado("Vitor");
        EstadoJogoResponse estado2 = consultarEstado("Yago");

        assertEquals(7, estado1.getMinhaMaoCount());
        assertEquals(7, estado2.getMinhaMaoCount());

        assertEquals(14, estado1.getPecasBaralho());
        assertEquals(14, estado2.getPecasBaralho());

        assertEquals(0, estado1.getPecasMesaCount());
        assertEquals(0, estado2.getPecasMesaCount());

        assertEquals(2, estado1.getJogadoresCount());
        assertEquals(2, estado2.getJogadoresCount());

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                estado1.getFase()
        );

        System.out.println(
                "[ONLINE] Distribuicao de pecas correta."
        );
    }

    // ==========================================
    // TESTE 2 - PRIVACIDADE DAS MAOS
    // ==========================================

    @Test
    void deveManterMaoDosJogadoresPrivada() {

        EstadoJogoResponse estado1 = consultarEstado("Vitor");
        EstadoJogoResponse estado2 = consultarEstado("Yago");

        Set<String> mao1 = new HashSet<>();
        Set<String> mao2 = new HashSet<>();

        for (PecaMensagem peca : estado1.getMinhaMaoList()) {
            mao1.add(identificarPeca(peca));
        }

        for (PecaMensagem peca : estado2.getMinhaMaoList()) {
            mao2.add(identificarPeca(peca));
        }

        assertEquals(7, mao1.size());
        assertEquals(7, mao2.size());

        Set<String> todasPecas = new HashSet<>(mao1);
        todasPecas.addAll(mao2);

        assertEquals(
                14,
                todasPecas.size(),
                "Existem pecas repetidas entre as maos."
        );

        assertEquals(
                7,
                buscarJogador(estado1, "Yago")
                        .getQuantidadePecas()
        );

        assertEquals(
                7,
                buscarJogador(estado2, "Vitor")
                        .getQuantidadePecas()
        );

        System.out.println(
                "[ONLINE] Maos distintas e privadas."
        );
    }

    // ==========================================
    // TESTE 3 - PECA INICIAL OBRIGATORIA
    // ==========================================

    @Test
    void deveObrigarJogadorAUtilizarPecaInicialCorreta() {

        JogadaInicial inicial = identificarJogadaInicial();

        EstadoJogoResponse antes =
                consultarEstado(inicial.jogador());

        int indiceIncorreto =
                (inicial.indice() + 1)
                        % antes.getMinhaMaoCount();

        AcaoJogoResponse resposta = jogarPeca(
                inicial.jogador(),
                indiceIncorreto,
                LadoJogada.DIREITA
        );

        assertEquals(
                "DEVE_JOGAR_MAIOR_BUCHA",
                resposta.getResultado()
        );

        EstadoJogoResponse depois =
                consultarEstado(inicial.jogador());

        assertEquals(0, depois.getPecasMesaCount());
        assertEquals(7, depois.getMinhaMaoCount());

        assertEquals(
                inicial.jogador(),
                depois.getJogadorDaVez()
        );

        executarPrimeiraJogada();

        System.out.println(
                "[ONLINE] Regra da primeira jogada validada."
        );
    }

    // ==========================================
    // TESTE 4 - ALTERNANCIA DE TURNO
    // ==========================================

    @Test
    void deveAlternarTurnoAposJogadaValida() {

        JogadaInicial inicial = executarPrimeiraJogada();

        EstadoJogoResponse estado =
                consultarEstado(inicial.jogador());

        assertEquals(
                adversario(inicial.jogador()),
                estado.getJogadorDaVez()
        );

        assertEquals(6, estado.getMinhaMaoCount());
        assertEquals(1, estado.getPecasMesaCount());

        System.out.println(
                "[ONLINE] Turno transferido corretamente."
        );
    }

    // ==========================================
    // TESTE 5 - JOGADA FORA DA VEZ
    // ==========================================

    @Test
    void deveBloquearJogadaForaDaVez() {

        EstadoJogoResponse antes =
                consultarEstado("Vitor");

        String jogadorDaVez =
                antes.getJogadorDaVez();

        String jogadorIncorreto =
                adversario(jogadorDaVez);

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                () -> jogarPeca(
                        jogadorIncorreto,
                        0,
                        LadoJogada.DIREITA
                )
        );

        assertEquals(
                Status.Code.PERMISSION_DENIED,
                erro.getStatus().getCode()
        );

        EstadoJogoResponse depois =
                consultarEstado(jogadorIncorreto);

        assertEquals(0, depois.getPecasMesaCount());
        assertEquals(7, depois.getMinhaMaoCount());

        assertEquals(
                jogadorDaVez,
                depois.getJogadorDaVez()
        );

        System.out.println(
                "[ONLINE] Jogada fora da vez bloqueada."
        );
    }

    // ==========================================
    // TESTE 6 - SINCRONIZACAO DA MESA
    // ==========================================

    @Test
    void deveSincronizarMesaEntreJogadores() {

        JogadaInicial inicial = executarPrimeiraJogada();

        EstadoJogoResponse estado1 = consultarEstado("Vitor");
        EstadoJogoResponse estado2 = consultarEstado("Yago");

        assertEquals(
                estado1.getPecasMesaList(),
                estado2.getPecasMesaList()
        );

        assertEquals(1, estado1.getPecasMesaCount());

        assertEquals(
                identificarPeca(inicial.peca()),
                identificarPeca(estado1.getPecasMesa(0))
        );

        assertEquals(
                estado1.getJogadorDaVez(),
                estado2.getJogadorDaVez()
        );

        assertEquals(
                6,
                buscarJogador(estado1, inicial.jogador())
                        .getQuantidadePecas()
        );

        assertEquals(
                6,
                buscarJogador(estado2, inicial.jogador())
                        .getQuantidadePecas()
        );

        System.out.println(
                "[ONLINE] Mesa sincronizada entre clientes."
        );
    }

    // ==========================================
    // TESTE 7 - COMPRA DE PECAS
    // ==========================================

    @Test
    void deveRespeitarRegrasDeCompra() throws Exception {

        JogadaInicial inicial = identificarJogadaInicial();

        AcaoJogoResponse compraBloqueada =
                comprarPeca(inicial.jogador());

        assertEquals(
                "POSSUI_JOGADA_VALIDA",
                compraBloqueada.getResultado()
        );

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                procurarTurnoSemJogada();

        String jogador = antes.getJogadorDaVez();

        assertFalse(possuiJogadaValida(antes));
        assertTrue(antes.getPecasBaralho() > 0);

        AcaoJogoResponse resposta = comprarPeca(jogador);

        assertEquals(
                "COMPRA_REALIZADA",
                resposta.getResultado()
        );

        EstadoJogoResponse depois =
                consultarEstado(jogador);

        assertEquals(
                antes.getMinhaMaoCount() + 1,
                depois.getMinhaMaoCount()
        );

        assertEquals(
                antes.getPecasBaralho() - 1,
                depois.getPecasBaralho()
        );

        assertEquals(
                jogador,
                depois.getJogadorDaVez()
        );

        AcaoJogoResponse segundaCompra =
                comprarPeca(jogador);

        String resultadoEsperado =
                possuiJogadaValida(depois)
                        ? "POSSUI_JOGADA_VALIDA"
                        : "COMPROU_JA_REALIZADA";

        assertEquals(
                resultadoEsperado,
                segundaCompra.getResultado()
        );

        EstadoJogoResponse estadoFinal =
                consultarEstado(jogador);

        assertEquals(
                depois.getMinhaMaoCount(),
                estadoFinal.getMinhaMaoCount()
        );

        assertEquals(
                depois.getPecasBaralho(),
                estadoFinal.getPecasBaralho()
        );

        System.out.println(
                "[ONLINE] Regras de compra validadas."
        );
    }

    // ==========================================
    // TESTE 8 - PASSAR A VEZ
    // ==========================================

    @Test
    void deveRespeitarRegrasDePassagem() throws Exception {

        JogadaInicial inicial = identificarJogadaInicial();

        AcaoJogoResponse passagemBloqueada =
                passarVez(inicial.jogador());

        assertEquals(
                "NAO_PODE_PASSAR",
                passagemBloqueada.getResultado()
        );

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                procurarTurnoSemJogada();

        String jogador = antes.getJogadorDaVez();

        assertFalse(possuiJogadaValida(antes));
        assertTrue(antes.getPecasBaralho() > 0);

        AcaoJogoResponse semComprar =
                passarVez(jogador);

        assertEquals(
                "NAO_PODE_PASSAR_SEM_COMPRAR",
                semComprar.getResultado()
        );

        EstadoJogoResponse aposTentativa =
                consultarEstado(jogador);

        assertEquals(
                jogador,
                aposTentativa.getJogadorDaVez()
        );

        assertEquals(
                antes.getMinhaMaoList(),
                aposTentativa.getMinhaMaoList()
        );

        assertEquals(
                antes.getPecasMesaList(),
                aposTentativa.getPecasMesaList()
        );

        assertEquals(
                antes.getPecasBaralho(),
                aposTentativa.getPecasBaralho()
        );

        AcaoJogoResponse compra =
                comprarPeca(jogador);

        assertEquals(
                "COMPRA_REALIZADA",
                compra.getResultado()
        );

        EstadoJogoResponse depoisDaCompra =
                consultarEstado(jogador);

        assertEquals(
                jogador,
                depoisDaCompra.getJogadorDaVez()
        );

        assertEquals(
                antes.getMinhaMaoCount() + 1,
                depoisDaCompra.getMinhaMaoCount()
        );

        assertEquals(
                antes.getPecasBaralho() - 1,
                depoisDaCompra.getPecasBaralho()
        );

        AcaoJogoResponse passagem =
                passarVez(jogador);

        if (possuiJogadaValida(depoisDaCompra)) {

            assertEquals(
                    "NAO_PODE_PASSAR",
                    passagem.getResultado()
            );

            assertEquals(
                    jogador,
                    consultarEstado(jogador)
                            .getJogadorDaVez()
            );

        } else {

            assertEquals(
                    "VEZ_PASSADA",
                    passagem.getResultado()
            );

            EstadoJogoResponse depois =
                    consultarEstado(jogador);

            if (depois.getNumeroRodada()
                    == depoisDaCompra.getNumeroRodada()
                    && depois.getFase()
                    == FasePartidaMensagem.EM_ANDAMENTO
                    && depois.getPecasMesaCount()
                    == depoisDaCompra.getPecasMesaCount()) {

                assertEquals(
                        adversario(jogador),
                        depois.getJogadorDaVez()
                );
            }
        }

        System.out.println(
                "[ONLINE] Regras de passagem validadas."
        );
    }

    // ==========================================
    // TESTE 9 - GATO
    // ==========================================

    @Test
    void deveRegistrarGatoEPerderTurno() throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antes = null;
        int indiceInvalido = -1;

        for (int tentativa = 0; tentativa < 20; tentativa++) {

            EstadoJogoResponse estado =
                    consultarJogadorDaVez();

            if (estado.getNumeroRodada() != 1
                    || estado.getFase()
                    != FasePartidaMensagem.EM_ANDAMENTO
                    || estado.getPecasMesaCount() == 0) {

                break;
            }

            int pontaDireita = estado
                    .getPecasMesa(
                            estado.getPecasMesaCount() - 1
                    )
                    .getLadoB();

            for (int i = 0; i < estado.getMinhaMaoCount(); i++) {

                PecaMensagem peca =
                        estado.getMinhaMao(i);

                if (!encaixa(peca, pontaDireita)) {

                    antes = estado;
                    indiceInvalido = i;
                    break;
                }
            }

            if (indiceInvalido >= 0) {
                break;
            }

            JogadaPossivel jogada =
                    encontrarJogadaValida(estado);

            assertNotNull(jogada);

            AcaoJogoResponse resposta = jogarPeca(
                    estado.getJogadorDaVez(),
                    jogada.indice(),
                    jogada.lado()
            );

            if ("PARTIDA_ENCERRADA".equals(
                    resposta.getResultado())) {
                break;
            }

            assertEquals(
                    "JOGADA_VALIDA",
                    resposta.getResultado()
            );

            Thread.sleep(INTERVALO_ACOES_MS);
        }

        assertNotNull(
                antes,
                "Nao foi encontrado um cenario de gato."
        );

        String jogador = antes.getJogadorDaVez();

        int gatosAntes =
                buscarJogador(antes, jogador).getGatos();

        AcaoJogoResponse resposta = jogarPeca(
                jogador,
                indiceInvalido,
                LadoJogada.DIREITA
        );

        assertEquals("GATO", resposta.getResultado());

        EstadoJogoResponse depois =
                consultarEstado(jogador);

        assertEquals(
                gatosAntes + 1,
                buscarJogador(depois, jogador).getGatos()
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
                adversario(jogador),
                depois.getJogadorDaVez()
        );

        System.out.println(
                "[ONLINE] Gato registrado corretamente."
        );
    }

    // ==========================================
    // TESTE 10 - STREAMING APOS JOGADA
    // ==========================================

    @Test
    void deveNotificarAmbosJogadoresAposJogada()
            throws Exception {

        JogadaInicial inicial =
                executarPrimeiraJogada();

        EstadoJogoResponse estado1 =
                observador1.aguardarMesa(1);

        EstadoJogoResponse estado2 =
                observador2.aguardarMesa(1);

        assertEquals(
                estado1.getPecasMesaList(),
                estado2.getPecasMesaList()
        );

        assertEquals(
                identificarPeca(inicial.peca()),
                identificarPeca(estado1.getPecasMesa(0))
        );

        assertEquals(
                adversario(inicial.jogador()),
                estado1.getJogadorDaVez()
        );

        assertEquals(
                estado1.getJogadorDaVez(),
                estado2.getJogadorDaVez()
        );

        if ("Vitor".equals(inicial.jogador())) {

            assertEquals(6, estado1.getMinhaMaoCount());
            assertEquals(7, estado2.getMinhaMaoCount());

        } else {

            assertEquals(7, estado1.getMinhaMaoCount());
            assertEquals(6, estado2.getMinhaMaoCount());
        }

        assertFalse(estado1.getPartidaPausada());
        assertFalse(estado2.getPartidaPausada());

        assertNull(observador1.erro);
        assertNull(observador2.erro);

        System.out.println(
                "[ONLINE] Ambos receberam a jogada pelo streaming."
        );
    }

    // ==========================================
    // CONEXAO E PREPARACAO
    // ==========================================

    private ManagedChannel criarCanal() {

        return ManagedChannelBuilder
                .forAddress(HOST, PORTA)
                .useTransportSecurity()
                .build();
    }

    // ==========================================
    // HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(String jogador) {

        HeartbeatResponse resposta =
                clienteDoJogador(jogador)
                        .withDeadlineAfter(3, TimeUnit.SECONDS)
                        .heartbeat(criarAcaoSimples(jogador));

        assertTrue(resposta.getRecebido());
    }

    private void enviarHeartbeatPeriodico(String jogador) {

        try {

            enviarHeartbeat(jogador);

        } catch (RuntimeException | AssertionError erro) {

            erroHeartbeat.compareAndSet(null, erro);
        }
    }

    private void iniciarHeartbeats() {

        enviarHeartbeat("Vitor");
        enviarHeartbeat("Yago");

        executorHeartbeat =
                Executors.newScheduledThreadPool(2);

        int intervalo =
                ConfiguracaoServidor.INTERVALO_HEARTBEAT_SEGUNDOS;

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico("Vitor"),
                intervalo,
                intervalo,
                TimeUnit.SECONDS
        );

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico("Yago"),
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

            assertNull(erroHeartbeat.get());
            assertNull(observador1.erro);
            assertNull(observador2.erro);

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

            Thread.sleep(500);
        }

        fail(
                "Os jogadores nao ficaram disponiveis "
                        + "para iniciar a partida."
        );
    }

    // ==========================================
    // PREPARAR PARTIDA
    // ==========================================

    private void prepararPartida()
            throws InterruptedException {

        CriarSalaResponse criacao = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .criarSala(
                        CriarSalaRequest.newBuilder()
                                .setNomeCriador("Vitor")
                                .build()
                );

        codigoSala = criacao.getCodigoSala();
        token1 = criacao.getTokenJogador();

        EntrarSalaResponse entrada = cliente2
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .entrarSala(
                        EntrarSalaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setNomeJogador("Yago")
                                .build()
                );

        token2 = entrada.getTokenJogador();

        iniciarHeartbeats();

        observador1 = new ObservadorEstado();
        observador2 = new ObservadorEstado();

        observador1.iniciar(
                async1,
                criarRequest("Vitor")
        );

        observador2.iniciar(
                async2,
                criarRequest("Yago")
        );

        aguardarInicioDisponivel();

        IniciarPartidaResponse inicio = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(token1)
                                .build()
                );

        assertTrue(inicio.getIniciada());

        EstadoJogoResponse estado1 =
                observador1.aguardarMesa(0);

        EstadoJogoResponse estado2 =
                observador2.aguardarMesa(0);

        assertFalse(estado1.getPartidaPausada());
        assertFalse(estado2.getPartidaPausada());

        assertEquals(2, estado1.getJogadoresCount());
        assertEquals(2, estado2.getJogadoresCount());

        assertTrue(
                estado1.getJogadoresList()
                        .stream()
                        .allMatch(JogadorMensagem::getConectado)
        );

        assertTrue(
                estado2.getJogadoresList()
                        .stream()
                        .allMatch(JogadorMensagem::getConectado)
        );

        System.out.println(
                "[ONLINE] Sala preparada: " + codigoSala
        );

        System.out.println(
                "[ONLINE] Ambos os jogadores conectados."
        );
    }

    // ==========================================
    // REQUISICOES GRPC
    // ==========================================

    private String tokenDoJogador(String jogador) {

        return switch (jogador) {

            case "Vitor" -> token1;
            case "Yago" -> token2;

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido: " + jogador
            );
        };
    }

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub
    clienteDoJogador(String jogador) {

        return switch (jogador) {

            case "Vitor" -> cliente1;
            case "Yago" -> cliente2;

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido: " + jogador
            );
        };
    }

    private EstadoJogoRequest criarRequest(String jogador) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDoJogador(jogador))
                .build();
    }

    private AcaoSimplesRequest criarAcaoSimples(
            String jogador
    ) {

        return AcaoSimplesRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDoJogador(jogador))
                .build();
    }

    private EstadoJogoResponse consultarEstado(
            String jogador
    ) {

        return clienteDoJogador(jogador)
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .consultarEstadoJogo(criarRequest(jogador));
    }

    private AcaoJogoResponse jogarPeca(
            String jogador,
            int indice,
            LadoJogada lado
    ) {

        return clienteDoJogador(jogador)
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .jogarPeca(
                        JogarPecaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenJogador(
                                        tokenDoJogador(jogador)
                                )
                                .setIndicePeca(indice)
                                .setLado(lado)
                                .build()
                );
    }

    private AcaoJogoResponse comprarPeca(String jogador) {

        return clienteDoJogador(jogador)
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .comprarPeca(criarAcaoSimples(jogador));
    }

    private AcaoJogoResponse passarVez(String jogador) {

        return clienteDoJogador(jogador)
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .passarVez(criarAcaoSimples(jogador));
    }

    // ==========================================
    // METODOS AUXILIARES DE JOGABILIDADE
    // ==========================================

    private String adversario(String jogador) {

        return switch (jogador) {

            case "Vitor" -> "Yago";
            case "Yago" -> "Vitor";

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido."
            );
        };
    }

    private JogadorMensagem buscarJogador(
            EstadoJogoResponse estado,
            String nome
    ) {

        return estado.getJogadoresList()
                .stream()
                .filter(j -> j.getNome().equals(nome))
                .findFirst()
                .orElseThrow();
    }

    private String identificarPeca(PecaMensagem peca) {

        int menor = Math.min(
                peca.getLadoA(),
                peca.getLadoB()
        );

        int maior = Math.max(
                peca.getLadoA(),
                peca.getLadoB()
        );

        return menor + "-" + maior;
    }

    private EstadoJogoResponse consultarJogadorDaVez() {

        EstadoJogoResponse estado =
                consultarEstado("Vitor");

        if ("Vitor".equals(estado.getJogadorDaVez())) {
            return estado;
        }

        if ("Yago".equals(estado.getJogadorDaVez())) {
            return consultarEstado("Yago");
        }

        return fail(
                "Jogador da vez invalido: "
                        + estado.getJogadorDaVez()
        );
    }

    private JogadaInicial identificarJogadaInicial() {

        EstadoJogoResponse estado1 =
                consultarEstado("Vitor");

        EstadoJogoResponse estado2 =
                consultarEstado("Yago");

        JogadaInicial melhor = null;
        int maiorPrioridade = -1;

        for (String jogador : new String[]{"Vitor", "Yago"}) {

            EstadoJogoResponse estado =
                    "Vitor".equals(jogador)
                            ? estado1
                            : estado2;

            for (int i = 0; i < estado.getMinhaMaoCount(); i++) {

                PecaMensagem peca =
                        estado.getMinhaMao(i);

                boolean bucha =
                        peca.getLadoA() == peca.getLadoB();

                int prioridade = bucha
                        ? 100 + peca.getLadoA()
                        : peca.getLadoA() + peca.getLadoB();

                if (prioridade > maiorPrioridade) {

                    maiorPrioridade = prioridade;

                    melhor = new JogadaInicial(
                            jogador,
                            i,
                            peca
                    );
                }
            }
        }

        assertNotNull(melhor);

        assertEquals(
                melhor.jogador(),
                estado1.getJogadorDaVez()
        );

        assertEquals(
                melhor.jogador(),
                estado2.getJogadorDaVez()
        );

        return melhor;
    }

    private JogadaInicial executarPrimeiraJogada() {

        JogadaInicial inicial =
                identificarJogadaInicial();

        AcaoJogoResponse resposta = jogarPeca(
                inicial.jogador(),
                inicial.indice(),
                LadoJogada.DIREITA
        );

        assertEquals(
                "JOGADA_VALIDA",
                resposta.getResultado()
        );

        return inicial;
    }

    private boolean encaixa(
            PecaMensagem peca,
            int ponta
    ) {

        return peca.getLadoA() == ponta
                || peca.getLadoB() == ponta;
    }

    private int indiceMaiorBucha(
            EstadoJogoResponse estado
    ) {

        int indiceMaior = -1;
        int maiorPrioridade = -1;

        for (int i = 0; i < estado.getMinhaMaoCount(); i++) {

            PecaMensagem peca =
                    estado.getMinhaMao(i);

            boolean bucha =
                    peca.getLadoA() == peca.getLadoB();

            int prioridade = bucha
                    ? 100 + peca.getLadoA()
                    : peca.getLadoA() + peca.getLadoB();

            if (prioridade > maiorPrioridade) {

                maiorPrioridade = prioridade;
                indiceMaior = i;
            }
        }

        return indiceMaior;
    }

    private JogadaPossivel encontrarJogadaValida(
            EstadoJogoResponse estado
    ) {

        if (estado.getMinhaMaoCount() == 0) {
            return null;
        }

        if (estado.getPecasMesaCount() == 0) {

            int indice = estado.getNumeroRodada() == 1
                    ? indiceMaiorBucha(estado)
                    : 0;

            return new JogadaPossivel(
                    indice,
                    LadoJogada.DIREITA
            );
        }

        int pontaEsquerda = estado
                .getPecasMesa(0)
                .getLadoA();

        int pontaDireita = estado
                .getPecasMesa(
                        estado.getPecasMesaCount() - 1
                )
                .getLadoB();

        for (int i = 0; i < estado.getMinhaMaoCount(); i++) {

            PecaMensagem peca =
                    estado.getMinhaMao(i);

            if (encaixa(peca, pontaEsquerda)) {

                return new JogadaPossivel(
                        i,
                        LadoJogada.ESQUERDA
                );
            }

            if (encaixa(peca, pontaDireita)) {

                return new JogadaPossivel(
                        i,
                        LadoJogada.DIREITA
                );
            }
        }

        return null;
    }

    private boolean possuiJogadaValida(
            EstadoJogoResponse estado
    ) {

        return encontrarJogadaValida(estado) != null;
    }

    // ==========================================
    // VERIFICAR CONEXOES DURANTE A BUSCA
    // ==========================================

    private void verificarConexoes(
            EstadoJogoResponse estado
    ) {

        assertNull(
                erroHeartbeat.get(),
                "Falha inesperada no heartbeat."
        );

        assertNull(
                observador1.erro,
                "Falha no streaming de Vitor."
        );

        assertNull(
                observador2.erro,
                "Falha no streaming de Yago."
        );

        assertFalse(
                estado.getPartidaPausada(),
                "A partida foi pausada durante a busca."
        );

        assertEquals(
                2,
                estado.getJogadoresCount()
        );

        assertTrue(
                estado.getJogadoresList()
                        .stream()
                        .allMatch(JogadorMensagem::getConectado),
                "Existe um jogador desconectado."
        );
    }

    // ==========================================
    // VALIDAR RESULTADO DE JOGADA AUTOMATICA
    // ==========================================

    private void validarJogadaAutomatica(
            AcaoJogoResponse resposta
    ) {

        String resultado = resposta.getResultado();

        assertTrue(
                "JOGADA_VALIDA".equals(resultado)
                        || "PARTIDA_ENCERRADA".equals(resultado),
                "Resultado inesperado da jogada: "
                        + resultado
        );
    }

    // ==========================================
    // VALIDAR RESULTADO DE PASSAGEM AUTOMATICA
    // ==========================================

    private void validarPassagemAutomatica(
            AcaoJogoResponse resposta
    ) {

        String resultado = resposta.getResultado();

        assertTrue(
                "VEZ_PASSADA".equals(resultado)
                        || "PARTIDA_ENCERRADA".equals(resultado),
                "Resultado inesperado da passagem: "
                        + resultado
        );
    }

    // ==========================================
    // AGUARDAR ENCERRAMENTO DA LOJA OU PREPARACAO
    // ==========================================

    private void aguardarRetornoDaJogabilidade(
            long prazoBusca
    ) throws InterruptedException {

        long prazoFase = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(55);

        while (System.nanoTime() - prazoFase < 0
                && System.nanoTime() - prazoBusca < 0) {

            EstadoJogoResponse estado =
                    consultarEstado("Vitor");

            verificarConexoes(estado);

            if (estado.getCompeticaoEncerrada()) {
                return;
            }

            if (estado.getFase()
                    == FasePartidaMensagem.EM_ANDAMENTO) {

                System.out.println(
                        "[ONLINE] Rodada "
                                + estado.getNumeroRodada()
                                + " iniciada."
                );

                return;
            }

            assertTrue(
                    estado.getFase()
                            == FasePartidaMensagem.LOJA_PETISCOS
                            || estado.getFase()
                            == FasePartidaMensagem.PREPARACAO_RODADA,
                    "Fase inesperada durante a espera: "
                            + estado.getFase()
            );

            Thread.sleep(500);
        }

        fail(
                "A loja ou preparacao nao foi encerrada "
                        + "dentro do tempo esperado."
        );
    }

    // ==========================================
    // PROCURAR TURNO SEM JOGADA VALIDA
    // ==========================================

    private EstadoJogoResponse procurarTurnoSemJogada()
            throws InterruptedException {

        long prazoBusca = System.nanoTime()
                + TimeUnit.MINUTES.toNanos(
                TEMPO_MAXIMO_BUSCA_MINUTOS
        );

        int ultimaRodada = -1;

        for (int tentativa = 0;
             tentativa < MAX_ITERACOES_BUSCA;
             tentativa++) {

            if (System.nanoTime() - prazoBusca >= 0) {
                break;
            }

            EstadoJogoResponse estadoPublico =
                    consultarEstado("Vitor");

            verificarConexoes(estadoPublico);

            if (estadoPublico.getCompeticaoEncerrada()) {

                return fail(
                        "A competicao terminou antes de encontrar "
                                + "um turno sem jogada valida "
                                + "com pecas disponiveis no baralho."
                );
            }

            if (estadoPublico.getFase()
                    == FasePartidaMensagem.LOJA_PETISCOS
                    || estadoPublico.getFase()
                    == FasePartidaMensagem.PREPARACAO_RODADA) {

                System.out.println(
                        "[ONLINE] Aguardando encerramento da fase: "
                                + estadoPublico.getFase()
                );

                aguardarRetornoDaJogabilidade(prazoBusca);

                continue;
            }

            assertEquals(
                    FasePartidaMensagem.EM_ANDAMENTO,
                    estadoPublico.getFase()
            );

            if (estadoPublico.getNumeroRodada()
                    != ultimaRodada) {

                ultimaRodada =
                        estadoPublico.getNumeroRodada();

                System.out.println(
                        "[ONLINE] Procurando turno sem jogada "
                                + "na rodada "
                                + ultimaRodada
                );
            }

            String jogador =
                    estadoPublico.getJogadorDaVez();

            assertTrue(
                    "Vitor".equals(jogador)
                            || "Yago".equals(jogador),
                    "Jogador da vez invalido: " + jogador
            );

            EstadoJogoResponse estado =
                    "Vitor".equals(jogador)
                            ? estadoPublico
                            : consultarEstado(jogador);

            verificarConexoes(estado);

            assertEquals(
                    jogador,
                    estado.getJogadorDaVez()
            );

            JogadaPossivel jogada =
                    encontrarJogadaValida(estado);

            // Cenario necessario para testar compra e passagem:
            // jogador sem jogada valida e baralho com pecas.

            if (jogada == null
                    && estado.getPecasBaralho() > 0) {

                System.out.println(
                        "[ONLINE] Turno sem jogada encontrado."
                );

                System.out.println(
                        "[ONLINE] Jogador: " + jogador
                );

                System.out.println(
                        "[ONLINE] Rodada: "
                                + estado.getNumeroRodada()
                );

                System.out.println(
                        "[ONLINE] Pecas no baralho: "
                                + estado.getPecasBaralho()
                );

                return estado;
            }

            // Se existir jogada valida, joga normalmente.
            // A busca continua mesmo que a rodada termine.

            if (jogada != null) {

                AcaoJogoResponse resposta = jogarPeca(
                        jogador,
                        jogada.indice(),
                        jogada.lado()
                );

                validarJogadaAutomatica(resposta);

                Thread.sleep(INTERVALO_ACOES_MS);

                continue;
            }

            // Se nao houver jogada valida e o baralho
            // estiver vazio, passa a vez.

            assertEquals(
                    0,
                    estado.getPecasBaralho()
            );

            AcaoJogoResponse passagem =
                    passarVez(jogador);

            validarPassagemAutomatica(passagem);

            Thread.sleep(INTERVALO_ACOES_MS);
        }

        return fail(
                "Nao foi encontrado um turno sem jogada valida "
                        + "dentro de "
                        + MAX_ITERACOES_BUSCA
                        + " iteracoes ou "
                        + TEMPO_MAXIMO_BUSCA_MINUTOS
                        + " minutos."
        );
    }

    // ==========================================
    // RECORDS AUXILIARES
    // ==========================================

    private record JogadaInicial(
            String jogador,
            int indice,
            PecaMensagem peca
    ) {}

    private record JogadaPossivel(
            int indice,
            LadoJogada lado
    ) {}

    // ==========================================
    // OBSERVADOR DO STREAMING
    // ==========================================

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private Context.CancellableContext contexto;

        private final BlockingQueue<EstadoJogoResponse>
                estados = new LinkedBlockingQueue<>();

        private volatile Throwable erro;
        private volatile boolean encerrado;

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

        EstadoJogoResponse aguardarMesa(int quantidade)
                throws InterruptedException {

            long inicio = System.nanoTime();

            long limite =
                    TimeUnit.SECONDS.toNanos(15);

            while (System.nanoTime() - inicio < limite) {

                assertNull(
                        erro,
                        "Erro no streaming."
                );

                EstadoJogoResponse estado =
                        estados.poll(
                                250,
                                TimeUnit.MILLISECONDS
                        );

                if (estado != null
                        && estado.getPecasMesaCount()
                        == quantidade
                        && estado.getFase()
                        == FasePartidaMensagem.EM_ANDAMENTO
                        && !estado.getPartidaPausada()
                        && !estado.getCompeticaoEncerrada()
                        && estado.getJogadoresCount() == 2
                        && estado.getJogadoresList()
                        .stream()
                        .allMatch(
                                JogadorMensagem::getConectado
                        )) {

                    return estado;
                }

                if (encerrado && estados.isEmpty()) {
                    break;
                }
            }

            return fail(
                    "Streaming nao recebeu mesa com "
                            + quantidade + " pecas."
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
    }
}