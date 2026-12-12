package br.com.dominando.server;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;

public class GerenciadorTemporizadores {
    private static final ScheduledExecutorService temporizador = Executors.newScheduledThreadPool(2);

    private ScheduledFuture<?> tarefaLoja;
    private ScheduledFuture<?> tarefaPreparacao;

    private long versaoLoja;
    private long versaoPreparacao;

    public boolean agendarLoja(long tempoRestante, LongConsumer encerramento) {
        if (tarefaLoja != null && !tarefaLoja.isDone()) {
            return false;
        }

        long versao = ++versaoLoja;
        tarefaLoja = temporizador.schedule(() -> encerramento.accept(versao), tempoRestante, TimeUnit.NANOSECONDS);

        return true;
    }

    public boolean agendarPreparacao(long tempoRestante, LongConsumer encerramento) {
        if (tarefaPreparacao != null && !tarefaPreparacao.isDone()) {
            return false;
        }

        long versao = ++versaoPreparacao;

        tarefaPreparacao = temporizador.schedule(() -> encerramento.accept(versao), tempoRestante, TimeUnit.NANOSECONDS);
        return true;
    }

    public void cancelarLoja() {
        versaoLoja++;

        if (tarefaLoja != null) {
            tarefaLoja.cancel(false);
            tarefaLoja = null;
        }
    }


    public void cancelarPreparacao() {
        versaoPreparacao++;

        if (tarefaPreparacao != null) {
            tarefaPreparacao.cancel(false);
            tarefaPreparacao = null;
        }
    }


    public boolean versaoLojaValida(long versao) {
        return versao == versaoLoja;
    }

    public boolean versaoPreparacaoValida(long versao) {
        return versao == versaoPreparacao;
    }

    public boolean possuiTarefaLoja() {
        return tarefaLoja != null;
    }

    public boolean possuiTarefaPreparacao() {
        return tarefaPreparacao != null;
    }

    public void limparTarefaLoja() {
        tarefaLoja = null;
    }

    public void limparTarefaPreparacao() {
        tarefaPreparacao = null;
    }

}
