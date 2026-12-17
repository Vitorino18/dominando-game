package modo.solo;

import br.com.dominando.model.LadoMesa;
import br.com.dominando.model.Peca;

import br.com.dominando.modos.solo.bot.EstrategiaMediana;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EstrategiaMedianaTest {
    private EstrategiaMediana estrategia;

    @BeforeEach
    void setUp() {
        estrategia = new EstrategiaMediana();
    }

    @Test
    void devePriorizarPecasDeMaiorValor() {

        Peca maior = new Peca(6, 5);
        Peca menor = new Peca(2, 1);

        List<Peca> mao = List.of(maior, menor);

        int avaliacaoMaior = estrategia.avaliarJogada(
                maior,
                LadoMesa.DIREITA,
                mao,
                List.of(),
                null
        );

        int avaliacaoMenor = estrategia.avaliarJogada(
                menor,
                LadoMesa.DIREITA,
                mao,
                List.of(),
                null
        );

        assertEquals(33, avaliacaoMaior);
        assertEquals(9, avaliacaoMenor);

        assertTrue(avaliacaoMaior > avaliacaoMenor);
    }

    @Test
    void deveAdicionarBonusParaBucha() {

        Peca bucha = new Peca(3, 3);
        Peca comum = new Peca(2, 4);

        List<Peca> mao = List.of(bucha, comum);

        int avaliacaoBucha = estrategia.avaliarJogada(
                bucha,
                LadoMesa.DIREITA,
                mao,
                List.of(),
                null
        );

        int avaliacaoComum = estrategia.avaliarJogada(
                comum,
                LadoMesa.DIREITA,
                mao,
                List.of(),
                null
        );

        assertEquals(4, avaliacaoBucha - avaliacaoComum);
    }

    @Test
    void deveAdicionarBonusParaUltimaPeca() {

        Peca ultima = new Peca(2, 3);

        int avaliacao = estrategia.avaliarJogada(
                ultima,
                LadoMesa.DIREITA,
                List.of(ultima),
                List.of(new Peca(1, 2)),
                null
        );

        assertEquals(1015, avaliacao);
    }

    @Test
    void devePriorizarFlexibilidadeDaMao() {

        Peca primeira = new Peca(2, 4);
        Peca segunda = new Peca(1, 5);

        List<Peca> mao = List.of(
                primeira,
                segunda,
                new Peca(4, 6),
                new Peca(4, 3)
        );

        List<Peca> mesa = List.of(
                new Peca(1, 2)
        );

        int avaliacaoPrimeira = estrategia.avaliarJogada(
                primeira,
                LadoMesa.DIREITA,
                mao,
                mesa,
                null
        );

        int avaliacaoSegunda = estrategia.avaliarJogada(
                segunda,
                LadoMesa.ESQUERDA,
                mao,
                mesa,
                null
        );

        assertEquals(24, avaliacaoPrimeira);
        assertEquals(20, avaliacaoSegunda);

        assertTrue(
                avaliacaoPrimeira > avaliacaoSegunda
        );
    }

    @Test
    void deveAdicionarBonusAoBloquearPecaRevelada() {

        Peca peca = new Peca(3, 2);

        List<Peca> mao = List.of(
                peca,
                new Peca(1, 4)
        );

        List<Peca> mesa = List.of(
                new Peca(3, 5)
        );

        Peca revelada = new Peca(3, 6);

        int semOvo = estrategia.avaliarJogada(
                peca,
                LadoMesa.ESQUERDA,
                mao,
                mesa,
                null
        );

        int comOvo = estrategia.avaliarJogada(
                peca,
                LadoMesa.ESQUERDA,
                mao,
                mesa,
                revelada
        );

        assertEquals(8, comOvo - semOvo);
    }

    @Test
    void deveSimularCorretamentePontaEsquerda() {

        Peca peca = new Peca(2, 4);

        List<Peca> mao = List.of(
                peca,
                new Peca(4, 6),
                new Peca(2, 3)
        );

        List<Peca> mesa = List.of(
                new Peca(2, 5)
        );

        int avaliacao = estrategia.avaliarJogada(
                peca,
                LadoMesa.ESQUERDA,
                mao,
                mesa,
                null
        );

        assertEquals(20, avaliacao);
    }

    @Test
    void deveSimularCorretamentePontaDireita() {

        Peca peca = new Peca(4, 5);

        List<Peca> mao = List.of(
                peca,
                new Peca(4, 6),
                new Peca(5, 3)
        );

        List<Peca> mesa = List.of(
                new Peca(2, 5)
        );

        int avaliacao = estrategia.avaliarJogada(
                peca,
                LadoMesa.DIREITA,
                mao,
                mesa,
                null
        );

        assertEquals(29, avaliacao);
    }

    @Test
    void naoDeveModificarMaoOuMesa() {

        Peca peca = new Peca(2, 4);

        List<Peca> mao = new ArrayList<>(
                List.of(
                        peca,
                        new Peca(4, 6),
                        new Peca(1, 3)
                )
        );

        List<Peca> mesa = new ArrayList<>(
                List.of(new Peca(2, 5))
        );

        List<Peca> maoOriginal = List.copyOf(mao);
        List<Peca> mesaOriginal = List.copyOf(mesa);

        estrategia.avaliarJogada(
                peca,
                LadoMesa.ESQUERDA,
                mao,
                mesa,
                new Peca(2, 6)
        );

        assertEquals(maoOriginal, mao);
        assertEquals(mesaOriginal, mesa);

        assertEquals(2, peca.getLadoA());
        assertEquals(4, peca.getLadoB());
    }
}