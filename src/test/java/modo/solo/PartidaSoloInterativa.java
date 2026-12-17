package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.controller.PartidaSoloController;
import br.com.dominando.modos.solo.dto.EstadoPartidaSolo;
import br.com.dominando.modos.solo.dto.EstadoPecaSolo;

import java.util.Scanner;

public class PartidaSoloInterativa {

    private final Scanner scanner = new Scanner(System.in);

    private PartidaSoloController controller;

    public static void main(String[] args)
            throws InterruptedException {

        new PartidaSoloInterativa().executar();
    }

    public void executar() throws InterruptedException {

        System.out.println("""

                ========================================
                           DESCE UMA
                          MODO SOLO
                ========================================
                """);

        System.out.print("Digite seu nome: ");

        String nome = scanner.nextLine().trim();

        if (nome.isBlank()) {
            nome = "Jogador";
        }

        controller = new PartidaSoloController(nome);

        controller.iniciar();

        while (true) {

            controller.atualizar();

            EstadoPartidaSolo estado =
                    controller.consultarEstado();

            if (estado.competicaoEncerrada()) {

                exibirResultadoFinal(estado);

                break;
            }

            switch (estado.fase()) {

                case EM_ANDAMENTO -> {

                    exibirEstado(estado);

                    if (estado.vezDoBot()) {

                        aguardarBot();

                    } else if (estado.minhaVez()) {

                        if (!executarTurnoHumano(estado)) {
                            return;
                        }
                    }
                }

                case LOJA_PETISCOS -> {

                    if (!executarLoja(estado)) {
                        return;
                    }
                }

                case PREPARACAO_RODADA -> {

                    if (!executarPreparacao(estado)) {
                        return;
                    }
                }

                default -> Thread.sleep(100);
            }
        }
    }

    // ========================================
    // VISUALIZACAO
    // ========================================

    private void exibirEstado(EstadoPartidaSolo estado) {

        System.out.println(
                "\n========================================"
        );

        System.out.println(
                "RODADA " + estado.numeroRodada()
        );

        System.out.println(
                estado.jogador().nome()
                        + " [" + estado.jogador().vitorias() + "]"
                        + " X "
                        + "[" + estado.bot().vitorias() + "] Bot"
        );

        System.out.println(
                "========================================"
        );

        System.out.println(
                "Pontos: " + estado.jogador().pontuacao()
        );

        System.out.println(
                "Gatos: " + estado.jogador().gatos()
        );

        System.out.println(
                "Moedas de petiscos: "
                        + estado.jogador().pontosPetiscos()
        );

        System.out.println(
                "Peças do bot: "
                        + estado.bot().quantidadePecas()
        );

        System.out.println(
                "Peças no baralho: "
                        + estado.pecasBaralho()
        );

        System.out.println(
                "Petisco: "
                        + (estado.meuPetisco() == null
                        ? "Nenhum"
                        : estado.meuPetisco())
        );

        System.out.println("\nMESA:");

        if (estado.pecasMesa().isEmpty()) {

            System.out.println("[ Mesa vazia ]");

        } else {

            for (EstadoPecaSolo peca : estado.pecasMesa()) {

                System.out.print(
                        formatarPeca(peca) + " "
                );
            }

            System.out.println();
        }

        System.out.println("\nSUA MÃO:");

        for (int i = 0; i < estado.minhaMao().size(); i++) {

            System.out.print(
                    (i + 1) + ":"
                            + formatarPeca(
                            estado.minhaMao().get(i)
                    ) + "  "
            );
        }

        System.out.println();

        System.out.println(
                "\nVez de: " + estado.jogadorDaVez()
        );
    }

    private String formatarPeca(EstadoPecaSolo peca) {

        return "[" + peca.ladoA()
                + "|" + peca.ladoB() + "]";
    }

    // ========================================
    // TURNO HUMANO
    // ========================================

    private boolean executarTurnoHumano(
            EstadoPartidaSolo estado
    ) {

        System.out.println("""

                1 - Jogar peça
                2 - Comprar peça
                3 - Passar vez
                4 - Utilizar petisco
                0 - Sair
                """);

        int opcao = lerInteiro("Escolha: ");

        try {

            switch (opcao) {

                case 1 -> jogarPeca(estado);

                case 2 -> exibirResultado(
                        controller.comprarPeca()
                );

                case 3 -> exibirResultado(
                        controller.passarVez()
                );

                case 4 -> utilizarPetisco(estado);

                case 0 -> {
                    return false;
                }

                default -> System.out.println(
                        "Opção inválida."
                );
            }

        } catch (IllegalArgumentException
                 | IllegalStateException e) {

            System.out.println(e.getMessage());
        }

        return true;
    }

