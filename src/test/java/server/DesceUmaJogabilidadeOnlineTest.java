package server;

import br.com.dominando.grpc.*;

import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(
        named = "desceuma.online",
        matches = "true"
)
class DesceUmaJogabilidadeOnlineTest {

    private static final String HOST =
            "glaring-surging-saga.ngrok-free.dev";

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

        cliente1 = DesceUmaServiceGrpc.newBlockingStub(canal1);
        cliente2 = DesceUmaServiceGrpc.newBlockingStub(canal2);

        async1 = DesceUmaServiceGrpc.newStub(canal1);
        async2 = DesceUmaServiceGrpc.newStub(canal2);

        prepararPartida();
    }

    @AfterEach
    void finalizar() throws InterruptedException {

        canal1.shutdownNow();
        canal2.shutdownNow();

        canal1.awaitTermination(5, TimeUnit.SECONDS);
        canal2.awaitTermination(5, TimeUnit.SECONDS);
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

        // Com a mesa vazia, existe jogada valida.

        AcaoJogoResponse compraBloqueada =
                comprarPeca(inicial.jogador());

        assertEquals(
                "POSSUI_JOGADA_VALIDA",
                compraBloqueada.getResultado()
        );

        executarPrimeiraJogada();

        // Procura um turno sem jogadas validas.

        EstadoJogoResponse antes =
                procurarTurnoSemJogada();

        String jogador = antes.getJogadorDaVez();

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

        // Uma segunda compra deve ser bloqueada.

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

        AcaoJogoResponse semComprar =
                passarVez(jogador);

        assertEquals(
                "NAO_PODE_PASSAR_SEM_COMPRAR",
                semComprar.getResultado()
        );

        AcaoJogoResponse compra =
                comprarPeca(jogador);

        assertEquals(
                "COMPRA_REALIZADA",
                compra.getResultado()
        );

        EstadoJogoResponse depoisDaCompra =
                consultarEstado(jogador);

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

            assertEquals(
                    adversario(jogador),
                    consultarEstado(jogador)
                            .getJogadorDaVez()
            );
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

            if (estado.getNumeroRodada() != 1) {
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

            Thread.sleep(200);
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

        ObservadorEstado observador1 =
                new ObservadorEstado();

        ObservadorEstado observador2 =
                new ObservadorEstado();

        try {

            observador1.iniciar(
                    async1,
                    criarRequest("Vitor")
            );

            observador2.iniciar(
                    async2,
                    criarRequest("Yago")
            );

            observador1.aguardarMesa(0);
            observador2.aguardarMesa(0);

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

            assertNull(observador1.erro);
            assertNull(observador2.erro);

            System.out.println(
                    "[ONLINE] Ambos receberam a jogada pelo streaming."
            );

        } finally {

            observador1.cancelar();
            observador2.cancelar();
        }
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

    private void prepararPartida() {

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

        IniciarPartidaResponse inicio = cliente1
                .withDeadlineAfter(10, TimeUnit.SECONDS)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(token1)
                                .build()
                );

        assertTrue(inicio.getIniciada());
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

        return consultarEstado("Yago");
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

    private JogadaPossivel encontrarJogadaValida(
            EstadoJogoResponse estado
    ) {

        if (estado.getMinhaMaoCount() == 0) {
            return null;
        }

        if (estado.getPecasMesaCount() == 0) {

            return new JogadaPossivel(
                    0,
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

    private EstadoJogoResponse procurarTurnoSemJogada()
            throws InterruptedException {

        // Limita a busca a 30 turnos da primeira rodada.

        for (int tentativa = 0; tentativa < 30; tentativa++) {

            EstadoJogoResponse estado =
                    consultarJogadorDaVez();

            if (estado.getNumeroRodada() != 1) {
                break;
            }

            assertEquals(
                    FasePartidaMensagem.EM_ANDAMENTO,
                    estado.getFase()
            );

            JogadaPossivel jogada =
                    encontrarJogadaValida(estado);

            if (jogada == null
                    && estado.getPecasBaralho() > 0) {

                return estado;
            }

            if (jogada == null) {
                break;
            }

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

            // Evita uma rajada artificial de requisicoes.

            Thread.sleep(200);
        }

        return fail(
                "Nao foi encontrado um turno sem jogada "
                        + "valida antes do fim da rodada."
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
                        == quantidade) {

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