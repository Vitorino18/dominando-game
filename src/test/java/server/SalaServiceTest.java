package server;

import br.com.dominando.server.*;
import br.com.dominando.grpc.EstadoJogoResponse;
import br.com.dominando.service.SalaService;
import io.grpc.stub.StreamObserver;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SalaServiceTest {

    private SalaService service;

    @BeforeEach
    void preparar() {
        service = new SalaService();
    }

    @AfterEach
    void finalizar() {
        service.encerrar();
    }

    // ==========================================
    // MÉTODOS AUXILIARES
    // ==========================================

    private StreamObserver<EstadoJogoResponse> criarObservador() {

        return new StreamObserver<EstadoJogoResponse>() {

            @Override
            public void onNext(EstadoJogoResponse estado) {
            }

            @Override
            public void onError(Throwable throwable) {
            }

            @Override
            public void onCompleted() {
            }
        };
    }

    private void conectarJogador(
            Sala sala,
            ParticipanteSala participante) {

        String token = participante.getToken();

        sala.registrarHeartbeat(token);

        sala.acompanharJogo(
                token,
                criarObservador(),
                Runnable::run
        );
    }

    private void conectarJogadores(
            Sala sala,
            ParticipanteSala segundoJogador) {

        conectarJogador(sala, sala.getCriador());
        conectarJogador(sala, segundoJogador);

        assertTrue(sala.podeIniciar());
    }

    // ==========================================
    // TESTES DE PARTICIPANTES E AUTORIZAÇÃO
    // ==========================================

    @Test
    void deveIdentificarJogadorPeloToken() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        assertSame(
                yago,
                sala.buscarPorToken(yago.getToken())
        );
    }

    @Test
    void somenteCriadorPodeIniciarPartida() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        conectarJogadores(sala, yago);

        assertThrows(
                SecurityException.class,
                () -> sala.iniciarPartida(yago.getToken())
        );

        assertFalse(sala.isIniciada());
    }

    @Test
    void criadorPodeIniciarComDoisJogadores() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        conectarJogadores(sala, yago);

        String tokenCriador =
                sala.getCriador().getToken();

        sala.iniciarPartida(tokenCriador);

        assertTrue(sala.isIniciada());
        assertNotNull(sala.getPartidaGeral());
    }

    @Test
    void naoDeveAceitarTerceiroJogador() {

        Sala sala = service.criarSala("Vitor");

        sala.adicionarJogador("Yago");

        assertThrows(
                IllegalStateException.class,
                () -> sala.adicionarJogador("Lucas")
        );
    }

    @Test
    void naoDeveIniciarComTokenInvalido() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        conectarJogadores(sala, yago);

        assertThrows(
                SecurityException.class,
                () -> sala.iniciarPartida("TOKEN-INVALIDO")
        );

        assertFalse(sala.isIniciada());
    }

    // ==========================================
    // TESTES DE GERENCIAMENTO DE SALAS
    // ==========================================

    @Test
    void deveCriarSalaComCodigoDeSeisCaracteres() {

        Sala sala = service.criarSala("Vitor");

        assertNotNull(sala);
        assertEquals(6, sala.getCodigo().length());
        assertEquals(1, sala.getJogadores().size());
        assertEquals(1, service.quantidadeSalas());
    }

    @Test
    void deveCriarSalasComCodigosDiferentes() {

        Sala sala1 = service.criarSala("Vitor");
        Sala sala2 = service.criarSala("Lucas");

        assertNotEquals(
                sala1.getCodigo(),
                sala2.getCodigo()
        );
    }

    @Test
    void deveBuscarSalaPeloCodigo() {

        Sala sala = service.criarSala("Vitor");

        Sala encontrada = service.buscarSala(
                sala.getCodigo().toLowerCase()
        );

        assertSame(sala, encontrada);
    }

    @Test
    void devePermitirEntradaDoSegundoJogador() {

        Sala sala = service.criarSala("Vitor");

        service.entrarNaSala(
                sala.getCodigo(),
                "Yago"
        );

        assertEquals(2, sala.getJogadores().size());

        assertTrue(
                sala.getJogadores().contains("Yago")
        );

        // Entrar na sala não significa estar conectado.
        assertFalse(sala.podeIniciar());
    }

    @Test
    void deveRejeitarSalaInexistente() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.entrarNaSala("XXXXXX", "Yago")
        );
    }

    @Test
    void deveIniciarSalaComDoisJogadores() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago = service.entrarNaSala(
                sala.getCodigo(),
                "Yago"
        );

        conectarJogadores(sala, yago);

        service.iniciarSala(
                sala.getCodigo(),
                sala.getCriador().getToken()
        );

        assertTrue(sala.isIniciada());
        assertNotNull(sala.getPartidaGeral());

        assertNotNull(
                sala.getPartidaGeral().getPartidaAtual()
        );
    }

    @Test
    void naoDeveIniciarSalaComUmJogador() {

        Sala sala = service.criarSala("Vitor");

        conectarJogador(sala, sala.getCriador());

        assertThrows(
                IllegalStateException.class,
                () -> service.iniciarSala(
                        sala.getCodigo(),
                        sala.getCriador().getToken()
                )
        );

        assertFalse(sala.isIniciada());
    }

    @Test
    void deveRemoverSala() {

        Sala sala = service.criarSala("Vitor");

        assertTrue(
                service.removerSala(sala.getCodigo())
        );

        assertNull(
                service.buscarSala(sala.getCodigo())
        );

        assertEquals(0, service.quantidadeSalas());
    }

    // ==========================================
    // TESTES DE CONEXÃO
    // ==========================================

    @Test
    void naoDeveIniciarComDoisJogadoresDesconectados() {

        Sala sala = service.criarSala("Vitor");

        sala.adicionarJogador("Yago");

        assertFalse(sala.podeIniciar());

        assertThrows(
                IllegalStateException.class,
                () -> sala.iniciarPartida(
                        sala.getCriador().getToken()
                )
        );

        assertFalse(sala.isIniciada());
        assertNull(sala.getPartidaGeral());
    }

    @Test
    void naoDeveIniciarComApenasUmJogadorConectado() {

        Sala sala = service.criarSala("Vitor");

        sala.adicionarJogador("Yago");

        conectarJogador(sala, sala.getCriador());

        assertFalse(sala.podeIniciar());

        assertThrows(
                IllegalStateException.class,
                () -> sala.iniciarPartida(
                        sala.getCriador().getToken()
                )
        );

        assertFalse(sala.isIniciada());
    }

    @Test
    void naoDeveIniciarSomenteComHeartbeats() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        sala.registrarHeartbeat(
                sala.getCriador().getToken()
        );

        sala.registrarHeartbeat(yago.getToken());

        assertFalse(sala.podeIniciar());

        assertThrows(
                IllegalStateException.class,
                () -> sala.iniciarPartida(
                        sala.getCriador().getToken()
                )
        );

        assertFalse(sala.isIniciada());
    }

    @Test
    void devePermitirInicioQuandoAmbosEstiveremConectados() {

        Sala sala = service.criarSala("Vitor");

        ParticipanteSala yago =
                sala.adicionarJogador("Yago");

        assertFalse(sala.podeIniciar());

        conectarJogador(sala, sala.getCriador());

        assertFalse(sala.podeIniciar());

        conectarJogador(sala, yago);

        assertTrue(sala.podeIniciar());
    }
}