    private void jogarPeca(EstadoPartidaSolo estado) {

        int indice = lerInteiro(
                "Número da peça: "
        ) - 1;

        if (indice < 0
                || indice >= estado.minhaMao().size()) {

            System.out.println("Peça inválida.");

            return;
        }

        LadoMesa lado = LadoMesa.DIREITA;

        if (!estado.pecasMesa().isEmpty()) {

            System.out.println("""

                    1 - Esquerda
                    2 - Direita
                    """);

            int escolha = lerInteiro("Lado: ");

            if (escolha == 1) {

                lado = LadoMesa.ESQUERDA;

            } else if (escolha != 2) {

                System.out.println("Lado inválido.");

                return;
            }
        }

        ResultadoJogada resultado =
                controller.jogarPeca(indice, lado);

        exibirResultado(resultado);
    }

    private void exibirResultado(
            ResultadoJogada resultado
    ) {

        String mensagem = switch (resultado) {

            case JOGADA_VALIDA ->
                    "Peça jogada com sucesso!";

            case GATO ->
                    "GATO! Jogada inválida. Você perdeu a vez.";

            case NAO_POSSUI_PECA ->
                    "Você não possui essa peça.";

            case PARTIDA_ENCERRADA ->
                    "A rodada foi encerrada!";

            case COMPRA_REALIZADA ->
                    "Peça comprada com sucesso!";

            case COMPROU_JA_REALIZADA ->
                    "Você já comprou neste turno.";

            case POSSUI_JOGADA_VALIDA ->
                    "Você possui uma jogada válida.";

            case BARALHO_VAZIO ->
                    "O baralho está vazio.";

            case NAO_PODE_PASSAR ->
                    "Você não pode passar a vez.";

            case NAO_PODE_PASSAR_SEM_COMPRAR ->
                    "Você precisa comprar antes de passar.";

            case VEZ_PASSADA ->
                    "Você passou a vez.";

            default -> resultado.toString();
        };

        System.out.println("\n" + mensagem);
    }

    // ========================================
    // TURNO DO BOT
    // ========================================

    private void aguardarBot()
            throws InterruptedException {

        System.out.println("\nBot pensando...");

        EstadoPartidaSolo antes =
                controller.consultarEstado();

        while (controller.consultarEstado().vezDoBot()) {

            controller.atualizar();

            Thread.sleep(50);
        }

        EstadoPartidaSolo depois =
                controller.consultarEstado();

        if (depois.numeroRodada() != antes.numeroRodada()
                || depois.fase() != FasePartida.EM_ANDAMENTO) {

            System.out.println("O bot concluiu a rodada.");

            return;
        }

        if (depois.pecasBaralho()
                < antes.pecasBaralho()) {

            System.out.println("O bot comprou uma peça.");
        }

        if (depois.pecasMesa().size()
                > antes.pecasMesa().size()) {

            System.out.println("O bot jogou uma peça.");

        } else if (depois.minhaVez()) {

            System.out.println("O bot passou a vez.");
        }
    }

    // ========================================
    // LOJA DE PETISCOS
    // ========================================

    private boolean executarLoja(
            EstadoPartidaSolo estado
    ) throws InterruptedException {

        System.out.println("""

                ========================================
                         LOJA DE PETISCOS
                ========================================
                """);

        System.out.println(
                "Saldo: "
                        + estado.jogador().pontosPetiscos()
        );

        System.out.println(
                "Tempo restante: "
                        + estado.tempoLojaRestanteSegundos()
                        + " segundos"
        );

        System.out.println(
                "Petisco atual: " + estado.meuPetisco()
        );

        if (estado.jaCompreiNestaLoja()
                || estado.petiscosDisponiveis().isEmpty()) {

            System.out.println(
                    "Nenhuma compra disponível."
            );

            aguardarEncerramentoLoja();

            return true;
        }

        for (int i = 0;
             i < estado.petiscosDisponiveis().size();
             i++) {

            TipoPetiscos tipo =
                    estado.petiscosDisponiveis().get(i);

            System.out.println(
                    (i + 1) + " - " + tipo
                            + " (" + obterPreco(tipo)
                            + " moedas)"
            );
        }

        System.out.println("0 - Não comprar");
        System.out.println("-1 - Sair do jogo");

        int opcao = lerInteiro("Escolha: ");

        controller.atualizar();

        if (opcao == -1) {
            return false;
        }

        if (controller.consultarEstado().fase()
                != FasePartida.LOJA_PETISCOS) {

            System.out.println("A loja foi encerrada.");

            return true;
        }

        if (opcao == 0) {

            aguardarEncerramentoLoja();

            return true;
        }

        int indice = opcao - 1;

        if (indice < 0
                || indice >= estado.petiscosDisponiveis().size()) {

            System.out.println("Opção inválida.");

            return true;
        }

        TipoPetiscos tipo =
                estado.petiscosDisponiveis().get(indice);

        ResultadoPetiscosLoja resultado =
                controller.comprarPetisco(tipo);

        System.out.println(
                "Resultado da compra: " + resultado
        );

        if (resultado ==
                ResultadoPetiscosLoja.COMPRA_REALIZADA) {

            aguardarEncerramentoLoja();
        }

        return true;
    }

