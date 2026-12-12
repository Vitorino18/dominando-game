
package server;

import br.com.dominando.grpc.*;
import br.com.dominando.model.*;
import br.com.dominando.server.*;
import br.com.dominando.service.SalaService;

import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

public class DesceUmaReconexaoTest {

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

    // CONFIGURAÇÃO DO SERVIDOR E DOS CLIENTES //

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

        CriarSalaResponse criacao = stubVitor.criarSala(
                CriarSalaRequest.newBuilder()
                        .setNomeCriador("Vitor")
                        .build()
        );

        codigoSala = criacao.getCodigoSala();
        tokenVitor = criacao.getTokenJogador();

        EntrarSalaResponse entrada = stubYago.entrarSala(
                EntrarSalaRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setNomeJogador("Yago")
                        .build()
        );

        tokenYago = entrada.getTokenJogador();

        iniciarHeartbeats();

        observadorVitor = new ObservadorEstado();
        observadorYago = new ObservadorEstado();

        observadorVitor.iniciar(
                canalVitor,
                criarRequest(tokenVitor)
        );

        observadorYago.iniciar(
                canalYago,
                criarRequest(tokenYago)
        );

        aguardarJogadoresConectados();

        IniciarPartidaResponse inicio =
                stubVitor.iniciarPartida(
                        IniciarPartidaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenCriador(tokenVitor)
                                .build()
                );

        assertTrue(inicio.getIniciada());

