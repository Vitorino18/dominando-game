package server;

import br.com.dominando.grpc.*;
import br.com.dominando.server.ConfiguracaoServidor;

import io.grpc.*;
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
public class DesceUmaDesconexaoOnlineTest {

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

    private volatile boolean heartbeatVitor = true;
    private volatile boolean heartbeatYago = true;

    private final Object bloqueioVitor = new Object();
    private final Object bloqueioYago = new Object();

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

        CriarSalaResponse criacao = stubDe(VITOR)
                .criarSala(
                        CriarSalaRequest.newBuilder()
                                .setNomeCriador(VITOR)
                                .build()
                );

        codigoSala = criacao.getCodigoSala();
        tokenVitor = criacao.getTokenJogador();

        EntrarSalaResponse entrada = stubDe(YAGO)
                .entrarSala(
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
                estado -> ambosConectados(estado)
                        && estado.getFase()
                        == FasePartidaMensagem.EM_ANDAMENTO,
                15
        );

        observadorYago.aguardar(
                estado -> ambosConectados(estado)
                        && estado.getFase()
                        == FasePartidaMensagem.EM_ANDAMENTO,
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

        heartbeatVitor = false;
        heartbeatYago = false;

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
                "Falha inesperada no heartbeat."
        );

        System.out.println(
                "[ONLINE] Clientes encerrados."
        );
    }

    // ==========================================
    // METODOS AUXILIARES DE COMUNICACAO
    // ==========================================

    private ManagedChannel criarCanal() {

        return ManagedChannelBuilder
                .forAddress(HOST, PORTA)
                .useTransportSecurity()
                .build();
    }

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

    private Object bloqueioDe(String nome) {

        return nome.equals(VITOR)
                ? bloqueioVitor
                : bloqueioYago;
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

    private boolean ambosConectados(
            EstadoJogoResponse estado) {

        return !estado.getPartidaPausada()
                && !estado.getCompeticaoEncerrada()
                && estado.getJogadoresCount() == 2
                && estado.getJogadoresList()
                .stream()
                .allMatch(JogadorMensagem::getConectado);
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
    // SISTEMA DE HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(String nome) {

        HeartbeatResponse resposta = stubDe(nome)
                .withDeadlineAfter(3, TimeUnit.SECONDS)
                .heartbeat(criarAcao(nome));

        assertTrue(resposta.getRecebido());
    }

    private void enviarHeartbeatPeriodico(String nome) {

        synchronized (bloqueioDe(nome)) {

            boolean ativo = nome.equals(VITOR)
                    ? heartbeatVitor
                    : heartbeatYago;

            if (!ativo) {
                return;
            }

            try {

                enviarHeartbeat(nome);

            } catch (RuntimeException | AssertionError erro) {

                erroHeartbeat.compareAndSet(null, erro);
            }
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

    private void aguardarInicioDisponivel()
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(15);

        while (System.nanoTime() - prazo < 0) {

            assertNull(erroHeartbeat.get());
            assertNull(observadorVitor.erro);
            assertNull(observadorYago.erro);

            ConsultarSalaResponse resposta =
                    stubDe(VITOR).consultarSala(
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
    // DESCONEXAO E RECONEXAO
    // ==========================================

    private void desconectar(String nome)
            throws InterruptedException {

        synchronized (bloqueioDe(nome)) {

            if (nome.equals(VITOR)) {

                heartbeatVitor = false;

            } else {

                heartbeatYago = false;
            }

            ManagedChannel canal = canalDe(nome);

            canal.shutdownNow();

            assertTrue(
                    canal.awaitTermination(
                            5, TimeUnit.SECONDS
                    ),
                    "Nao foi possivel encerrar o canal."
            );
        }

        System.out.println(
                "[ONLINE] Canal encerrado: " + nome
        );
    }

    private void reconectar(String nome) {

        synchronized (bloqueioDe(nome)) {

            ManagedChannel novoCanal = criarCanal();

            ObservadorEstado novoObservador =
                    new ObservadorEstado();

            if (nome.equals(VITOR)) {

                canalVitor = novoCanal;

                stubVitor = DesceUmaServiceGrpc
                        .newBlockingStub(novoCanal);

                observadorVitor = novoObservador;

            } else {

                canalYago = novoCanal;

                stubYago = DesceUmaServiceGrpc
                        .newBlockingStub(novoCanal);

                observadorYago = novoObservador;
            }

            enviarHeartbeat(nome);

            novoObservador.iniciar(
                    novoCanal,
                    criarRequest(nome)
            );

            if (nome.equals(VITOR)) {

                heartbeatVitor = true;

            } else {

                heartbeatYago = true;
            }
        }

        System.out.println(
                "[ONLINE] Novo canal criado: " + nome
        );
    }

    // ==========================================
    // VERIFICACAO DE ESTADOS
    // ==========================================

    private EstadoJogoResponse aguardarEstado(
            String nome,
            Predicate<EstadoJogoResponse> condicao,
            int segundos)
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(segundos);

        EstadoJogoResponse ultimoEstado = null;

        while (System.nanoTime() - prazo < 0) {

            assertNull(erroHeartbeat.get());

            ultimoEstado = consultarEstado(nome);

            if (condicao.test(ultimoEstado)) {
                return ultimoEstado;
            }

            Thread.sleep(500);
        }

        return fail(
                "Tempo excedido aguardando estado de "
                        + nome
                        + "\nUltimo estado: "
                        + ultimoEstado
        );
    }

    private EstadoJogoResponse aguardarPausa(
            String desconectado)
            throws InterruptedException {

        String conectado = adversarioDe(desconectado);

        EstadoJogoResponse estado = aguardarEstado(
                conectado,
                resposta -> resposta.getPartidaPausada()
                        && !buscarJogador(
                        resposta,
                        desconectado
                ).getConectado(),
                15
        );

        assertFalse(
                estado.getCompeticaoEncerrada()
        );

        assertTrue(
                buscarJogador(
                        estado,
                        conectado
                ).getConectado()
        );

        assertTrue(
                estado.getJogadoresDesconectadosList()
                        .contains(desconectado)
        );

        assertEquals(
                1,
                estado.getJogadoresDesconectadosCount()
        );

        assertTrue(
                estado.getTempoReconexaoRestanteSegundos() > 0
        );

        assertTrue(
                estado.getTempoReconexaoRestanteSegundos()
                        <= ConfiguracaoServidor
                        .TEMPO_RECONEXAO_SEGUNDOS
        );

        System.out.println(
                "[ONLINE] Partida pausada."
        );

        System.out.println(
                "[ONLINE] Tempo para reconexao: "
                        + estado.getTempoReconexaoRestanteSegundos()
        );

        return estado;
    }

    private EstadoJogoResponse aguardarRetomada(
            String nome)
            throws InterruptedException {

        EstadoJogoResponse estado = aguardarEstado(
                nome,
                this::ambosConectados,
                15
        );

        assertFalse(estado.getPartidaPausada());

        assertFalse(
                estado.getCompeticaoEncerrada()
        );

        assertEquals(
                0,
                estado.getJogadoresDesconectadosCount()
        );

        assertEquals(
                0,
                estado.getTempoReconexaoRestanteSegundos()
        );

        System.out.println(
                "[ONLINE] Partida retomada."
        );

        return estado;
    }

    private EstadoJogoResponse aguardarEncerramento(
            String nome)
            throws InterruptedException {

        EstadoJogoResponse estado = aguardarEstado(
                nome,
                EstadoJogoResponse::getCompeticaoEncerrada,
                40
        );

        verificarEncerramentoPorDesconexao(estado);

        return estado;
    }

    private void verificarEncerramentoPorDesconexao(
            EstadoJogoResponse estado) {

        assertTrue(
                estado.getCompeticaoEncerrada()
        );

        assertFalse(
                estado.getPartidaPausada()
        );

        assertEquals(
                FasePartidaMensagem.ENCERRADA,
                estado.getFase()
        );

        assertEquals(
                MotivoEncerramentoMensagem.DESCONEXAO,
                estado.getMotivoEncerramento()
        );

        assertTrue(
                estado.getCampeao().isBlank(),
                "Desconexao nao deve gerar campeao."
        );

        assertEquals(
                0,
                estado.getTempoReconexaoRestanteSegundos()
        );
    }

    // ==========================================
    // PRESERVACAO DO ESTADO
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
                antes.getJaCompreiNestaLoja(),
                depois.getJaCompreiNestaLoja()
        );

        assertEquals(
                antes.getEstouPreparado(),
                depois.getEstouPreparado()
        );

        assertEquals(
                antes.getPossoUtilizarPetisco(),
                depois.getPossoUtilizarPetisco()
        );

        assertEquals(
                antes.getJogadoresCount(),
                depois.getJogadoresCount()
        );

        for (JogadorMensagem jogadorAntes :
                antes.getJogadoresList()) {

            JogadorMensagem jogadorDepois =
                    buscarJogador(
                            depois,
                            jogadorAntes.getNome()
                    );

            assertEquals(
                    jogadorAntes.getQuantidadePecas(),
                    jogadorDepois.getQuantidadePecas()
            );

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
                    jogadorAntes.getPreparado(),
                    jogadorDepois.getPreparado()
            );
        }
    }

    private void verificarPontuacaoPreservada(
            EstadoJogoResponse antes,
            EstadoJogoResponse depois) {

        assertEquals(
                antes.getJogadoresCount(),
                depois.getJogadoresCount()
        );

        for (JogadorMensagem jogadorAntes :
                antes.getJogadoresList()) {

            JogadorMensagem jogadorDepois =
                    buscarJogador(
                            depois,
                            jogadorAntes.getNome()
                    );

            assertEquals(
                    jogadorAntes.getVitorias(),
                    jogadorDepois.getVitorias()
            );

            assertEquals(
                    jogadorAntes.getPontuacao(),
                    jogadorDepois.getPontuacao()
            );

            assertEquals(
                    jogadorAntes.getPontosPetiscos(),
                    jogadorDepois.getPontosPetiscos()
            );

            assertEquals(
                    jogadorAntes.getGatos(),
                    jogadorDepois.getGatos()
            );
        }
    }

    private void verificarAcaoBloqueada(
            ExecutavelAcao acao) {

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                acao::executar
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );
    }

    @FunctionalInterface
    private interface ExecutavelAcao {

        void executar();
    }

    // ==========================================
    // AUTOMACAO DAS JOGADAS
    // ==========================================

    private record Jogada(
            int indice,
            LadoJogada lado) {
    }

    private int indiceMaiorBucha(
            List<PecaMensagem> mao) {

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

    private void executarPrimeiraJogada()
            throws InterruptedException {

        EstadoJogoResponse estado =
                consultarEstado(VITOR);

        String jogador = estado.getJogadorDaVez();

        EstadoJogoResponse estadoJogador =
                consultarEstado(jogador);

        Jogada jogada =
                encontrarJogada(estadoJogador);

        assertNotNull(jogada);

        validarResultado(
                jogarPeca(
                        jogador,
                        jogada.indice(),
                        jogada.lado()
                ),
                "JOGADA_VALIDA"
        );

        Thread.sleep(INTERVALO_ACOES_MS);

        assertEquals(
                1,
                consultarEstado(VITOR)
                        .getPecasMesaCount()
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
                estado.getPartidaPausada()
        );

        assertFalse(
                estado.getCompeticaoEncerrada()
        );

        String nome = estado.getJogadorDaVez();

        assertTrue(
                nome.equals(VITOR) || nome.equals(YAGO)
        );

        EstadoJogoResponse estadoJogador =
                consultarEstado(nome);

        Jogada jogada =
                encontrarJogada(estadoJogador);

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

        if (estadoJogador.getPecasBaralho() > 0) {

            validarResultado(
                    stubDe(nome).comprarPeca(
                            criarAcao(nome)
                    ),
                    "COMPRA_REALIZADA"
            );

            EstadoJogoResponse depoisCompra =
                    consultarEstado(nome);

            if (mudouRodada(
                    estadoJogador,
                    depoisCompra)) {

                Thread.sleep(INTERVALO_ACOES_MS);

                return;
            }

            if (depoisCompra.getPecasMesaCount()
                    < estadoJogador.getPecasMesaCount()) {

                Thread.sleep(INTERVALO_ACOES_MS);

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
    // AUTOMACAO DA LOJA E PREPARACAO
    // ==========================================

    private EstadoJogoResponse aguardarFase(
            FasePartidaMensagem fase,
            int segundos)
            throws InterruptedException {

        Thread.sleep(1000);

        return aguardarEstado(
                VITOR,
                estado -> estado.getFase() == fase
                        && ambosConectados(estado),
                segundos
        );
    }

    private EstadoJogoResponse disputarAteLoja(
            int rodadaDesejada)
            throws InterruptedException {

        for (int i = 0; i < 1000; i++) {

            EstadoJogoResponse estado =
                    consultarEstado(VITOR);

            assertNull(erroHeartbeat.get());

            assertFalse(
                    estado.getCompeticaoEncerrada(),
                    "Competicao encerrada antes da loja."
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

        EstadoJogoResponse estado =
                disputarAteLoja(2);

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado.getFase()
        );

        assertEquals(
                2,
                estado.getNumeroRodada()
        );

        assertEquals(
                3,
                estado.getPetiscosLojaCount()
        );

        assertTrue(
                estado.getTempoLojaRestanteSegundos() > 0
        );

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

        String jogador =
                jogadorComMaiorSaldo(estado);

        if (buscarJogador(estado, jogador)
                .getPontosPetiscos() >= custo) {

            return jogador;
        }

        estado = disputarAteLoja(4);

        jogador = jogadorComMaiorSaldo(estado);

        assertTrue(
                buscarJogador(estado, jogador)
                        .getPontosPetiscos() >= custo
        );

        return jogador;
    }

    private String prepararTorresmo()
            throws InterruptedException {

        String comprador =
                abrirLojaComSaldoSuficiente(4);

        int saldoAnterior = buscarJogador(
                consultarEstado(comprador),
                comprador
        ).getPontosPetiscos();

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.TORRESMO
                ).getResultado()
        );

        assertEquals(
                saldoAnterior - 4,
                buscarJogador(
                        consultarEstado(comprador),
                        comprador
                ).getPontosPetiscos()
        );

        aguardarFase(
                FasePartidaMensagem.PREPARACAO_RODADA,
                40
        );

        EstadoJogoResponse estado =
                consultarEstado(comprador);

        assertFalse(
                estado.getEstouPreparado()
        );

        assertTrue(
                estado.getPossoUtilizarPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.TORRESMO,
                estado.getMeuPetisco()
        );

        assertTrue(
                estado.getTempoPreparacaoRestanteSegundos() > 0
        );

        return comprador;
    }

    // ==========================================
    // TESTE 1 - DESCONEXAO DURANTE A PARTIDA
    // ==========================================

    @Test
    void devePausarPartidaAoEncerrarCanal()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                consultarEstado(YAGO);

        desconectar(VITOR);

        assertTrue(
                canalVitor.isShutdown()
        );

        assertTrue(
                canalVitor.isTerminated()
        );

        assertFalse(heartbeatVitor);
        assertTrue(heartbeatYago);

        assertFalse(
                canalYago.isShutdown()
        );

        EstadoJogoResponse pausado =
                aguardarPausa(VITOR);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                pausado.getFase()
        );

        assertEquals(
                antes.getMinhaMaoList(),
                pausado.getMinhaMaoList()
        );

        assertEquals(
                antes.getPecasMesaList(),
                pausado.getPecasMesaList()
        );

        assertEquals(
                antes.getJogadorDaVez(),
                pausado.getJogadorDaVez()
        );

        observadorYago.aguardar(
                estado -> estado.getPartidaPausada()
                        && estado.getJogadoresDesconectadosList()
                        .contains(VITOR),
                10
        );

        System.out.println(
                "[OK] Encerramento do canal pausou a partida."
        );
    }

    // ==========================================
    // TESTE 2 - BLOQUEIO DE ACOES DURANTE A PAUSA
    // ==========================================

    @Test
    void deveBloquearAcoesDuranteDesconexao()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse estado =
                consultarEstado(VITOR);

        String conectado =
                estado.getJogadorDaVez();

        String desconectado =
                adversarioDe(conectado);

        EstadoJogoResponse antes =
                consultarEstado(conectado);

        desconectar(desconectado);

        aguardarPausa(desconectado);

        verificarAcaoBloqueada(
                () -> jogarPeca(
                        conectado,
                        0,
                        LadoJogada.ESQUERDA
                )
        );

        verificarAcaoBloqueada(
                () -> stubDe(conectado)
                        .comprarPeca(
                                criarAcao(conectado)
                        )
        );

        verificarAcaoBloqueada(
                () -> stubDe(conectado)
                        .passarVez(
                                criarAcao(conectado)
                        )
        );

        verificarAcaoBloqueada(
                () -> comprarPetisco(
                        conectado,
                        TipoPetiscoMensagem.OVO_COLORIDO
                )
        );

        verificarAcaoBloqueada(
                () -> utilizarPetisco(
                        conectado,
                        TipoPetiscoMensagem.OVO_COLORIDO,
                        null
                )
        );

        EstadoJogoResponse depois =
                consultarEstado(conectado);

        assertTrue(
                depois.getPartidaPausada()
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

        verificarPontuacaoPreservada(
                antes,
                depois
        );

        System.out.println(
                "[OK] Acoes bloqueadas durante a pausa."
        );
    }

    // ==========================================
    // TESTE 3 - RECONEXAO COM NOVO CANAL
    // ==========================================

    @Test
    void deveReconectarUtilizandoNovoCanal()
            throws Exception {

        executarPrimeiraJogada();

        ManagedChannel canalAnterior =
                canalVitor;

        String tokenAnterior =
                tokenVitor;

        String salaAnterior =
                codigoSala;

        desconectar(VITOR);

        aguardarPausa(VITOR);

        Thread.sleep(2000);

        reconectar(VITOR);

        assertNotSame(
                canalAnterior,
                canalVitor
        );

        assertTrue(
                canalAnterior.isTerminated()
        );

        assertFalse(
                canalVitor.isShutdown()
        );

        assertEquals(
                tokenAnterior,
                tokenVitor
        );

        assertEquals(
                salaAnterior,
                codigoSala
        );

        EstadoJogoResponse estadoVitor =
                aguardarRetomada(VITOR);

        EstadoJogoResponse estadoYago =
                aguardarRetomada(YAGO);

        observadorVitor.aguardar(
                this::ambosConectados,
                15
        );

        // Consome primeiro a notificacao da pausa,
        // evitando aceitar um estado antigo da fila.

        observadorYago.aguardar(
                EstadoJogoResponse::getPartidaPausada,
                10
        );

        observadorYago.aguardar(
                this::ambosConectados,
                15
        );

        assertEquals(
                estadoVitor.getPecasMesaList(),
                estadoYago.getPecasMesaList()
        );

        assertEquals(
                estadoVitor.getJogadorDaVez(),
                estadoYago.getJogadorDaVez()
        );

        assertTrue(heartbeatVitor);
        assertTrue(heartbeatYago);

        assertNull(observadorVitor.erro);
        assertNull(observadorYago.erro);

        System.out.println(
                "[OK] Reconexao realizada com novo canal."
        );
    }

    // ==========================================
    // TESTE 4 - PRESERVACAO DOS DADOS
    // ==========================================

    @Test
    void devePreservarEstadoAposReconexao()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antesVitor =
                consultarEstado(VITOR);

        EstadoJogoResponse antesYago =
                consultarEstado(YAGO);

        desconectar(YAGO);

        aguardarPausa(YAGO);

        Thread.sleep(2000);

        reconectar(YAGO);

        EstadoJogoResponse depoisVitor =
                aguardarRetomada(VITOR);

        EstadoJogoResponse depoisYago =
                aguardarRetomada(YAGO);

        verificarEstadoPreservado(
                antesVitor,
                depoisVitor
        );

        verificarEstadoPreservado(
                antesYago,
                depoisYago
        );

        // Verifica se a partida continua jogavel.

        executarTurno(depoisVitor);

        EstadoJogoResponse aposTurno =
                consultarEstado(VITOR);

        assertFalse(
                aposTurno.getPartidaPausada()
        );

        assertFalse(
                aposTurno.getCompeticaoEncerrada()
        );

        assertNotEquals(
                depoisVitor.getJogadorDaVez(),
                aposTurno.getJogadorDaVez()
        );

        System.out.println(
                "[OK] Maos, mesa, turno e pontuacao preservados."
        );

        System.out.println(
                "[OK] Partida continuou normalmente."
        );
    }

    // ==========================================
    // TESTE 5 - DESCONEXAO DURANTE A LOJA
    // ==========================================

    @Test
    void deveCongelarLojaAoEncerrarCanal()
            throws Exception {

        EstadoJogoResponse loja =
                abrirPrimeiraLoja();

        String comprador =
                jogadorComMaiorSaldo(loja);

        String adversario =
                adversarioDe(comprador);

        int saldoAnterior = buscarJogador(
                consultarEstado(comprador),
                comprador
        ).getPontosPetiscos();

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        comprador,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        EstadoJogoResponse antesComprador =
                consultarEstado(comprador);

        EstadoJogoResponse antesAdversario =
                consultarEstado(adversario);

        assertEquals(
                saldoAnterior - 2,
                buscarJogador(
                        antesComprador,
                        comprador
                ).getPontosPetiscos()
        );

        desconectar(comprador);

        EstadoJogoResponse pausado =
                aguardarPausa(comprador);

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                pausado.getFase()
        );

        long tempoCongelado =
                pausado.getTempoLojaRestanteSegundos();

        assertTrue(tempoCongelado > 0);

        Thread.sleep(3000);

        EstadoJogoResponse durantePausa =
                consultarEstado(adversario);

        assertTrue(
                durantePausa.getPartidaPausada()
        );

        assertEquals(
                tempoCongelado,
                durantePausa.getTempoLojaRestanteSegundos()
        );

        verificarAcaoBloqueada(
                () -> comprarPetisco(
                        adversario,
                        TipoPetiscoMensagem.OVO_COLORIDO
                )
        );

        reconectar(comprador);

        EstadoJogoResponse recuperadoComprador =
                aguardarRetomada(comprador);

        EstadoJogoResponse recuperadoAdversario =
                aguardarRetomada(adversario);

        verificarEstadoPreservado(
                antesComprador,
                recuperadoComprador
        );

        verificarEstadoPreservado(
                antesAdversario,
                recuperadoAdversario
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                recuperadoComprador.getMeuPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                recuperadoAdversario.getMeuPetisco()
        );

        assertTrue(
                recuperadoComprador.getJaCompreiNestaLoja()
        );

        assertTrue(
                recuperadoComprador
                        .getTempoLojaRestanteSegundos() > 0
        );

        assertTrue(
                recuperadoComprador
                        .getTempoLojaRestanteSegundos()
                        <= tempoCongelado
        );

        EstadoJogoResponse novaRodada =
                aguardarEstado(
                        comprador,
                        estado -> estado.getNumeroRodada() == 3
                                && estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        40
                );

        assertEquals(
                7,
                novaRodada.getMinhaMaoCount()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                novaRodada.getMeuPetisco()
        );

        System.out.println(
                "[OK] Loja congelada durante desconexao."
        );

        System.out.println(
                "[OK] Compra e saldo preservados."
        );

        System.out.println(
                "[OK] Loja retomada normalmente."
        );
    }

    // ==========================================
    // TESTE 6 - DESCONEXAO DURANTE PREPARACAO
    // ==========================================

    @Test
    void deveCongelarPreparacaoAoEncerrarCanal()
            throws Exception {

        String comprador =
                prepararTorresmo();

        String adversario =
                adversarioDe(comprador);

        EstadoJogoResponse antesComprador =
                consultarEstado(comprador);

        EstadoJogoResponse antesAdversario =
                consultarEstado(adversario);

        desconectar(comprador);

        EstadoJogoResponse pausado =
                aguardarPausa(comprador);

        assertEquals(
                FasePartidaMensagem.PREPARACAO_RODADA,
                pausado.getFase()
        );

        long tempoCongelado =
                pausado.getTempoPreparacaoRestanteSegundos();

        assertTrue(tempoCongelado > 0);

        Thread.sleep(3000);

        EstadoJogoResponse durantePausa =
                consultarEstado(adversario);

        assertTrue(
                durantePausa.getPartidaPausada()
        );

        assertEquals(
                tempoCongelado,
                durantePausa
                        .getTempoPreparacaoRestanteSegundos()
        );

        verificarAcaoBloqueada(
                () -> stubDe(adversario)
                        .confirmarPreparacao(
                                criarAcao(adversario)
                        )
        );

        verificarAcaoBloqueada(
                () -> utilizarPetisco(
                        adversario,
                        TipoPetiscoMensagem.TORRESMO,
                        null
                )
        );

        reconectar(comprador);

        EstadoJogoResponse recuperadoComprador =
                aguardarRetomada(comprador);

        EstadoJogoResponse recuperadoAdversario =
                aguardarRetomada(adversario);

        verificarEstadoPreservado(
                antesComprador,
                recuperadoComprador
        );

        verificarEstadoPreservado(
                antesAdversario,
                recuperadoAdversario
        );

        assertEquals(
                FasePartidaMensagem.PREPARACAO_RODADA,
                recuperadoComprador.getFase()
        );

        assertTrue(
                recuperadoComprador
                        .getTempoPreparacaoRestanteSegundos() > 0
        );

        assertTrue(
                recuperadoComprador
                        .getTempoPreparacaoRestanteSegundos()
                        <= tempoCongelado
        );

        assertTrue(
                recuperadoComprador.getPossoUtilizarPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.TORRESMO,
                recuperadoComprador.getMeuPetisco()
        );

        UtilizarPetiscoResponse uso =
                utilizarPetisco(
                        comprador,
                        TipoPetiscoMensagem.TORRESMO,
                        null
                );

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

        EstadoJogoResponse depois =
                aguardarEstado(
                        comprador,
                        estado -> estado.getFase()
                                == FasePartidaMensagem.EM_ANDAMENTO
                                && ambosConectados(estado),
                        10
                );

        assertEquals(
                7,
                depois.getMinhaMaoCount()
        );

        assertEquals(
                14,
                depois.getPecasBaralho()
        );

        assertEquals(
                0,
                depois.getPecasMesaCount()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertTrue(
                depois.getEstouPreparado()
        );

        assertEquals(
                antesAdversario.getMinhaMaoList(),
                consultarEstado(adversario)
                        .getMinhaMaoList()
        );

        System.out.println(
                "[OK] Preparacao congelada e retomada."
        );

        System.out.println(
                "[OK] Torresmo utilizado apos reconexao."
        );
    }

    // ==========================================
    // TESTE 7 - EXPIRACAO DO PRAZO
    // ==========================================

    @Test
    void deveEncerrarCompeticaoAoExpirarPrazo()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                consultarEstado(YAGO);

        desconectar(VITOR);

        aguardarPausa(VITOR);

        System.out.println(
                "[ONLINE] Aguardando expiracao do prazo."
        );

        EstadoJogoResponse encerrado =
                aguardarEncerramento(YAGO);

        verificarPontuacaoPreservada(
                antes,
                encerrado
        );

        EstadoJogoResponse notificacao =
                observadorYago.aguardar(
                        EstadoJogoResponse::getCompeticaoEncerrada,
                        10
                );

        verificarEncerramentoPorDesconexao(
                notificacao
        );

        assertTrue(
                canalVitor.isTerminated()
        );

        assertFalse(
                heartbeatVitor
        );

        System.out.println(
                "[OK] Competicao encerrada por desconexao."
        );

        System.out.println(
                "[OK] Jogador conectado recebeu notificacao."
        );
    }

    // ==========================================
    // TESTE 8 - RECONEXAO APOS EXPIRACAO
    // ==========================================

    @Test
    void deveInformarEncerramentoAoJogadorQueRetornar()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                consultarEstado(VITOR);

        desconectar(VITOR);

        aguardarPausa(VITOR);

        aguardarEncerramento(YAGO);

        System.out.println(
                "[ONLINE] Tentando reconectar apos expiracao."
        );

        reconectar(VITOR);

        EstadoJogoResponse recuperado =
                observadorVitor.aguardar(
                        EstadoJogoResponse::getCompeticaoEncerrada,
                        15
                );

        verificarEncerramentoPorDesconexao(
                recuperado
        );

        EstadoJogoResponse consulta =
                consultarEstado(VITOR);

        verificarEncerramentoPorDesconexao(
                consulta
        );

        verificarPontuacaoPreservada(
                antes,
                consulta
        );

        assertFalse(
                consulta.getPartidaPausada()
        );

        verificarAcaoBloqueada(
                () -> jogarPeca(
                        VITOR,
                        0,
                        LadoJogada.ESQUERDA
                )
        );

        System.out.println(
                "[OK] Jogador recebeu motivo do encerramento."
        );

        System.out.println(
                "[OK] Competicao encerrada nao foi retomada."
        );
    }

    // ==========================================
    // TESTE 9 - AMBOS OS JOGADORES DESCONECTADOS
    // ==========================================

    @Test
    void deveEncerrarCompeticaoComAmbosDesconectados()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antes =
                consultarEstado(VITOR);

        desconectar(VITOR);

        aguardarPausa(VITOR);

        desconectar(YAGO);

        assertTrue(
                canalVitor.isTerminated()
        );

        assertTrue(
                canalYago.isTerminated()
        );

        assertFalse(heartbeatVitor);
        assertFalse(heartbeatYago);

        System.out.println(
                "[ONLINE] Ambos os jogadores desconectados."
        );

        // Nenhuma consulta ou heartbeat durante a espera.
        // O monitor do servidor deve encerrar a competicao.

        Thread.sleep(
                TimeUnit.SECONDS.toMillis(
                        ConfiguracaoServidor
                                .TEMPO_RECONEXAO_SEGUNDOS + 5L
                )
        );

        reconectar(VITOR);

        EstadoJogoResponse estadoVitor =
                observadorVitor.aguardar(
                        EstadoJogoResponse::getCompeticaoEncerrada,
                        15
                );

        verificarEncerramentoPorDesconexao(
                estadoVitor
        );

        reconectar(YAGO);

        EstadoJogoResponse estadoYago =
                observadorYago.aguardar(
                        EstadoJogoResponse::getCompeticaoEncerrada,
                        15
                );

        verificarEncerramentoPorDesconexao(
                estadoYago
        );

        verificarPontuacaoPreservada(
                antes,
                estadoVitor
        );

        verificarPontuacaoPreservada(
                antes,
                estadoYago
        );

        assertEquals(
                estadoVitor.getMotivoEncerramento(),
                estadoYago.getMotivoEncerramento()
        );

        System.out.println(
                "[OK] Competicao encerrada com ambos offline."
        );

        System.out.println(
                "[OK] Ambos receberam motivo do encerramento."
        );
    }

    // ==========================================
    // TESTE 10 - DESCONEXOES CONSECUTIVAS
    // ==========================================

    @Test
    void deveReiniciarPrazoAposCadaReconexao()
            throws Exception {

        executarPrimeiraJogada();

        EstadoJogoResponse antesVitor =
                consultarEstado(VITOR);

        EstadoJogoResponse antesYago =
                consultarEstado(YAGO);

        desconectar(VITOR);

        EstadoJogoResponse primeiraPausa =
                aguardarPausa(VITOR);

        long primeiroPrazo =
                primeiraPausa
                        .getTempoReconexaoRestanteSegundos();

        Thread.sleep(5000);

        EstadoJogoResponse durantePausa =
                consultarEstado(YAGO);

        long prazoReduzido =
                durantePausa
                        .getTempoReconexaoRestanteSegundos();

        assertTrue(
                prazoReduzido < primeiroPrazo
        );

        assertTrue(
                prazoReduzido > 0
        );

        reconectar(VITOR);

        aguardarRetomada(VITOR);
        aguardarRetomada(YAGO);

        desconectar(YAGO);

        EstadoJogoResponse segundaPausa =
                aguardarPausa(YAGO);

        long novoPrazo =
                segundaPausa
                        .getTempoReconexaoRestanteSegundos();

        assertTrue(
                novoPrazo > prazoReduzido,
                "O prazo de reconexao deveria ser reiniciado."
        );

        assertTrue(
                novoPrazo
                        <= ConfiguracaoServidor
                        .TEMPO_RECONEXAO_SEGUNDOS
        );

        reconectar(YAGO);

        aguardarRetomada(VITOR);
        aguardarRetomada(YAGO);

        // Alterna novas desconexoes entre os jogadores.

        for (String nome : List.of(VITOR, YAGO)) {

            ManagedChannel canalAnterior =
                    canalDe(nome);

            desconectar(nome);

            aguardarPausa(nome);

            Thread.sleep(1000);

            reconectar(nome);

            assertNotSame(
                    canalAnterior,
                    canalDe(nome)
            );

            assertTrue(
                    canalAnterior.isTerminated()
            );

            EstadoJogoResponse depoisVitor =
                    aguardarRetomada(VITOR);

            EstadoJogoResponse depoisYago =
                    aguardarRetomada(YAGO);

            verificarEstadoPreservado(
                    antesVitor,
                    depoisVitor
            );

            verificarEstadoPreservado(
                    antesYago,
                    depoisYago
            );
        }

        assertNull(erroHeartbeat.get());

        assertNull(observadorVitor.erro);
        assertNull(observadorYago.erro);

        System.out.println(
                "[OK] Prazo reiniciado apos cada retomada."
        );

        System.out.println(
                "[OK] Estado preservado em desconexoes consecutivas."
        );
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
        public void onNext(
                EstadoJogoResponse estado) {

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

                EstadoJogoResponse estado =
                        estados.poll(
                                200,
                                TimeUnit.MILLISECONDS
                        );

                if (estado != null
                        && condicao.test(estado)) {

                    return estado;
                }

                if (erro != null) {

                    return fail(
                            "Erro no streaming.",
                            erro
                    );
                }

                if (encerrado && estados.isEmpty()) {

                    return fail(
                            "Streaming encerrado antes "
                                    + "do estado esperado."
                    );
                }
            }

            return fail(
                    "Estado esperado nao recebido "
                            + "pelo streaming."
            );
        }
    }
}