    private int obterPreco(TipoPetiscos tipo) {

        return switch (tipo) {

            case OVO_COLORIDO -> 2;

            case COXINHA, TORRESMO -> 4;

            default -> 0;
        };
    }

    private void aguardarEncerramentoLoja()
            throws InterruptedException {

        System.out.println(
                "Aguardando encerramento da loja..."
        );

        long ultimoTempo = -1;

        while (controller.consultarEstado().fase()
                == FasePartida.LOJA_PETISCOS) {

            controller.atualizar();

            EstadoPartidaSolo estado =
                    controller.consultarEstado();

            long tempo =
                    estado.tempoLojaRestanteSegundos();

            if (tempo != ultimoTempo) {

                System.out.print(
                        "\rTempo restante: "
                                + tempo + " segundos   "
                );

                ultimoTempo = tempo;
            }

            Thread.sleep(100);
        }

        System.out.println("\nLoja encerrada.");
    }

    // ========================================
    // PREPARACAO DA RODADA
    // ========================================

    private boolean executarPreparacao(
            EstadoPartidaSolo estado
    ) throws InterruptedException {

        System.out.println("""

                ========================================
                       PREPARAÇÃO DA RODADA
                ========================================
                """);

        exibirEstado(estado);

        System.out.println(
                "Tempo restante: "
                        + estado.tempoPreparacaoRestanteSegundos()
                        + " segundos"
        );

        if (!estado.estouPreparado()) {

            System.out.println("""

                    1 - Utilizar Torresmo
                    2 - Confirmar preparação
                    0 - Sair
                    """);

            int opcao = lerInteiro("Escolha: ");

            if (opcao == 0) {
                return false;
            }

            controller.atualizar();

            if (controller.consultarEstado().fase()
                    != FasePartida.PREPARACAO_RODADA) {

                return true;
            }

            if (opcao == 1) {

                utilizarPetisco(
                        controller.consultarEstado()
                );

            } else if (opcao == 2) {

                controller.confirmarPreparacao();

            } else {

                System.out.println("Opção inválida.");

                return true;
            }
        }

        while (controller.consultarEstado().fase()
                == FasePartida.PREPARACAO_RODADA

                && controller.consultarEstado()
                .estouPreparado()) {

            controller.atualizar();

            Thread.sleep(100);
        }

        return true;
    }

    // ========================================
    // UTILIZACAO DE PETISCOS
    // ========================================

    private void utilizarPetisco(
            EstadoPartidaSolo estado
    ) {

        TipoPetiscos tipo = estado.meuPetisco();

        if (tipo == null) {

            System.out.println(
                    "Você não possui petiscos."
            );

            return;
        }

        if (!estado.possoUtilizarPetisco()) {

            System.out.println(
                    "Você não pode utilizar esse petisco agora."
            );

            return;
        }

        Integer indice = null;

        if (tipo == TipoPetiscos.COXINHA) {

            indice = lerInteiro(
                    "Qual peça deseja trocar? "
            ) - 1;

            if (indice < 0
                    || indice >= estado.minhaMao().size()) {

                System.out.println("Peça inválida.");

                return;
            }
        }

        UsoPetisco resultado =
                controller.utilizarPetisco(tipo, indice);

        System.out.println(
                "Resultado: " + resultado.resultado()
        );

        if (resultado.sucesso()
                && resultado.pecaRevelada() != null) {

            Peca peca = resultado.pecaRevelada();

            System.out.println(
                    "Peça revelada do bot: ["
                            + peca.getLadoA()
                            + "|" + peca.getLadoB()
                            + "]"
            );
        }
    }

    // ========================================
    // ENCERRAMENTO
    // ========================================

    private void exibirResultadoFinal(
            EstadoPartidaSolo estado
    ) {

        System.out.println("""

                ========================================
                         COMPETIÇÃO ENCERRADA
                ========================================
                """);

        System.out.println(
                "CAMPEÃO: " + estado.campeao()
        );

        System.out.println(
                "\n" + estado.jogador().nome()
                        + " X Bot"
        );

        System.out.println(
                "Vitórias: "
                        + estado.jogador().vitorias()
                        + " X "
                        + estado.bot().vitorias()
        );

        System.out.println(
                "Pontuação: "
                        + estado.jogador().pontuacao()
                        + " X "
                        + estado.bot().pontuacao()
        );

        System.out.println(
                "Gatos: "
                        + estado.jogador().gatos()
                        + " X "
                        + estado.bot().gatos()
        );

        System.out.println(
                "========================================"
        );
    }

    private int lerInteiro(String mensagem) {

        while (true) {

            System.out.print(mensagem);

            try {

                return Integer.parseInt(
                        scanner.nextLine().trim()
                );

            } catch (NumberFormatException e) {

                System.out.println(
                        "Digite um número válido."
                );
            }
        }
    }
}