        aguardarRetomada("Vitor");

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
                "[OK] Ambos os jogadores conectados."
        );

        System.out.println(
                "========================================"
        );
    }

    // ENCERRAMENTO DO SERVIDOR E DOS CLIENTES //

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

        System.out.println("[TESTE] Servidor encerrado.");

        assertNull(
                erroHeartbeat.get(),
                "Ocorreu uma falha no envio de heartbeat."
        );
    }

    // CONTROLE DE HEARTBEAT //

    private void enviarHeartbeat(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stub,
            String token) {

        HeartbeatResponse resposta = stub
                .withDeadlineAfter(2, TimeUnit.SECONDS)
                .heartbeat(
                        AcaoSimplesRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenJogador(token)
                                .build()
                );

        assertTrue(resposta.getRecebido());
    }

    private void enviarHeartbeatPeriodico(
            DesceUmaServiceGrpc.DesceUmaServiceBlockingStub stub,
            String token) {

        try {

            enviarHeartbeat(stub, token);

        } catch (RuntimeException | AssertionError erro) {

            erroHeartbeat.compareAndSet(null, erro);
        }
    }

    private void iniciarHeartbeats() {

        enviarHeartbeat(stubVitor, tokenVitor);
        enviarHeartbeat(stubYago, tokenYago);

        executorHeartbeat =
                Executors.newScheduledThreadPool(2);

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico(
                        stubVitor, tokenVitor
                ),
                2, 2, TimeUnit.SECONDS
        );

        executorHeartbeat.scheduleAtFixedRate(
                () -> enviarHeartbeatPeriodico(
                        stubYago, tokenYago
                ),
                2, 2, TimeUnit.SECONDS
        );
    }

    private void aguardarJogadoresConectados()
            throws InterruptedException {

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(5);

        while (System.nanoTime() - prazo < 0) {

            if (sala.podeIniciar()) {
                return;
            }

            Thread.sleep(50);
        }

        fail("Os jogadores não se conectaram dentro do prazo.");
    }

    // MÉTODOS AUXILIARES //

    private EstadoJogoRequest criarRequest(String token) {

        return EstadoJogoRequest.newBuilder()
                .setCodigoSala(codigoSala)
                .setTokenJogador(token)
                .build();
    }

    private EstadoJogoResponse estadoVitor() {

        return stubVitor
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .consultarEstadoJogo(
                        criarRequest(tokenVitor)
                );
    }

    private EstadoJogoResponse estadoYago() {

        return stubYago
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .consultarEstadoJogo(
                        criarRequest(tokenYago)
                );
    }

    private EstadoJogoResponse consultarEstado(String nome) {

        return nome.equals("Vitor")
                ? estadoVitor()
                : estadoYago();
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

    private String tokenDe(String nome) {

        return nome.equals("Vitor")
                ? tokenVitor
                : tokenYago;
    }

    private DesceUmaServiceGrpc.DesceUmaServiceBlockingStub
    stubDe(String nome) {

        return (nome.equals("Vitor")
                ? stubVitor
                : stubYago)
                .withDeadlineAfter(5, TimeUnit.SECONDS);
    }

    private String adversarioDe(String nome) {

        return nome.equals("Vitor")
                ? "Yago"
                : "Vitor";
    }

    private ManagedChannel canalDe(String nome) {

        return nome.equals("Vitor")
                ? canalVitor
                : canalYago;
    }

    private ObservadorEstado observadorDe(String nome) {

        return nome.equals("Vitor")
                ? observadorVitor
                : observadorYago;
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
            Integer indicePeca) {

        UtilizarPetiscoRequest.Builder request =
                UtilizarPetiscoRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .setTipo(tipo);

        if (indicePeca != null) {
            request.setIndicePeca(indicePeca);
        }

        return stubDe(nome).utilizarPetisco(
                request.build()
        );
    }

    private ConfirmarPreparacaoResponse confirmarPreparacao(
            String nome) {

        return stubDe(nome).confirmarPreparacao(
                AcaoSimplesRequest.newBuilder()
                        .setCodigoSala(codigoSala)
                        .setTokenJogador(tokenDe(nome))
                        .build()
        );
    }

    private EstadoJogoResponse aguardarFase(
            FasePartidaMensagem faseEsperada,
            int limiteSegundos) throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(limiteSegundos);

        // Evita excesso de requisições.

        Thread.sleep(1000);

        while (System.nanoTime() - prazo < 0) {

            EstadoJogoResponse estado = estadoVitor();

            if (estado.getFase() == faseEsperada
                    && !estado.getPartidaPausada()) {

                return estado;
            }

            Thread.sleep(500);
        }

        fail("Tempo excedido aguardando fase: " + faseEsperada);

        return null;
    }

    // SIMULAR O ENCERRAMENTO DE UMA RODADA //

    private String finalizarRodada() {

        Sala sala = salaService.buscarSala(codigoSala);

        assertNotNull(sala);

        String nomeVencedor;

        synchronized (sala) {

            Partida partida = sala.getPartidaGeral()
                    .getPartidaAtual();

            assertTrue(
                    partida.getMesa().getPecasMesa().isEmpty(),
                    "Este método deve ser usado no início da rodada."
            );

            Jogador jogador = partida.getJogadorVez();

            nomeVencedor = jogador.getNome();

            List<Peca> mao = List.copyOf(jogador.getMao());

            // Prioriza a maior bucha.
            // Caso não exista, seleciona a maior peça.

            Peca escolhida = mao.stream()
                    .filter(Peca::bucha)
                    .max((a, b) -> Integer.compare(
                            a.getLadoA(),
                            b.getLadoA()
                    ))
                    .orElseGet(() -> mao.stream()
                            .max((a, b) -> Integer.compare(
                                    a.getLadoA() + a.getLadoB(),
                                    b.getLadoA() + b.getLadoB()
                            ))
                            .orElseThrow()
                    );

            jogador.limparMao();

            for (Peca peca : mao) {

                if (peca != escolhida) {
                    partida.getBaralho().devolverPeca(peca);
                }
            }

            jogador.adicionarPeca(escolhida);
        }

        AcaoJogoResponse resposta =
                stubDe(nomeVencedor).jogarPeca(
                        JogarPecaRequest.newBuilder()
                                .setCodigoSala(codigoSala)
                                .setTokenJogador(
                                        tokenDe(nomeVencedor)
                                )
                                .setIndicePeca(0)
                                .setLado(LadoJogada.ESQUERDA)
                                .build()
                );

        assertEquals(
                "PARTIDA_ENCERRADA",
                resposta.getResultado()
        );

        System.out.println(
                "[TESTE] Vencedor da rodada: " + nomeVencedor
        );

        return nomeVencedor;
    }

    // AVANÇAR ATÉ A PRIMEIRA LOJA //

    private String abrirPrimeiraLoja() {

        String vencedorPrimeira = finalizarRodada();

        EstadoJogoResponse estado = estadoVitor();

        assertEquals(2, estado.getNumeroRodada());

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                estado.getFase()
        );

        assertEquals(
                2,
                buscarJogador(
                        estado, vencedorPrimeira
                ).getPontosPetiscos()
        );

        String vencedorSegunda = finalizarRodada();

        assertEquals(
                vencedorPrimeira,
                vencedorSegunda
        );

        estado = estadoVitor();

        assertEquals(
                FasePartidaMensagem.LOJA_PETISCOS,
                estado.getFase()
        );

        assertEquals(2, estado.getNumeroRodada());

        assertEquals(
                4,
                buscarJogador(
                        estado, vencedorSegunda
                ).getPontosPetiscos()
        );

        assertEquals(3, estado.getPetiscosLojaCount());

        assertTrue(
                estado.getTempoLojaRestanteSegundos() > 0
        );

        assertTrue(
                estado.getTempoLojaRestanteSegundos() <= 30
        );

        assertFalse(estado.getPartidaPausada());

        System.out.println(
                "[OK] Vencedor acumulou 4 moedas."
        );

        System.out.println(
                "[OK] Loja aberta após a segunda rodada."
        );

        return vencedorSegunda;
    }

    // AVANÇAR ATÉ A PREPARAÇÃO DA RODADA //

    private String abrirPreparacao() throws Exception {

        String vencedor = abrirPrimeiraLoja();

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.TORRESMO
                ).getResultado()
        );

        System.out.println("[OK] Torresmo comprado.");

        System.out.println(
                "[TESTE] Aguardando encerramento da loja..."
        );

        aguardarFase(
                FasePartidaMensagem.PREPARACAO_RODADA,
                35
        );

        EstadoJogoResponse estado = consultarEstado(vencedor);

        assertEquals(3, estado.getNumeroRodada());

        assertFalse(estado.getEstouPreparado());

        assertFalse(estado.getPartidaPausada());

        assertTrue(estado.getPossoUtilizarPetisco());

        assertEquals(
                TipoPetiscoMensagem.TORRESMO,
                estado.getMeuPetisco()
        );

        assertTrue(
                estado.getTempoPreparacaoRestanteSegundos() > 0
        );

        assertTrue(
                consultarEstado(adversarioDe(vencedor))
                        .getEstouPreparado()
        );

        System.out.println(
                "[OK] Fase de preparação iniciada."
        );

        return vencedor;
    }

    // CONTROLE DE DESCONEXÃO E RECONEXÃO //

    private void desconectar(String nome) {

        observadorDe(nome).cancelar();

        System.out.println(
                "[TESTE] Jogador desconectado: " + nome
        );
    }

    private void reconectar(String nome) {

        enviarHeartbeat(
                stubDe(nome),
                tokenDe(nome)
        );

        ObservadorEstado novoObservador =
                new ObservadorEstado();

        if (nome.equals("Vitor")) {

            observadorVitor = novoObservador;

        } else {

            observadorYago = novoObservador;
        }

        novoObservador.iniciar(
                canalDe(nome),
                criarRequest(tokenDe(nome))
        );

        System.out.println(
                "[TESTE] Jogador reconectado: " + nome
        );
    }

    private EstadoJogoResponse aguardarEstado(
            String nome,
            Predicate<EstadoJogoResponse> condicao,
            int segundos) throws InterruptedException {

        long prazo = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(segundos);

        EstadoJogoResponse ultimoEstado = null;

        while (System.nanoTime() - prazo < 0) {

            ultimoEstado = consultarEstado(nome);

            if (condicao.test(ultimoEstado)) {
                return ultimoEstado;
            }

            Thread.sleep(500);
        }

        fail(
                "Estado esperado não encontrado. Último estado: "
                        + ultimoEstado
        );

        return null;
    }

    private EstadoJogoResponse aguardarPausa(
            String desconectado) throws InterruptedException {

        String adversario = adversarioDe(desconectado);

        return aguardarEstado(
                adversario,
                estado -> estado.getPartidaPausada()
                        && estado.getJogadoresDesconectadosList()
                        .contains(desconectado)
                        && !buscarJogador(
                        estado, desconectado
                ).getConectado(),
                5
        );
    }

    private EstadoJogoResponse aguardarRetomada(
            String nome) throws InterruptedException {

        return aguardarEstado(
                nome,
                estado -> !estado.getPartidaPausada()
                        && !estado.getCompeticaoEncerrada()
                        && estado.getJogadoresDesconectadosCount() == 0
                        && estado.getJogadoresCount() == 2
                        && estado.getJogadoresList()
                        .stream()
                        .allMatch(JogadorMensagem::getConectado),
                5
        );
    }

    // COMPARAÇÃO DO ESTADO DA COMPETIÇÃO //

    private void verificarEstadoPreservado(
            EstadoJogoResponse antes,
            EstadoJogoResponse depois) {

        assertEquals(
                antes.getNumeroRodada(),
                depois.getNumeroRodada(),
                "O número da rodada foi alterado."
        );

        assertEquals(
                antes.getFase(),
                depois.getFase(),
                "A fase da competição foi alterada."
        );

        assertEquals(
                antes.getMinhaMaoList(),
                depois.getMinhaMaoList(),
                "A mão do jogador foi alterada."
        );

        assertEquals(
                antes.getPecasMesaList(),
                depois.getPecasMesaList(),
                "As peças da mesa foram alteradas."
        );

        assertEquals(
                antes.getPecasBaralho(),
                depois.getPecasBaralho(),
                "A quantidade de peças da cava foi alterada."
        );

        assertEquals(
                antes.getJogadorDaVez(),
                depois.getJogadorDaVez(),
                "O jogador da vez foi alterado."
        );

        assertEquals(
                antes.getMeuPetisco(),
                depois.getMeuPetisco(),
                "O petisco do jogador foi alterado."
        );

        assertEquals(
                antes.getEstouPreparado(),
                depois.getEstouPreparado()
        );

        assertEquals(
                antes.getJaCompreiNestaLoja(),
                depois.getJaCompreiNestaLoja()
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
                    jogadorAntes.getPontuacao(),
                    jogadorDepois.getPontuacao(),
                    "A pontuação foi alterada."
            );

            assertEquals(
                    jogadorAntes.getVitorias(),
                    jogadorDepois.getVitorias(),
                    "A quantidade de vitórias foi alterada."
            );

            assertEquals(
                    jogadorAntes.getGatos(),
                    jogadorDepois.getGatos(),
                    "A quantidade de gatos foi alterada."
            );

            assertEquals(
                    jogadorAntes.getPontosPetiscos(),
                    jogadorDepois.getPontosPetiscos(),
                    "O saldo de petiscos foi alterado."
            );

            assertEquals(
                    jogadorAntes.getQuantidadePecas(),
                    jogadorDepois.getQuantidadePecas()
            );

            assertEquals(
                    jogadorAntes.getPreparado(),
                    jogadorDepois.getPreparado()
            );
        }
    }

    // TESTE 1 - PAUSAR DURANTE A PREPARAÇÃO //

    @Test
    void devePausarDurantePreparacao() throws Exception {

        System.out.println(
                "\n[TESTE] PAUSA DURANTE A PREPARAÇÃO"
        );

        String vencedor = abrirPreparacao();

        String adversario = adversarioDe(vencedor);

        desconectar(vencedor);

        EstadoJogoResponse pausado =
                aguardarPausa(vencedor);

        assertTrue(pausado.getPartidaPausada());

        assertEquals(
                FasePartidaMensagem.PREPARACAO_RODADA,
                pausado.getFase()
        );

        assertEquals(
                1,
                pausado.getJogadoresDesconectadosCount()
        );

        assertTrue(
                buscarJogador(
                        pausado, adversario
                ).getConectado()
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos() > 0
        );

        assertTrue(
                pausado.getTempoReconexaoRestanteSegundos()
                        <= ConfiguracaoServidor.TEMPO_RECONEXAO_SEGUNDOS
        );

        System.out.println(
                "[OK] Preparação pausada."
        );

        // Não permite utilizar Torresmo durante a pausa.

        StatusRuntimeException erroPetisco = assertThrows(
                StatusRuntimeException.class,
                () -> utilizarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.TORRESMO,
                        null
                )
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erroPetisco.getStatus().getCode()
        );

        System.out.println(
                "[OK] Utilização de petisco bloqueada."
        );

        // Não permite confirmar a preparação durante a pausa.

        StatusRuntimeException erroPreparacao = assertThrows(
                StatusRuntimeException.class,
                () -> confirmarPreparacao(vencedor)
        );

        assertEquals(
                Status.Code.FAILED_PRECONDITION,
                erroPreparacao.getStatus().getCode()
        );

        System.out.println(
                "[OK] Confirmação de preparação bloqueada."
        );

        assertEquals(
                TipoPetiscoMensagem.TORRESMO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        assertFalse(
                consultarEstado(vencedor).getEstouPreparado()
        );

        System.out.println(
                "[OK] Torresmo preservado."
        );

        System.out.println(
                "[SUCESSO] Preparação pausada e ações bloqueadas."
        );
    }

    // TESTE 2 - CONGELAMENTO DO TEMPO DA PREPARAÇÃO //

    @Test
    void deveCongelarTempoPreparacao() throws Exception {

        System.out.println(
                "\n[TESTE] CONGELAMENTO DA PREPARAÇÃO"
        );

        String vencedor = abrirPreparacao();

        String adversario = adversarioDe(vencedor);

        desconectar(vencedor);

        EstadoJogoResponse pausado =
                aguardarPausa(vencedor);

        long tempoPreparacao =
                pausado.getTempoPreparacaoRestanteSegundos();

        long tempoReconexao =
                pausado.getTempoReconexaoRestanteSegundos();

        assertTrue(tempoPreparacao > 0);

        assertTrue(tempoReconexao > 0);

        System.out.println(
                "[TESTE] Tempo da preparação: "
                        + tempoPreparacao
        );

        System.out.println(
                "[TESTE] Prazo de reconexão: "
                        + tempoReconexao
        );

        Thread.sleep(3000);

        EstadoJogoResponse durantePausa =
                consultarEstado(adversario);

        assertTrue(durantePausa.getPartidaPausada());

        assertEquals(
                FasePartidaMensagem.PREPARACAO_RODADA,
                durantePausa.getFase()
        );

        assertEquals(
                tempoPreparacao,
                durantePausa.getTempoPreparacaoRestanteSegundos(),
                "O tempo da preparação não deveria diminuir."
        );

        assertTrue(
                durantePausa.getTempoReconexaoRestanteSegundos()
                        < tempoReconexao,
                "O prazo de reconexão deveria continuar diminuindo."
        );

        assertFalse(durantePausa.getCompeticaoEncerrada());

        System.out.println(
                "[OK] Tempo da preparação congelado: "
                        + durantePausa
                        .getTempoPreparacaoRestanteSegundos()
        );

        System.out.println(
                "[OK] Prazo de reconexão atualizado: "
                        + durantePausa
                        .getTempoReconexaoRestanteSegundos()
        );

        System.out.println(
                "[SUCESSO] Temporizadores funcionando corretamente."
        );
    }

    // TESTE 3 - RETOMAR A PREPARAÇÃO APÓS RECONEXÃO //

    @Test
    void deveRetomarPreparacaoAposReconexao()
            throws Exception {

        System.out.println(
                "\n[TESTE] RETOMADA DA PREPARAÇÃO"
        );

        String vencedor = abrirPreparacao();

        String adversario = adversarioDe(vencedor);

        EstadoJogoResponse antesVencedor =
                consultarEstado(vencedor);

        EstadoJogoResponse antesAdversario =
                consultarEstado(adversario);

        desconectar(vencedor);

        EstadoJogoResponse pausado =
                aguardarPausa(vencedor);

        long tempoCongelado =
                pausado.getTempoPreparacaoRestanteSegundos();

        assertTrue(tempoCongelado > 0);

        Thread.sleep(2000);

        reconectar(vencedor);

        EstadoJogoResponse recuperado =
                observadorDe(vencedor).aguardar(
                        estado -> !estado.getPartidaPausada()
                                && estado.getFase()
                                == FasePartidaMensagem.PREPARACAO_RODADA
                                && estado.getJogadoresDesconectadosCount()
                                == 0
                                && estado.getJogadoresList()
                                .stream()
                                .allMatch(JogadorMensagem::getConectado),
                        5
                );

        EstadoJogoResponse recuperadoAdversario =
                aguardarRetomada(adversario);

        verificarEstadoPreservado(
                antesVencedor,
                recuperado
        );

        verificarEstadoPreservado(
                antesAdversario,
                recuperadoAdversario
        );

        assertEquals(
                0L,
                recuperado.getTempoReconexaoRestanteSegundos()
        );

        assertTrue(
                recuperado.getTempoPreparacaoRestanteSegundos() > 0
        );

        assertTrue(
                recuperado.getTempoPreparacaoRestanteSegundos()
                        <= tempoCongelado
        );

        assertTrue(recuperado.getPossoUtilizarPetisco());

        assertFalse(recuperado.getEstouPreparado());

        assertEquals(
                TipoPetiscoMensagem.TORRESMO,
                recuperado.getMeuPetisco()
        );

        System.out.println(
                "[OK] Estado da preparação preservado."
        );

        System.out.println(
                "[OK] Torresmo disponível após a reconexão."
        );

        UtilizarPetiscoResponse uso =
                utilizarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.TORRESMO,
                        null
                );

        assertEquals(
                "PETISCO_UTILIZADO",
                uso.getResultado()
        );

        EstadoJogoResponse depois =
                consultarEstado(vencedor);

        assertEquals(
                FasePartidaMensagem.EM_ANDAMENTO,
                depois.getFase()
        );

        assertTrue(depois.getEstouPreparado());

        assertFalse(depois.getPartidaPausada());

        assertEquals(7, depois.getMinhaMaoCount());

        assertEquals(
                recuperado.getPecasBaralho(),
                depois.getPecasBaralho()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                depois.getMeuPetisco()
        );

        assertEquals(
                antesAdversario.getMinhaMaoList(),
                consultarEstado(adversario).getMinhaMaoList()
        );

        System.out.println(
                "[OK] Torresmo utilizado após a reconexão."
        );

        System.out.println(
                "[OK] Mão do adversário preservada."
        );

        System.out.println(
                "[SUCESSO] Preparação retomada corretamente."
        );
    }

    // TESTE 4 - NOVO PRAZO APÓS NOVA DESCONEXÃO //

    @Test
    void deveReiniciarPrazoEmNovaDesconexao()
            throws Exception {

        System.out.println(
                "\n[TESTE] NOVO PRAZO DE RECONEXÃO"
        );

        desconectar("Vitor");

        EstadoJogoResponse primeiraPausa =
                aguardarPausa("Vitor");

        long primeiroPrazo =
                primeiraPausa.getTempoReconexaoRestanteSegundos();

        assertTrue(primeiroPrazo > 0);

        System.out.println(
                "[TESTE] Primeiro prazo: " + primeiroPrazo
        );

        Thread.sleep(4000);

        EstadoJogoResponse durantePausa =
                consultarEstado("Yago");

        long prazoReduzido =
                durantePausa.getTempoReconexaoRestanteSegundos();

        assertTrue(prazoReduzido < primeiroPrazo);

        System.out.println(
                "[OK] Prazo reduzido para: " + prazoReduzido
        );

        reconectar("Vitor");

        EstadoJogoResponse retomado =
                aguardarRetomada("Vitor");

        assertEquals(
                0L,
                retomado.getTempoReconexaoRestanteSegundos()
        );

        System.out.println(
                "[OK] Primeira reconexão concluída."
        );

        // Nova desconexão após a retomada.

        desconectar("Vitor");

        EstadoJogoResponse segundaPausa =
                aguardarPausa("Vitor");

        long novoPrazo =
                segundaPausa.getTempoReconexaoRestanteSegundos();

        assertTrue(
                novoPrazo > prazoReduzido,
                "Uma nova desconexão deve iniciar um novo prazo."
        );

        assertTrue(
                novoPrazo >=
                        ConfiguracaoServidor.TEMPO_RECONEXAO_SEGUNDOS - 2
        );

        assertTrue(
                novoPrazo <=
                        ConfiguracaoServidor.TEMPO_RECONEXAO_SEGUNDOS
        );

        System.out.println(
                "[OK] Novo prazo iniciado: " + novoPrazo
        );

        reconectar("Vitor");

        EstadoJogoResponse estadoFinal =
                aguardarRetomada("Vitor");

        assertFalse(estadoFinal.getPartidaPausada());

        assertFalse(estadoFinal.getCompeticaoEncerrada());

        assertEquals(
                0L,
                estadoFinal.getTempoReconexaoRestanteSegundos()
        );

        System.out.println(
                "[SUCESSO] Novo prazo de reconexão iniciado."
        );
    }

    // TESTE 5 - PRESERVAR O PRAZO ORIGINAL //

    @Test
    void naoDeveReiniciarPrazoQuandoSegundoJogadorDesconectar()
            throws Exception {

        System.out.println(
                "\n[TESTE] PRESERVAÇÃO DO PRAZO ORIGINAL"
        );

        desconectar("Vitor");

        EstadoJogoResponse primeiraPausa =
                aguardarPausa("Vitor");

        long prazoInicial =
                primeiraPausa.getTempoReconexaoRestanteSegundos();

        assertTrue(prazoInicial > 0);

        Thread.sleep(4000);

        EstadoJogoResponse antesSegundaDesconexao =
                consultarEstado("Yago");

        long prazoAnterior =
                antesSegundaDesconexao
                        .getTempoReconexaoRestanteSegundos();

        assertTrue(prazoAnterior < prazoInicial);

        System.out.println(
                "[TESTE] Prazo antes da segunda desconexão: "
                        + prazoAnterior
        );

        desconectar("Yago");

        EstadoJogoResponse ambosDesconectados =
                aguardarEstado(
                        "Vitor",
                        estado -> estado.getPartidaPausada()
                                && estado.getJogadoresDesconectadosCount()
                                == 2,
                        5
                );

        assertTrue(
                ambosDesconectados
                        .getJogadoresDesconectadosList()
                        .containsAll(
                                List.of("Vitor", "Yago")
                        )
        );

        assertFalse(
                buscarJogador(
                        ambosDesconectados, "Vitor"
                ).getConectado()
        );

        assertFalse(
                buscarJogador(
                        ambosDesconectados, "Yago"
                ).getConectado()
        );

        assertTrue(
                ambosDesconectados
                        .getTempoReconexaoRestanteSegundos()
                        <= prazoAnterior,
                "A segunda desconexão não pode renovar o prazo."
        );

        assertTrue(
                ambosDesconectados
                        .getTempoReconexaoRestanteSegundos() > 0
        );

        System.out.println(
                "[OK] Ambos os jogadores desconectados."
        );

        System.out.println(
                "[OK] Prazo original preservado."
        );

        // Reconecta apenas Vitor.

        reconectar("Vitor");

        EstadoJogoResponse apenasVitor =
                aguardarEstado(
                        "Vitor",
                        estado -> estado.getPartidaPausada()
                                && buscarJogador(
                                estado, "Vitor"
                        ).getConectado()
                                && !buscarJogador(
                                estado, "Yago"
                        ).getConectado()
                                && estado.getJogadoresDesconectadosCount()
                                == 1,
                        5
                );

        assertTrue(apenasVitor.getPartidaPausada());

        assertTrue(
                apenasVitor.getJogadoresDesconectadosList()
                        .contains("Yago")
        );

        assertTrue(
                apenasVitor.getTempoReconexaoRestanteSegundos()
                        <= prazoAnterior
        );

        System.out.println(
                "[OK] Apenas Vitor reconectado."
        );

        System.out.println(
                "[OK] Competição continua pausada."
        );

        // Reconecta Yago.

        reconectar("Yago");

        EstadoJogoResponse retomado =
                aguardarRetomada("Yago");

        assertFalse(retomado.getPartidaPausada());

        assertFalse(retomado.getCompeticaoEncerrada());

        assertEquals(
                0L,
                retomado.getTempoReconexaoRestanteSegundos()
        );

        assertEquals(
                0,
                retomado.getJogadoresDesconectadosCount()
        );

        System.out.println(
                "[OK] Ambos os jogadores reconectados."
        );

        System.out.println(
                "[SUCESSO] Prazo original de reconexão preservado."
        );
    }

    // TESTE 6 - DESCONEXÕES CONSECUTIVAS //

    @Test
    void devePreservarEstadoAposDesconexoesConsecutivas()
            throws Exception {

        System.out.println(
                "\n[TESTE] DESCONEXÕES CONSECUTIVAS"
        );

        String vencedor = abrirPrimeiraLoja();

        assertEquals(
                "COMPRA_REALIZADA",
                comprarPetisco(
                        vencedor,
                        TipoPetiscoMensagem.OVO_COLORIDO
                ).getResultado()
        );

        System.out.println(
                "[OK] Ovo Colorido comprado."
        );

        aguardarFase(
                FasePartidaMensagem.EM_ANDAMENTO,
                35
        );

        EstadoJogoResponse estadoInicialVitor =
                estadoVitor();

        EstadoJogoResponse estadoInicialYago =
                estadoYago();

        assertEquals(
                3,
                estadoInicialVitor.getNumeroRodada()
        );

        assertEquals(
                3,
                estadoInicialYago.getNumeroRodada()
        );

        assertEquals(
                7,
                estadoInicialVitor.getMinhaMaoCount()
        );

        assertEquals(
                7,
                estadoInicialYago.getMinhaMaoCount()
        );

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        List<String> desconexoes = List.of(
                "Vitor",
                "Yago",
                "Vitor",
                "Yago"
        );

        int ciclo = 0;

        for (String nome : desconexoes) {

            ciclo++;

            System.out.println(
                    "\n[TESTE] Ciclo " + ciclo
                            + " de reconexão: " + nome
            );

            desconectar(nome);

            EstadoJogoResponse pausado =
                    aguardarPausa(nome);

            assertTrue(pausado.getPartidaPausada());

            assertFalse(pausado.getCompeticaoEncerrada());

            assertTrue(
                    pausado.getTempoReconexaoRestanteSegundos() > 0
            );

            Thread.sleep(1000);

            reconectar(nome);

            aguardarRetomada(nome);

            EstadoJogoResponse atualVitor =
                    estadoVitor();

            EstadoJogoResponse atualYago =
                    estadoYago();

            verificarEstadoPreservado(
                    estadoInicialVitor,
                    atualVitor
            );

            verificarEstadoPreservado(
                    estadoInicialYago,
                    atualYago
            );

            assertFalse(atualVitor.getPartidaPausada());

            assertFalse(atualYago.getPartidaPausada());

            assertFalse(atualVitor.getCompeticaoEncerrada());

            assertFalse(atualYago.getCompeticaoEncerrada());

            assertEquals(
                    0L,
                    atualVitor.getTempoReconexaoRestanteSegundos()
            );

            assertEquals(
                    0L,
                    atualYago.getTempoReconexaoRestanteSegundos()
            );

            assertEquals(
                    0,
                    atualVitor.getJogadoresDesconectadosCount()
            );

            assertEquals(
                    0,
                    atualYago.getJogadoresDesconectadosCount()
            );

            System.out.println(
                    "[OK] Mãos preservadas."
            );

            System.out.println(
                    "[OK] Pontuações e vitórias preservadas."
            );

            System.out.println(
                    "[OK] Saldo e petiscos preservados."
            );

            System.out.println(
                    "[OK] Ciclo " + ciclo + " concluído."
            );
        }

        assertEquals(
                TipoPetiscoMensagem.OVO_COLORIDO,
                consultarEstado(vencedor).getMeuPetisco()
        );

        assertEquals(
                TipoPetiscoMensagem.PETISCO_NAO_INFORMADO,
                consultarEstado(
                        adversarioDe(vencedor)
                ).getMeuPetisco()
        );

        System.out.println(
                "[OK] Privacidade dos petiscos preservada."
        );

        System.out.println(
                "[SUCESSO] Todas as reconexões consecutivas passaram."
        );
    }

    // OBSERVADOR DO STREAMING //

    private static class ObservadorEstado
            implements StreamObserver<EstadoJogoResponse> {

        private final BlockingQueue<EstadoJogoResponse> estados =
                new LinkedBlockingQueue<>();

        private Context.CancellableContext contexto;

        private volatile Throwable erro;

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

            System.out.println(
                    "[STREAM] " + throwable.getMessage()
            );
        }

        @Override
        public void onCompleted() {

            System.out.println("[STREAM] Encerrado.");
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

            while (true) {

                long restante = prazo - System.nanoTime();

                if (restante <= 0) {
                    break;
                }

                EstadoJogoResponse estado = estados.poll(
                        restante,
                        TimeUnit.NANOSECONDS
                );

                if (estado == null) {
                    break;
                }

                if (condicao.test(estado)) {
                    return estado;
                }
            }

            if (erro != null) {

                fail(
                        "Erro no streaming: " + erro.getMessage(),
                        erro
                );
            }

            fail(
                    "Estado esperado não recebido pelo streaming."
            );

            return null;
        }
    }
}
