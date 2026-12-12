package server;

import br.com.dominando.server.ConfiguracaoServidor;
import br.com.dominando.server.ParticipanteSala;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ParticipanteSalaTest {

    @Test
    void deveGerarTokensDiferentes() {

        ParticipanteSala jogador1 =
                new ParticipanteSala("Vitor", true);

        ParticipanteSala jogador2 =
                new ParticipanteSala("Yago", false);

        assertNotEquals(
                jogador1.getToken(),
                jogador2.getToken()
        );
    }

    @Test
    void deveIdentificarCriador() {

        ParticipanteSala jogador =
                new ParticipanteSala("Vitor", true);

        assertTrue(jogador.isCriador());
    }

    @Test
    void deveIdentificarConvidado() {

        ParticipanteSala jogador =
                new ParticipanteSala("Yago", false);

        assertFalse(jogador.isCriador());
    }

    @Test
    void naoDeveAceitarNomeVazio() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ParticipanteSala(" ", false)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ParticipanteSala("", false)
        );
    }

    @Test
    void naoDeveAceitarNomeNulo() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ParticipanteSala(null, false)
        );
    }

    @Test
    void naoDeveAceitarNomeAcimaDoLimite() {

        String nome = "A".repeat(
                ConfiguracaoServidor.MAX_TAMANHO_NOME + 1
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ParticipanteSala(nome, false)
        );
    }

    @Test
    void deveAceitarNomeNoLimite() {

        String nome = "A".repeat(
                ConfiguracaoServidor.MAX_TAMANHO_NOME
        );

        ParticipanteSala jogador =
                new ParticipanteSala(nome, false);

        assertEquals(nome, jogador.getNome());
    }

    @Test
    void naoDeveAceitarCaracteresInvalidos() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ParticipanteSala("Vitor@!", false)
        );
    }

    @Test
    void deveRemoverEspacosDasExtremidades() {

        ParticipanteSala jogador =
                new ParticipanteSala("  Vitor  ", false);

        assertEquals("Vitor", jogador.getNome());
    }

    @Test
    void deveAceitarNomeComAcentos() {

        ParticipanteSala jogador =
                new ParticipanteSala("João", false);

        assertEquals("João", jogador.getNome());
    }

    @Test
    void deveAceitarNomeComEspacosInternos() {

        ParticipanteSala jogador =
                new ParticipanteSala("Vitor Joaquim", false);

        assertEquals("Vitor Joaquim", jogador.getNome());
    }

    @Test
    void deveAceitarNumerosHifenESublinhado() {

        ParticipanteSala jogador =
                new ParticipanteSala("Vitor_18-ABC", false);

        assertEquals("Vitor_18-ABC", jogador.getNome());
    }

    @Test
    void deveGerarTokenValido() {

        ParticipanteSala jogador =
                new ParticipanteSala("Vitor", false);

        assertNotNull(jogador.getToken());
        assertFalse(jogador.getToken().isBlank());
    }

    @Test
    void deveInicializarHeartbeatValido() {

        ParticipanteSala jogador =
                new ParticipanteSala("Vitor", false);

        assertFalse(jogador.heartbeatExpirado());
    }
}