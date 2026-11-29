package br.com.dominando.model;

import java.util.List;
import java.util.ArrayList;
import br.com.dominando.service.*;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class PartidaGeral {
    private final List<Jogador> jogadores;

    private Partida partidaAtual;

    private Jogador vencedorAnterior;
    private Jogador jogadorInicialPartidaAtual;
    private Jogador campeao;

    private int numeroRodada;
    private FasePartida fase;

    private final LojaPetiscos lojaPetiscos;
    private final LojaPetiscosService lojaPetiscosService;

    private final PetiscoService petiscoService = new PetiscoService();

    private final Set<Jogador> jogadoresPreparados = new HashSet<>();

    private long prazoPreparacaoNanos;

    // Controle da pausa e encerramento //

    private boolean pausada;
    private long tempoPreparacaoPausadoNanos;
    private MotivoEncerramento motivoEncerramento;


    private static final int LIMITE_VITORIAS = Integer.parseInt(
            System.getenv().getOrDefault("DESCEUMA_LIMITE_VITORIAS", "5")
    );

    public static final int DURACAO_PREPARACAO_SEGUNDOS = 15;

    public PartidaGeral(List<String> nomesJogadores) {
        if (nomesJogadores == null) {
            throw new IllegalArgumentException("A lista de jogadores não pode ser nula.");
        }

        if (nomesJogadores.size() < 2 || nomesJogadores.size() > 4) {
            throw new IllegalArgumentException("A competição deve ter entre 2 e 4 jogadores.");
        }

        this.jogadores = new ArrayList<>();

        for (String nome : nomesJogadores) {

            if (nome == null || nome.isBlank()) {
                throw new IllegalArgumentException("O nome do jogador não pode ser vazio.");
            }

            jogadores.add(new Jogador(nome));
        }

        this.numeroRodada = 1;
        this.fase = FasePartida.NAO_INICIADA;

        this.lojaPetiscos = new LojaPetiscos();

        this.lojaPetiscosService = new LojaPetiscosService(lojaPetiscos);

        this.pausada = false;
        this.tempoPreparacaoPausadoNanos = 0;

        this.motivoEncerramento = MotivoEncerramento.NAO_ENCERRADA;
    }

    public void inicioCompeticao() {

        if (fase != FasePartida.NAO_INICIADA) {
            throw new IllegalStateException("A competição já foi iniciada.");
        }

        iniciarPrimeiraPartida();
    }

    private void iniciarPrimeiraPartida() {

        partidaAtual = new Partida(jogadores, null);
        partidaAtual.iniciarPartida();

        jogadorInicialPartidaAtual = partidaAtual.getJogadorVez();
        fase = FasePartida.EM_ANDAMENTO;
    }

    // Controle da pausa //

    public boolean pausarCompeticao() {
        if (pausada || competicaoEncerrada() || fase == FasePartida.NAO_INICIADA) {
            return false;
        }

        if (fase == FasePartida.LOJA_PETISCOS) {
            lojaPetiscos.pausar();

        } else if (fase == FasePartida.PREPARACAO_RODADA) {
            tempoPreparacaoPausadoNanos = Math.max(0, prazoPreparacaoNanos - System.nanoTime());
        }

        pausada = true;
        System.out.println("[COMPETIÇÃO] Pausada.");
        return true;
    }

    public boolean retomarCompeticao() {
        if (!pausada || competicaoEncerrada()) {
            return false;
        }

        if (fase == FasePartida.LOJA_PETISCOS) {
            lojaPetiscos.retomar();
        } else if (fase == FasePartida.PREPARACAO_RODADA) {
            prazoPreparacaoNanos = System.nanoTime() + tempoPreparacaoPausadoNanos;
        }

        pausada = false;
        tempoPreparacaoPausadoNanos = 0;

        System.out.println("[COMPETIÇÃO] Retomada.");
        return true;
    }

    public boolean encerrarPorDesconexao() {
        if (competicaoEncerrada() || fase == FasePartida.NAO_INICIADA || !pausada) {
            return false;
        }

        lojaPetiscos.fechar();

        prazoPreparacaoNanos = 0;
        tempoPreparacaoPausadoNanos = 0;

        jogadoresPreparados.clear();

        pausada = false;
        campeao = null;
        partidaAtual = null;

        motivoEncerramento = MotivoEncerramento.DESCONEXAO;

        fase = FasePartida.ENCERRADA;

        System.out.println("[COMPETIÇÃO] Encerrada por desconexão.");
        return true;
    }

    public boolean isPausada() {
        return pausada;
    }

    public MotivoEncerramento getMotivoEncerramento() {
        return motivoEncerramento;
    }

    // Controle das rodadas //

    public void verificarFimPartida() {
        if (pausada || competicaoEncerrada() || partidaAtual == null || fase != FasePartida.EM_ANDAMENTO) {
            return;
        }

        if (partidaAtual.terminouRodada()) {
            Jogador vencedor = partidaAtual.getVencedor();
            finalizarPartida(vencedor);
            return;
        }

        // Verifica se a partida ficou travada //
        if (partidaAtual.rodadaTravada()) {
            List<Jogador> vencedores = partidaAtual.getVencedorRodadaTravada();
            if (vencedores.size() > 1) {
                reiniciarPartidaEmpatada();
                return;
            }
            finalizarPartida(vencedores.getFirst());
        }
    }

    private void finalizarPartida(Jogador vencedor) {
        partidaAtual.calcularPontosRodada(vencedor);
        vencedor.registrarVitoria();
        vencedorAnterior = vencedor;
        expirarPetiscosDaRodada();

        if (vencedor.getVitorias() >= LIMITE_VITORIAS) {
            campeao = vencedor;
            partidaAtual = null;

            motivoEncerramento = MotivoEncerramento.VITORIA_NORMAL;

            fase = FasePartida.ENCERRADA;
            return;
        }

        if (numeroRodada % 2 == 0) {
            abrirLojaPetiscos();
            return;
        }
        avancarRodada();
    }

    private void expirarPetiscosDaRodada() {
        for (Jogador jogador : jogadores) {
            jogador.getInventarioPetiscos().expirarPetisco(numeroRodada);
        }
    }

    // Controle da loja //

    private void abrirLojaPetiscos() {
        lojaPetiscos.abrir(numeroRodada);
        fase = FasePartida.LOJA_PETISCOS;

        System.out.println("[LOJA] Aberta após a rodada " + numeroRodada);
    }

    public ResultadoPetiscosLoja comprarPetisco(Jogador jogador, TipoPetiscos tipo) {
        if (pausada || fase != FasePartida.LOJA_PETISCOS) {
            return ResultadoPetiscosLoja.LOJA_FECHADA;
        }
        if (jogador == null) {
            return ResultadoPetiscosLoja.JOGADOR_INVALIDO;
        }

        return lojaPetiscosService.comprarPetisco(jogador, tipo);
    }

    public boolean verificarEncerramentoLoja() {
        if (pausada || fase != FasePartida.LOJA_PETISCOS) {
            return false;
        }
        if (!lojaPetiscos.tempoExpirado()) {
            return false;
        }

        lojaPetiscos.fechar();
        System.out.println("[LOJA] Encerrada.");
        avancarRodada();
        return true;
    }

    private void avancarRodada() {
        numeroRodada++;
        iniciarNovaPartida(vencedorAnterior);
    }

    private void reiniciarPartidaEmpatada() {
        System.out.println("Empate na rodada " + numeroRodada + ". Reiniciando...");
        iniciarNovaPartida(vencedorAnterior);
    }

    private void iniciarNovaPartida(Jogador jogadorInicial) {
        partidaAtual = new Partida(jogadores, jogadorInicial);
        partidaAtual.iniciarPartida();
        jogadorInicialPartidaAtual = partidaAtual.getJogadorVez();
        prepararRodada();
    }

    // Controle da preparação //

    private void prepararRodada() {
        jogadoresPreparados.clear();

        tempoPreparacaoPausadoNanos = 0;

        for (Jogador jogador : jogadores) {
            boolean possuiTorresmo = jogador.getInventarioPetiscos().podeUsarPetisco(TipoPetiscos.TORRESMO, numeroRodada);
            if (!possuiTorresmo) {
                jogadoresPreparados.add(jogador);
            }
        }

        fase = FasePartida.PREPARACAO_RODADA;

        prazoPreparacaoNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(DURACAO_PREPARACAO_SEGUNDOS);
        verificarJogadoresPreparados();
    }

    private void verificarJogadoresPreparados() {
        if (pausada || fase != FasePartida.PREPARACAO_RODADA) {
            return;
        }

        if (jogadoresPreparados.size() == jogadores.size()) {
            fase = FasePartida.EM_ANDAMENTO;

            prazoPreparacaoNanos = 0;
            System.out.println("Rodada " + numeroRodada + " iniciada.");
        }
    }

    public boolean confirmarPreparacao(Jogador jogador) {
        if (pausada || fase != FasePartida.PREPARACAO_RODADA) {
            return false;
        }

        if (jogador == null || !jogadores.contains(jogador)) {
            return false;
        }

        if (!jogadoresPreparados.add(jogador)) {
            return false;
        }

        verificarJogadoresPreparados();
        return true;
    }

    // Controle da utilização dos petiscos //

    public UsoPetisco utilizarPetisco(Jogador jogador, TipoPetiscos tipo, Integer indicePeca) {
        if (pausada || competicaoEncerrada()) {
            return UsoPetisco.resultado(ResultadoUsoPetisco.FASE_INVALIDA);
        }

        if (jogador == null || !jogadores.contains(jogador)) {
            return UsoPetisco.resultado(ResultadoUsoPetisco.JOGADOR_INVALIDO);
        }

        if (tipo == TipoPetiscos.TORRESMO && fase == FasePartida.PREPARACAO_RODADA && jogadoresPreparados.contains(jogador)) {
            return UsoPetisco.resultado(ResultadoUsoPetisco.JOGADOR_JA_PREPARADO);
        }

        if (preparacaoExpirada()) {
            return UsoPetisco.resultado(ResultadoUsoPetisco.FASE_INVALIDA);
        }

        UsoPetisco uso = petiscoService.utilizarPetisco(partidaAtual, jogador, tipo, numeroRodada, fase, indicePeca);

        if (uso.sucesso() && tipo == TipoPetiscos.TORRESMO) {
            jogadoresPreparados.add(jogador);
            verificarJogadoresPreparados();
        }
        return uso;
    }

    public boolean encerrarPreparacao() {
        if (pausada || fase != FasePartida.PREPARACAO_RODADA) {
            return false;
        }

        jogadoresPreparados.addAll(jogadores);
        verificarJogadoresPreparados();
        return true;
    }

    public boolean preparacaoExpirada() {
        return !pausada && fase == FasePartida.PREPARACAO_RODADA && System.nanoTime() - prazoPreparacaoNanos >= 0;
    }

    public long getTempoPreparacaoRestanteNanos() {
        if (fase != FasePartida.PREPARACAO_RODADA) {
            return 0;
        }
        if (pausada) {
            return tempoPreparacaoPausadoNanos;
        }
        return Math.max(0, prazoPreparacaoNanos - System.nanoTime());
    }

    public long getTempoPreparacaoRestanteSegundos() {
        long restante = getTempoPreparacaoRestanteNanos();

        return (restante + 999_999_999L) / 1_000_000_000L;
    }

    // Validações //

    public boolean podeRealizarJogadas() {
        return !pausada && fase == FasePartida.EM_ANDAMENTO;
    }

    public boolean isLojaAberta() {
        return !pausada && fase == FasePartida.LOJA_PETISCOS && lojaPetiscos.isAberta();
    }

    public boolean isJogadorPreparado(Jogador jogador) {
        return jogadoresPreparados.contains(jogador);
    }

    public boolean competicaoEncerrada() {
        return fase == FasePartida.ENCERRADA;
    }

    // Getters //

    public List<Jogador> getJogadores() {
        return List.copyOf(jogadores);
    }
    public Partida getPartidaAtual() {
        return partidaAtual;
    }
    public Jogador getVencedorAnterior() {
        return vencedorAnterior;
    }
    public Jogador getJogadorInicialPartidaAtual() {
        return jogadorInicialPartidaAtual;
    }
    public Jogador getCampeao() {
        return campeao;
    }
    public int getNumeroRodada() {
        return numeroRodada;
    }
    public FasePartida getFase() {
        return fase;
    }
    public LojaPetiscos getLojaPetiscos() {
        return lojaPetiscos;
    }
}