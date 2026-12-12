package br.com.dominando.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class GerenciadorConexoes  {
    private final GerenciadorAssinaturas gerenciadorAssinaturas;
    private Long prazoReconexaoNanos;
    private long ultimoTempoReconexaoNotificado = -1;
    private List<String> jogadoresDesconectados = List.of();

    public GerenciadorConexoes(GerenciadorAssinaturas gerenciadorAssinaturas) {
        this.gerenciadorAssinaturas = gerenciadorAssinaturas;
    }

    public boolean jogadorConectado(ParticipanteSala participante) {
        if (participante == null || participante.heartbeatExpirado()) {
            return false;
        }
        return gerenciadorAssinaturas.quantidadeStreamsAtivos(participante.getToken()) > 0;
    }

    public List<String> identificarDesconectados(List<ParticipanteSala> participantes) {
        List<String> desconectados = new ArrayList<>();

        for (ParticipanteSala participante : participantes) {
            if (!jogadorConectado(participante)) {
                desconectados.add(participante.getNome());
            }
        }
        return desconectados;
    }

    public boolean atualizarDesconectados(List<String> desconectados) {
        boolean mudou = !jogadoresDesconectados.equals(desconectados);
        jogadoresDesconectados = List.copyOf(desconectados);
        return mudou;
    }

    public void iniciarPrazoReconexao() {
        prazoReconexaoNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(ConfiguracaoServidor.TEMPO_RECONEXAO_SEGUNDOS);
        ultimoTempoReconexaoNotificado = -1;
    }

    public boolean prazoReconexaoExpirado() {
        return prazoReconexaoNanos != null && System.nanoTime() - prazoReconexaoNanos >= 0;
    }

    public long getTempoReconexaoRestanteSegundos() {
        if (prazoReconexaoNanos == null) {
            return 0;
        }

        long restante = Math.max(0, prazoReconexaoNanos - System.nanoTime());

        return (restante + 999_999_999L) / 1_000_000_000L;
    }

    public boolean tempoReconexaoMudou(long tempoRestante) {
        return tempoRestante != ultimoTempoReconexaoNotificado;
    }

    public void registrarTempoNotificado(long tempoRestante) {
        ultimoTempoReconexaoNotificado = tempoRestante;
    }

    public void encerrarPrazoReconexao() {
        prazoReconexaoNanos = null;
    }

    public void limparDesconectados() {
        jogadoresDesconectados = List.of();
    }

    public void resetarReconexao() {
        prazoReconexaoNanos = null;
        ultimoTempoReconexaoNotificado = -1;
        limparDesconectados();
    }

    public List<String> getJogadoresDesconectados() {
        return jogadoresDesconectados;
    }



}
