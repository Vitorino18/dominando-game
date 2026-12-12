import br.com.dominando.grpc.*;
import br.com.dominando.model.*;
import br.com.dominando.server.*;
import br.com.dominando.service.SalaService;

import io.grpc.*;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(value = 10, unit = TimeUnit.MINUTES)
public class DesceUmaCompeticaoCompletaTest {

    private Server servidor;

    private ManagedChannel canalVitor;
    private ManagedChannel canalYago;

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubVitor;
    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stubYago;

    private SalaService salaService;

    private String codigoSala;
    private String tokenVitor;
    private String tokenYago;

    private ObservadorEstado observadorVitor;
    private ObservadorEstado observadorYago;

    private ScheduledExecutorService executorHeartbeat;

    private final AtomicReference<Throwable> erroHeartbeat =
            new AtomicReference<>();

    // ==========================================
    // CONFIGURACAO
    // ==========================================

    @BeforeEach
    void configurar() throws Exception {

        salaService = new SalaService();

        servidor = ServerBuilder.forPort(0)
                .addService(new DesceUmaGrpcService(salaService))
                .build()
                .start();

        int porta = servidor.getPort();

        canalVitor = ManagedChannelBuilder
                .forAddress("localhost", porta)
                .usePlaintext()
                .build();

        canalYago = ManagedChannelBuilder
                .forAddress("localhost", porta)
                .usePlaintext()
                .build();

        stubVitor = DesceUmaServiceGrpc
                .newBlockingStub(canalVitor);

        stubYago = DesceUmaServiceGrpc
                .newBlockingStub(canalYago);

        CriarSalaResponse criacao = stubVitor
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .criarSala(
                        CriarSalaRequest.newBuilder()
                                .setNomeCriador("Vitor")
                                .build()
                );

        codigoSala = criacao.getCodigoSala();
        tokenVitor = criacao.getTokenJogador();

        EntrarSalaResponse entrada = stubYago
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .entrarSala(
                        EntrarSalaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setNomeJogador("Yago")
                                .build()
                );

        tokenYago = entrada.getTokenJogador();

        iniciarHeartbeats();
        iniciarStreams();
        aguardarInicioDisponivel();

        IniciarPartidaResponse inicio = stubVitor
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(tokenVitor)
                                .build()
                );

        assertTrue(inicio.getIniciada());

        aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                15
        );

        EstadoJogoResponse estadoVitor =
                consultarEstado("Vitor");

        EstadoJogoResponse estadoYago =
                consultarEstado("Yago");

        verificarConexoes(estadoVitor);
        verificarConexoes(estadoYago);

        assertEquals(7, estadoVitor.getMinhaMaoCount());
        assertEquals(7, estadoYago.getMinhaMaoCount());

        assertEquals(14, estadoVitor.getPecasBaralho());
        assertEquals(14, estadoYago.getPecasBaralho());

        System.out.println(
                "\n========================================"
        );

        System.out.println(
                "[TESTE] Sala criada: " + codigoSala
        );

        System.out.println(
                "[TESTE] Servidor iniciado na porta: " + porta
        );

        System.out.println(
                "[TESTE] Ambos os jogadores conectados."
        );

        System.out.println(
                "========================================"
        );
    }

    // ==========================================
    // ENCERRAMENTO
    // ==========================================

    @AfterEach
    void encerrar() throws Exception {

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

        if (salaService != null) {
            salaService.encerrar();
        }

        if (servidor != null) {

            servidor.shutdownNow();

            servidor.awaitTermination(
                    5, TimeUnit.SECONDS
            );
        }

        assertNull(
                erroHeartbeat.get(),
                "Falha no envio de heartbeat."
        );

        System.out.println(
                "[TESTE] Servidor encerrado."
        );
    }

    // ==========================================
    // HEARTBEAT
    // ==========================================

    private void enviarHeartbeat(String nome) {

        DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stub =
                nome.equals("Vitor")
                        ? stubVitor
                        : stubYago;

        HeartbeatResponse resposta = stub
                .withDeadlineAfter(3, TimeUnit.SECONDS)
                .heartbeat(acaoSimples(nome));

        assertTrue(
                resposta.getRecebido(),
                "Heartbeat nao confirmado."
        );
    }

    private void enviarHeartbeatPeriodico(String nome) {

        try {

            enviarHeartbeat(nome);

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
    // STREAMING
    // ==========================================

    private void iniciarStreams() {

        observadorVitor = new ObservadorEstado();
        observadorYago = new ObservadorEstado();

        observadorVitor.iniciar(
                DesceUmaServiceGrpc.newStub(canalVitor),
                criarEstadoRequest("Vitor")
        );

        observadorYago.iniciar(
                DesceUmaServiceGrpc.newStub(canalYago),
                criarEstadoRequest("Yago")
        );
    }

    // ==========================================
    // AGUARDAR CONEXAO DOS JOGADORES
    // ==========================================

    private void aguardarInicioDisponivel()
            throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(15);

        while (System.nanoTime() - prazo < 0) {

            assertNull(erroHeartbeat.get());

            assertNull(
                    observadorVitor.erro.get(),
                    "Falha no streaming de Vitor."
            );

            assertNull(
                    observadorYago.erro.get(),
                    "Falha no streaming de Yago."
            );

            ConsultarSalaResponse resposta = stubVitor
                    .withDeadlineAfter(5, TimeUnit.SECONDS)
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
                        + "para iniciar a partida."
        );
    }

    // ==========================================
    // VERIFICAR CONEXOES
    // ==========================================

    private void verificarConexoes(
            EstadoJogoResponse estado
    ) {

        assertNull(
                erroHeartbeat.get(),
                "Falha inesperada no heartbeat."
        );

        assertNull(
                observadorVitor.erro.get(),
                "Falha inesperada no streaming de Vitor."
        );

        assertNull(
                observadorYago.erro.get(),
                "Falha inesperada no streaming de Yago."
        );

        assertFalse(
                estado.getPartidaPausada(),
                "A partida foi pausada inesperadamente."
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

        assertEquals(
                0,
                estado.getJogadoresDesconectadosCount()
        );

        assertEquals(
                0,
                estado.getTempoReconexaoRestanteSegundos()
        );
    }

    // ==========================================
    // METODOS AUXILIARES
    // ==========================================

    private Sala getSala() {

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        return sala;
    }

    private String tokenDe(String nome) {

        return switch (nome) {

            case "Vitor" -> tokenVitor;
            case "Yago" -> tokenYago;

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido: " + nome
            );
        };
    }

    private String adversarioDe(String nome) {

        return switch (nome) {

            case "Vitor" -> "Yago";
            case "Yago" -> "Vitor";

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido: " + nome
            );
        };
    }

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub
    stubDe(String nome) {

        return switch (nome) {

            case "Vitor" -> stubVitor.withDeadlineAfter(
                    5, TimeUnit.SECONDS
            );

            case "Yago" -> stubYago.withDeadlineAfter(
                    5, TimeUnit.SECONDS
            );

            default -> throw new IllegalArgumentException(
                    "Jogador desconhecido: " + nome
            );
        };
    }

    private EstadoJogoRequest criarEstadoRequest(
            String nome
    ) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDe(nome))
                .build();
    }

    private EstadoJogoResponse consultarEstado(
            String nome
    ) {

        return stubDe(nome).consultarEstadoJogo(
                criarEstadoRequest(nome)
        );
    }

    private EstadoJogoResponse estado() {

        return consultarEstado("Vitor");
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

    private int saldo(String nome) {

        return buscarJogador(
                estado(),
                nome
        ).getPontosPetiscos();
    }

    private int vitorias(String nome) {

        return buscarJogador(
                estado(),
                nome
        ).getVitorias();
    }

    private ComprarPetiscoResponse comprarPetisco(
            String nome,
            TipoPetiscoMensagem tipo
    ) {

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
            TipoPetiscoMensagem tipo
    ) {

        return stubDe(nome).utilizarPetisco(
                UtilizarPetiscoRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setTipo(tipo)
                        .build()
        );
    }

    private AcaoSimplesRequest acaoSimples(
            String nome
    ) {

        return AcaoSimplesRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(tokenDe(nome))
                .build();
    }

    // ==========================================
    // AGUARDAR FASE
    // ==========================================

    private EstadoJogoResponse aguardarFase(
            FasePartidaMensagem faseEsperada,
            int limiteSegundos
    ) throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(limiteSegundos);

        Thread.sleep(1000);

        while (System.nanoTime() - prazo < 0) {

            EstadoJogoResponse atual = estado();

            verificarConexoes(atual);

            assertFalse(
                    atual.getCompeticaoEncerrada(),
                    "A competicao terminou inesperadamente."
            );

            if (atual.getFase() == faseEsperada) {
                return atual;
            }

            Thread.sleep(500);
        }

        return fail(
                "Tempo excedido aguardando fase: "
                        + faseEsperada
        );
    }

    private void aguardarFechamentoLoja()
            throws InterruptedException {

        System.out.println(
                "[TESTE] Aguardando fechamento da loja..."
        );

        aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                40
        );

        EstadoJogoResponse atual = estado();

        assertEquals(
                0,
                atual.getTempoLojaRestanteSegundos()
        );

        assertEquals(
                0,
                atual.getPetiscosLojaCount()
        );

        assertEquals(
                0,
                atual.getPecasMesaCount()
        );

        assertEquals(
                14,
                atual.getPecasBaralho()
        );

        assertEquals(
                7,
                consultarEstado("Vitor").getMinhaMaoCount()
        );

        assertEquals(
                7,
                consultarEstado("Yago").getMinhaMaoCount()
        );
    }

    // ==========================================
    // PREPARACAO CONTROLADA DAS RODADAS
    // ==========================================

    private Peca escolherPeca(Jogador jogador) {

        return jogador.getMao()
                .stream()
                .filter(Peca::bucha)
                .max(
                        Comparator.comparingInt(
                                Peca::getLadoA
                        )
                )
                .orElseGet(() -> jogador.getMao()
                        .stream()
                        .max(
                                Comparator.comparingInt(
                                        p -> p.getLadoA()
                                                + p.getLadoB()
                                )
                        )
                        .orElseThrow()
                );
    }

    private void deixarUmaPeca(
            Partida partida,
            Jogador jogador,
            Peca escolhida
    ) {

        List<Peca> mao =
                List.copyOf(jogador.getMao());

        jogador.limparMao();

        for (Peca peca : mao) {

            if (peca != escolhida) {

                partida.getBaralho()
                        .devolverPeca(peca);
            }
        }

        jogador.adicionarPeca(escolhida);
    }

    private AcaoJogoResponse jogarPrimeiraPeca(
            String nome
    ) {

        return stubDe(nome).jogarPeca(
                JogarPecaRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setIndicePeca(0)
                        .setLado(LadoJogada.ESQUERDA)
                        .build()
        );
    }

    // ==========================================
    // FINALIZAR RODADA CONTROLADA
    // ==========================================

    private String finalizarRodada()
            throws InterruptedException {

        EstadoJogoResponse antes = estado();

        verificarConexoes(antes);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                antes.getFase()
        );

        assertFalse(
                antes.getCompeticaoEncerrada()
        );

        Sala sala = getSala();

        String vencedor;

        synchronized (sala) {

            Partida partida = sala.getPartidaGeral()
                    .getPartidaAtual();

            assertNotNull(partida);

            assertTrue(
                    partida.getMesa()
                            .getPecasMesa()
                            .isEmpty()
            );

            Jogador jogador =
                    partida.getJogadorVez();

            vencedor = jogador.getNome();

            Peca escolhida =
                    escolherPeca(jogador);

            deixarUmaPeca(
                    partida,
                    jogador,
                    escolhida
            );
        }

        JogadorMensagem jogadorAntes =
                buscarJogador(antes, vencedor);

        AcaoJogoResponse resposta =
                jogarPrimeiraPeca(vencedor);

        assertEquals(
                "PARTIDA_ENCERRADA",
                resposta.getResultado()
        );

        Thread.sleep(500);

        EstadoJogoResponse depois = estado();

        JogadorMensagem jogadorDepois =
                buscarJogador(depois, vencedor);

        assertEquals(
                jogadorAntes.getVitorias() + 1,
                jogadorDepois.getVitorias()
        );

        assertEquals(
                jogadorAntes.getPontosPetiscos() + 2,
                jogadorDepois.getPontosPetiscos()
        );

        assertEquals(
                jogadorAntes.getVitorias() + 1,
                vitorias(vencedor)
        );

        System.out.println(
                "[TESTE] Vencedor da rodada: "
                        + vencedor
        );

        Thread.sleep(500);

        return vencedor;
    }

    // ==========================================
    // FINALIZAR RODADA COM VENCEDOR ESCOLHIDO
    // ==========================================

    private void finalizarRodadaComVencedor(
            String vencedor
    ) throws InterruptedException {

        EstadoJogoResponse antes = estado();

        verificarConexoes(antes);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                antes.getFase()
        );

        assertFalse(
                antes.getCompeticaoEncerrada()
        );

        Sala sala = getSala();

        String jogadorInicial =
                antes.getJogadorDaVez();

        if (jogadorInicial.equals(vencedor)) {

            assertEquals(
                    vencedor,
                    finalizarRodada()
            );

            return;
        }

        JogadorMensagem vencedorAntes =
                buscarJogador(antes, vencedor);

        JogadorMensagem adversarioAntes =
                buscarJogador(
                        antes,
                        adversarioDe(vencedor)
                );

        synchronized (sala) {

            Partida partida = sala.getPartidaGeral()
                    .getPartidaAtual();

            assertNotNull(partida);

            assertTrue(
                    partida.getMesa()
                            .getPecasMesa()
                            .isEmpty()
            );

            assertTrue(
                    sala.getPartidaGeral()
                            .getNumeroRodada() > 1
            );

            Jogador inicial =
                    partida.getJogadorVez();

            Jogador desejado =
                    partida.getJogadores()
                            .stream()
                            .filter(j ->
                                    j.getNome().equals(vencedor)
                            )
                            .findFirst()
                            .orElseThrow();

            List<Peca> todas = new ArrayList<>();

            for (Jogador jogador : partida.getJogadores()) {

                todas.addAll(
                        jogador.retirarTodasPecas()
                );
            }

            while (partida.getBaralho()
                    .quantidadePecas() > 0) {

                todas.add(
                        partida.getBaralho().comprarPeca()
                );
            }

            assertEquals(28, todas.size());

            Peca primeira =
                    retirarPeca(todas, 6, 6);

            Peca reserva =
                    retirarPeca(todas, 0, 0);

            Peca ultima =
                    retirarPeca(todas, 6, 5);

            inicial.adicionarPeca(primeira);
            inicial.adicionarPeca(reserva);

            desejado.adicionarPeca(ultima);

            partida.getBaralho()
                    .devolverPecas(todas);
        }

        AcaoJogoResponse primeira =
                jogarPrimeiraPeca(jogadorInicial);

        assertEquals(
                "JOGADA_VALIDA",
                primeira.getResultado()
        );

        Thread.sleep(250);

        AcaoJogoResponse ultima =
                jogarPrimeiraPeca(vencedor);

        assertEquals(
                "PARTIDA_ENCERRADA",
                ultima.getResultado()
        );

        Thread.sleep(500);

        EstadoJogoResponse depois = estado();

        JogadorMensagem vencedorDepois =
                buscarJogador(depois, vencedor);

        JogadorMensagem adversarioDepois =
                buscarJogador(
                        depois,
                        adversarioDe(vencedor)
                );

        assertEquals(
                vencedorAntes.getVitorias() + 1,
                vencedorDepois.getVitorias()
        );

        assertEquals(
                vencedorAntes.getPontosPetiscos() + 2,
                vencedorDepois.getPontosPetiscos()
        );

        assertEquals(
                adversarioAntes.getVitorias(),
                adversarioDepois.getVitorias()
        );

        assertEquals(
                adversarioAntes.getPontosPetiscos(),
                adversarioDepois.getPontosPetiscos()
        );

        System.out.println(
                "[TESTE] Vencedor da rodada: "
                        + vencedor
        );

        Thread.sleep(500);
    }

    // ==========================================
    // RETIRAR PECA ESPECIFICA
    // ==========================================

    private Peca retirarPeca(
            List<Peca> pecas,
            int ladoA,
            int ladoB
    ) {

        for (int i = 0; i < pecas.size(); i++) {

            Peca peca = pecas.get(i);

            boolean corresponde =
                    (peca.getLadoA() == ladoA
                            && peca.getLadoB() == ladoB)
                            ||
                            (peca.getLadoA() == ladoB
                                    && peca.getLadoB() == ladoA);

            if (corresponde) {

                return pecas.remove(i);
            }
        }

        throw new IllegalStateException(
                "Peca nao encontrada: "
                        + ladoA + "|" + ladoB
        );
    }

    // ==========================================
    // ABRIR PRIMEIRA LOJA
    // ==========================================

    private String abrirPrimeiraLoja()
            throws InterruptedException {

        String vencedor = finalizarRodada();

        assertEquals(
                2,
                saldo(vencedor)
        );

        assertEquals(
                1,
                vitorias(vencedor)
        );

        finalizarRodadaComVencedor(vencedor);

        assertEquals(
                4,
                saldo(vencedor)
        );

        assertEquals(
                2,
                vitorias(vencedor)
        );

        EstadoJogoResponse atual = estado();

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                atual.getFase()
        );

        assertEquals(
                2,
                atual.getNumeroRodada()
        );

        assertEquals(
                3,
                atual.getPetiscosLojaCount()
        );

        assertTrue(
                atual.getTempoLojaRestanteSegundos() > 0
        );

        System.out.println(
                "[OK] Primeira loja aberta."
        );

        Thread.sleep(500);

        return vencedor;
    }

    // ==========================================
    // TESTE 1 - EXPIRACAO E COMPRAS CONSECUTIVAS
    // ==========================================

    @Test
    void deveExpirarPetiscoEBloquearCompraConsecutiva()
            throws Exception {

        System.out.println(
                "\n[TESTE] EXPIRACAO E COMPRAS CONSECUTIVAS"
        );

        String vencedor = abrirPrimeiraLoja();

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        assertEquals(
                2,
                saldo(vencedor)
        );

        aguardarFechamentoLoja();

        assertEquals(
                3,
                estado().getNumeroRodada()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        // Finaliza a rodada 3 sem utilizar o petisco.

        finalizarRodadaComVencedor(vencedor);

        assertEquals(
                4,
                estado().getNumeroRodada()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        assertFalse(
                consultarEstado(vencedor)
                        .getPossoUtilizarPetisco()
        );

        assertEquals(
                "PETISCO_INDISPONIVEL",
                utilizarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        System.out.println(
                "[OK] Petisco expirou apos a rodada 3."
        );

        Thread.sleep(500);

        // Finaliza a rodada 4.

        finalizarRodadaComVencedor(vencedor);

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado().getFase()
        );

        assertEquals(
                4,
                estado().getNumeroRodada()
        );

        assertEquals(
                6,
                saldo(vencedor)
        );

        ComprarPetiscoResponse repetido =
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                );

        assertEquals(
                "PETISCO_REPETIDO",
                repetido.getResultado()
        );

        assertEquals(
                6,
                saldo(vencedor)
        );

        System.out.println(
                "[OK] Compra repetida recusada."
        );

        // Um petisco diferente deve ser permitido.

        ComprarPetiscoResponse diferente =
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.COXINHA
                );

        assertEquals(
                "COMPRA_REALIZADA",
                diferente.getResultado()
        );

        assertEquals(
                2,
                saldo(vencedor)
        );

        System.out.println(
                "[OK] Compra de petisco diferente permitida."
        );

        aguardarFechamentoLoja();

        assertEquals(
                5,
                estado().getNumeroRodada()
        );

        assertEquals(
                TipoPetiscoMensagem.COXINHA,
                consultarEstado(vencedor).getMeuPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(
                        adversarioDe(vencedor)
                ).getMeuPetisco()
        );

        System.out.println(
                "[SUCESSO] Expiracao e restricoes funcionando!"
        );
    }

    // ==========================================
    // TESTE 2 - PULAR UMA LOJA
    // ==========================================

    @Test
    void devePermitirMesmoPetiscoDepoisDePularUmaLoja()
            throws Exception {

        System.out.println(
                "\n[TESTE] PULAR UMA LOJA"
        );

        String vencedor = abrirPrimeiraLoja();

        String adversario =
                adversarioDe(vencedor);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        aguardarFechamentoLoja();

        // Rodadas 3 e 4 vencidas pelo adversario.

        finalizarRodadaComVencedor(adversario);
        finalizarRodadaComVencedor(adversario);

        assertEquals(
                4,
                estado().getNumeroRodada()
        );

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado().getFase()
        );

        assertEquals(
                2,
                vitorias(vencedor)
        );

        assertEquals(
                2,
                vitorias(adversario)
        );

        // Nao compra nada na segunda loja.

        System.out.println(
                "[TESTE] Pulando a loja da rodada 4."
        );

        aguardarFechamentoLoja();

        // Rodada 5 vencida pelo comprador original.

        finalizarRodadaComVencedor(vencedor);

        // Rodada 6 vencida pelo adversario.

        finalizarRodadaComVencedor(adversario);

        assertEquals(
                6,
                estado().getNumeroRodada()
        );

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado().getFase()
        );

        assertEquals(
                3,
                vitorias(vencedor)
        );

        assertEquals(
                3,
                vitorias(adversario)
        );

        assertEquals(
                4,
                saldo(vencedor)
        );

        ComprarPetiscoResponse compra =
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                );

        assertEquals(
                "COMPRA_REALIZADA",
                compra.getResultado()
        );

        assertEquals(
                2,
                saldo(vencedor)
        );

        System.out.println(
                "[OK] Mesmo petisco comprado novamente."
        );

        aguardarFechamentoLoja();

        assertEquals(
                7,
                estado().getNumeroRodada()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        System.out.println(
                "[SUCESSO] Restricao reiniciada apos pular loja!"
        );
    }

    // ==========================================
    // PREPARAR EMPATE CONTROLADO
    // ==========================================

    private void prepararEmpate() {

        Sala sala = getSala();

        synchronized (sala) {

            Partida partida = sala.getPartidaGeral()
                    .getPartidaAtual();

            assertNotNull(partida);

            List<Peca> todas = new ArrayList<>();

            for (Jogador jogador : partida.getJogadores()) {

                todas.addAll(
                        jogador.retirarTodasPecas()
                );
            }

            while (partida.getBaralho()
                    .quantidadePecas() > 0) {

                todas.add(
                        partida.getBaralho().comprarPeca()
                );
            }

            assertEquals(
                    28,
                    todas.size()
            );

            assertTrue(
                    partida.getMesa()
                            .getPecasMesa()
                            .isEmpty()
            );

            Jogador primeiro =
                    partida.getJogadores().get(0);

            Jogador segundo =
                    partida.getJogadores().get(1);

            // As duas maos possuem soma igual a 4.

            primeiro.adicionarPeca(
                    retirarPeca(todas, 4, 0)
            );

            segundo.adicionarPeca(
                    retirarPeca(todas, 3, 1)
            );

            // Cria uma mesa com pontas iguais a 6.

            Peca mesa =
                    retirarPeca(todas, 6, 6);

            MesaServiceParaTeste.colocarPeca(
                    partida,
                    mesa
            );

            /*
             * As pecas restantes ficam fora do cenario
             * artificial para simular a cava esgotada.
             *
             * Uma nova Partida restaurara as 28 pecas.
             */

            assertEquals(
                    0,
                    partida.getBaralho().quantidadePecas()
            );

            assertEquals(
                    primeiro.valorTotalMao(),
                    segundo.valorTotalMao()
            );

            assertTrue(
                    partida.rodadaTravada()
            );
        }
    }

    // ==========================================
    // SERVICO AUXILIAR DE MESA
    // ==========================================

    private static class MesaServiceParaTeste {

        static void colocarPeca(
                Partida partida,
                Peca peca
        ) {

            br.com.dominando.service.MesaService mesaService =
                    new br.com.dominando.service.MesaService(
                            partida.getMesa()
                    );

            mesaService.jogarPeca(
                    peca,
                    LadoMesa.ESQUERDA
            );
        }
    }

    // ==========================================
    // TESTE 3 - EMPATE E PRESERVACAO DO PETISCO
    // ==========================================

    @Test
    void deveRepetirRodadaEmpatadaEPreservarPetisco()
            throws Exception {

        System.out.println(
                "\n[TESTE] EMPATE E PRESERVACAO DO PETISCO"
        );

        String vencedor = abrirPrimeiraLoja();

        String adversario =
                adversarioDe(vencedor);

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        aguardarFechamentoLoja();

        assertEquals(
                3,
                estado().getNumeroRodada()
        );

        EstadoJogoResponse antes = estado();

        JogadorMensagem vencedorAntes =
                buscarJogador(antes, vencedor);

        JogadorMensagem adversarioAntes =
                buscarJogador(antes, adversario);

        Partida partidaAnterior;

        synchronized (getSala()) {

            partidaAnterior = getSala()
                    .getPartidaGeral()
                    .getPartidaAtual();
        }

        prepararEmpate();

        String jogadorDaVez =
                estado().getJogadorDaVez();

        /*
         * O passe pelo gRPC dispara a verificacao
         * de encerramento da rodada travada.
         */

        AcaoJogoResponse resposta =
                stubDe(jogadorDaVez).passarVez(
                        acaoSimples(jogadorDaVez)
                );

        assertEquals(
                "VEZ_PASSADA",
                resposta.getResultado()
        );

        Thread.sleep(500);

        EstadoJogoResponse depois = estado();

        verificarConexoes(depois);

        assertEquals(
                3,
                depois.getNumeroRodada()
        );

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                depois.getFase()
        );

        assertFalse(
                depois.getCompeticaoEncerrada()
        );

        synchronized (getSala()) {

            assertNotSame(
                    partidaAnterior,
                    getSala()
                            .getPartidaGeral()
                            .getPartidaAtual()
            );
        }

        JogadorMensagem vencedorDepois =
                buscarJogador(depois, vencedor);

        JogadorMensagem adversarioDepois =
                buscarJogador(depois, adversario);

        assertEquals(
                vencedorAntes.getPontosPetiscos(),
                vencedorDepois.getPontosPetiscos()
        );

        assertEquals(
                adversarioAntes.getPontosPetiscos(),
                adversarioDepois.getPontosPetiscos()
        );

        assertEquals(
                vencedorAntes.getVitorias(),
                vencedorDepois.getVitorias()
        );

        assertEquals(
                adversarioAntes.getVitorias(),
                adversarioDepois.getVitorias()
        );

        assertEquals(
                vencedorAntes.getPontuacao(),
                vencedorDepois.getPontuacao()
        );

        assertEquals(
                adversarioAntes.getPontuacao(),
                adversarioDepois.getPontuacao()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        assertEquals(
                7,
                consultarEstado(vencedor).getMinhaMaoCount()
        );

        assertEquals(
                7,
                consultarEstado(adversario).getMinhaMaoCount()
        );

        assertEquals(
                0,
                depois.getPecasMesaCount()
        );

        assertEquals(
                14,
                depois.getPecasBaralho()
        );

        assertEquals(
                0,
                depois.getPetiscosLojaCount()
        );

        System.out.println(
                "[OK] Numero da rodada preservado."
        );

        System.out.println(
                "[OK] Nenhuma moeda distribuida."
        );

        System.out.println(
                "[OK] Nenhuma tampinha distribuida."
        );

        System.out.println(
                "[OK] Pontuacao preservada."
        );

        System.out.println(
                "[OK] Petisco preservado apos empate."
        );

        System.out.println(
                "[OK] Pecas redistribuidas corretamente."
        );

        Thread.sleep(500);

        // Confirma que o petisco ainda pode ser utilizado.

        assertEquals(
                vencedor,
                estado().getJogadorDaVez()
        );

        assertTrue(
                consultarEstado(vencedor)
                        .getPossoUtilizarPetisco()
        );

        UtilizarPetiscoResponse uso =
                utilizarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                );

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

        assertTrue(
                uso.hasPecaRevelada()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        System.out.println(
                "[SUCESSO] Empate tratado corretamente!"
        );
    }

    // ==========================================
    // TESTE 4 - COMPETICAO COMPLETA DE 9 RODADAS
    // ==========================================

    @Test
    void deveAbrirTodasAsLojasEEncerrarCompeticao()
            throws Exception {

        System.out.println(
                "\n[TESTE] COMPETICAO COMPLETA"
        );

        List<Integer> lojasAbertas =
                new ArrayList<>();

        String primeiroVencedor =
                finalizarRodada();

        String segundoVencedor =
                adversarioDe(primeiroVencedor);

        assertEquals(
                2,
                estado().getNumeroRodada()
        );

        /*
         * Alterna os vencedores:
         *
         * Rodada 1: primeiro jogador
         * Rodada 2: segundo jogador
         * Rodada 3: primeiro jogador
         * Rodada 4: segundo jogador
         * Rodada 5: primeiro jogador
         * Rodada 6: segundo jogador
         * Rodada 7: primeiro jogador
         * Rodada 8: segundo jogador
         * Rodada 9: primeiro jogador
         */

        for (int rodada = 2; rodada <= 9; rodada++) {

            assertEquals(
                    rodada,
                    estado().getNumeroRodada()
            );

            String vencedor = rodada % 2 == 0
                    ? segundoVencedor
                    : primeiroVencedor;

            finalizarRodadaComVencedor(vencedor);

            EstadoJogoResponse atual = estado();

            assertEquals(
                    (rodada + 1) / 2,
                    buscarJogador(
                            atual,
                            primeiroVencedor
                    ).getVitorias()
            );

            assertEquals(
                    rodada / 2,
                    buscarJogador(
                            atual,
                            segundoVencedor
                    ).getVitorias()
            );

            if (rodada == 9) {

                assertTrue(
                        atual.getCompeticaoEncerrada()
                );

                assertEquals(
                        FasePartidaMensagem.ENCERRADA,
                        atual.getFase()
                );

                assertEquals(
                        primeiroVencedor,
                        atual.getCampeao()
                );

                assertEquals(
                        MotivoEncerramentoMensagem.VITORIA_NORMAL,
                        atual.getMotivoEncerramento()
                );

                break;
            }

            assertFalse(
                    atual.getCompeticaoEncerrada()
            );

            if (rodada % 2 == 0) {

                assertEquals(
                        FasePartidaMensagem.LOJA_PETISCOS,
                        atual.getFase()
                );

                assertEquals(
                        rodada,
                        atual.getNumeroRodada()
                );

                assertEquals(
                        3,
                        atual.getPetiscosLojaCount()
                );

                assertTrue(
                        atual.getTempoLojaRestanteSegundos() > 0
                );

                lojasAbertas.add(rodada);

                System.out.println(
                        "[OK] Loja aberta apos rodada "
                                + rodada
                );

                aguardarFechamentoLoja();

                assertEquals(
                        rodada + 1,
                        estado().getNumeroRodada()
                );

            } else {

                assertEquals(
                        FasePartidaMensagem.EM_ANDAMENTO,
                        atual.getFase()
                );

                assertEquals(
                        rodada + 1,
                        atual.getNumeroRodada()
                );

                assertEquals(
                        0,
                        atual.getPetiscosLojaCount()
                );

                System.out.println(
                        "[OK] Nenhuma loja apos rodada "
                                + rodada
                );
            }

            Thread.sleep(500);
        }

        assertEquals(
                List.of(2, 4, 6, 8),
                lojasAbertas
        );

        EstadoJogoResponse finalCompeticao =
                estado();

        verificarEncerramentoNormal(
                finalCompeticao,
                primeiroVencedor,
                9
        );

        assertEquals(
                5,
                vitorias(primeiroVencedor)
        );

        assertEquals(
                4,
                vitorias(segundoVencedor)
        );

        assertEquals(
                10,
                saldo(primeiroVencedor)
        );

        assertEquals(
                8,
                saldo(segundoVencedor)
        );

        Thread.sleep(1000);

        verificarSincronizacaoFinal(
                primeiroVencedor,
                9
        );

        verificarAcoesBloqueadas(
                primeiroVencedor
        );

        Thread.sleep(1000);

        verificarAcoesBloqueadas(
                segundoVencedor
        );

        System.out.println(
                "[OK] Todas as lojas abertas corretamente: "
                        + lojasAbertas
        );

        System.out.println(
                "[OK] Campeao: " + primeiroVencedor
        );

        System.out.println(
                "[OK] Placar final: 5 x 4"
        );

        System.out.println(
                "[SUCESSO] Competicao completa funcionando!"
        );
    }

    // ==========================================
    // TESTE 5 - ENCERRAMENTO EM RODADA PAR
    // ==========================================

    @Test
    void naoDeveAbrirLojaQuandoCompeticaoEncerrarEmRodadaPar()
            throws Exception {

        System.out.println(
                "\n[TESTE] CAMPEONATO ENCERRADO EM RODADA PAR"
        );

        String campeao =
                finalizarRodada();

        String adversario =
                adversarioDe(campeao);

        // Rodada 2: adversario vence.

        finalizarRodadaComVencedor(adversario);

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado().getFase()
        );

        aguardarFechamentoLoja();

        // Rodadas 3 e 4: campeao vence.

        finalizarRodadaComVencedor(campeao);
        finalizarRodadaComVencedor(campeao);

        assertEquals(
                3,
                vitorias(campeao)
        );

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado().getFase()
        );

        aguardarFechamentoLoja();

        // Rodada 5: quarta vitoria.

        finalizarRodadaComVencedor(campeao);

        assertEquals(
                4,
                vitorias(campeao)
        );

        assertFalse(
                estado().getCompeticaoEncerrada()
        );

        // Rodada 6: quinta vitoria.

        finalizarRodadaComVencedor(campeao);

        EstadoJogoResponse atual = estado();

        verificarEncerramentoNormal(
                atual,
                campeao,
                6
        );

        assertEquals(
                5,
                vitorias(campeao)
        );

        assertEquals(
                1,
                vitorias(adversario)
        );

        assertEquals(
                10,
                saldo(campeao)
        );

        assertEquals(
                2,
                saldo(adversario)
        );

        synchronized (getSala()) {

            assertFalse(
                    getSala()
                            .getPartidaGeral()
                            .isLojaAberta()
            );
        }

        Thread.sleep(1000);

        verificarSincronizacaoFinal(
                campeao,
                6
        );

        verificarAcoesBloqueadas(campeao);

        Thread.sleep(1000);

        verificarAcoesBloqueadas(adversario);

        System.out.println(
                "[OK] Campeonato encerrado na rodada 6."
        );

        System.out.println(
                "[OK] Placar final: 5 x 1."
        );

        System.out.println(
                "[OK] Nenhuma loja aberta apos o campeonato."
        );

        System.out.println(
                "[SUCESSO] Encerramento em rodada par funcionando!"
        );
    }

    // ==========================================
    // VERIFICAR ENCERRAMENTO NORMAL
    // ==========================================

    private void verificarEncerramentoNormal(
            EstadoJogoResponse estado,
            String campeao,
            int rodadaFinal
    ) {

        assertTrue(
                estado.getCompeticaoEncerrada()
        );

        assertEquals(
                FasePartidaMensagem.ENCERRADA,
                estado.getFase()
        );

        assertEquals(
                MotivoEncerramentoMensagem.VITORIA_NORMAL,
                estado.getMotivoEncerramento()
        );

        assertEquals(
                campeao,
                estado.getCampeao()
        );

        assertEquals(
                rodadaFinal,
                estado.getNumeroRodada()
        );

        assertFalse(
                estado.getPartidaPausada()
        );

        assertEquals(
                0,
                estado.getPetiscosLojaCount()
        );

        assertEquals(
                0,
                estado.getTempoLojaRestanteSegundos()
        );

        assertEquals(
                0,
                estado.getTempoPreparacaoRestanteSegundos()
        );

        assertEquals(
                0,
                estado.getTempoReconexaoRestanteSegundos()
        );

        assertEquals(
                5,
                buscarJogador(
                        estado,
                        campeao
                ).getVitorias()
        );
    }

    // ==========================================
    // VERIFICAR SINCRONIZACAO FINAL
    // ==========================================

    private void verificarSincronizacaoFinal(
            String campeao,
            int rodadaFinal
    ) throws InterruptedException {

        EstadoJogoResponse estadoVitor =
                consultarEstado("Vitor");

        EstadoJogoResponse estadoYago =
                consultarEstado("Yago");

        verificarEncerramentoNormal(
                estadoVitor,
                campeao,
                rodadaFinal
        );

        verificarEncerramentoNormal(
                estadoYago,
                campeao,
                rodadaFinal
        );

        verificarPlacarIgual(
                estadoVitor,
                estadoYago
        );

        EstadoJogoResponse streamVitor =
                observadorVitor.aguardarEncerramento();

        EstadoJogoResponse streamYago =
                observadorYago.aguardarEncerramento();

        verificarEncerramentoNormal(
                streamVitor,
                campeao,
                rodadaFinal
        );

        verificarEncerramentoNormal(
                streamYago,
                campeao,
                rodadaFinal
        );

        verificarPlacarIgual(
                streamVitor,
                streamYago
        );

        verificarPlacarIgual(
                estadoVitor,
                streamVitor
        );

        verificarPlacarIgual(
                estadoYago,
                streamYago
        );

        System.out.println(
                "[OK] Encerramento sincronizado entre jogadores."
        );

        System.out.println(
                "[OK] Ambos receberam o campeao pelo streaming."
        );
    }

    private void verificarPlacarIgual(
            EstadoJogoResponse primeiro,
            EstadoJogoResponse segundo
    ) {

        assertEquals(
                primeiro.getCampeao(),
                segundo.getCampeao()
        );

        assertEquals(
                primeiro.getNumeroRodada(),
                segundo.getNumeroRodada()
        );

        assertEquals(
                primeiro.getMotivoEncerramento(),
                segundo.getMotivoEncerramento()
        );

        for (String nome : List.of("Vitor", "Yago")) {

            JogadorMensagem jogador1 =
                    buscarJogador(primeiro, nome);

            JogadorMensagem jogador2 =
                    buscarJogador(segundo, nome);

            assertEquals(
                    jogador1.getVitorias(),
                    jogador2.getVitorias()
            );

            assertEquals(
                    jogador1.getPontuacao(),
                    jogador2.getPontuacao()
            );

            assertEquals(
                    jogador1.getPontosPetiscos(),
                    jogador2.getPontosPetiscos()
            );

            assertEquals(
                    jogador1.getGatos(),
                    jogador2.getGatos()
            );
        }
    }

    // ==========================================
    // VERIFICAR ACOES BLOQUEADAS
    // ==========================================

    private void verificarAcoesBloqueadas(
            String nome
    ) throws InterruptedException {

        EstadoJogoResponse antes =
                consultarEstado(nome);

        verificarAcaoBloqueada(
                () -> jogarPrimeiraPeca(nome)
        );

        verificarAcaoBloqueada(
                () -> stubDe(nome).comprarPeca(
                        acaoSimples(nome)
                )
        );

        verificarAcaoBloqueada(
                () -> stubDe(nome).passarVez(
                        acaoSimples(nome)
                )
        );

        verificarAcaoBloqueada(
                () -> comprarPetisco(
                        nome,
                        TipoPetiscoMensagem.OVO_COLORIDO
                )
        );

        verificarAcaoBloqueada(
                () -> utilizarPetisco(
                        nome,
                        TipoPetiscoMensagem.OVO_COLORIDO
                )
        );

        verificarAcaoBloqueada(
                () -> stubDe(nome).confirmarPreparacao(
                        acaoSimples(nome)
                )
        );

        Thread.sleep(500);

        EstadoJogoResponse depois =
                consultarEstado(nome);

        verificarPlacarIgual(
                antes,
                depois
        );

        assertTrue(
                depois.getCompeticaoEncerrada()
        );

        assertEquals(
                FasePartidaMensagem.ENCERRADA,
                depois.getFase()
        );

        System.out.println(
                "[OK] Acoes bloqueadas apos encerramento: "
                        + nome
        );
    }

    private void verificarAcaoBloqueada(
            Runnable acao
    ) {

        StatusRuntimeException erro = assertThrows(
                StatusRuntimeException.class,
                acao::run
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erro.getStatus().getCode()
        );
    }

    // ==========================================
    // OBSERVADOR DO STREAMING
    // ==========================================

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private Context.CancellableContext contexto;

        private final AtomicReference<EstadoJogoResponse>
                estadoFinal = new AtomicReference<>();

        private final AtomicReference<Throwable>
                erro = new AtomicReference<>();

        private final CountDownLatch encerramentoRecebido =
                new CountDownLatch(1);

        private volatile boolean streamEncerrado;

        void iniciar(
                DesceUmaServiceGrpc.DesceUmaServiceStub stub,
                EstadoJogoRequest request
        ) {

            contexto = Context.current()
                    .withCancellation();

            contexto.run(() ->
                    stub.acompanharJogo(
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

        EstadoJogoResponse aguardarEncerramento()
                throws InterruptedException {

            boolean recebeu =
                    encerramentoRecebido.await(
                            15,
                            TimeUnit.SECONDS
                    );

            assertTrue(
                    recebeu,
                    "Streaming nao recebeu o encerramento."
            );

            EstadoJogoResponse estado =
                    estadoFinal.get();

            assertNotNull(
                    estado,
                    "Streaming terminou sem receber "
                            + "o estado final. Erro: "
                            + erro.get()
                            + ". Encerrado: "
                            + streamEncerrado
            );

            assertTrue(
                    estado.getCompeticaoEncerrada()
            );

            return estado;
        }

        @Override
        public void onNext(
                EstadoJogoResponse estado
        ) {

            if (estado.getCompeticaoEncerrada()) {

                estadoFinal.set(estado);

                encerramentoRecebido.countDown();
            }
        }

        @Override
        public void onError(Throwable throwable) {

            erro.compareAndSet(
                    null,
                    throwable
            );

            streamEncerrado = true;

            encerramentoRecebido.countDown();
        }

        @Override
        public void onCompleted() {

            streamEncerrado = true;

            encerramentoRecebido.countDown();
        }
    }
}