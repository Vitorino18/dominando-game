package br.com.dominando.server;

import br.com.dominando.model.*;
import br.com.dominando.grpc.EstadoJogoResponse;
import br.com.dominando.mapper.EstadoJogoMapper;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class Sala {
    private static final int MAX_JOGADORES = ConfiguracaoServidor.MAX_JOGADORES_POR_SALA;

    private final String codigo;
    private final List<ParticipanteSala> participantes;

    private final GerenciadorAssinaturas gerenciadorAssinaturas = new GerenciadorAssinaturas();
    private final GerenciadorTemporizadores gerenciadorTemporizadores = new GerenciadorTemporizadores();
    private final GerenciadorConexoes gerenciadorConexoes = new GerenciadorConexoes(gerenciadorAssinaturas);

    private PartidaGeral partidaGeral;
    private boolean iniciada;

    private long ultimaAtividade = System.nanoTime();
    private Long competicaoEncerradaDesde;

    private boolean removida = false;
    private boolean recursosLiberados = false;


    public Sala(String codigo, String criador) {
        this.codigo = codigo;
        this.participantes = new ArrayList<>();
        participantes.add(new ParticipanteSala(criador, true));

        this.iniciada = false;
    }

    public synchronized ParticipanteSala adicionarJogador(String nome) {
        verificarSalaAtiva();
        if (iniciada || participantes.size() >= MAX_JOGADORES) {
            throw new IllegalStateException("A sala está cheia ou já foi iniciada.");
        }

        nome = ParticipanteSala.validarNome(nome);

        for (ParticipanteSala participante : participantes) {
            if (participante.getNome().equalsIgnoreCase(nome)) {
                throw new IllegalArgumentException("Já existe um jogador com esse nome na sala.");
            }
        }

        ParticipanteSala novo = new ParticipanteSala(nome, false);

        participantes.add(novo);
        registrarAtividade();

        return novo;
    }

    public synchronized ParticipanteSala buscarPorToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }

        for (ParticipanteSala participante : participantes) {
            if (Objects.equals(participante.getToken(), token)) {
                return participante;
            }
        }
        return null;
    }

    private Jogador buscarJogador(ParticipanteSala participante) {
        for (Jogador jogador : partidaGeral.getJogadores()) {
            if (jogador.getNome().equals(participante.getNome())) {
                return jogador;
            }
        }
        throw new IllegalStateException("Jogador não encontrado na competição.");
    }

    public synchronized void validarRequisicao(String token) {
        verificarSalaAtiva();

        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }
        if (!participante.permitirRequisicao()) {
            throw Status.RESOURCE_EXHAUSTED.withDescription("Muitas requisições. Aguarde um instante.").asRuntimeException();
        }
    }

    private void verificarSalaAtiva() {
        if (removida) {
            throw new IllegalStateException("Esta sala foi encerrada por inatividade.");
        }
    }

    private void verificarCompeticaoDisponivel() {
        verificarSalaAtiva();
        verificarConexoes();

        if (!iniciada || partidaGeral == null || partidaGeral.competicaoEncerrada()) {
            throw new IllegalStateException("Não existe uma competição em andamento.");
        }
        if (partidaGeral.isPausada()) {
            throw new IllegalStateException("PARTIDA_PAUSADA");
        }
    }

    public synchronized boolean podeIniciar() {
        return !iniciada  && participantes.size() == MAX_JOGADORES && participantes.stream().
                allMatch(participante -> jogadorConectado(participante.getToken()));
    }

    public synchronized void iniciarPartida(String tokenCriador) {
        verificarSalaAtiva();
        ParticipanteSala solicitante = buscarPorToken(tokenCriador);

        if (solicitante == null || !solicitante.isCriador()) {
            throw new SecurityException("Somente o criador pode iniciar a partida.");
        }

        if (!podeIniciar()) {
            throw new IllegalStateException("Os dois jogadores precisam estar conectados para iniciar.");
        }

        List<String> nomes = new ArrayList<>();

        for (ParticipanteSala participante : participantes) {
            nomes.add(participante.getNome());
        }

        partidaGeral = new PartidaGeral(nomes);
        partidaGeral.inicioCompeticao();
        iniciada = true;

        registrarAtividade();
    }

    public synchronized ResultadoJogada executarAcao(String token, AcaoJogo acao, Integer indicePeca, LadoMesa lado) {
        verificarSalaAtiva();
        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }

        verificarCompeticaoDisponivel();

        if (!partidaGeral.podeRealizarJogadas()) {
            throw new IllegalStateException("Não é possível jogar durante esta fase.");
        }

        Partida partida = partidaGeral.getPartidaAtual();
        Jogador jogador = partida.getJogadorVez();

        if (!jogador.getNome().equals(participante.getNome())) {
            throw new SecurityException("Não é a vez deste jogador.");
        }

        ResultadoJogada resultado;

        switch (acao) {
            case JOGAR_PECA -> {
                if (indicePeca == null || lado == null) {
                    throw new IllegalArgumentException("Informe a peça e o lado.");
                }

                if (indicePeca < 0 || indicePeca >= jogador.getMao().size()) {
                    throw new IllegalArgumentException("Índice de peça inválido.");
                }

                Peca peca = jogador.getMao().get(indicePeca);
                resultado = partida.jogar(peca, lado);
            }

            case COMPRAR_PECA -> resultado = partida.comprarPeca();

            case PASSAR_VEZ -> resultado = partida.passarVez();

            default -> throw new IllegalArgumentException("Ação não reconhecida.");
        }

        if(resultado == ResultadoJogada.JOGADA_VALIDA || resultado == ResultadoJogada.GATO || resultado == ResultadoJogada.COMPRA_REALIZADA
                || resultado == ResultadoJogada.VEZ_PASSADA || resultado == ResultadoJogada.PARTIDA_ENCERRADA){
            registrarAtividade();
        }

        partidaGeral.verificarFimPartida();

        if (partidaGeral.competicaoEncerrada() && competicaoEncerradaDesde == null) {
            competicaoEncerradaDesde = System.nanoTime();
        }

        atualizarTemporizadores();
        return resultado;
    }

    public synchronized ResultadoPetiscosLoja comprarPetisco(String token, TipoPetiscos tipo) {
        verificarSalaAtiva();
        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }

        verificarCompeticaoDisponivel();

        Jogador jogador = buscarJogador(participante);

        ResultadoPetiscosLoja resultado = partidaGeral.comprarPetisco(jogador, tipo);

        if (resultado == ResultadoPetiscosLoja.COMPRA_REALIZADA) {
            registrarAtividade();
            System.out.println("[SALA " + codigo + "] " + jogador.getNome() + " comprou " + tipo.getNome());
            notificarJogadores();
        }

        return resultado;
    }

    public synchronized UsoPetisco utilizarPetisco(String token, TipoPetiscos tipo, Integer indicePeca) {
        verificarSalaAtiva();

        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }

        verificarCompeticaoDisponivel();

        Jogador jogador = buscarJogador(participante);

        UsoPetisco uso = partidaGeral.utilizarPetisco(jogador, tipo, indicePeca);

        if (uso.sucesso()) {
            registrarAtividade();

            System.out.println("[SALA " + codigo + "] " + jogador.getNome() + " utilizou " + tipo.getNome());

            atualizarTemporizadores();
            notificarJogadores();
        }
        return uso;
    }

    public synchronized boolean confirmarPreparacao(String token) {
        verificarSalaAtiva();
        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }

        verificarCompeticaoDisponivel();

        if (partidaGeral.preparacaoExpirada()) {
            partidaGeral.encerrarPreparacao();

            atualizarTemporizadores();
            notificarJogadores();

            return false;
        }

        Jogador jogador = buscarJogador(participante);

        boolean confirmado = partidaGeral.confirmarPreparacao(jogador);

        if (confirmado) {
            registrarAtividade();
            atualizarTemporizadores();
            notificarJogadores();
        }
        return confirmado;
    }

    // registrar uma conexão de streaming //
    public synchronized AssinaturaJogo acompanharJogo(String token, StreamObserver<EstadoJogoResponse> observer, Executor executor) {
        verificarSalaAtiva();

        if (buscarPorToken(token) == null) {
            throw new SecurityException("Token inválido.");
        }

        verificarConexoes();

        if (quantidadeStreamsAtivos(token) >= ConfiguracaoServidor.MAX_STREAMS_POR_JOGADOR) {
            throw Status.RESOURCE_EXHAUSTED.withDescription("Limite de conexões simultâneas atingido.").asRuntimeException();
        }

        verificarSalaAtiva();

        AtomicReference<AssinaturaJogo> referencia = new AtomicReference<>();
        AssinaturaJogo assinatura = new AssinaturaJogo(token, observer, executor, () -> removerAssinatura(referencia.get()));

        referencia.set(assinatura);

        assinatura.registrarCancelamento();

        if (assinatura.isAtiva()) {
            gerenciadorAssinaturas.adicionar(assinatura);
        }

        // Protege contra cancelamento durante o registro //
        if (!assinatura.isAtiva()) {
            gerenciadorAssinaturas.remover(assinatura);
            verificarConexoes();

            return assinatura;
        }

        verificarConexoes();

        // Envia o estado inicial se o jogo já começou //
        if (iniciada && partidaGeral != null) {
            assinatura.publicar(consultarEstadoJogo(token));
        }

        notificarJogadores();
        return assinatura;
    }

    private synchronized void removerAssinatura(AssinaturaJogo assinatura) {
        if (gerenciadorAssinaturas.remover(assinatura)) {
            verificarConexoes();
            System.out.println("[SALA " + codigo + "] Assinatura removida.");
            notificarJogadores();
        }
    }

    private void removerStreamsExpirados() {
        List<AssinaturaJogo> expiradas = gerenciadorAssinaturas.removerExpiradas(token -> {
            ParticipanteSala participante = buscarPorToken(token);
            return participante == null || participante.heartbeatExpirado();});

        for (AssinaturaJogo assinatura : expiradas) {
            assinatura.encerrarPorHeartbeatExpirado();
        }
    }

    // notificar todos os clientes conectados //
    public synchronized void notificarJogadores() {
        if (removida) {
            return;
        }
        if (!iniciada || partidaGeral == null) {
            return;
        }

        System.out.println("[SALA] Notificando jogadores. Assinaturas: " + gerenciadorAssinaturas.quantidadeAssinaturas());

        for (AssinaturaJogo assinatura : gerenciadorAssinaturas.listarAssinaturas()) {

            if (!assinatura.isAtiva()) {
                continue;
            }

            EstadoJogoResponse estado = consultarEstadoJogo(assinatura.getToken());
            assinatura.publicar(estado);
        }
    }

    public synchronized EstadoJogoResponse consultarEstadoJogo(String token) {
        verificarSalaAtiva();
        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }
        if (!iniciada || partidaGeral == null) {
            throw new IllegalStateException("A competição ainda não começou.");
        }

        Jogador meuJogador = buscarJogador(participante);

        return EstadoJogoMapper.converterEstado(partidaGeral,meuJogador, gerenciadorConexoes.getJogadoresDesconectados(),
                gerenciadorConexoes.getTempoReconexaoRestanteSegundos(), this::jogadorConectadoPorNome);
    }

    private long quantidadeStreamsAtivos(String token) {
        return gerenciadorAssinaturas.quantidadeStreamsAtivos(token);
    }

    public synchronized void registrarHeartbeat(String token) {
        verificarSalaAtiva();

        ParticipanteSala participante = buscarPorToken(token);

        if (participante == null) {
            throw new SecurityException("Token inválido.");
        }
        verificarConexoes();
        participante.registrarHeartbeat();
        verificarConexoes();
    }

    public synchronized void verificarConexoes() {
        if (removida) {
            return;
        }

        removerStreamsExpirados();

        if (!iniciada || partidaGeral == null || partidaGeral.competicaoEncerrada()) {
            return;
        }

        if (partidaGeral.isPausada() && gerenciadorConexoes.prazoReconexaoExpirado()) {
            encerrarCompeticaoPorDesconexao();
            notificarJogadores();
            return;
        }

        removerStreamsExpirados();
        List<String> desconectados = gerenciadorConexoes.identificarDesconectados(participantes);

        if (!desconectados.isEmpty()) {
            boolean mudouDesconectados = gerenciadorConexoes.atualizarDesconectados(desconectados);
            boolean iniciouPausa = !partidaGeral.isPausada();

            if (iniciouPausa) {
                pausarPorDesconexao();
            }

            long tempoRestante = gerenciadorConexoes.getTempoReconexaoRestanteSegundos();

            if (iniciouPausa || mudouDesconectados || gerenciadorConexoes.tempoReconexaoMudou(tempoRestante)) {
                gerenciadorConexoes.registrarTempoNotificado(tempoRestante);
                notificarJogadores();
            }
            return;
        }

        if (partidaGeral.isPausada()) {
            retomarAposReconexao();
            notificarJogadores();

        } else {
            gerenciadorConexoes.limparDesconectados();
        }
    }

    private boolean jogadorConectadoPorNome(String nome) {
        for (ParticipanteSala participante : participantes) {
            if (participante.getNome().equals(nome)) {
                return jogadorConectado(participante.getToken());
            }
        }
        return false;
    }

    private void pausarPorDesconexao() {
        if (!partidaGeral.pausarCompeticao()) {
            return;
        }

        gerenciadorConexoes.iniciarPrazoReconexao();
        cancelarTemporizadorLoja();
        cancelarTemporizadorPreparacao();

        System.out.println("[SALA " + codigo + "] Competição pausada.");
        System.out.println("[SALA " + codigo + "] Desconectados: " +  gerenciadorConexoes.getJogadoresDesconectados());
    }

    private void retomarAposReconexao() {
        if (gerenciadorConexoes.prazoReconexaoExpirado()) {
            encerrarCompeticaoPorDesconexao();
            return;
        }
        if (!partidaGeral.retomarCompeticao()) {
            return;
        }

        gerenciadorConexoes.resetarReconexao();
        registrarAtividade();
        atualizarTemporizadores();

        System.out.println("[SALA " + codigo + "] Competição retomada.");
    }

    private void encerrarCompeticaoPorDesconexao() {
        if (!partidaGeral.encerrarPorDesconexao()) {
            return;
        }

        gerenciadorConexoes.encerrarPrazoReconexao();
        cancelarTemporizadorLoja();
        cancelarTemporizadorPreparacao();

        competicaoEncerradaDesde = System.nanoTime();
        System.out.println("[SALA " + codigo + "] Competição encerrada por desconexão.");
    }

    // temporizador da loja de petiscos //
    private synchronized void agendarEncerramentoLoja() {
        if (partidaGeral == null || partidaGeral.isPausada() || partidaGeral.getFase() != FasePartida.LOJA_PETISCOS) {
            return;
        }
        int numeroLoja = partidaGeral.getLojaPetiscos().getNumeroLoja();

        long tempoRestante = partidaGeral.getLojaPetiscos().getTempoRestanteNanos();

        boolean agendado = gerenciadorTemporizadores.agendarLoja(tempoRestante, versao -> encerrarLojaAutomaticamente(numeroLoja, versao));

        if (agendado) {
            System.out.println("[SALA " + codigo + "] Encerramento da loja agendado.");
        }
    }

    private synchronized void encerrarLojaAutomaticamente(int numeroLoja, long versao) {
        if (removida || !gerenciadorTemporizadores.versaoLojaValida(versao)) {
            return;
        }

        gerenciadorTemporizadores.limparTarefaLoja();
        verificarConexoes();

        if (!gerenciadorTemporizadores.versaoLojaValida(versao) || partidaGeral == null || partidaGeral.isPausada() || partidaGeral.competicaoEncerrada()) {
            return;
        }

        if (partidaGeral.getFase() != FasePartida.LOJA_PETISCOS) {
            return;
        }

        if (partidaGeral.getLojaPetiscos().getNumeroLoja() != numeroLoja) {
            return;
        }

        boolean lojaEncerrada = partidaGeral.verificarEncerramentoLoja();

        if (lojaEncerrada) {
            System.out.println("[SALA " + codigo + "] Loja encerrada automaticamente.");
            atualizarTemporizadores();
            notificarJogadores();

        } else {
            agendarEncerramentoLoja();
        }
    }

    private synchronized void cancelarTemporizadorLoja() {
        gerenciadorTemporizadores.cancelarLoja();
    }

    private synchronized void agendarEncerramentoPreparacao() {
        if (partidaGeral == null || partidaGeral.isPausada() || partidaGeral.getFase() != FasePartida.PREPARACAO_RODADA) {
            return;
        }

        long tempoRestante = partidaGeral.getTempoPreparacaoRestanteNanos();
        boolean agendado = gerenciadorTemporizadores.agendarPreparacao(tempoRestante, this::encerrarPreparacaoAutomaticamente);

        if (agendado) {
            System.out.println("[SALA " + codigo + "] Encerramento da preparação agendado.");
        }
    }

    private synchronized void encerrarPreparacaoAutomaticamente(long versao) {
        if (removida || !gerenciadorTemporizadores.versaoPreparacaoValida(versao)) {
            return;
        }

        gerenciadorTemporizadores.limparTarefaPreparacao();
        verificarConexoes();

        if ( !gerenciadorTemporizadores.versaoPreparacaoValida(versao) || partidaGeral == null || partidaGeral.isPausada() || partidaGeral.competicaoEncerrada()) {
            return;
        }

        if (partidaGeral.getFase() != FasePartida.PREPARACAO_RODADA) {
            return;
        }

        if (!partidaGeral.preparacaoExpirada()) {
            agendarEncerramentoPreparacao();
            return;
        }

        if (partidaGeral.encerrarPreparacao()) {
            System.out.println("[SALA " + codigo + "] " + "Preparação encerrada automaticamente.");
            notificarJogadores();
        }
    }

    private synchronized void cancelarTemporizadorPreparacao() {
        gerenciadorTemporizadores.cancelarPreparacao();
    }

    private synchronized void atualizarTemporizadores() {
        verificarSalaAtiva();
        if (partidaGeral == null || partidaGeral.isPausada() || partidaGeral.competicaoEncerrada()) {
            cancelarTemporizadorLoja();
            cancelarTemporizadorPreparacao();
            return;
        }

        if (partidaGeral.getFase() == FasePartida.LOJA_PETISCOS) {
            agendarEncerramentoLoja();

        } else if (gerenciadorTemporizadores.possuiTarefaLoja()) {
            cancelarTemporizadorLoja();
        }

        if (partidaGeral.getFase() == FasePartida.PREPARACAO_RODADA) {
            agendarEncerramentoPreparacao();

        } else if (gerenciadorTemporizadores.possuiTarefaPreparacao()) {
            cancelarTemporizadorPreparacao();
        }
    }

    private synchronized void registrarAtividade() {
        ultimaAtividade = System.nanoTime();
    }

    private boolean tempoExpirado(long inicio, int minutos) {
        long tempoDecorrido = System.nanoTime() - inicio;
        return tempoDecorrido >= TimeUnit.MINUTES.toNanos(minutos);
    }

    public synchronized boolean deveSerRemovida() {
        if (removida) {
            return true;
        }
        // Competição encerrada //
        if (competicaoEncerradaDesde != null) {
            int tempoRetencao = ConfiguracaoServidor.TEMPO_SALA_ENCERRADA_MINUTOS;
            if (partidaGeral != null && partidaGeral.getMotivoEncerramento() == MotivoEncerramento.DESCONEXAO) {
                tempoRetencao = ConfiguracaoServidor.TEMPO_SALA_ENCERRADA_DESCONEXAO_MINUTOS;
            }
            return tempoExpirado(competicaoEncerradaDesde, tempoRetencao);
        }

        // Sala aguardando início //
        if (!iniciada) {
            return tempoExpirado(ultimaAtividade, ConfiguracaoServidor.TEMPO_SALA_AGUARDANDO_MINUTOS);
        }

        // Não remove uma competição durante a reconexão //
        if (partidaGeral != null && partidaGeral.isPausada()) {
            return false;
        }

        // Competição sem atividade //
        return tempoExpirado(ultimaAtividade, ConfiguracaoServidor.TEMPO_INATIVIDADE_MINUTOS);
    }

    public synchronized boolean marcarExpirada() {
        if (removida || !deveSerRemovida()) {
            return false;
        }
        removida = true;
        return true;
    }

    public void encerrarSala() {
        List<AssinaturaJogo> assinaturasEncerradas;

        synchronized (this) {
            if (recursosLiberados) {
                return;
            }
            removida = true;
            recursosLiberados = true;

            cancelarTemporizadorLoja();
            cancelarTemporizadorPreparacao();

            assinaturasEncerradas = gerenciadorAssinaturas.removerTodas();
        }

        for (AssinaturaJogo assinatura : assinaturasEncerradas) {
            assinatura.encerrarPeloServidor();
        }

        System.out.println("[SALA " + codigo + "] Encerrada.");
    }

    private boolean jogadorConectado(String token) {
        ParticipanteSala participante = buscarPorToken(token);
        return gerenciadorConexoes.jogadorConectado(participante);
    }


    public String getCodigo() {
        return codigo;
    }
    public synchronized List<String> getJogadores() {
        List<String> nomes = new ArrayList<>();

        for (ParticipanteSala participante : participantes) {
            nomes.add(participante.getNome());
        }

        return List.copyOf(nomes);
    }
    public synchronized ParticipanteSala getCriador() {
        return participantes.getFirst();
    }
    public synchronized boolean isIniciada() {
        return iniciada;
    }
    public synchronized PartidaGeral getPartidaGeral() {
        return partidaGeral;
    }
}
