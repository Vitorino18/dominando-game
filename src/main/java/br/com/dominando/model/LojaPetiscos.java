package br.com.dominando.model;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class LojaPetiscos {
    public static final int DURACAO_SEGUNDOS = 30;
    private boolean aberta;
    private int numeroLoja;
    private int rodadaEncerrada;
    private long prazoNanos;

    private boolean pausada;
    private long tempoRestantePausadoNanos;

    public LojaPetiscos() {
        this.aberta = false;
        this.numeroLoja = 0;
        this.rodadaEncerrada = 0;
        this.prazoNanos = 0;
        this.pausada = false;
        this.tempoRestantePausadoNanos = 0;
    }

    public void abrir(int rodadaEncerrada) {
        if (aberta) {
            throw new IllegalStateException("A loja já está aberta.");
        }
        if (rodadaEncerrada <= 0 || rodadaEncerrada % 2 != 0 || rodadaEncerrada <= this.rodadaEncerrada) {
            throw new IllegalArgumentException("Rodada inválida para abertura da loja.");
        }

        this.rodadaEncerrada = rodadaEncerrada;

        numeroLoja++;
        aberta = true;
        pausada = false;
        tempoRestantePausadoNanos = 0;
        prazoNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(DURACAO_SEGUNDOS);
    }

    public void fechar() {
        aberta = false;
        prazoNanos = 0;
        pausada = false;
        tempoRestantePausadoNanos = 0;
    }


    public void pausar() {
        if (!aberta || pausada) {
            return;
        }
        tempoRestantePausadoNanos = Math.max(0, prazoNanos - System.nanoTime());
        pausada = true;
    }
    public void retomar() {
        if (!aberta || !pausada) {
            return;
        }
        prazoNanos = System.nanoTime() + tempoRestantePausadoNanos;
        pausada = false;
        tempoRestantePausadoNanos = 0;
    }

    public boolean isPausada() {
        return pausada;
    }
    public boolean isAberta() {
        return aberta && !tempoExpirado();
    }

    public boolean tempoExpirado() {
        return aberta && System.nanoTime() - prazoNanos >= 0;
    }

    public long getTempoRestanteNanos() {
        if (!aberta) {
            return 0;
        }
        if (pausada) {
            return tempoRestantePausadoNanos;
        }
        return Math.max(0, prazoNanos - System.nanoTime());
    }
    public long getTempoRestanteSegundos() {
        long restante = getTempoRestanteNanos();
        return (restante + 999_999_999L) / 1_000_000_000L;
    }

    public int getNumeroLoja() {
        return numeroLoja;
    }
    public int getRodadaEncerrada() {
        return rodadaEncerrada;
    }
    public int getProximaRodada() {
        return rodadaEncerrada + 1;
    }
    public List<TipoPetiscos> getPetiscosDisponiveis() {
        return List.of(TipoPetiscos.values());
    }

}
