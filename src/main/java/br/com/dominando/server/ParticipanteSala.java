package br.com.dominando.server;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class ParticipanteSala {
    private final String nome;
    private final String token;
    private final boolean criador;
    private final LimitadorRequisicoes limitador = new LimitadorRequisicoes(ConfiguracaoServidor.MAX_REQUISICOES_POR_SEGUNDO);
    private volatile long ultimoHeartbeatNanos;

    public ParticipanteSala(String nome, boolean criador) {
        this.nome =  validarNome(nome);
        this.criador = criador;
        this.token = UUID.randomUUID().toString();
        registrarHeartbeat();
    }

    public static String validarNome(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("O nome do jogador não pode ser vazio.");
        }

        nome = nome.strip();
        if (nome.length() > ConfiguracaoServidor.MAX_TAMANHO_NOME) {
            throw new IllegalArgumentException("O nome deve possuir no máximo " + ConfiguracaoServidor.MAX_TAMANHO_NOME + " caracteres.");
        }
        if (!nome.matches("[\\p{L}\\p{M}\\p{N} _-]+")) {
            throw new IllegalArgumentException("O nome contém caracteres inválidos.");
        }
        return nome;
    }

    public boolean permitirRequisicao() {
        return limitador.permitirRequisicao();
    }

    public void registrarHeartbeat() {
        ultimoHeartbeatNanos = System.nanoTime();
    }

    public boolean heartbeatExpirado() {
        long tempoDecorrido = System.nanoTime() - ultimoHeartbeatNanos;
        long tempoLimite = TimeUnit.SECONDS.toNanos(ConfiguracaoServidor.TEMPO_LIMITE_HEARTBEAT_SEGUNDOS);
        return tempoDecorrido >= tempoLimite;
    }



    public String getNome() {
        return nome;
    }
    public String getToken() {
        return token;
    }
    public boolean isCriador() {
        return criador;
    }
}
