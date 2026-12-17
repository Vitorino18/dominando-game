package modo.solo;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.bot.EstrategiaMediana;
import br.com.dominando.modos.solo.bot.JogadaBot;

import br.com.dominando.modos.solo.service.BotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BotServiceTest {

    private BotService botService;
    private Jogador humano;
    private Jogador bot;
    private Partida partida;

    @BeforeEach
    void setUp() {

        botService = new BotService(
                new EstrategiaMediana()
        );

        humano = new Jogador("Humano");
        bot = new Jogador("Bot");

        partida = new Partida(
                List.of(humano, bot),
                bot
        );

        partida.iniciarPartida();

        definirMao(humano,
                new Peca(1, 2),
                new Peca(3, 4)
        );

        definirMao(bot,
                new Peca(2, 6),
                new Peca(5, 4),
                new Peca(0, 0)
        );

        definirMesa(new Peca(2, 5));

        definirBaralho(
                new Peca(6, 6),
                new Peca(3, 3)
        );
    }

    @Test
    void deveIdentificarJogadasValidas() {

        List<JogadaBot> jogadas =
                botService.identificarJogadas(
                        partida, bot
                );

        assertEquals(2, jogadas.size());

        assertTrue(jogadas.stream().anyMatch(jogada ->
                jogada.peca().equals(new Peca(2, 6))
                        && jogada.ladoMesa() == LadoMesa.ESQUERDA
        ));

        assertTrue(jogadas.stream().anyMatch(jogada ->
                jogada.peca().equals(new Peca(5, 4))
                        && jogada.ladoMesa() == LadoMesa.DIREITA
        ));
    }

    @Test
    void deveIgnorarPecasIncompativeis() {

        List<JogadaBot> jogadas =
                botService.identificarJogadas(
                        partida, bot
                );

        assertFalse(jogadas.stream().anyMatch(jogada ->
                jogada.peca().equals(new Peca(0, 0))
        ));
    }

    @Test
    void deveRespeitarBuchaObrigatoria() {

        Partida primeiraPartida = new Partida(
                List.of("Humano", "Bot")
        );

        primeiraPartida.iniciarPartida();

        Jogador jogadorInicial =
                primeiraPartida.getJogadorVez();

        List<JogadaBot> jogadas =
                botService.identificarJogadas(
                        primeiraPartida,
                        jogadorInicial
                );

        assertFalse(jogadas.isEmpty());

        Optional<Peca> maiorBucha =
                jogadorInicial.getMao()
                        .stream()
                        .filter(Peca::bucha)
                        .max(java.util.Comparator.comparingInt(
                                Peca::valorTotal
                        ));

        Peca obrigatoria = maiorBucha.orElseGet(() ->
                jogadorInicial.getMao()
                        .stream()
                        .max(java.util.Comparator.comparingInt(
                                Peca::valorTotal
                        ))
                        .orElseThrow()
        );

        assertTrue(jogadas.stream().allMatch(jogada ->
                jogada.peca().equals(obrigatoria)
        ));

        ResultadoJogada resultado =
                botService.executarTurno(
                        primeiraPartida,
                        jogadorInicial
                );

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                obrigatoria,
                primeiraPartida.getMesa()
                        .getPecasMesa().getFirst()
        );

        assertEquals(0, jogadorInicial.getErros());
    }

    @Test
    void deveEscolherJogadaDeMaiorAvaliacao() {

        definirMao(bot,
                new Peca(2, 6),
                new Peca(5, 0),
                new Peca(0, 1)
        );

        Optional<JogadaBot> melhorJogada =
                botService.escolherMelhorJogada(
                        partida, bot
                );

        assertTrue(melhorJogada.isPresent());

        assertEquals(
                new Peca(2, 6),
                melhorJogada.get().peca()
        );

        assertEquals(
                LadoMesa.ESQUERDA,
                melhorJogada.get().ladoMesa()
        );
    }

    @Test
    void deveJogarPecaEAvancarTurno() {

        int quantidadeAntes =
                bot.quantidadePecas();

        int mesaAntes =
                partida.getMesa().quantidadePecasMesa();

        int baralhoAntes =
                partida.getBaralho().quantidadePecas();

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                quantidadeAntes - 1,
                bot.quantidadePecas()
        );

        assertEquals(
                mesaAntes + 1,
                partida.getMesa().quantidadePecasMesa()
        );

        assertEquals(
                baralhoAntes,
                partida.getBaralho().quantidadePecas()
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );
    }

    @Test
    void deveComprarPecaEJogarQuandoPossivel() {

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        definirBaralho(
                new Peca(2, 6),
                new Peca(3, 3)
        );

        int quantidadeAntes =
                bot.quantidadePecas();

        int baralhoAntes =
                partida.getBaralho().quantidadePecas();

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                quantidadeAntes,
                bot.quantidadePecas()
        );

        assertEquals(
                baralhoAntes - 1,
                partida.getBaralho().quantidadePecas()
        );

        assertEquals(
                2,
                partida.getMesa().quantidadePecasMesa()
        );

        assertFalse(
                bot.possuiPeca(new Peca(2, 6))
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );
    }

    @Test
    void deveComprarApenasUmaPecaEPassar() {

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        definirBaralho(
                new Peca(3, 3),
                new Peca(2, 6)
        );

        int quantidadeAntes =
                bot.quantidadePecas();

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.VEZ_PASSADA,
                resultado
        );

        assertEquals(
                quantidadeAntes + 1,
                bot.quantidadePecas()
        );

        assertEquals(
                1,
                partida.getBaralho().quantidadePecas()
        );

        assertEquals(
                1,
                partida.getMesa().quantidadePecasMesa()
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );
    }

    @Test
    void devePassarQuandoBaralhoEstiverVazio() {

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        definirBaralho();

        assertFalse(partida.rodadaTravada());

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.VEZ_PASSADA,
                resultado
        );

        assertEquals(2, bot.quantidadePecas());

        assertSame(
                humano,
                partida.getJogadorVez()
        );
    }

    @Test
    void naoDeveJogarDuranteTurnoDoHumano() {

        botService.executarTurno(
                partida, bot
        );

        assertSame(
                humano,
                partida.getJogadorVez()
        );

        int quantidadeAntes =
                bot.quantidadePecas();

        int mesaAntes =
                partida.getMesa().quantidadePecasMesa();

        assertTrue(
                botService.identificarJogadas(
                        partida, bot
                ).isEmpty()
        );

        assertThrows(
                IllegalStateException.class,
                () -> botService.executarTurno(
                        partida, bot
                )
        );

        assertEquals(
                quantidadeAntes,
                bot.quantidadePecas()
        );

        assertEquals(
                mesaAntes,
                partida.getMesa().quantidadePecasMesa()
        );
    }

    @Test
    void naoDeveRegistrarGatos() {

        int gatosAntes = bot.getErros();

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.JOGADA_VALIDA,
                resultado
        );

        assertEquals(
                gatosAntes,
                bot.getErros()
        );
    }

    @Test
    void deveEncerrarRodadaAoJogarUltimaPeca() {

        definirMao(bot,
                new Peca(2, 6)
        );

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.PARTIDA_ENCERRADA,
                resultado
        );

        assertEquals(0, bot.quantidadePecas());

        assertTrue(partida.terminouRodada());

        assertSame(
                bot,
                partida.getVencedor()
        );
    }

    @Test
    void naoDeveAgirComRodadaTravada() {

        definirMao(bot,
                new Peca(0, 0),
                new Peca(1, 1)
        );

        definirMao(humano,
                new Peca(3, 3),
                new Peca(4, 4)
        );

        definirBaralho();

        assertTrue(partida.rodadaTravada());

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.PARTIDA_ENCERRADA,
                resultado
        );

        assertEquals(2, bot.quantidadePecas());

        assertEquals(
                1,
                partida.getMesa().quantidadePecasMesa()
        );
    }

    @Test
    void naoDeveAgirComRodadaEncerrada() {

        bot.limparMao();

        assertTrue(partida.terminouRodada());

        int mesaAntes =
                partida.getMesa().quantidadePecasMesa();

        int baralhoAntes =
                partida.getBaralho().quantidadePecas();

        ResultadoJogada resultado =
                botService.executarTurno(
                        partida, bot
                );

        assertEquals(
                ResultadoJogada.PARTIDA_ENCERRADA,
                resultado
        );

        assertEquals(
                mesaAntes,
                partida.getMesa().quantidadePecasMesa()
        );

        assertEquals(
                baralhoAntes,
                partida.getBaralho().quantidadePecas()
        );
    }

    // Métodos auxiliares para controlar os cenários.

    private void definirMao(
            Jogador jogador,
            Peca... pecas
    ) {

        jogador.limparMao();

        for (Peca peca : pecas) {
            jogador.adicionarPeca(peca);
        }
    }

    private void definirMesa(Peca... pecas) {

        partida.getMesa()
                .getListaInterna()
                .clear();

        partida.getMesa()
                .getListaInterna()
                .addAll(List.of(pecas));
    }

    private void definirBaralho(Peca... pecas) {

        Baralho baralho = partida.getBaralho();

        while (baralho.quantidadePecas() > 0) {
            baralho.comprarPeca();
        }

        baralho.devolverPecas(
                List.of(pecas)
        );
    }
}