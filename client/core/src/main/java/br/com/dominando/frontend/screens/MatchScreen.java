package br.com.dominando.frontend.screens;

import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.actions.SequenceAction;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.actions.TemporalAction;

import br.com.dominando.frontend.settings.GameSettings;
import br.com.dominando.frontend.ui.OpeningDialogs;
import br.com.dominando.frontend.match.LocalDominoRound;
import br.com.dominando.frontend.match.LocalDominoRound.Placement;
import br.com.dominando.frontend.match.LocalDominoRound.Player;
import br.com.dominando.frontend.match.LocalDominoRound.Side;
import br.com.dominando.frontend.match.LocalDominoRound.Stone;
import br.com.dominando.frontend.ui.DominoAssets;
import br.com.dominando.frontend.ui.DominoTile;
import br.com.dominando.frontend.ui.CavaView;
import br.com.dominando.frontend.ui.ScoreView;
import br.com.dominando.frontend.ui.PlayerInfoView;
import br.com.dominando.frontend.ui.RoundResultView;
import br.com.dominando.frontend.ui.RoundResultView.MatchEndReason;
import br.com.dominando.frontend.ui.IntervalView;
import br.com.dominando.frontend.ui.SnackActionView;
import br.com.dominando.frontend.ui.IntervalView.Snack;
import br.com.dominando.frontend.audio.GameAudio;
import br.com.dominando.frontend.ui.OnlineHandsView;
import br.com.dominando.frontend.ui.TableImpact;
import br.com.dominando.frontend.match.TutorialScenarios;
import br.com.dominando.frontend.match.TutorialScenarios.Lesson;
import br.com.dominando.frontend.ui.TutorialOverlay;
import br.com.dominando.frontend.ui.GameViewport;
import br.com.dominando.frontend.ui.OpeningButtons;
import br.com.dominando.frontend.ui.TorresmoDecisionView;
import br.com.dominando.frontend.ui.FinalSlamView;

import br.com.dominando.grpc.EstadoJogoResponse;
import br.com.dominando.grpc.JogadorMensagem;
import br.com.dominando.grpc.PecaMensagem;
import br.com.dominando.grpc.LadoJogada;
import br.com.dominando.grpc.FasePartidaMensagem;
import br.com.dominando.grpc.TipoPetiscoMensagem;
import br.com.dominando.grpc.UtilizarPetiscoResponse;
import br.com.dominando.grpc.MotivoEncerramentoMensagem;

import java.util.function.BiConsumer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class MatchScreen extends ScreenAdapter {
    private static final float WIDTH = 1920f;
    private static final float HEIGHT = 1080f;
    private static final float ENTRANCE_DURATION = 4.4f;
    private static final float BAR_AMBIENCE_DUCK_START = ENTRANCE_DURATION - 0.50f;
    private static final float BAR_AMBIENCE_TAIL_DURATION = 1.20f;
    private static final float BAR_AMBIENCE_END = ENTRANCE_DURATION + BAR_AMBIENCE_TAIL_DURATION;
    private static final float BAR_AMBIENCE_SHUFFLE_LEVEL = 0.25f;
    private static final float SHUFFLE_DURATION = 2.8f;
    private static final float SHUFFLE_END = ENTRANCE_DURATION + SHUFFLE_DURATION;
    private static final float DEAL_SLIDE = 0.45f;
    private static final float DEAL_INTERVAL = 0.06f;
    private static final float DEAL_DURATION = 6 * DEAL_INTERVAL + DEAL_SLIDE;
    private static final float PREPARATION_END = SHUFFLE_END + DEAL_DURATION + 0.35f;
    private static final float STONE_WIDTH = 60f;
    private static final float STONE_HEIGHT = 111.82f;
    private static final int CAPS_TO_WIN = 5;
    private final Stage stage;
    private final Texture backgroundTexture;
    private Image background;
    private float entranceTime;

    private final Texture seatedTexture;
    private final Image seatedBackground;

    private final Texture floorTexture;
    private final Texture tableTexture;
    private final Image floorBackground;
    private final Image tableImage;

    private final DominoAssets dominoAssets;
    private final Group tilesLayer;
    private final Group hudLayer;
    private final Group gameHud = new Group();
    private final Group shuffleLayer = new Group();

    private final CavaView cavaView;

    private final ScoreView playerScoreView;
    private final ScoreView opponentScoreView;

    private final PlayerInfoView playerInfoView;
    private final PlayerInfoView opponentInfoView;

    private final DominoTile leftEndPreview;
    private final DominoTile rightEndPreview;
    private final RoundResultView roundResultView;
    private final IntervalView intervalView;
    private final Texture intervalFadeTexture;
    private final Image intervalFade;
    private Runnable afterInterval;
    private int humanCoins;
    private final Set<IntervalView.Snack> boughtSnacks = EnumSet.noneOf(IntervalView.Snack.class);
    private final BitmapFont controlsFont;
    private final Random random = new Random();
    private final Map<Stone, DominoTile> handActors = new IdentityHashMap<>();
    private final Map<Placement, DominoTile> chainActors = new IdentityHashMap<>();
    private LocalDominoRound round;
    private Player roundOpeningPreference;
    private Stone selectedStone;
    private final List<ChainMove> chainMoves = new ArrayList<>();
    private int chainSizePercent = 100;
    private boolean leavingResult;
    private boolean entranceFinished;
    private boolean movingStone;
    private boolean roundScored;
    private int humanCaps;
    private int opponentCaps;

    private final OpeningDialogs matchSettings;
    private final OpeningButtons matchButtons;
    private final CavaView dealCavaView;
    private final PassButton passButton;

    private boolean closedRoundPreview;

    private final Group redistributionMessage;
    private boolean redistributingTie;

    private final SnackActionView snackActionView;
    private Snack nextRoundSnack;
    private Snack roundSnack;
    private boolean snackUsed;
    private boolean choosingCoxinha;
    private boolean torresmoArmed;
    private Player snackTurn;
    private boolean humanDrewThisTurn;
    private Stone revealedStone;
    private float revealRemaining;
    private static final float BAR_AMBIENCE_VOLUME = 0.45f;

    private final GameSettings gameSettings = new GameSettings();

    private final GameViewport viewport = new GameViewport(WIDTH, HEIGHT);

    private final Music barAmbience;
    private final Sound shuffleSound;
    private final Sound dealSound;
    private final Sound drawSound;
    private final Sound passTapSound;
    private final Sound roundVictorySound;
    private final Sound coinRewardSound;
    private final Sound snackPurchaseSound;
    private final Runnable onUiClick;
    private final ImageButton settingsButton;

    private final boolean online;
    private final String onlinePlayerName;
    private final OnlineHandsView onlineHandsView;


    private final List<PecaMensagem> onlineTable = new ArrayList<>();

    private BiConsumer<Integer, LadoJogada> onJogarPecaOnline;
    private EstadoJogoResponse onlineBeforePlay;
    private boolean onlinePlayAnswered;
    private String onlineActionMessage;
    private EstadoJogoResponse onlineState;
    private String onlineConnectionMessage;
    private Runnable onComprarPecaOnline;
    private boolean onlineBoughtThisTurn;
    private Runnable onPassarVezOnline;
    private boolean onlineShowingResult;
    private boolean onlineFinalShown;
    private long onlineShopDeadlineNanos;
    private Consumer<Snack> onComprarPetiscoOnline;
    private int onlinePendingPurchaseRound = -1;
    private Runnable onUsarOvoOnline;
    private int onlinePendingEggRound = -1;
    private int onlineUsedEggRound = -1;
    private int onlineUncertainEggRound = -1;

    private DominoTile onlineRevealedTile;
    private long onlineRevealDeadlineNanos;
    private float onlineRevealDuration;

    private IntConsumer onUsarCoxinhaOnline;
    private boolean onlineChoosingCoxinha;
    private int onlinePendingCoxinhaRound = -1;
    private int onlineUsedCoxinhaRound = -1;
    private int onlineCoxinhaIndex = -1;

    private List<PecaMensagem> onlineCoxinhaHandBefore;
    private final Rectangle onlineCoxinhaOrigin = new Rectangle();
    private int onlineUncertainCoxinhaRound = -1;
    private EstadoJogoResponse onlineCoxinhaStateAtError;

    private Runnable onUsarTorresmoOnline;
    private Runnable onConfirmarPreparacaoOnline;

    private int onlinePendingTorresmoRound = -1;
    private int onlinePendingPreparationRound = -1;
    private int onlineUsedTorresmoRound = -1;

    private List<PecaMensagem> onlineTorresmoHandBefore;
    private long onlinePreparationDeadlineNanos;
    private Group onlineTorresmoAnimation;

    private final TableImpact tableImpact;
    private boolean suppressImpactAfterReconnect;

    private final boolean tutorialMode;
    private boolean tutorialStarted;
    private boolean tutorialAwaitingNext;
    private boolean tutorialTransitionPending;

    private TutorialOverlay tutorialOverlay;
    private Lesson tutorialLesson = Lesson.OPENING;

    private String tutorialHintKey;
    private int tutorialInitialStock;
    private int tutorialInitialChain;
    private Runnable tutorialExitAction;
    private Actor tutorialHandFocus;
    private boolean tutorialOpponentScheduled;
    private int tutorialShopStep = -1;

    private List<PecaMensagem> onlineLastMoveBoard;
    private int onlineLastMoveRound = -1;
    private boolean animatingLastOnlineStone;
    private Runnable afterLastOnlineStone;

    private boolean onlineShowingEndNotice;

    private final TorresmoDecisionView torresmoDecision;
    private int onlineTorresmoDecisionRound = -1;
    private Runnable torresmoPreviewCleanup;

    private final FinalSlamView finalSlam;
    private boolean onlineFinalSlamPending;
    private Runnable finalSlamPreviewCleanup;

    public MatchScreen(Runnable onLeaveMatch, Runnable onUiClick) {
        this(onLeaveMatch, onUiClick, null, null);
    }

    private DominoTile encontrarOrigemOnline(PecaMensagem peca) {
        for (int i = 0; ; i++) {
            DominoTile tile = onlineHandsView.getTile(true, i);
            onlineHandsView.setBoardCenterX(OPENING_X);

            if (tile == null) {
                break;
            }

            boolean mesmaOrdem =
                tile.getUpperValue() == peca.getLadoA() && tile.getLowerValue() == peca.getLadoB();

            boolean ordemInvertida =
                tile.getUpperValue() == peca.getLadoB() && tile.getLowerValue() == peca.getLadoA();

            if (mesmaOrdem || ordemInvertida) {
                return tile;
            }
        }

        return onlineHandsView.getTile(false, 0);
    }

    public void setOnComprarPecaOnline(Runnable callback) {
        onComprarPecaOnline = callback;
    }

    private boolean temEncaixeOnline() {
        if (onlineState == null) {
            return false;
        }

        for (PecaMensagem peca : onlineState.getMinhaMaoList()) {
            if (criarPreviaOnline(peca, Side.LEFT) != null || criarPreviaOnline(peca, Side.RIGHT) != null) {
                return true;
            }
        }

        return false;
    }

    public void setOnUsarTorresmoOnline(Runnable callback) {
        onUsarTorresmoOnline = callback;
    }

    public void setOnConfirmarPreparacaoOnline(Runnable callback) {
        onConfirmarPreparacaoOnline = callback;
    }

    private void previewEggDirect() {
        boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (Gdx.app.getType()
            != com.badlogic.gdx.Application.ApplicationType.Desktop
            || !alt
            || !Gdx.input.isKeyJustPressed(Input.Keys.O)
            || online
            || !isTutorialGuided()
            || tutorialStarted
            || !entranceFinished
            || movingStone
            || closedRoundPreview
            || roundResultView.isVisible()
            || intervalView.isVisible()
            || stage.getActors().peek() != hudLayer
            || torresmoDecision.isActive()
            || onlineRevealedTile != null) {
            return;
        }

        stage.cancelTouchFocus();
        Gdx.input.setInputProcessor(null);

        snackActionView.showSnack(Snack.OVO);
        playerInfoView.setSnackVisible(true);
        snackActionView.showUsedEgg();

        layoutSideControls();
        tutorialOverlay.setVisible(false);
        showEggReveal(5, 2);

        hudLayer.addAction(new TemporalAction(5f) {
            @Override
            protected void update(float percent) {
                if (onlineRevealedTile != null) {
                    layoutEggReveal();

                    snackActionView.highlightTile(
                        onlineRevealedTile,
                        1f - percent
                    );
                }
            }

            @Override
            protected void end() {
                limparRevelacaoOvoOnline();
                showRoundSnack();
                layoutSideControls();

                tutorialOverlay.setVisible(true);
                Gdx.input.setInputProcessor(stage);
            }
        });
    }

    private boolean podeDecidirPreparacaoOnline() {
        return online
            && onlineState != null
            && entranceFinished
            && !conexaoOnlineInterrompida()
            && !onlineShowingResult
            && !onlineFinalShown
            && !movingStone
            && !intervalView.isVisible()
            && !onlineState.getCompeticaoEncerrada()
            && onlineState.getFase()
            == FasePartidaMensagem.PREPARACAO_RODADA
            && !onlineState.getEstouPreparado()
            && onlineState.getMeuPetisco()
            == TipoPetiscoMensagem.TORRESMO
            && onlinePendingTorresmoRound == -1
            && onlinePendingPreparationRound == -1
            && stage.getActors().peek() == hudLayer
            && onlineTorresmoAnimation == null
            && tempoPreparacaoOnlineRestante() > 0f;
    }

    private boolean mostrarAvisoEncerramentoOnline(
        EstadoJogoResponse anterior,
        EstadoJogoResponse estado,
        JogadorMensagem local,
        JogadorMensagem adversario
    ) {
        if (anterior == null
            || !entranceFinished
            || suppressImpactAfterReconnect
            || anterior.getFase() != FasePartidaMensagem.EM_ANDAMENTO
            || estado.getMotivoEncerramento()
            == MotivoEncerramentoMensagem.DESCONEXAO) {
            return false;
        }

        String vencedor = vencedorRodadaOnline(anterior, estado);

        if (vencedor == null) {
            return false;
        }

        final boolean venceu = onlinePlayerName.equals(vencedor);

        boolean mesmoFimDeRodada =
            estado.getNumeroRodada() == anterior.getNumeroRodada()
                && (estado.getCompeticaoEncerrada()
                || estado.getFase()
                == FasePartidaMensagem.LOJA_PETISCOS);

        boolean mesaFechada = mesmoFimDeRodada
            && local.getQuantidadePecas() > 0
            && adversario.getQuantidadePecas() > 0;

        // Se a mão final está disponível e alguém zerou,
        // mantém a animação de batida que já temos.
        if (mesmoFimDeRodada && !mesaFechada) {
            return false;
        }

        int moedasAntes = local.getPontosPetiscos();

        for (JogadorMensagem jogador : anterior.getJogadoresList()) {
            if (onlinePlayerName.equals(jogador.getNome())) {
                moedasAntes = jogador.getPontosPetiscos();
                break;
            }
        }

        final int moedas = Math.max(
            0, local.getPontosPetiscos() - moedasAntes
        );

        onlineShowingEndNotice = true;
        onlineShowingResult = true;

        bloquearInteracaoOnline();
        onlineHandsView.setVisible(false);
        cavaView.setVisible(false);

        roundResultView.clearActions();
        roundResultView.showOnlineRoundNotice(mesaFechada, venceu);

        roundResultView.addAction(Actions.sequence(
            Actions.delay(3f),
            Actions.run(() -> {
                if (!onlineShowingEndNotice) {
                    return;
                }

                onlineShowingEndNotice = false;

                if (estado.getCompeticaoEncerrada()) {
                    mostrarFinalOnline(
                        local.getVitorias(),
                        adversario.getVitorias()
                    );
                } else {
                    mostrarRodadaOnline(
                        venceu,
                        local.getVitorias(),
                        adversario.getVitorias(),
                        moedas
                    );
                }
            })
        ));

        return true;
    }

    public void confirmarUsoTorresmoOnline(int rodada, String resultado) {
        if (onlinePendingTorresmoRound != rodada
            || onlineState == null
            || onlineState.getNumeroRodada() != rodada) {
            return;
        }

        if ("PETISCO_UTILIZADO".equals(resultado)) {
            onlineUsedTorresmoRound = rodada;
            aplicarEstadoOnline(onlineState);
            return;
        }

        onlinePendingTorresmoRound = -1;
        onlineTorresmoHandBefore = null;
        onlineActionMessage = "Petisco não utilizado";

        Gdx.app.log("Petisco", resultado);
        aplicarEstadoOnline(onlineState);
    }

    public void confirmarPreparacaoOnline(int rodada, boolean confirmado) {
        if (onlinePendingPreparationRound != rodada
            || onlineState == null
            || onlineState.getNumeroRodada() != rodada) {
            return;
        }

        if (!confirmado) {
            onlinePendingPreparationRound = -1;
            onlineActionMessage = "Preparação não confirmada";
        }

        aplicarEstadoOnline(onlineState);
    }

    public boolean falharPreparacaoOnline(int rodada) {
        if (onlineState == null
            || onlineState.getNumeroRodada() != rodada
            || (
            onlinePendingTorresmoRound != rodada
                && onlinePendingPreparationRound != rodada
        )) {
            return false;
        }

        onlineActionMessage = "Sincronizando preparo...";
        aplicarEstadoOnline(onlineState);
        return true;
    }

    private void atualizarDecisoesPreparacaoOnline() {
        if (onlineState == null) {
            return;
        }

        int rodada = onlineState.getNumeroRodada();
        boolean preparando = onlineState.getFase() == FasePartidaMensagem.PREPARACAO_RODADA;

        if (onlinePendingPreparationRound != -1 && (onlinePendingPreparationRound != rodada || onlineState.getEstouPreparado() || !preparando)) {
            onlinePendingPreparationRound = -1;
            onlineActionMessage = null;
        }

        if (onlinePendingTorresmoRound == -1) {
            return;
        }

        if (onlinePendingTorresmoRound != rodada) {
            onlinePendingTorresmoRound = -1;
            onlineTorresmoHandBefore = null;
            onlineActionMessage = null;
            return;
        }

        boolean trocaRecebida = onlineState.getMeuPetisco() != TipoPetiscoMensagem.TORRESMO
                && onlineState.getEstouPreparado()
                && onlineState.getMinhaMaoCount() > 0
                && (preparando || onlineState.getFase() == FasePartidaMensagem.EM_ANDAMENTO);

        if (trocaRecebida) {
            List<PecaMensagem> anteriores = onlineTorresmoHandBefore;

            onlinePendingTorresmoRound = -1;
            onlineTorresmoHandBefore = null;
            onlineUsedTorresmoRound = rodada;
            onlineActionMessage = null;

            if (entranceFinished && anteriores != null) {
                animarMaoTorresmoOnline(anteriores);
            }

            return;
        }

        if (!preparando) {
            onlinePendingTorresmoRound = -1;
            onlineTorresmoHandBefore = null;
            onlineActionMessage = null;
        }
    }

    private void usarTorresmoOnline() {
        if (!podeDecidirPreparacaoOnline() || !onlineState.getPossoUtilizarPetisco() || onUsarTorresmoOnline == null) {
            return;
        }

        onUiClick.run();
        onlineHandsView.setSelectedIndex(-1);
        onlineTorresmoHandBefore = new ArrayList<>(onlineState.getMinhaMaoList());
        onlinePendingTorresmoRound = onlineState.getNumeroRodada();
        onlineActionMessage = "Trocando mão...";

        aplicarEstadoOnline(onlineState);
        onUsarTorresmoOnline.run();
    }

    private boolean podeComprarOnline() {
        return canSelectOnline()
            && !onlineChoosingCoxinha
            && !onlineBoughtThisTurn
            && onlineState.getPecasBaralho() > 0
            && !temEncaixeOnline()
            && !onlineShowingResult
            && !onlineFinalShown
            && !torresmoDecision.isActive();
    }

    private void comprarPecaOnline() {
        if (!podeComprarOnline() || onComprarPecaOnline == null) {
            return;
        }

        onlineBeforePlay = onlineState;
        onlinePlayAnswered = false;
        onlineActionMessage = null;

        aplicarEstadoOnline(onlineState);

        onComprarPecaOnline.run();
    }

    private String vencedorRodadaOnline(EstadoJogoResponse anterior, EstadoJogoResponse atual) {
        if (anterior == null) {
            return null;
        }

        String vencedor = null;
        int novasVitorias = 0;

        for (JogadorMensagem jogador : atual.getJogadoresList()) {
            for (JogadorMensagem antigo : anterior.getJogadoresList()) {
                if (jogador.getNome().equals(antigo.getNome())) {
                    int diferenca =
                        jogador.getVitorias() - antigo.getVitorias();

                    if (diferenca < 0) {
                        return null;
                    }

                    if (diferenca > 0) {
                        novasVitorias += diferenca;
                        vencedor = jogador.getNome();
                    }

                    break;
                }
            }
        }

        return novasVitorias == 1 ? vencedor : null;
    }

    private boolean registrarCompraOnline(EstadoJogoResponse anterior, EstadoJogoResponse atual) {
        boolean minhaVez = onlinePlayerName.equals(atual.getJogadorDaVez());
        boolean mudouTurno = anterior == null || !anterior.getJogadorDaVez().equals(atual.getJogadorDaVez());

        boolean reiniciouMesa = anterior != null
            && anterior.getPecasMesaCount() > 0
            && atual.getPecasMesaCount() == 0;

        if (!minhaVez || mudouTurno || reiniciouMesa) {
            onlineBoughtThisTurn = false;
        }

        boolean compraRecebida = anterior != null
                && !mudouTurno
                && !reiniciouMesa
                && atual.getPecasBaralho() == anterior.getPecasBaralho() - 1
                && atual.getPecasMesaList().equals(anterior.getPecasMesaList());

        if (compraRecebida && minhaVez) {
            onlineBoughtThisTurn = true;
        }

        return compraRecebida;
    }

    public void setOnPassarVezOnline(Runnable callback) {
        onPassarVezOnline = callback;
    }

    private void bloquearInteracaoOnline() {
        stage.cancelTouchFocus();

        gameHud.setTouchable(Touchable.disabled);
        onlineHandsView.setSelectionEnabled(false);

        cavaView.setTouchable(Touchable.disabled);
        passButton.setAvailable(false);

        leftEndPreview.setVisible(false);
        rightEndPreview.setVisible(false);

        playerInfoView.setActiveTurn(false);
        opponentInfoView.setActiveTurn(false);
    }

    public void setOnComprarPetiscoOnline(Consumer<Snack> callback) {
        onComprarPetiscoOnline = callback;
    }

    private float tempoLojaOnlineRestante() {
        if (onlineState == null
            || onlineState.getFase() != FasePartidaMensagem.LOJA_PETISCOS) {
            return 0f;
        }

        if (onlineState.getPartidaPausada()) {
            return onlineState.getTempoLojaRestanteSegundos();
        }

        return Math.max(
            0f,
            (onlineShopDeadlineNanos - System.nanoTime())
                / 1_000_000_000f
        );
    }

    private void solicitarCompraPetiscoOnline(Snack snack) {
        if (onlineState == null
            || onlineState.getFase() != FasePartidaMensagem.LOJA_PETISCOS
            || onlineState.getJaCompreiNestaLoja()
            || onlinePendingPurchaseRound != -1
            || conexaoOnlineInterrompida()
            || tempoLojaOnlineRestante() <= 0f
            || onComprarPetiscoOnline == null) {

            intervalView.refuseOnlinePurchase();
            return;
        }

        onlinePendingPurchaseRound = onlineState.getNumeroRodada();
        onComprarPetiscoOnline.accept(snack);
    }

    public void confirmarCompraPetiscoOnline(int rodada, String resultado) {
        if (onlineState == null
            || onlinePendingPurchaseRound != rodada
            || onlineState.getNumeroRodada() != rodada
            || onlineState.getFase() != FasePartidaMensagem.LOJA_PETISCOS) {
            return;
        }

        onlinePendingPurchaseRound = -1;

        if ("COMPRA_REALIZADA".equals(resultado)) {
            intervalView.confirmOnlinePurchase();
            playSnackPurchaseSound();
        } else {
            intervalView.refuseOnlinePurchase();
            Gdx.app.log("Loja", "Pedido recusado: " + resultado);
        }
    }

    private void atualizarLojaOnline() {
        if (onlineState == null
            || intervalFade.getParent() != null) {
            return;
        }

        if (lojaOnlineAtiva()) {
            if (onlineShowingResult || onlineFinalShown) {
                return;
            }

            if (!intervalView.isVisible()) {
                bloquearInteracaoOnline();

                fadeInterval(() -> {
                    if (!lojaOnlineAtiva()
                        || onlineShowingResult
                        || onlineFinalShown) {
                        return;
                    }

                    intervalView.openOnline(
                        humanCoins,
                        tempoLojaOnlineRestante(),
                        onlineState.getJaCompreiNestaLoja(),
                        this::solicitarCompraPetiscoOnline
                    );

                    intervalView.setOnlineOffers(
                        onlineState.getPetiscosLojaList()
                    );

                    intervalView.setReconnecting(false);

                    intervalView.toFront();
                });

                return;
            }

            intervalView.setOnlineOffers(
                onlineState.getPetiscosLojaList()
            );

            intervalView.updateOnline(
                humanCoins,
                tempoLojaOnlineRestante(),
                onlineState.getJaCompreiNestaLoja()
            );

            if (onlineState.getJaCompreiNestaLoja()
                && onlinePendingPurchaseRound
                == onlineState.getNumeroRodada()) {
                confirmarCompraPetiscoOnline(
                    onlineState.getNumeroRodada(),
                    "COMPRA_REALIZADA"
                );
            }

            intervalView.setReconnecting(false);

            return;
        }

        if (!intervalView.isVisible()) {
            return;
        }

        fadeInterval(() -> {
            if (onlineState == null || lojaOnlineAtiva()) {
                return;
            }

            intervalView.closeOnline();
            onlinePendingPurchaseRound = -1;
            gameHud.setTouchable(Touchable.childrenOnly);

            boolean distribuir =
                !onlineShowingResult
                    && !onlineFinalShown
                    && !onlineState.getCompeticaoEncerrada()
                    && onlineState.getPecasMesaCount() == 0
                    && onlineState.getMinhaMaoCount() == 7
                    && onlineState.getPecasBaralho() == 14;

            for (JogadorMensagem jogador
                : onlineState.getJogadoresList()) {
                distribuir = distribuir
                    && jogador.getQuantidadePecas() == 7;
            }

            if (distribuir) {
                entranceFinished = false;
                entranceTime = ENTRANCE_DURATION;

                aplicarEstadoOnline(onlineState);
                updateEntrance();
                playShuffleSound();
            }
        });
    }

    private boolean lojaOnlineAtiva() {
        return onlineState != null
            && !onlineState.getCompeticaoEncerrada()
            && onlineState.getFase()
            == FasePartidaMensagem.LOJA_PETISCOS;
    }

    private void mostrarRodadaOnline(boolean venceu, int minhasTampinhas, int tampinhasAdversario, int moedasRecebidas) {
        onlineShowingResult = true;
        bloquearInteracaoOnline();

        onlineHandsView.setVisible(false);
        cavaView.setVisible(false);
        playerInfoView.setTurnPrompt("Rodada encerrada");

        roundResultView.clearActions();
        roundResultView.showWinningPlay(venceu);

        roundResultView.addAction(Actions.sequence(
            Actions.delay(1.2f),
            Actions.run(() -> {
                playerScoreView.setDisplayedScore(minhasTampinhas);
                opponentScoreView.setDisplayedScore(
                    tampinhasAdversario
                );

                roundResultView.showWinningCap(venceu);

                if (venceu) {
                    playRoundVictorySound();
                }
            }),
            Actions.delay(2f),
            Actions.run(() -> {
                if (venceu && moedasRecebidas > 0) {
                    showCoinReward(moedasRecebidas);
                }
            }),
            Actions.delay(2f),
            Actions.fadeOut(0.25f, Interpolation.smooth),
            Actions.run(this::terminarResultadoOnline)
        ));
    }

    private void terminarResultadoOnline() {
        onlineShowingResult = false;

        roundResultView.setVisible(false);
        roundResultView.getColor().a = 1f;

        tilesLayer.clearActions();
        limparMesaOnline();
        onlineTable.clear();

        movingStone = false;
        onlineBoughtThisTurn = false;

        onlineHandsView.setVisible(true);
        gameHud.setTouchable(Touchable.childrenOnly);

        boolean distribuir =
            onlineState.getPecasMesaCount() == 0
                && onlineState.getMinhaMaoCount() == 7
                && onlineState.getPecasBaralho() == 14;

        for (JogadorMensagem jogador : onlineState.getJogadoresList()) {
            distribuir =
                distribuir && jogador.getQuantidadePecas() == 7;
        }

        entranceFinished = false;

        if (distribuir) {
            entranceTime = ENTRANCE_DURATION;
        }

        aplicarEstadoOnline(onlineState);

        if (distribuir) {
            updateEntrance();
            playShuffleSound();
        } else {
            // Se a rodada já avançou, exibe seu estado mais recente.
            entranceFinished = true;
            aplicarEstadoOnline(onlineState);
        }
    }

    private void mostrarFinalOnline(int minhasTampinhas, int tampinhasAdversario) {
        boolean disconnected = onlineState.getMotivoEncerramento() == MotivoEncerramentoMensagem.DESCONEXAO;

        if (finalSlam.isActive()) {
            if (!disconnected) {
                return;
            }

            finalSlam.cancel();
        }

        if (onlineFinalSlamPending && !disconnected) {
            onlineFinalSlamPending = false;

            playFinalSlam(() -> mostrarFinalOnline(
                minhasTampinhas,
                tampinhasAdversario
            ));

            return;
        }

        onlineFinalSlamPending = false;
        onlineShowingResult = false;
        onlineFinalShown = true;

        entranceFinished = true;
        entranceTime = PREPARATION_END;

        matchSettings.close();

        intervalFade.clearActions();
        intervalFade.remove();
        intervalView.closeOnline();
        afterInterval = null;

        limparAnimacaoTorresmoOnline();
        movingStone = false;

        tableImpact.stop();
        GameAudio.stop(barAmbience);
        shuffleSound.stop();
        dealSound.stop();
        roundVictorySound.stop();
        coinRewardSound.stop();

        bloquearInteracaoOnline();
        onlineHandsView.setVisible(false);

        playerScoreView.setDisplayedScore(minhasTampinhas);
        opponentScoreView.setDisplayedScore(tampinhasAdversario);

        roundResultView.clearActions();
        roundResultView.setVisible(false);

        hudLayer.setVisible(true);
        hudLayer.toFront();
        roundResultView.toFront();

        if (onlineState.getMotivoEncerramento() == MotivoEncerramentoMensagem.DESCONEXAO) {
            roundResultView.showOnlineDisconnection(minhasTampinhas, tampinhasAdversario);
        } else {
            if (onlinePlayerName.equals(onlineState.getCampeao())) {
                tableImpact.victoryPulse();
            }

            roundResultView.showOnlineMatchWinner(onlinePlayerName.equals(onlineState.getCampeao()), minhasTampinhas, tampinhasAdversario);
        }
    }

    private boolean podePassarOnline() {
        return canSelectOnline()
            && !onlineChoosingCoxinha
            && !temEncaixeOnline()
            && (onlineBoughtThisTurn || onlineState.getPecasBaralho() == 0);
    }

    private void registrarBatidaOnline() {
        if (!podePassarOnline() || onPassarVezOnline == null || !passButton.isVisible() || passButton.taps >= 2) {
            return;
        }

        passButton.showTaps(passButton.taps + 1);
        playPassTap();

        if (passButton.taps == 2) {
            passButton.setTouchable(Touchable.disabled);

            passButton.addAction(Actions.sequence(
                Actions.delay(0.22f),
                Actions.run(this::enviarPasseOnline)
            ));
        }
    }

    private void enviarPasseOnline() {
        if (!podePassarOnline() || onPassarVezOnline == null) {
            passButton.setAvailable(false);
            aplicarEstadoOnline(onlineState);
            return;
        }

        onlineBeforePlay = onlineState;
        onlinePlayAnswered = false;
        onlineActionMessage = null;

        aplicarEstadoOnline(onlineState);

        onPassarVezOnline.run();
    }

    public MatchScreen(
        Runnable onLeaveMatch,
        Runnable onUiClick,
        String playerName,
        EstadoJogoResponse initialState
    ) {
        this(
            onLeaveMatch,
            onUiClick,
            playerName,
            initialState,
            false
        );
    }

    public MatchScreen(Runnable onLeaveMatch, Runnable onUiClick, String playerName, EstadoJogoResponse initialState, boolean tutorialMode) {
        this.tutorialMode = tutorialMode && initialState == null;

        if (this.tutorialMode) {
            entranceTime = PREPARATION_END;
            entranceFinished = true;
        }

        this.onUiClick = onUiClick;
        online = initialState != null;
        onlinePlayerName = playerName == null ? "" : playerName.trim();

        barAmbience = GameAudio.newMusic(Gdx.files.internal("audio/ambiente-bar.ogg"));
        shuffleSound = GameAudio.newSound(Gdx.files.internal("audio/embaralhar-domino.wav"));
        dealSound = GameAudio.newSound(Gdx.files.internal("audio/distribuir-domino.mp3"));
        drawSound = GameAudio.newSound(Gdx.files.internal("audio/cavar-domino.mp3"));
        passTapSound = GameAudio.newSound(Gdx.files.internal("audio/batida-mesa.mp3"));
        roundVictorySound = GameAudio.newSound(Gdx.files.internal("audio/vitoria-rodada-mesa.wav"));
        coinRewardSound = GameAudio.newSound(Gdx.files.internal("audio/moedas-recompensa.wav"));
        snackPurchaseSound = GameAudio.newSound(Gdx.files.internal("audio/compra-petisco.wav"));
        tableImpact = new TableImpact();

        backgroundTexture = new Texture(Gdx.files.internal("ui/match/cenario-chegada.png"));
        backgroundTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        stage = new Stage(viewport);

        background = new Image(backgroundTexture);
        background.setScaling(Scaling.fill);
        background.setBounds(0f, 0f, WIDTH, HEIGHT);
        background.setTouchable(Touchable.disabled);
        stage.addActor(background);

        seatedTexture = new Texture(Gdx.files.internal("ui/match/cenario-sentado.png"));
        seatedTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        seatedBackground = new Image(seatedTexture);
        seatedBackground.setScaling(Scaling.fill);
        seatedBackground.setBounds(0f, 0f, WIDTH, HEIGHT);
        seatedBackground.setTouchable(Touchable.disabled);
        seatedBackground.getColor().a = 0f;

        floorTexture = new Texture(Gdx.files.internal("ui/match/chao-vista-superior.png"));
        floorTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        tableTexture = new Texture(Gdx.files.internal("ui/match/mesa-vista-superior.png"));
        tableTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        floorBackground = new Image(floorTexture);
        floorBackground.setScaling(Scaling.fill);
        floorBackground.setBounds(0f, 0f, WIDTH, HEIGHT);
        floorBackground.setTouchable(Touchable.disabled);
        floorBackground.setVisible(false);
        stage.addActor(floorBackground);

        tableImage = new Image(tableTexture);
        tableImage.setBounds(404f, HEIGHT - 25f - 1053f, 1140f, 1053f);
        tableImage.setTouchable(Touchable.disabled);
        tableImage.setVisible(false);

        stage.addActor(tableImage);
        stage.addActor(seatedBackground);

        dominoAssets = new DominoAssets();

        shuffleLayer.setTouchable(Touchable.disabled);
        shuffleLayer.setVisible(false);
        createShuffleTiles();
        stage.addActor(shuffleLayer);

        tilesLayer = new Group();
        tilesLayer.setSize(WIDTH,HEIGHT);
        tilesLayer.setTouchable(Touchable.childrenOnly);
        tilesLayer.setVisible(false);

        stage.addActor(tilesLayer);

        leftEndPreview = createEndPreview(Side.LEFT);
        rightEndPreview = createEndPreview(Side.RIGHT);

        tilesLayer.addActor(leftEndPreview);
        tilesLayer.addActor(rightEndPreview);

        cavaView = new CavaView(dominoAssets, 14);
        cavaView.setScale(CAVA_SCALE);
        cavaView.setPosition(CAVA_X, CAVA_Y);

        tilesLayer.addActor(cavaView);

        dealCavaView = new CavaView(dominoAssets, 14);
        dealCavaView.setScale(CAVA_SCALE);
        dealCavaView.setPosition(CAVA_X, CAVA_Y);
        dealCavaView.setTouchable(Touchable.disabled);
        dealCavaView.setVisible(false);
        stage.addActor(dealCavaView);

        playerScoreView = new ScoreView(false, 0);
        opponentScoreView = new ScoreView(true, 0);

        playerScoreView.setBounds(1320f, 65f, 176f, 144f);
        playerScoreView.setOrigin(88f, 72f);
        playerScoreView.setRotation(42.76f);

        opponentScoreView.setBounds(470f, 880f, 176f, 144f);
        opponentScoreView.setOrigin(88f, 72f);
        opponentScoreView.setRotation(-133.16f);

        tilesLayer.addActor(playerScoreView);
        tilesLayer.addActor(opponentScoreView);

        hudLayer = new Group();
        hudLayer.setSize(WIDTH, HEIGHT);
        hudLayer.setTouchable(Touchable.childrenOnly);
        hudLayer.setVisible(false);

        stage.addActor(hudLayer);

        gameHud.setSize(WIDTH, HEIGHT);
        gameHud.setTouchable(Touchable.childrenOnly);

        hudLayer.addActor(gameHud);

        opponentInfoView = new PlayerInfoView(false, "Adversário", 7);
        opponentInfoView.setPosition(48f, HEIGHT - 48f - opponentInfoView.getHeight());

        gameHud.addActor(opponentInfoView);

        playerInfoView = new PlayerInfoView(true, "Você", 7);
        playerInfoView.setPosition(WIDTH - 48f - playerInfoView.getWidth(), 48f);

        gameHud.addActor(playerInfoView);

        snackActionView = new SnackActionView(this::useSnack);
        gameHud.addActor(snackActionView);

        matchSettings = new OpeningDialogs(gameSettings, () -> {}, onLeaveMatch);
        matchButtons = new OpeningButtons();
        settingsButton = matchButtons.createSettingsButton(() -> matchSettings.open(stage));
        gameHud.addActor(settingsButton);

        controlsFont = createControlsFont();

        passButton = new PassButton(controlsFont);
        passButton.setPosition(134f, 48f);
        passButton.setAvailable(false);
        passButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                registerPassTap();
            }
        });

        gameHud.addActor(passButton);

        roundResultView = new RoundResultView(
            () -> closeFinalResult(() -> Gdx.app.postRunnable(onLeaveMatch)),
            this::startRematchWaiting,
            onUiClick
        );
        hudLayer.addActor(roundResultView);

        torresmoDecision = new TorresmoDecisionView(
            dominoAssets,
            () -> GameAudio.play(dealSound, 0.45f)
        );

        hudLayer.addActor(torresmoDecision);
        torresmoDecision.resize(viewport);

        finalSlam = new FinalSlamView(dominoAssets);
        hudLayer.addActor(finalSlam);
        intervalView = new IntervalView(onUiClick);
        hudLayer.addActor(intervalView);

        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        try {
            pixel.setColor(Color.BLACK);
            pixel.fill();
            intervalFadeTexture = new Texture(pixel);
        } finally {
            pixel.dispose();
        }

        intervalFade = new Image(intervalFadeTexture);
        intervalFade.setSize(WIDTH, HEIGHT);
        intervalFade.setTouchable(Touchable.enabled);

        redistributionMessage = roundResultView.createRedistributionMessage();
        stage.getRoot().addActorBefore(hudLayer, redistributionMessage);

        cavaView.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (online) {
                    comprarPecaOnline();
                    return;
                }

                if (canAct() && !choosingCoxinha) {
                    drawForCurrentPlayer();
                }
            }
        });

        if (online) {
            onlineHandsView = new OnlineHandsView(dominoAssets, WIDTH, HEIGHT, HUMAN_HAND_Y, OPPONENT_HAND_Y);
            tilesLayer.addActor(onlineHandsView);
            onlineHandsView.setOnSelect(this::selecionarPecaOnline);
            snackActionView.setVisible(false);
            aplicarEstadoOnline(initialState);
        } else {
            onlineHandsView = null;
            startRound(null);
        }

        if (this.tutorialMode) {
            setupTutorial(onLeaveMatch);
        }
    }

    private void playFinalSlam(Runnable finished) {
        stage.cancelTouchFocus();
        movingStone = true;

        finalSlam.play(new ArrayList<>(chainActors.values()), tableImpact::finalHit, () -> {
                movingStone = false;

                for (DominoTile tile : chainActors.values()) {
                    tile.setVisible(false);
                }

                finished.run();
            }
        );
    }

    private List<DominoTile> minhaMaoVisualOnline() {
        List<DominoTile> hand = new ArrayList<>();

        for (int i = 0; i < onlineState.getMinhaMaoCount(); i++) {
            DominoTile tile = onlineHandsView.getTile(true, i);

            if (tile != null) {
                hand.add(tile);
            }
        }

        return hand;
    }

    private Rectangle origemCavaTorresmo() {
        return new Rectangle(
            CAVA_X + 70f * CAVA_SCALE,
            CAVA_Y + 30f * CAVA_SCALE,
            44f,
            82f
        );
    }

    private void terminarDecisaoTorresmo() {
        if (onlineState == null) {
            return;
        }

        for (DominoTile tile : minhaMaoVisualOnline()) {
            tile.setVisible(true);
        }

        aplicarEstadoOnline(onlineState);
    }

    private boolean manterMaoTorresmoOnline() {
        if (!podeDecidirPreparacaoOnline()
            || onConfirmarPreparacaoOnline == null) {
            return false;
        }

        onUiClick.run();

        onlinePendingPreparationRound =
            onlineState.getNumeroRodada();

        onlineActionMessage = "Mantendo mão...";

        aplicarEstadoOnline(onlineState);
        onConfirmarPreparacaoOnline.run();

        return true;
    }

    private void atualizarTelaTorresmoOnline() {
        if (!online || onlineState == null) {
            return;
        }

        boolean preparando =
            onlineState.getFase()
                == FasePartidaMensagem.PREPARACAO_RODADA;

        boolean possui =
            onlineState.getMeuPetisco()
                == TipoPetiscoMensagem.TORRESMO;

        int rodada = onlineState.getNumeroRodada();

        if (torresmoDecision.isActive()) {
            if (onlineTorresmoDecisionRound != rodada
                || onlineState.getCompeticaoEncerrada()
                || onlineShowingResult
                || onlineFinalShown
                || intervalView.isVisible()) {

                torresmoDecision.cancel();

                for (DominoTile tile : minhaMaoVisualOnline()) {
                    tile.setVisible(true);
                }

                return;
            }

            boolean pausada = conexaoOnlineInterrompida();
            torresmoDecision.setSuspended(pausada);

            if (pausada) {
                return;
            }

            torresmoDecision.setRemaining(
                tempoPreparacaoOnlineRestante()
            );

            torresmoDecision.setAllowed(
                onlineState.getPossoUtilizarPetisco()
                    && onUsarTorresmoOnline != null,
                onConfirmarPreparacaoOnline != null
            );

            if (!torresmoDecision.isLeaving()) {
                if (onlineState.getEstouPreparado()
                    || !preparando) {

                    if (!possui
                        && torresmoDecision.getChoice()
                        == TorresmoDecisionView.Choice.EXCHANGE) {

                        torresmoDecision.exchange(
                            minhaMaoVisualOnline(),
                            this::terminarDecisaoTorresmo
                        );
                    } else {
                        torresmoDecision.keep(
                            minhaMaoVisualOnline(),
                            this::terminarDecisaoTorresmo
                        );
                    }
                } else if (torresmoDecision.isWaiting()
                    && onlinePendingTorresmoRound == -1
                    && onlinePendingPreparationRound == -1) {

                    torresmoDecision.retry();
                }
            }

            for (DominoTile tile : minhaMaoVisualOnline()) {
                tile.setVisible(false);
            }

            onlineHandsView.setSelectionEnabled(false);
            return;
        }

        if (!entranceFinished
            || conexaoOnlineInterrompida()
            || !preparando
            || !possui
            || onlineState.getEstouPreparado()
            || onlineShowingResult
            || onlineFinalShown
            || intervalView.isVisible()
            || onlineTorresmoAnimation != null
            || onlineTorresmoDecisionRound == rodada
            || tempoPreparacaoOnlineRestante() <= 0f
            || stage.getActors().peek() != hudLayer) {
            return;
        }

        onlineTorresmoDecisionRound = rodada;
        onlineHandsView.setSelectionEnabled(false);

        torresmoDecision.toFront();

        torresmoDecision.open(
            minhaMaoVisualOnline(),
            origemCavaTorresmo(),
            tempoPreparacaoOnlineRestante(),
            () -> {
                if (!podeDecidirPreparacaoOnline()
                    || !onlineState.getPossoUtilizarPetisco()
                    || onUsarTorresmoOnline == null) {
                    return false;
                }

                usarTorresmoOnline();
                return true;
            },
            this::manterMaoTorresmoOnline,
            false
        );
    }

    private void previewTorresmoDirect() {
        boolean alt =
            Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (Gdx.app.getType()
            != com.badlogic.gdx.Application.ApplicationType.Desktop
            || !alt
            || !Gdx.input.isKeyJustPressed(Input.Keys.T)
            || online
            || !isTutorialGuided()
            || tutorialStarted
            || !entranceFinished
            || movingStone
            || closedRoundPreview
            || roundResultView.isVisible()
            || intervalView.isVisible()
            || onlineRevealedTile != null
            || torresmoDecision.isActive()
            || stage.getActors().peek() != hudLayer) {
            return;
        }

        final List<DominoTile> originals = new ArrayList<>();

        for (Stone stone : round.hand(Player.HUMAN)) {
            DominoTile tile = handActors.get(stone);

            if (tile != null) {
                originals.add(tile);
                tile.setVisible(false);
            }
        }

        final List<DominoTile> demo = new ArrayList<>();

        int[][] values = {
            {3, 1},
            {3, 3},
            {2, 1},
            {4, 2},
            {5, 4},
            {5, 6},
            {5, 0}
        };

        float start = WIDTH / 2f
            - (7f * 98f + 6f * 12f) / 2f;

        for (int i = 0; i < values.length; i++) {
            DominoTile tile = new DominoTile(
                dominoAssets,
                values[i][0],
                values[i][1]
            );

            tile.setTouchable(Touchable.disabled);

            tile.setBounds(
                start + i * 110f,
                HUMAN_HAND_Y - 91.32f,
                98f,
                182.64f
            );

            tilesLayer.addActor(tile);
            demo.add(tile);
        }

        stage.cancelTouchFocus();
        tutorialOverlay.setVisible(false);

        torresmoPreviewCleanup = () -> {
            torresmoPreviewCleanup = null;

            for (DominoTile tile : demo) {
                tile.remove();
            }

            for (DominoTile tile : originals) {
                tile.setVisible(true);
            }

            tutorialOverlay.setVisible(true);
        };

        torresmoDecision.toFront();

        torresmoDecision.open(
            demo,
            origemCavaTorresmo(),
            12f,
            () -> {
                onUiClick.run();

                int[][] next = {
                    {6, 6},
                    {6, 4},
                    {4, 4},
                    {4, 1},
                    {1, 0},
                    {0, 0},
                    {0, 6}
                };

                for (int i = 0; i < next.length; i++) {
                    demo.get(i).setValues(
                        next[i][0],
                        next[i][1]
                    );
                }

                torresmoDecision.exchange(demo, () -> {
                    if (torresmoPreviewCleanup != null) {
                        torresmoPreviewCleanup.run();
                    }
                });

                return true;
            },
            () -> {
                onUiClick.run();

                torresmoDecision.keep(demo, () -> {
                    if (torresmoPreviewCleanup != null) {
                        torresmoPreviewCleanup.run();
                    }
                });

                return true;
            },
            true
        );
    }

    private int stonesRemainingForImpact(EstadoJogoResponse previous, EstadoJogoResponse current) {
        if (previous == null
            || suppressImpactAfterReconnect
            || !isTableAmbienceAllowed()
            || previous.getNumeroRodada() != current.getNumeroRodada()
            || previous.getFase() != FasePartidaMensagem.EM_ANDAMENTO
            || current.getFase() != FasePartidaMensagem.EM_ANDAMENTO
            || current.getPecasMesaCount()
            != previous.getPecasMesaCount() + 1) {
            return -1;
        }

        String mover = previous.getJogadorDaVez();

        if (onlinePlayerName.equals(mover)) {
            return current.getMinhaMaoCount() == previous.getMinhaMaoCount() - 1 ? current.getMinhaMaoCount() : -1;
        }

        int before = -1;
        int after = -1;

        for (JogadorMensagem player : previous.getJogadoresList()) {
            if (mover.equals(player.getNome())) {
                before = player.getQuantidadePecas();
            }
        }

        for (JogadorMensagem player : current.getJogadoresList()) {
            if (mover.equals(player.getNome())) {
                after = player.getQuantidadePecas();
            }
        }

        return before > 0 && after == before - 1 ? after : -1;
    }

    private void atualizarMesaOnline(
        List<PecaMensagem> mesa,
        int stonesRemaining,
        boolean localMove
    ) {
        if (onlineTable.equals(mesa)) {
            return;
        }

        int quantidadeAnterior = onlineTable.size();

        boolean adicionouUma = mesa.size() == quantidadeAnterior + 1;
        Placement novaPeca = null;

        if (adicionouUma && mesa.subList(0, quantidadeAnterior).equals(onlineTable)) {
            novaPeca = adicionarPecaNaMesaOnline(mesa.get(mesa.size() - 1), Side.RIGHT);
        } else if (adicionouUma && mesa.subList(1, mesa.size()).equals(onlineTable)) {
            novaPeca = adicionarPecaNaMesaOnline(mesa.get(0), Side.LEFT);
        } else {
            limparMesaOnline();

            if (!mesa.isEmpty()) {
                int centro = mesa.size() / 2;

                adicionarPecaNaMesaOnline(mesa.get(centro), Side.LEFT);

                for (int i = centro - 1; i >= 0; i--) {
                    adicionarPecaNaMesaOnline(mesa.get(i), Side.LEFT);
                }

                for (int i = centro + 1; i < mesa.size(); i++) {
                    adicionarPecaNaMesaOnline(mesa.get(i), Side.RIGHT);
                }
            }
        }

        int percent = chainSizePercent;
        Map<Placement, Pose> poses = layoutChain(chainMoves, percent);

        while (poses == null && percent > MIN_CHAIN_PERCENT) {
            percent -= CHAIN_SCALE_STEP;
            poses = layoutChain(chainMoves, percent);
        }

        if (poses == null) {
            throw new IllegalStateException ("As peças recebidas não couberam na mesa.");
        }

        chainSizePercent = percent;

        for (DominoTile tile : chainActors.values()) {
            tile.clearActions();
        }

        boolean animar = entranceFinished && novaPeca != null;
        movingStone = animar;

        if (animar) {
            applyChainLayout(poses, novaPeca);
            animarJogadaOnline(
                chainActors.get(novaPeca),
                poses.get(novaPeca),
                stonesRemaining,
                localMove
            );
        } else {
            for (Map.Entry<Placement, DominoTile> entry : chainActors.entrySet()) {
                poses.get(entry.getKey()).applyTo(entry.getValue());
            }
        }

        onlineTable.clear();
        onlineTable.addAll(mesa);

    }

    private void animarJogadaOnline(
        DominoTile tile,
        Pose destino,
        int stonesRemaining,
        boolean localMove
    ) {
        float duration = CHAIN_MOVE_DURATION;
        final int roundNumber = onlineState.getNumeroRodada();

        tile.toFront();
        tile.addAction(Actions.sequence(
            Actions.parallel(
                Actions.moveTo(destino.x, destino.y, duration, Interpolation.smooth),
                Actions.sizeTo(destino.width, destino.height, duration, Interpolation.smooth),
                Actions.rotateTo(destino.rotation, duration, Interpolation.smooth)
            ),
            Actions.run(() -> {
                if (stonesRemaining >= 0
                    && onlineState.getNumeroRodada() == roundNumber
                    && !suppressImpactAfterReconnect
                    && isTableAmbienceAllowed()) {
                    tableImpact.hit(stonesRemaining, localMove);
                }

                movingStone = false;

                if (animatingLastOnlineStone) {
                    finishLastOnlineStone();
                } else {
                    aplicarEstadoOnline(onlineState);
                }
            })
        ));
    }

    private Placement adicionarPecaNaMesaOnline(PecaMensagem peca, Side side) {
        Placement placement = Placement.fromValues(peca.getLadoA(), peca.getLadoB());
        DominoTile tile = new DominoTile(dominoAssets, placement.stone.first, placement.stone.second);

        DominoTile origem = encontrarOrigemOnline(peca);

        if (origem != null) {
            Vector2 posicao = origem.localToAscendantCoordinates(tilesLayer, new Vector2(0f, 0f));

            tile.setBounds(posicao.x, posicao.y, origem.getWidth(), origem.getHeight());
            tile.setRotation(origem.getRotation());
        }

        tile.setTouchable(Touchable.disabled);

        chainMoves.add(new ChainMove(placement, side));
        chainActors.put(placement, tile);
        tilesLayer.addActor(tile);

        return placement;
    }

    private void animarMaoTorresmoOnline(List<PecaMensagem> anteriores) {
        if (torresmoDecision.isActive()) {
            torresmoDecision.exchange(
                minhaMaoVisualOnline(),
                this::terminarDecisaoTorresmo
            );
            return;
        }

        limparAnimacaoTorresmoOnline();

        final Group animacao = new Group();
        animacao.setTouchable(Touchable.disabled);

        onlineTorresmoAnimation = animacao;
        tilesLayer.addActor(animacao);
        onlineHandsView.setSelectionEnabled(false);

        int quantidade = onlineState.getMinhaMaoCount();

        float cavaX = CAVA_X + 70f * CAVA_SCALE;
        float cavaY = CAVA_Y + 30f * CAVA_SCALE;

        float inicioEntrada =
            0.35f + Math.max(0, anteriores.size() - 1) * 0.03f;

        for (int i = 0; i < quantidade; i++) {
            final DominoTile alvo = onlineHandsView.getTile(true, i);

            if (alvo == null) {
                continue;
            }

            Vector2 posicao = alvo.localToAscendantCoordinates(
                tilesLayer,
                new Vector2(0f, 0f)
            );

            float x = posicao.x;
            float y = posicao.y;
            float largura = alvo.getWidth();
            float altura = alvo.getHeight();

            alvo.setVisible(false);

            if (i < anteriores.size()) {
                PecaMensagem antiga = anteriores.get(i);

                DominoTile devolvida = new DominoTile(
                    dominoAssets,
                    antiga.getLadoA(),
                    antiga.getLadoB()
                );

                devolvida.setTouchable(Touchable.disabled);
                devolvida.setBounds(x, y, largura, altura);
                animacao.addActor(devolvida);

                devolvida.addAction(Actions.sequence(
                    Actions.delay(i * 0.03f),
                    Actions.parallel(
                        Actions.moveTo(
                            cavaX, cavaY, 0.35f, Interpolation.smooth
                        ),
                        Actions.sizeTo(
                            44f, 82f, 0.35f, Interpolation.smooth
                        )
                    ),
                    Actions.removeActor()
                ));
            }

            PecaMensagem recebida = onlineState.getMinhaMao(i);

            DominoTile nova = new DominoTile(
                dominoAssets,
                recebida.getLadoA(),
                recebida.getLadoB()
            );

            nova.setTouchable(Touchable.disabled);
            nova.setBounds(cavaX, cavaY, 44f, 82f);
            nova.setVisible(false);
            animacao.addActor(nova);

            nova.addAction(Actions.sequence(
                Actions.delay(inicioEntrada + i * 0.05f),
                Actions.visible(true),
                Actions.run(() -> {
                    GameAudio.play(dealSound, 0.45f);
                }),
                Actions.parallel(
                    Actions.moveTo(
                        x, y, CHAIN_MOVE_DURATION, Interpolation.smooth
                    ),
                    Actions.sizeTo(
                        largura, altura,
                        CHAIN_MOVE_DURATION, Interpolation.smooth
                    )
                ),
                Actions.run(() -> alvo.setVisible(true)),
                Actions.removeActor()
            ));
        }

        float duracao =
            inicioEntrada
                + Math.max(0, quantidade - 1) * 0.05f
                + CHAIN_MOVE_DURATION
                + 0.03f;

        animacao.addAction(Actions.sequence(
            Actions.delay(duracao),
            Actions.run(() -> {
                if (onlineTorresmoAnimation != animacao) {
                    return;
                }

                limparAnimacaoTorresmoOnline();
                aplicarEstadoOnline(onlineState);
            })
        ));
    }

    private void limparAnimacaoTorresmoOnline() {
        if (onlineTorresmoAnimation != null) {
            onlineTorresmoAnimation.clearActions();
            onlineTorresmoAnimation.remove();
            onlineTorresmoAnimation = null;
        }

        if (onlineHandsView == null || onlineState == null) {
            return;
        }

        for (int i = 0; i < onlineState.getMinhaMaoCount(); i++) {
            DominoTile tile = onlineHandsView.getTile(true, i);

            if (tile != null) {
                tile.setVisible(true);
            }
        }
    }

    private void limparMesaOnline() {
        for (DominoTile tile : chainActors.values()) {
            tile.clearActions();
            tile.remove();
        }

        chainActors.clear();
        chainMoves.clear();
        chainSizePercent = 100;
    }

    public void aplicarEstadoOnline(EstadoJogoResponse estado) {
        if (!online || estado == null) {
            return;
        }

        JogadorMensagem local = null;
        JogadorMensagem adversario = null;

        for (JogadorMensagem jogador : estado.getJogadoresList()) {
            if (onlinePlayerName.equals(jogador.getNome())) {
                local = jogador;
            } else {
                adversario = jogador;
            }
        }

        if (local == null || adversario == null) {
            throw new IllegalStateException(
                "Não foi possível identificar os dois jogadores."
            );
        }

        humanCoins = local.getPontosPetiscos();
        EstadoJogoResponse anterior = onlineState;
        onlineState = estado;

        if (estado != anterior) {
            long agora = System.nanoTime();

            if (estado.getFase() == FasePartidaMensagem.LOJA_PETISCOS) {
                onlineShopDeadlineNanos = agora
                    + estado.getTempoLojaRestanteSegundos()
                    * 1_000_000_000L;
            }

            if (estado.getFase()
                == FasePartidaMensagem.PREPARACAO_RODADA) {

                onlinePreparationDeadlineNanos = agora
                    + estado.getTempoPreparacaoRestanteSegundos()
                    * 1_000_000_000L;
            }
        }

        atualizarConfirmacaoOnline();

        if (onlineFinalShown) {
            return;
        }

        if (onlineShowingEndNotice) {
            if (estado.getMotivoEncerramento()
                != MotivoEncerramentoMensagem.DESCONEXAO) {
                return;
            }

            onlineShowingEndNotice = false;
            roundResultView.clearActions();
        }

        if (animatingLastOnlineStone) {
            if (estado.getMotivoEncerramento()
                != MotivoEncerramentoMensagem.DESCONEXAO) {
                return;
            }

            animatingLastOnlineStone = false;
            afterLastOnlineStone = null;
        }

        if (!onlineShowingResult
            && animateLastOnlineStone(anterior, estado, local, adversario)) {
            return;
        }

        if (!onlineShowingResult
            && mostrarAvisoEncerramentoOnline(
            anterior, estado, local, adversario
        )) {
            return;
        }

        if (estado.getCompeticaoEncerrada()) {
            mostrarFinalOnline(local.getVitorias(), adversario.getVitorias());
            return;
        }

        if (onlineShowingResult) {
            return;
        }

        String vencedor = vencedorRodadaOnline(anterior, estado);

        if (vencedor != null) {
            int moedasRecebidas = 0;

            if (anterior != null) {
                for (JogadorMensagem jogador : anterior.getJogadoresList()) {
                    if (onlinePlayerName.equals(jogador.getNome())) {
                        moedasRecebidas = Math.max(0, local.getPontosPetiscos() - jogador.getPontosPetiscos());
                        break;
                    }
                }
            }

            mostrarRodadaOnline(onlinePlayerName.equals(vencedor), local.getVitorias(), adversario.getVitorias(), moedasRecebidas);
            return;
        }

        boolean compraRecebida = registrarCompraOnline(anterior, estado);

        if (entranceFinished && foiPasseAdversarioOnline(anterior, estado)) {
            tilesLayer.addAction(Actions.sequence(
                Actions.run(this::playPassTap),
                Actions.delay(0.18f),
                Actions.run(this::playPassTap)
            ));
        }

        int stonesRemaining = stonesRemainingForImpact(anterior, estado);

        boolean localMove = anterior != null
            && onlinePlayerName.equals(anterior.getJogadorDaVez());

        atualizarMesaOnline(
            estado.getPecasMesaList(),
            stonesRemaining,
            localMove
        );

        if (onlineConnectionMessage == null && estado != anterior) {
            suppressImpactAfterReconnect = false;
        }

        onlineHandsView.setHands(estado.getMinhaMaoList(), adversario.getQuantidadePecas());
        atualizarTrocaCoxinhaOnline();
        atualizarDecisoesPreparacaoOnline();

        if (entranceFinished && compraRecebida) {
            boolean compraLocal = onlinePlayerName.equals(estado.getJogadorDaVez());
            int index = compraLocal ? estado.getMinhaMaoCount() - 1 : adversario.getQuantidadePecas() - 1;
            animarCompraOnline(compraLocal, index);
        }

        playerInfoView.setPlayerName(local.getNome());
        opponentInfoView.setPlayerName(adversario.getNome());

        playerInfoView.setDisplayedCount(estado.getMinhaMaoCount());
        opponentInfoView.setDisplayedCount(
            adversario.getQuantidadePecas()
        );

        playerScoreView.setDisplayedScore(local.getVitorias());
        opponentScoreView.setDisplayedScore(adversario.getVitorias());

        cavaView.setDisplayedCount(estado.getPecasBaralho());
        cavaView.setVisible(estado.getPecasBaralho() > 0);
        cavaView.setTouchable(podeComprarOnline() ? Touchable.enabled : Touchable.disabled);

        dealCavaView.setDisplayedCount(estado.getPecasBaralho());

        passButton.setAvailable(podePassarOnline());
        leftEndPreview.setVisible(false);
        rightEndPreview.setVisible(false);

        boolean destacarVez =
            entranceFinished
                && onlineConnectionMessage == null
                && !estado.getCompeticaoEncerrada()
                && estado.getFase() == FasePartidaMensagem.EM_ANDAMENTO;

        onlineHandsView.setSelectionEnabled(
            destacarVez
                && !movingStone
                && onlineBeforePlay == null
                && local.getNome().equals(estado.getJogadorDaVez()));

        playerInfoView.setActiveTurn(
            destacarVez
                && local.getNome().equals(estado.getJogadorDaVez())
        );

        opponentInfoView.setActiveTurn(
            destacarVez
                && adversario.getConectado()
                && adversario.getNome().equals(estado.getJogadorDaVez())
        );

        if (!adversario.getConectado()) {
            opponentInfoView.setTurnPrompt("Reconectando...");
        }

        if (onlineConnectionMessage != null) {
            playerInfoView.setTurnPrompt(onlineConnectionMessage);
        } else if (estado.getCompeticaoEncerrada()) {
            playerInfoView.setTurnPrompt("Partida encerrada");
        } else if (estado.getFase() == FasePartidaMensagem.LOJA_PETISCOS) {
            playerInfoView.setTurnPrompt("Loja de petiscos");
        } else if (estado.getFase() == FasePartidaMensagem.PREPARACAO_RODADA) {
            playerInfoView.setTurnPrompt("Preparando rodada");
        } else if (estado.getFase() != FasePartidaMensagem.EM_ANDAMENTO) {
            playerInfoView.setTurnPrompt("Aguardando rodada");
        } else if (onlineActionMessage != null) {
            playerInfoView.setTurnPrompt(onlineActionMessage);
        } else if (onlineBeforePlay != null) {
            playerInfoView.setTurnPrompt("Confirmando jogada...");
        }
    }

    private float tempoPreparacaoOnlineRestante() {
        if (onlineState == null
            || onlineState.getFase()
            != FasePartidaMensagem.PREPARACAO_RODADA) {
            return 0f;
        }

        if (onlineState.getPartidaPausada()) {
            return onlineState.getTempoPreparacaoRestanteSegundos();
        }

        return Math.max(
            0f,
            (onlinePreparationDeadlineNanos - System.nanoTime())
                / 1_000_000_000f
        );
    }

    private void atualizarPreparacaoOnline() {
        if (onlineState == null
            || !entranceFinished
            || conexaoOnlineInterrompida()
            || onlineShowingResult
            || onlineFinalShown
            || intervalView.isVisible()
            || onlineState.getFase()
            != FasePartidaMensagem.PREPARACAO_RODADA) {
            return;
        }

        int rodada = onlineState.getNumeroRodada();

        boolean podeEscolher = !onlineState.getEstouPreparado() && onlineState.getMeuPetisco() == TipoPetiscoMensagem.TORRESMO;

        if (onlinePendingTorresmoRound == rodada) {
            playerInfoView.setTurnPrompt("Trocando mão...");
        } else if (onlinePendingPreparationRound == rodada) {
            playerInfoView.setTurnPrompt("Confirmando...");
        } else if (podeEscolher) {
            int segundos = (int) Math.ceil(
                tempoPreparacaoOnlineRestante()
            );

            playerInfoView.setTurnPrompt(segundos > 0 ? "Usar torresmo? " + segundos + "s" : "Encerrando preparo...");
        } else {
            playerInfoView.setTurnPrompt("Aguardando preparo");
        }

        for (JogadorMensagem jogador : onlineState.getJogadoresList()) {
            if (!onlinePlayerName.equals(jogador.getNome())
                && jogador.getConectado()) {
                opponentInfoView.setTurnPrompt(jogador.getPreparado() ? "Preparado" : "Escolhendo a mão");
            }
        }
    }

    private void animarCompraOnline(boolean compraLocal, int index) {
        DominoTile tile = onlineHandsView.getTile(compraLocal, index);

        if (tile == null) {
            return;
        }

        float targetX = tile.getX();
        float targetY = tile.getY();
        float targetWidth = tile.getWidth();
        float targetHeight = tile.getHeight();

        movingStone = true;
        onlineHandsView.setSelectionEnabled(false);

        tile.setBounds(CAVA_X + 70f * CAVA_SCALE, CAVA_Y + 30f * CAVA_SCALE, 44f, 82f);
        tile.toFront();

        GameAudio.play(drawSound, 0.65f);

        tile.addAction(Actions.sequence(
            Actions.parallel(
                Actions.moveTo(targetX, targetY, CHAIN_MOVE_DURATION, Interpolation.smooth),
                Actions.sizeTo(targetWidth, targetHeight, CHAIN_MOVE_DURATION, Interpolation.smooth)
            ),
            Actions.run(() -> {
                movingStone = false;
                aplicarEstadoOnline(onlineState);
            })
        ));
    }

    public void setOnJogarPecaOnline(
        BiConsumer<Integer, LadoJogada> callback
    ) {
        onJogarPecaOnline = callback;
    }

    private void enviarJogadaOnline(Side side) {
        if (!canSelectOnline() || onlineChoosingCoxinha || onJogarPecaOnline == null) {
            return;
        }

        refreshOnlinePreviews();
        DominoTile preview = side == Side.LEFT ? leftEndPreview : rightEndPreview;

        if (!preview.isVisible()) {
            return;
        }

        int index = onlineHandsView.getSelectedIndex();

        if (index < 0 || index >= onlineState.getMinhaMaoCount()) {
            return;
        }

        PecaMensagem peca = onlineState.getMinhaMao(index);

        Placement placement = criarPreviaOnline(peca, side);

        if (placement == null) {
            return;
        }

        onlineLastMoveBoard = null;
        onlineLastMoveRound = -1;

        if (onlineState.getMinhaMaoCount() == 1) {
            onlineLastMoveBoard = new ArrayList<>(onlineState.getPecasMesaList());

            PecaMensagem lastStone = peca.toBuilder().setLadoA(placement.left).setLadoB(placement.right).build();

            int position = side == Side.LEFT ? 0 : onlineLastMoveBoard.size();

            onlineLastMoveBoard.add(position, lastStone);
            onlineLastMoveRound = onlineState.getNumeroRodada();
        }

        LadoJogada lado = side == Side.LEFT ? LadoJogada.ESQUERDA : LadoJogada.DIREITA;
        onlineBeforePlay = onlineState;
        onlinePlayAnswered = false;
        onlineActionMessage = null;

        aplicarEstadoOnline(onlineState);

        onJogarPecaOnline.accept(index, lado);
    }

    private boolean animateLastOnlineStone(
        EstadoJogoResponse previous,
        EstadoJogoResponse current,
        JogadorMensagem local,
        JogadorMensagem opponent
    ) {
        if (previous == null
            || onlineLastMoveBoard == null
            || onlineLastMoveRound != previous.getNumeroRodada()
            || previous.getMinhaMaoCount() != 1
            || previous.getFase() != FasePartidaMensagem.EM_ANDAMENTO
            || !onlinePlayerName.equals(previous.getJogadorDaVez())
            || !onlineTable.equals(previous.getPecasMesaList())
            || !entranceFinished
            || suppressImpactAfterReconnect
            || current.getMotivoEncerramento()
            == MotivoEncerramentoMensagem.DESCONEXAO) {
            return false;
        }

        String winner = current.getCompeticaoEncerrada()
            ? current.getCampeao()
            : vencedorRodadaOnline(previous, current);

        if (!onlinePlayerName.equals(winner)) {
            return false;
        }

        int size = onlineTable.size();

        if (onlineLastMoveBoard.size() != size + 1
            || (!onlineLastMoveBoard.subList(0, size).equals(onlineTable)
            && !onlineLastMoveBoard.subList(1, size + 1)
            .equals(onlineTable))) {
            return false;
        }

        final boolean matchEnded = current.getCompeticaoEncerrada();
        final int mine = local.getVitorias();
        final int theirs = opponent.getVitorias();

        int oldCoins = local.getPontosPetiscos();

        for (JogadorMensagem player : previous.getJogadoresList()) {
            if (onlinePlayerName.equals(player.getNome())) {
                oldCoins = player.getPontosPetiscos();
                break;
            }
        }

        final int coins = Math.max(
            0, local.getPontosPetiscos() - oldCoins
        );

        afterLastOnlineStone = () -> {
            if (matchEnded) {
                onlineFinalSlamPending = true;
                mostrarFinalOnline(mine, theirs);
            } else {
                mostrarRodadaOnline(true, mine, theirs, coins);
            }
        };

        List<PecaMensagem> finalBoard = onlineLastMoveBoard;

        onlineLastMoveBoard = null;
        onlineLastMoveRound = -1;

        animatingLastOnlineStone = true;
        onlineShowingResult = true;

        bloquearInteracaoOnline();
        atualizarMesaOnline(finalBoard, 0, true);

        return true;
    }

    private void finishLastOnlineStone() {
        final Runnable after = afterLastOnlineStone;

        if (after == null) {
            return;
        }

        tilesLayer.addAction(Actions.sequence(
            Actions.delay(0.45f),
            Actions.run(() -> {
                if (!animatingLastOnlineStone
                    || afterLastOnlineStone != after) {
                    return;
                }

                afterLastOnlineStone = null;
                animatingLastOnlineStone = false;
                movingStone = false;

                after.run();
            })
        ));
    }

    public void confirmarJogadaOnline(String resultado) {
        if (onlineBeforePlay == null) {
            return;
        }

        onlinePlayAnswered = true;

        boolean aceita =
            "JOGADA_VALIDA".equals(resultado)
                || "PARTIDA_ENCERRADA".equals(resultado)
                || "GATO".equals(resultado)
                || "COMPRA_REALIZADA".equals(resultado)
                || "VEZ_PASSADA".equals(resultado);

        if ("COMPROU_JA_REALIZADA".equals(resultado)) {
            onlineBoughtThisTurn = true;
        }

        if (!aceita) {
            onlineBeforePlay = null;
            onlineActionMessage = "Jogada não aceita";
            onlineLastMoveBoard = null;
            onlineLastMoveRound = -1;

            Gdx.app.log(
                "Rede",
                "Resultado da jogada: " + resultado
            );
        }

        aplicarEstadoOnline(onlineState);
    }

    private void atualizarControlesOnline() {
        if (conexaoOnlineInterrompida()) {
            onlineHandsView.setSelectionEnabled(false);
            cavaView.setTouchable(Touchable.disabled);
            passButton.setAvailable(false);
            snackActionView.setButtonEnabled(false);

            leftEndPreview.setVisible(false);
            rightEndPreview.setVisible(false);

            playerInfoView.setActiveTurn(false);
            opponentInfoView.setActiveTurn(false);
            return;
        }

        boolean comprar = podeComprarOnline();
        boolean passar = podePassarOnline();

        cavaView.setTouchable(
            comprar ? Touchable.enabled : Touchable.disabled
        );

        passButton.setAvailable(passar);

        if (canSelectOnline() && onlineActionMessage == null) {
            String prompt;

            if (passar) {
                if (passButton.taps == 0) {
                    prompt = "Toque em passar";
                } else if (passButton.taps == 1) {
                    prompt = "Mais um toque";
                } else {
                    prompt = "Passando...";
                }
            } else if (comprar) {
                prompt = "Toque no cava";
            } else {
                prompt = "Sua vez";
            }

            playerInfoView.setTurnPrompt(prompt);
        }
    }

    public void falharJogadaOnline() {
        onlineLastMoveBoard = null;
        onlineLastMoveRound = -1;

        if (onlineBeforePlay == null) {
            return;
        }

        onlinePlayAnswered = true;
        onlineActionMessage = "Sem confirmação. Volte à sala.";

        aplicarEstadoOnline(onlineState);
    }

    private void atualizarConfirmacaoOnline() {
        if (onlineBeforePlay != null
            && onlinePlayAnswered
            && !onlineBeforePlay.equals(onlineState)) {

            onlineBeforePlay = null;
            onlineActionMessage = null;
        }
    }

    private boolean canSelectOnline() {
        return online
            && entranceFinished
            && !conexaoOnlineInterrompida()
            && onlineState != null
            && !onlineState.getCompeticaoEncerrada()
            && onlineState.getFase() == FasePartidaMensagem.EM_ANDAMENTO
            && !onlineShowingResult
            && !onlineFinalShown
            && onlinePlayerName.equals(onlineState.getJogadorDaVez())
            && onlineBeforePlay == null
            && onlinePendingEggRound == -1
            && onlinePendingCoxinhaRound == -1
            && onlinePendingTorresmoRound == -1
            && onlinePendingPreparationRound == -1
            && !movingStone
            && stage.getActors().peek() == hudLayer
            && onlineTorresmoAnimation == null;
    }

    private void selecionarPecaOnline(int index) {
        if (!canSelectOnline()) {
            return;
        }

        if (onlineChoosingCoxinha) {
            solicitarTrocaCoxinhaOnline(index);
            return;
        }

        int current = onlineHandsView.getSelectedIndex();
        onlineHandsView.setSelectedIndex(current == index ? -1 : index);
    }

    private boolean previasOnlineCabem(int percent) {
        if (layoutChain(chainMoves, percent) == null) {
            return false;
        }

        for (PecaMensagem peca : onlineState.getMinhaMaoList()) {
            Placement left = criarPreviaOnline(peca, Side.LEFT);
            Placement right = criarPreviaOnline(peca, Side.RIGHT);
            Pose leftPose = previewPose(left, Side.LEFT, percent);
            Pose rightPose = previewPose(right, Side.RIGHT, percent);

            if ((left != null && leftPose == null) || (right != null && rightPose == null)) {
                return false;
            }

            if (leftPose != null
                && rightPose != null
                && chainBody(leftPose).overlaps(chainBody(rightPose))) {
                return false;
            }
        }

        return true;
    }

    private boolean prepararEspacoOnline() {
        int percent = chainSizePercent;

        while (!previasOnlineCabem(percent)) {
            if (percent == MIN_CHAIN_PERCENT) {
                return false;
            }

            percent -= CHAIN_SCALE_STEP;
        }

        if (percent == chainSizePercent || chainMoves.isEmpty()) {
            return false;
        }

        Map<Placement, Pose> poses = layoutChain(chainMoves, percent);

        chainSizePercent = percent;
        movingStone = true;
        applyChainLayout(poses, null);
        DominoTile referencia = chainActors.get(chainMoves.get(0).placement);

        referencia.addAction(Actions.sequence(
            Actions.delay(CHAIN_MOVE_DURATION),
            Actions.run(() -> {
                movingStone = false;
                aplicarEstadoOnline(onlineState);
            })
        ));

        return true;
    }

    private void refreshOnlinePreviews() {
        leftEndPreview.setVisible(false);
        rightEndPreview.setVisible(false);

        if (!canSelectOnline() || onlineChoosingCoxinha) {
            return;
        }

        if (prepararEspacoOnline()) {
            return;
        }

        int index = onlineHandsView.getSelectedIndex();

        if (index < 0 || index >= onlineState.getMinhaMaoCount()) {
            return;
        }

        PecaMensagem peca = onlineState.getMinhaMao(index);

        Placement left = criarPreviaOnline(peca, Side.LEFT);
        Placement right = criarPreviaOnline(peca, Side.RIGHT);

        showPreview(leftEndPreview, left, previewPose(left, Side.LEFT, chainSizePercent));
        showPreview(rightEndPreview, right, previewPose(right, Side.RIGHT, chainSizePercent));
    }

    private Placement criarPreviaOnline(PecaMensagem peca, Side side) {
        int a = peca.getLadoA();
        int b = peca.getLadoB();

        if (onlineState.getPecasMesaCount() == 0) {
            if (side != Side.LEFT || !aberturaOnlinePermitida(peca)) {
                return null;
            }

            return Placement.fromValues(a, b);
        }

        if (side == Side.LEFT) {
            int ponta = onlineState.getPecasMesa(0).getLadoA();

            if (a != ponta && b != ponta) {
                return null;
            }

            int fora = a == ponta ? b : a;

            return Placement.fromValues(fora, ponta);
        }

        int ultimo = onlineState.getPecasMesaCount() - 1;
        int ponta = onlineState.getPecasMesa(ultimo).getLadoB();

        if (a != ponta && b != ponta) {
            return null;
        }

        int fora = a == ponta ? b : a;

        return Placement.fromValues(ponta, fora);
    }

    private boolean aberturaOnlinePermitida(PecaMensagem peca) {
        for (JogadorMensagem jogador : onlineState.getJogadoresList()) {
            if (jogador.getVitorias() > 0) {
                return true;
            }
        }

        int maiorBucha = -1;

        for (PecaMensagem candidata : onlineState.getMinhaMaoList()) {
            if (candidata.getLadoA() == candidata.getLadoB()) {
                maiorBucha = Math.max(
                    maiorBucha,
                    candidata.getLadoA()
                );
            }
        }

        return maiorBucha < 0
            || (peca.getLadoA() == maiorBucha
            && peca.getLadoB() == maiorBucha);
    }

    private boolean adversarioDesconectadoOnline() {
        if (!online || onlineState == null
            || onlineState.getCompeticaoEncerrada()) {
            return false;
        }

        for (JogadorMensagem jogador : onlineState.getJogadoresList()) {
            if (!onlinePlayerName.equals(jogador.getNome())
                && !jogador.getConectado()) {
                return true;
            }
        }

        return false;
    }

    private boolean conexaoOnlineInterrompida() {
        return online
            && (onlineConnectionMessage != null
            || adversarioDesconectadoOnline()
            || (onlineState != null
            && onlineState.getPartidaPausada()));
    }

    private void atualizarAvisoConexaoOnline() {
        if (!online) {
            return;
        }

        boolean encerrada = onlineFinalShown
            || (onlineState != null
            && onlineState.getCompeticaoEncerrada());

        boolean pausada = onlineState != null
            && onlineState.getPartidaPausada();

        boolean minhaDesconexaoInformada = pausada
            && onlineState.getJogadoresDesconectadosList()
            .contains(onlinePlayerName);

        boolean recuperandoMinhaConexao =
            "Reconectando...".equals(onlineConnectionMessage)
                || "Sincronizando...".equals(onlineConnectionMessage)
                || (onlineConnectionMessage == null
                && minhaDesconexaoInformada);

        boolean aguardandoAdversario =
            onlineConnectionMessage == null
                && !minhaDesconexaoInformada
                && (pausada || adversarioDesconectadoOnline());

        if (!encerrada
            && (recuperandoMinhaConexao || aguardandoAdversario)) {

            suppressImpactAfterReconnect = true;

            long segundos = onlineConnectionMessage == null && pausada
                ? onlineState.getTempoReconexaoRestanteSegundos()
                : -1L;

            matchSettings.setReconnectionSeconds(segundos);
            matchSettings.openReconnection(stage, aguardandoAdversario);
            return;
        }

        if (matchSettings.isReconnectionOpen()) {
            matchSettings.closeReconnection();

            if (onlineState != null && !encerrada) {
                aplicarEstadoOnline(onlineState);
            }
        }
    }

    public void setOnlineConnectionMessage(String mensagem) {
        if (mensagem != null) {
            suppressImpactAfterReconnect = true;
        }

        onlineConnectionMessage = mensagem;

        if (onlineState != null) {
            aplicarEstadoOnline(onlineState);
        }
    }

    private void playSnackPurchaseSound() {
        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(snackPurchaseSound, 0.70f);
        }
    }

    private void layoutSideControls() {
        float margin = 48f;

        float left = viewport.getLeft();
        float bottom = viewport.getBottom();
        float right = left + viewport.getWorldWidth();
        float top = bottom + viewport.getWorldHeight();

        opponentInfoView.setPosition(left + margin, top - margin - opponentInfoView.getHeight());
        playerInfoView.setPosition(right - margin - playerInfoView.getWidth(), bottom + margin);
        settingsButton.setPosition(right - margin - settingsButton.getWidth(), top - margin - settingsButton.getHeight());
        passButton.setPosition(opponentInfoView.getX() + (opponentInfoView.getWidth() - passButton.getWidth()) / 2f, bottom + margin);
        snackActionView.setPlayerAnchor(playerInfoView.getX(), playerInfoView.getY(), PlayerInfoView.UI_SCALE);

        layoutEggReveal();

        if (tutorialOverlay != null) {
            tutorialOverlay.resize(viewport);
        }
    }


    private void playRoundVictorySound() {
        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(roundVictorySound, 0.75f);
        }

        tableImpact.victoryPulse();
    }

    private void showCoinReward() {
        showCoinReward(2);
    }

    private void showCoinReward(int amount) {
        if (amount <= 0) {
            return;
        }

        roundResultView.showWinningCoins(amount);

        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(coinRewardSound, 0.70f);
        }
    }

    private void showRoundCounts(
        boolean tie, boolean humanWon, int human, int opponent
    ) {
        roundResultView.showCounts(tie, humanWon, human, opponent);

        if (!tie && humanWon) {
            roundResultView.addAction(Actions.sequence(
                Actions.delay(0.20f),
                Actions.run(this::playRoundVictorySound)
            ));
        }
    }

    private void playDealSounds(float previousTime) {
        float firstArrival = SHUFFLE_END + DEAL_SLIDE - 0.05f;
        float lastArrival = firstArrival + 6 * DEAL_INTERVAL;

        if (entranceTime < firstArrival || previousTime >= lastArrival
            || !gameSettings.isSoundEffectsEnabled()) {
            return;
        }

        for (int pair = 0; pair < 7; pair++) {
            float arrival = firstArrival + pair * DEAL_INTERVAL;
            if (previousTime < arrival && entranceTime >= arrival) {
                GameAudio.play(dealSound, 0.45f);
            }
        }
    }

    private void playPassTap() {
        if (!isTableAmbienceAllowed()
            || suppressImpactAfterReconnect) {
            return;
        }

        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(passTapSound, 0.95f);
        }

        tableImpact.passTap();
    }

    private void playShuffleSound() {
        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(shuffleSound, 0.85f);
        }
    }

    private void fadeInterval(Runnable atBlack) {
        stage.cancelTouchFocus();
        intervalFade.clearActions();
        intervalFade.getColor().a = 0f;
        stage.addActor(intervalFade);

        intervalFade.addAction(Actions.sequence(
            Actions.fadeIn(0.45f, Interpolation.smooth),
            Actions.run(atBlack),
            Actions.fadeOut(0.45f, Interpolation.smooth),
            Actions.removeActor()
        ));
    }

    private void openInterval(int balance, Set<IntervalView.Snack> alreadyBought,boolean boughtThisInterval, boolean refuseNextOrder, Runnable onFinished) {
        afterInterval = onFinished;
        fadeInterval(() -> {
            roundResultView.setVisible(false);
            intervalView.open(balance, alreadyBought, boughtThisInterval, refuseNextOrder, snack -> {
                if (onFinished != null) {
                    humanCoins -= snack.getPrice();
                    boughtSnacks.add(snack);
                    nextRoundSnack = snack;
                }

                playSnackPurchaseSound();
            });
        });
    }

    private void createShuffleTiles() {
        float[][] poses = {
            {697.6f, 325.8f, -18f}, {782f, 346.7f, 12f}, {879.6f, 318.5f, -30f},
            {963.8f, 341.3f, 22f}, {1044.8f, 320.2f, -10f}, {1144.4f, 350.4f, 32f},
            {1227.8f, 324.3f, -22f}, {720.7f, 456.5f, 28f}, {802.4f, 431.5f, -16f},
            {896.6f, 455.9f, 38f}, {975.7f, 428.5f, -26f}, {1058.4f, 447.5f, 16f},
            {1159.5f, 432.2f, -35f}, {1226.8f, 460.2f, 10f}, {696.7f, 606.5f, -28f},
            {782.7f, 630.1f, 20f}, {866f, 596.7f, -12f}, {969.2f, 622.3f, 34f},
            {1058.8f, 600.4f, -24f}, {1139.3f, 627.1f, 14f}, {1234.6f, 601.9f, -38f},
            {712.4f, 731.5f, 16f}, {808.4f, 708.4f, -32f}, {895.7f, 736.5f, 26f},
            {977.3f, 713.1f, -14f}, {1075.9f, 740.1f, 36f}, {1154.7f, 710.1f, -20f},
            {1231.5f, 727.7f, 8f}
        };

        for (int i = 0; i < poses.length; i++) {
            float[] pose = poses[i];
            Group position = new Group();
            position.setPosition(pose[0], HEIGHT - pose[1]);
            position.setUserObject(pose[2]);

            DominoTile tile = new DominoTile(dominoAssets, 0, 0);
            tile.setFaceDown(true);
            tile.setBounds(-22f, -41f, 44f, 82f);
            tile.setRotation(pose[2]);

            position.addActor(tile);
            shuffleLayer.addActor(position);
        }
    }

    private void updateShuffle() {
        boolean shuffling = entranceTime >= ENTRANCE_DURATION && entranceTime < PREPARATION_END;
        shuffleLayer.setVisible(shuffling);

        float dealTime = entranceTime - SHUFFLE_END;
        dealCavaView.setVisible(shuffling && dealTime >= DEAL_DURATION);

        if (!shuffling) {
            return;
        }

        float progress = Math.min(1f, (entranceTime - ENTRANCE_DURATION) / SHUFFLE_DURATION);
        float easedProgress = smooth(progress);
        float centerX = 974f;
        float centerY = 540f;
        float verticalScale = 0.82f;
        double fullTurn = 2 * Math.PI;
        double pull = Math.sin(Math.PI * progress);

        for (int i = 0; i < shuffleLayer.getChildren().size; i++) {
            Group position = (Group) shuffleLayer.getChildren().get(i);
            float startX = position.getX();
            float startY = position.getY();

            float offsetX = startX - centerX;
            float offsetY = (startY - centerY) / verticalScale;
            double turns = 0.68 + 0.07 * (i % 4);
            double angle = fullTurn * turns * easedProgress;

            double distanceFromCenter = Math.hypot(offsetX, offsetY);
            double centerWeight = 1.0 - Math.min(distanceFromCenter / 320.0, 1.0);
            double pullStrength = 0.20 + 0.12 * centerWeight;

            double radiusScale = 1.0 - pullStrength * pull * pull
                * (1.0 + Math.sin(fullTurn * progress + i * 1.7));

            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            float x = centerX + (float) (radiusScale * (offsetX * cos - offsetY * sin));
            float y = centerY + (float) (verticalScale * radiusScale * (offsetX * sin + offsetY * cos));

            DominoTile tile = (DominoTile) position.getChildren().first();
            placeDealtTile(tile, i, x, y, startX, startY, (Float) position.getUserObject(), dealTime);
        }
    }

    private void placeDealtTile(DominoTile tile, int index, float x, float y, float startX, float startY, float rotation, float dealTime) {
        float width = 44f;
        float height = 82f;
        boolean toCava = index >= 14;
        boolean visible = true;

        if (dealTime >= 0f) {
            int slot = index % 7;
            float slide = Math.max(0f, Math.min(1f,
                (dealTime - slot * DEAL_INTERVAL) / DEAL_SLIDE));
            float progress = smooth(slide);
            float targetX;
            float targetY;

            if (toCava) {
                targetX = CAVA_X + dealCavaView.getWidth() * CAVA_SCALE / 2f;
                targetY = CAVA_Y + dealCavaView.getHeight() * CAVA_SCALE / 2f;
                visible = slide < 1f;
            } else {
                Player player = index < 7 ? Player.OPPONENT : Player.HUMAN;
                DominoTile target;

                if (online) {
                    target = onlineHandsView.getTile(
                        player == Player.HUMAN,
                        slot
                    );
                } else {
                    Stone stone = round.hand(player).get(slot);
                    target = handActors.get(stone);
                }

                if (target == null) {
                    tile.setVisible(false);
                    return;
                }
                targetX = target.getX() + target.getWidth() / 2f;
                targetY = target.getY() + target.getHeight() / 2f;
                width += (target.getWidth() - width) * progress;
                height += (target.getHeight() - height) * progress;
            }

            x += (targetX - x) * progress;
            y += (targetY - y) * progress;
            rotation *= 1f - progress;
        }

        tile.setVisible(visible);
        tile.setBounds(x - startX - width / 2f, y - startY - height / 2f, width, height);
        tile.setRotation(rotation);
    }

    private void updateEntrance() {
        float fadeProgress = Math.min(entranceTime / 0.8f, 1f);
        float fade = fadeProgress * (3f - 2f * fadeProgress);

        background.getColor().a = fade;

        if (entranceTime < BAR_AMBIENCE_END) {
            float duckProgress = Math.max(0f, Math.min(1f, (entranceTime - BAR_AMBIENCE_DUCK_START) / (ENTRANCE_DURATION - BAR_AMBIENCE_DUCK_START)));
            float tailProgress = Math.max(0f, Math.min(1f, (entranceTime - ENTRANCE_DURATION) / BAR_AMBIENCE_TAIL_DURATION));
            float duck = 1f - (1f - BAR_AMBIENCE_SHUFFLE_LEVEL) * smooth(duckProgress);
            float tail = 1f - smooth(tailProgress);
            GameAudio.setVolume(barAmbience, BAR_AMBIENCE_VOLUME * fade * duck * tail);
        }

        float moveProgress = Math.min(entranceTime / 2f, 1f);
        float movement = moveProgress * moveProgress * (3f - 2f * moveProgress);
        float scale = 1f + 0.12f * movement;
        float visibleWidth = viewport.getWorldWidth();
        float visibleHeight = viewport.getWorldHeight();

        float width = visibleWidth * scale;
        float height = visibleHeight * scale;

        background.setBounds(viewport.getLeft() + (visibleWidth - width) * 0.5f, viewport.getBottom() + (visibleHeight - height) * 0.45f, width, height);

        float seatedProgress = Math.max(0f, Math.min((entranceTime - 2f) / 0.9f, 1f));
        background.setVisible(seatedProgress < 1f);

        float seatedExit = Math.max(0f, Math.min((entranceTime - 3.5f) / 0.9f, 1f));
        seatedBackground.getColor().a = smooth(seatedProgress) * (1f - smooth(seatedExit));

        boolean showTop = entranceTime >= 3.5f;
        floorBackground.setVisible(showTop);
        tableImage.setVisible(showTop);

        updateShuffle();
    }

    private float smooth(float progress) {
        return progress * progress * (3f - 2f * progress);
    }

    private DominoTile createEndPreview(Side side) {
        DominoTile preview = new DominoTile(dominoAssets, 0, 0);
        preview.getColor().a = 0.42f;
        preview.setVisible(false);
        preview.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (online) {
                    if (preview.isVisible()) {
                        enviarJogadaOnline(side);
                    }
                    return;
                }

                if (canAct() && preview.isVisible()) {
                    playStone(selectedStone, side);
                }
            }
        });
        return preview;
    }

    private void startRound(Player preferredStarter) {
        startRound(preferredStarter, random);
    }

    private void startRound(Player preferredStarter, Random dealRandom) {
        finalSlam.cancel();
        clearEggReveal();
        roundSnack = nextRoundSnack;
        nextRoundSnack = null;
        snackUsed = false;
        choosingCoxinha = false;
        torresmoArmed = false;
        snackTurn = null;
        humanDrewThisTurn = false;
        showRoundSnack();
        passButton.setAvailable(false);
        tilesLayer.clearActions();
        selectStone(null);

        for (DominoTile tile : handActors.values()) {
            tile.remove();
        }
        for (DominoTile tile : chainActors.values()) {
            tile.remove();
        }
        handActors.clear();
        chainActors.clear();

        chainMoves.clear();
        chainSizePercent = 100;
        leavingResult = false;
        cavaView.clearActions();
        roundScored = false;
        roundResultView.clearActions();
        roundResultView.setVisible(false);
        playerScoreView.setVisible(true);
        opponentScoreView.setVisible(true);
        playerInfoView.setVisible(true);
        opponentInfoView.setVisible(true);
        roundOpeningPreference = preferredStarter;
        round = isTutorialGuided() ? TutorialScenarios.create(tutorialLesson) : new LocalDominoRound(dealRandom, preferredStarter);

        for (Player player : Player.values()) {
            for (Stone stone : round.hand(player)) {
                createHandActor(stone, player);
            }
        }

        if (isTutorialGuided()) {
            installTutorialBoard();
        }

        layoutHand(Player.HUMAN);
        layoutHand(Player.OPPONENT);
        refreshTurn();
    }

    private void startRematchWaiting() {
        roundResultView.showRematchWaiting();

        Runnable response = closedRoundPreview && refuseRematchInPreview ? roundResultView::showRematchDeclined : this::startAcceptedRematch;

        roundResultView.addAction(Actions.delay(5f, Actions.run(response)));
    }

    private void startAcceptedRematch() {
        roundResultView.showRematchAccepted();
        roundResultView.addAction(Actions.delay(
            1.5f, Actions.run(() -> closeFinalResult(this::startNewMatch))
        ));
    }

    private void closeFinalResult(Runnable nextAction) {
        if (closedRoundPreview) {
            closeClosedRoundPreview();
            nextAction.run();
            return;
        }

        boolean encerrada = online ? onlineState != null && onlineState.getCompeticaoEncerrada() : matchIsFinished();

        if (!encerrada || leavingResult) {
            return;
        }

        leavingResult = true;
        roundResultView.setTouchable(Touchable.disabled);
        roundResultView.clearActions();
        roundResultView.addAction(Actions.sequence(
            Actions.fadeOut(0.18f, Interpolation.smooth),
            Actions.run(nextAction)
        ));
    }

    private void startNewMatch() {
        humanCaps = 0;
        opponentCaps = 0;
        humanCoins = 0;
        boughtSnacks.clear();
        playerScoreView.setDisplayedScore(0);
        opponentScoreView.setDisplayedScore(0);
        nextRoundSnack = null;
        startRound(null);
    }

    private boolean intervalIsDue() {
        int decidedRounds = humanCaps + opponentCaps;
        return round.winner() != null
            && !matchIsFinished()
            && decidedRounds > 0
            && decidedRounds % 2 == 0;
    }

    private void finishRoundAfter(SequenceAction result) {
        if (!intervalIsDue()) {
            result.addAction(Actions.fadeOut(0.25f, Interpolation.smooth));
        }

        result.addAction(Actions.run(this::beginNextRound));
        roundResultView.addAction(result);
    }

    private void beginNextRound() {
        Player nextStarter = round.winner() != null ? round.winner() : roundOpeningPreference;

        if (round.isBlocked() && round.winner() == null) {
            startTieRedistribution(nextStarter);
            return;
        }

        if (matchIsFinished()) {
            startNewMatch();
            return;
        }
        if (intervalIsDue()) {
            openInterval(humanCoins, boughtSnacks, false, false,() -> startTieRedistribution(nextStarter));
            return;
        }



        startRound(nextStarter);
    }

    private void startTieRedistribution(Player preferredStarter) {
        redistributingTie = true;
        entranceFinished = false;
        entranceTime = ENTRANCE_DURATION;

        startRound(preferredStarter);

        for (DominoTile tile : handActors.values()) {
            tile.setVisible(false);
        }
        cavaView.setVisible(false);

        updateEntrance();
        playShuffleSound();
    }

    private void createHandActor(Stone stone, Player player) {
        boolean local = player == Player.HUMAN;
        DominoTile tile = local ? new DominoTile(dominoAssets, stone.first, stone.second) : new DominoTile(dominoAssets, 0, 0);

        if (local) {
            tile.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (!canAct()) {
                        return;
                    }

                    if (choosingCoxinha) {
                        swapWithCoxinha(stone);
                    } else {
                        selectStone(selectedStone == stone ? null : stone);
                    }
                }
            });
        } else {
            tile.setFaceDown(true);
            tile.setTouchable(Touchable.disabled);
        }

        handActors.put(stone, tile);
        tilesLayer.addActor(tile);
    }

    private void layoutHand(Player player) {
        List<Stone> hand = round.hand(player);
        if (hand.isEmpty()) {
            return;
        }

        boolean local = player == Player.HUMAN;
        float tileWidth = local ? 98f : 44f;
        float tileHeight = local ? 182.64f : 82f;
        float gap = local ? 12f : 10f;
        float availableWidth = local ? 760f : 480f;
        float centerY = local ? HUMAN_HAND_Y : OPPONENT_HAND_Y;

        if (local && hand.size() > 1) {
            float gapThatFits = (availableWidth - hand.size() * tileWidth) / (hand.size() - 1);
            gap = Math.max(-10f, Math.min(gap, gapThatFits));
        }

        float totalWidth = hand.size() * tileWidth + (hand.size() - 1) * gap;
        float scale = Math.min(1f, availableWidth / totalWidth);
        float centerX = OPENING_X;
        float startX = centerX - totalWidth * scale / 2f;

        for (int i = 0; i < hand.size(); i++) {
            DominoTile tile = handActors.get(hand.get(i));
            float x = startX + i * (tileWidth + gap) * scale;
            float y = centerY - tileHeight * scale / 2f;
            float width = tileWidth * scale;
            float height = tileHeight * scale;
            if (tile.getX() == 0f && tile.getY() == 0f) {
                tile.setBounds(x, y, width, height);
            } else {
                tile.clearActions();
                tile.addAction(Actions.parallel(
                    Actions.moveTo(x, y, 0.24f, Interpolation.smooth),
                    Actions.sizeTo(width, height, 0.24f, Interpolation.smooth)
                ));
            }
        }
    }

    private boolean canAct() {
        return !online && entranceFinished && !movingStone && !round.isFinished() && round.turn() == Player.HUMAN;
    }

    public void setOnUsarCoxinhaOnline(IntConsumer callback) {
        onUsarCoxinhaOnline = callback;
    }

    private boolean canUseCoxinhaOnline() {
        return onUsarCoxinhaOnline != null
            && canSelectOnline()
            && !intervalView.isVisible()
            && onlineState.getMeuPetisco()
            == TipoPetiscoMensagem.COXINHA
            && onlineState.getPossoUtilizarPetisco()
            && onlineState.getPecasBaralho() > 0
            && onlineUsedCoxinhaRound != onlineState.getNumeroRodada()
            && onlineUncertainCoxinhaRound != onlineState.getNumeroRodada();
    }

    public boolean isTableAmbienceAllowed() {
        if (finalSlam.isActive()) {
            return true;
        }

        if (!entranceFinished
            || roundResultView.isVisible()
            || intervalView.isVisible()
            || closedRoundPreview
            || matchSettings.isExitConfirmationOpen()
            || matchSettings.isReconnectionOpen()
            || torresmoDecision.isActive()) {

            return false;
        }

        if (online && animatingLastOnlineStone) {
            return onlineState != null
                && onlineConnectionMessage == null
                && !onlineState.getPartidaPausada();
        }

        return !online
            || (
            onlineState != null
                && onlineConnectionMessage == null
                && !onlineState.getCompeticaoEncerrada()
                && (
                onlineState.getFase()
                    == FasePartidaMensagem.EM_ANDAMENTO
                    || onlineState.getFase()
                    == FasePartidaMensagem.PREPARACAO_RODADA
            )
        );
    }

    public void confirmarUsoCoxinhaOnline(int rodada, String resultado) {
        if (onlinePendingCoxinhaRound != rodada
            || onlineState == null
            || onlineState.getNumeroRodada() != rodada) {
            return;
        }

        if ("PETISCO_UTILIZADO".equals(resultado)) {
            onlineUsedCoxinhaRound = rodada;

            aplicarEstadoOnline(onlineState);
            return;
        }

        onlinePendingCoxinhaRound = -1;
        onlineChoosingCoxinha = false;
        onlineCoxinhaHandBefore = null;
        onlineCoxinhaIndex = -1;
        onlineCoxinhaStateAtError = null;
        onlineActionMessage = "Petisco não utilizado";

        Gdx.app.log("Petisco", resultado);
        aplicarEstadoOnline(onlineState);
    }

    public boolean falharUsoCoxinhaOnline(int rodada) {
        if (onlinePendingCoxinhaRound != rodada
            || onlineState == null
            || onlineState.getNumeroRodada() != rodada) {
            return false;
        }

        onlineUncertainCoxinhaRound = rodada;
        onlineCoxinhaStateAtError = onlineState;
        onlineActionMessage = "Sincronizando troca...";

        aplicarEstadoOnline(onlineState);
        return true;
    }

    private void atualizarTrocaCoxinhaOnline() {
        if (onlineState == null
            || onlineCoxinhaHandBefore == null
            || onlinePendingCoxinhaRound
            != onlineState.getNumeroRodada()
            || onlineState.getFase()
            != FasePartidaMensagem.EM_ANDAMENTO) {
            return;
        }

        int rodada = onlineState.getNumeroRodada();
        int index = onlineCoxinhaIndex;

        boolean indiceValido = index >= 0
                && index < onlineCoxinhaHandBefore.size()
                && index < onlineState.getMinhaMaoCount();

        boolean trocada = indiceValido && onlineCoxinhaHandBefore.size() == onlineState.getMinhaMaoCount() && !onlineCoxinhaHandBefore.get(index).equals(onlineState.getMinhaMao(index))
                && onlineState.getMeuPetisco()
                != TipoPetiscoMensagem.COXINHA;

        boolean recebeuEstadoAposErro = onlineUncertainCoxinhaRound == rodada
                && onlineCoxinhaStateAtError != null
                && onlineState != onlineCoxinhaStateAtError;

        if (!trocada && !recebeuEstadoAposErro) {
            return;
        }

        PecaMensagem oferecida = indiceValido ? onlineCoxinhaHandBefore.get(index) : null;

        Rectangle origem = new Rectangle(onlineCoxinhaOrigin);

        onlinePendingCoxinhaRound = -1;
        onlineChoosingCoxinha = false;
        onlineCoxinhaHandBefore = null;
        onlineCoxinhaIndex = -1;
        onlineCoxinhaStateAtError = null;

        if (trocada) {
            onlineUsedCoxinhaRound = rodada;
            onlineActionMessage = null;

            animarTrocaCoxinhaOnline(index, oferecida, origem);
        } else {
            onlineActionMessage = "Uso sem confirmação";
        }
    }

    private void animarTrocaCoxinhaOnline(int index, PecaMensagem oferecida, Rectangle origem) {
        DominoTile nova = onlineHandsView.getTile(true, index);

        if (nova == null || oferecida == null) {
            return;
        }

        DominoTile devolvida = new DominoTile(dominoAssets, oferecida.getLadoA(), oferecida.getLadoB());
        devolvida.setTouchable(Touchable.disabled);
        devolvida.setBounds(origem.x, origem.y, origem.width, origem.height
        );

        tilesLayer.addActor(devolvida);

        devolvida.addAction(Actions.sequence(
            Actions.parallel(
                Actions.moveTo(CAVA_X + 70f * CAVA_SCALE, CAVA_Y + 30f * CAVA_SCALE, CHAIN_MOVE_DURATION, Interpolation.smooth),
                Actions.sizeTo(44f, 82f, CHAIN_MOVE_DURATION, Interpolation.smooth)
            ),
            Actions.removeActor()
        ));

        animarCompraOnline(true, index);
    }

    private void alternarCoxinhaOnline() {
        if (!canUseCoxinhaOnline()) {
            return;
        }

        onUiClick.run();
        onlineChoosingCoxinha = !onlineChoosingCoxinha;
        onlineHandsView.setSelectedIndex(-1);

        onlineActionMessage = onlineChoosingCoxinha ? "Escolha a peça" : null;

        aplicarEstadoOnline(onlineState);
    }

    private void solicitarTrocaCoxinhaOnline(int index) {
        if (!onlineChoosingCoxinha
            || !canUseCoxinhaOnline()
            || index < 0
            || index >= onlineState.getMinhaMaoCount()) {
            return;
        }

        DominoTile tile = onlineHandsView.getTile(true, index);

        if (tile == null) {
            return;
        }

        onlineCoxinhaIndex = index;
        onlineCoxinhaHandBefore = new ArrayList<>(onlineState.getMinhaMaoList());

        Vector2 origin = tile.localToAscendantCoordinates(tilesLayer, new Vector2(0f, 0f));

        onlineCoxinhaOrigin.set(origin.x, origin.y, tile.getWidth(), tile.getHeight());
        onlineChoosingCoxinha = false;
        onlinePendingCoxinhaRound = onlineState.getNumeroRodada();
        onlineActionMessage = "Trocando peça...";

        onlineHandsView.setSelectedIndex(-1);
        aplicarEstadoOnline(onlineState);

        onUsarCoxinhaOnline.accept(index);
    }

    public void setOnUsarOvoOnline(Runnable callback) {
        onUsarOvoOnline = callback;
    }

    private boolean canUseOvoOnline() {
        return onUsarOvoOnline != null
            && canSelectOnline()
            && !intervalView.isVisible()
            && onlineState.getMeuPetisco()
            == TipoPetiscoMensagem.OVO_COLORIDO
            && onlineState.getPossoUtilizarPetisco()
            && onlineUsedEggRound != onlineState.getNumeroRodada()
            && onlineUncertainEggRound != onlineState.getNumeroRodada();
    }

    private void usarOvoOnline() {
        if (!canUseOvoOnline()) {
            return;
        }

        onUiClick.run();
        onlineHandsView.setSelectedIndex(-1);

        onlinePendingEggRound = onlineState.getNumeroRodada();
        onlineActionMessage = "Usando petisco...";

        aplicarEstadoOnline(onlineState);
        onUsarOvoOnline.run();
    }

    public void confirmarUsoOvoOnline(int rodada, UtilizarPetiscoResponse resposta) {
        if (onlinePendingEggRound != rodada) {
            return;
        }

        onlinePendingEggRound = -1;
        onlineActionMessage = null;

        if (onlineState == null
            || onlineState.getNumeroRodada() != rodada
            || onlineState.getFase() != FasePartidaMensagem.EM_ANDAMENTO) {
            return;
        }

        if (!"PETISCO_UTILIZADO".equals(resposta.getResultado())
            || !resposta.hasPecaRevelada()
            || resposta.getDuracaoRevelacaoSegundos() <= 0) {

            onlineActionMessage = "Petisco não utilizado";
            Gdx.app.log("Petisco", resposta.getResultado());
            aplicarEstadoOnline(onlineState);
            return;
        }

        onlineUsedEggRound = rodada;

        mostrarRevelacaoOvoOnline(
            resposta.getPecaRevelada(),
            resposta.getDuracaoRevelacaoSegundos()
        );

        aplicarEstadoOnline(onlineState);
    }

    public void falharUsoOvoOnline(int rodada) {
        if (onlinePendingEggRound != rodada) {
            return;
        }

        onlinePendingEggRound = -1;

        if (onlineState == null
            || onlineState.getNumeroRodada() != rodada) {
            return;
        }

        onlineUncertainEggRound = rodada;
        onlineActionMessage = "Uso sem confirmação";
        aplicarEstadoOnline(onlineState);
    }

    private boolean canUseEgg() {
        return roundSnack == Snack.OVO && !snackUsed && !humanDrewThisTurn
            && !closedRoundPreview && !intervalView.isVisible()
            && stage.getActors().peek() == hudLayer
            && canAct() && !round.hand(Player.OPPONENT).isEmpty();
    }

    private void showEggReveal(int first, int second) {
        limparRevelacaoOvoOnline();

        onlineRevealedTile = new DominoTile(dominoAssets, first, second);
        onlineRevealedTile.setFaceDown(false);
        onlineRevealedTile.setTouchable(Touchable.disabled);

        gameHud.addActor(onlineRevealedTile);

        layoutEggReveal();
        snackActionView.highlightTile(onlineRevealedTile, 1f);
    }

    private void layoutEggReveal() {
        if (onlineRevealedTile == null) {
            return;
        }

        float width = 180f;
        float height = width * STONE_HEIGHT / STONE_WIDTH;
        float centerX = opponentInfoView.getX() + opponentInfoView.getWidth() / 2f;

        onlineRevealedTile.setBounds(centerX - width / 2f, opponentInfoView.getY() - 88f - height, width, height);
    }

    private void mostrarRevelacaoOvoOnline(PecaMensagem peca, int segundos) {
        showEggReveal(peca.getLadoA(), peca.getLadoB());

        onlineRevealDuration = segundos;
        onlineRevealDeadlineNanos = System.nanoTime() + segundos * 1_000_000_000L;
    }

    private void limparRevelacaoOvoOnline() {
        if (onlineRevealedTile != null) {
            onlineRevealedTile.remove();
            onlineRevealedTile = null;
        }

        snackActionView.hideHighlight();
    }

    private void useEgg() {
        if (!canUseEgg()) {
            return;
        }

        List<Stone> opponentHand = round.hand(Player.OPPONENT);

        revealedStone = opponentHand.get(
            random.nextInt(opponentHand.size())
        );

        showEggReveal(revealedStone.first, revealedStone.second);

        revealRemaining = 5f;
        snackUsed = true;
        snackActionView.setButtonEnabled(false);
    }

    private void atualizarPetiscosOnline() {
        if (onlineState == null) {
            return;
        }

        int rodada = onlineState.getNumeroRodada();

        if (onlinePendingEggRound != -1
            && onlinePendingEggRound != rodada) {

            onlinePendingEggRound = -1;
            onlineActionMessage = null;
        }

        if (onlinePendingCoxinhaRound != -1
            && onlinePendingCoxinhaRound != rodada) {

            onlinePendingCoxinhaRound = -1;
            onlineCoxinhaHandBefore = null;
            onlineCoxinhaIndex = -1;
            onlineActionMessage = null;
        }

        if (onlineChoosingCoxinha && !canUseCoxinhaOnline()) {
            onlineChoosingCoxinha = false;
            onlineHandsView.setSelectedIndex(-1);

            if ("Escolha a peça".equals(onlineActionMessage)) {
                onlineActionMessage = null;
            }
        }

        boolean mostrar =
            entranceFinished
                && onlineConnectionMessage == null
                && !onlineShowingResult
                && !onlineFinalShown
                && !intervalView.isVisible()
                && (onlineState.getFase() == FasePartidaMensagem.EM_ANDAMENTO || onlineState.getFase() == FasePartidaMensagem.PREPARACAO_RODADA);


        if (!mostrar) {
            limparRevelacaoOvoOnline();
            snackActionView.showSnack(null);
            playerInfoView.setSnackVisible(false);
            return;
        }

        boolean possuiTorresmo =
            (
                onlineState.getMeuPetisco()
                    == TipoPetiscoMensagem.TORRESMO
                    && onlineState.getFase()
                    == FasePartidaMensagem.PREPARACAO_RODADA
            )
                || onlineUsedTorresmoRound == rodada
                || onlinePendingTorresmoRound == rodada;

        if (possuiTorresmo) {
            limparRevelacaoOvoOnline();
            snackActionView.showSnack(Snack.TORRESMO);
            playerInfoView.setSnackVisible(true);

            if (onlineUsedTorresmoRound == rodada) {
                snackActionView.showUsedSnack(Snack.TORRESMO);
            } else {
                snackActionView.setButtonEnabled(
                    podeDecidirPreparacaoOnline()
                        && onlineState.getPossoUtilizarPetisco()
                        && onUsarTorresmoOnline != null
                );
            }

            return;
        }

        boolean possuiCoxinha = onlineState.getMeuPetisco() == TipoPetiscoMensagem.COXINHA
                || onlineUsedCoxinhaRound == rodada
                || onlinePendingCoxinhaRound == rodada;

        boolean possuiOvo = onlineState.getMeuPetisco() == TipoPetiscoMensagem.OVO_COLORIDO
                || onlineUsedEggRound == rodada
                || onlinePendingEggRound == rodada;

        if (possuiCoxinha) {
            limparRevelacaoOvoOnline();
            snackActionView.showSnack(Snack.COXINHA);
            playerInfoView.setSnackVisible(true);

            if (onlineUsedCoxinhaRound == rodada) {
                snackActionView.showUsedSnack(Snack.COXINHA);
            } else {
                snackActionView.setButtonEnabled(
                    canUseCoxinhaOnline()
                );
            }

            return;
        }

        snackActionView.showSnack(possuiOvo ? Snack.OVO : null);
        playerInfoView.setSnackVisible(possuiOvo);

        if (onlineUsedEggRound == rodada) {
            snackActionView.showUsedEgg();
        } else {
            snackActionView.setButtonEnabled(
                canUseOvoOnline()
            );
        }

        if (onlineRevealedTile != null) {
            float restante =
                (onlineRevealDeadlineNanos - System.nanoTime()) / 1_000_000_000f;

            if (restante <= 0f || onlineUsedEggRound != rodada) {
                limparRevelacaoOvoOnline();
            } else {
                layoutEggReveal();
                snackActionView.highlightTile(onlineRevealedTile, restante / onlineRevealDuration);
            }
        }
    }

    private boolean canUseNewSnack() {
        return !snackUsed && !humanDrewThisTurn && !closedRoundPreview
            && !intervalView.isVisible() && stage.getActors().peek() == hudLayer
            && canAct();
    }

    private boolean canUseCoxinha() {
        return roundSnack == Snack.COXINHA && canUseNewSnack()
            && round.stockCount() > 0;
    }

    private boolean canUseTorresmo() {
        return roundSnack == Snack.TORRESMO && canUseNewSnack()
            && round.canDraw();
    }

    private void useSnack() {
        if (online) {
            if (onlineState == null) {
                return;
            }

            switch (onlineState.getMeuPetisco()) {
                case TORRESMO:
                    usarTorresmoOnline();
                    break;
                case COXINHA:
                    alternarCoxinhaOnline();
                    break;
                case OVO_COLORIDO:
                    usarOvoOnline();
                    break;
                default:
                    break;
            }

            return;
        }

        if (canUseEgg()) {
            onUiClick.run();
            useEgg();
            return;
        }

        if (canUseCoxinha()) {
            choosingCoxinha = !choosingCoxinha;
        } else if (canUseTorresmo()) {
            torresmoArmed = !torresmoArmed;
        } else {
            return;
        }

        onUiClick.run();
        selectStone(null);
        refreshTurn();
    }

    private void swapWithCoxinha(Stone offered) {
        if (!choosingCoxinha || !canUseCoxinha()) {
            return;
        }

        Stone replacement = round.swapStone(offered, random);
        if (replacement == null) {
            return;
        }

        choosingCoxinha = false;
        snackUsed = true;
        selectStone(null);

        DominoTile oldTile = handActors.remove(offered);
        oldTile.remove();
        createHandActor(replacement, Player.HUMAN);
        layoutHand(Player.HUMAN);

        snackActionView.showUsedSnack(Snack.COXINHA);
        refreshTurn();
        playerInfoView.setTurnPrompt("Peça trocada");
    }

    private void updateEggReveal(float delta) {
        if (revealedStone == null) {
            return;
        }

        revealRemaining -= delta;

        DominoTile tile = handActors.get(revealedStone);

        if (revealRemaining <= 0f
            || tile == null
            || onlineRevealedTile == null) {
            clearEggReveal();
            return;
        }

        layoutEggReveal();

        snackActionView.highlightTile(
            onlineRevealedTile,
            revealRemaining / 5f
        );
    }

    private void clearEggReveal() {
        limparRevelacaoOvoOnline();
        DominoTile tile = handActors.get(revealedStone);
        if (tile != null) {
            tile.setFaceDown(true);
            tile.setValues(0, 0);
        }

        revealedStone = null;
        snackActionView.hideHighlight();
        if (roundSnack == Snack.OVO && snackUsed) {
            snackActionView.showUsedEgg();
        }
    }

    private void previewOtherSnacks() {
        boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (!alt || !entranceFinished || movingStone || round.isFinished()
            || closedRoundPreview || roundResultView.isVisible()
            || stage.getActors().peek() != hudLayer) {
            return;
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.C)) {
            nextRoundSnack = Snack.COXINHA;
            startRound(Player.HUMAN, new Random(1L));
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.T)) {
            boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
            nextRoundSnack = Snack.TORRESMO;
            startRound(Player.OPPONENT, new Random(shift ? 2L : 30L));
        }
    }

    private void previewEgg() {
        boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (!alt || !Gdx.input.isKeyJustPressed(Input.Keys.O)
            || !canAct() || humanDrewThisTurn || closedRoundPreview
            || stage.getActors().peek() != hudLayer) {
            return;
        }

        clearEggReveal();
        roundSnack = Snack.OVO;
        snackUsed = false;
        choosingCoxinha = false;
        torresmoArmed = false;
        showRoundSnack();
        refreshTurn();
    }



    private void selectStone(Stone stone) {
        DominoTile previous = handActors.get(selectedStone);
        if (previous != null) {
            previous.setSelected(false);
        }
        selectedStone = stone;
        DominoTile selected = handActors.get(stone);
        if (selected != null) {
            selected.setSelected(true);
        }

        leftEndPreview.setVisible(false);
        rightEndPreview.setVisible(false);
        if (stone != null && canAct()) {
            refreshPreviews(stone);
        }
    }

    private void showRoundSnack() {
        playerInfoView.setSnackVisible(roundSnack != null);
        snackActionView.showSnack(roundSnack);
    }

    private void refreshPreviews(Stone stone) {
        Placement left = round.preview(stone, Side.LEFT);
        Placement right = chainMoves.isEmpty() && left != null ? null : round.preview(stone, Side.RIGHT);
        showPreview(leftEndPreview, left, previewPose(left, Side.LEFT, chainSizePercent));
        showPreview(rightEndPreview, right, previewPose(right, Side.RIGHT, chainSizePercent));
    }

    private boolean prepareHumanTurn() {
        int percent = chainSizePercent;
        while (!allPreviewsFit(percent)) {
            if (percent == MIN_CHAIN_PERCENT) {
                throw new IllegalStateException("As prévias não couberam na área de jogo.");
            }
            percent -= CHAIN_SCALE_STEP;
        }

        if (percent == chainSizePercent) {
            return false;
        }
        Map<Placement, Pose> poses = layoutChain(chainMoves, percent);
        chainSizePercent = percent;
        movingStone = true;
        cavaView.setTouchable(Touchable.disabled);
        passButton.setAvailable(false);
        applyChainLayout(poses, null);
        tilesLayer.addAction(Actions.sequence(
            Actions.delay(CHAIN_MOVE_DURATION),
            Actions.run(() -> {
                movingStone = false;
                refreshTurn();
            })
        ));
        return true;
    }

    private boolean allPreviewsFit(int percent) {
        for (Stone stone : round.hand(Player.HUMAN)) {
            Placement left = round.preview(stone, Side.LEFT);
            Placement right = chainMoves.isEmpty() && left != null ? null : round.preview(stone, Side.RIGHT);
            Pose leftPose = previewPose(left, Side.LEFT, percent);
            Pose rightPose = previewPose(right, Side.RIGHT, percent);
            if ((left != null && leftPose == null) || (right != null && rightPose == null)) {
                return false;
            }
            if (leftPose != null && rightPose != null && chainBody(leftPose).overlaps(chainBody(rightPose))) {
                return false;
            }
        }
        return true;
    }

    private Pose previewPose(Placement preview, Side side, int percent) {
        if (preview == null) {
            return null;
        }
        List<ChainMove> proposed = new ArrayList<>(chainMoves);
        proposed.add(new ChainMove(preview, side));
        Map<Placement, Pose> poses = layoutChain(proposed, percent);
        return poses == null ? null : poses.get(preview);
    }

    private void showPreview(DominoTile tile, Placement placement, Pose pose) {
        if (pose == null) {
            return;
        }
        tile.setValues(placement.stone.first, placement.stone.second);
        pose.applyTo(tile);
        tile.toFront();
        tile.setVisible(true);
    }

    private void playStone(Stone stone, Side side) {
        Player mover = round.turn();
        Placement placement = round.play(stone, side);
        if (placement == null) {
            return;
        }

        movingStone = true;
        selectStone(null);
        chainMoves.add(new ChainMove(placement, side));

        DominoTile tile = handActors.remove(stone);
        chainActors.put(placement, tile);
        tile.setValues(stone.first, stone.second);
        tile.setFaceDown(false);
        tile.setTouchable(Touchable.disabled);
        tile.toFront();

        cavaView.setTouchable(Touchable.disabled);
        passButton.setAvailable(false);
        layoutHand(mover);

        Map<Placement, Pose> poses = layoutChain(chainMoves, chainSizePercent);
        while (poses == null && chainSizePercent > MIN_CHAIN_PERCENT) {
            chainSizePercent -= CHAIN_SCALE_STEP;
            poses = layoutChain(chainMoves, chainSizePercent);
        }
        if (poses == null) {
            throw new IllegalStateException("A corrente não coube na área de jogo.");
        }
        applyChainLayout(poses, placement);
        Pose target = poses.get(placement);
        float duration = isTutorialGuided() ? 0.9f : CHAIN_MOVE_DURATION;
        tile.addAction(Actions.sequence(
            Actions.parallel(
                Actions.moveTo(target.x, target.y, duration, Interpolation.smooth),
                Actions.sizeTo(target.width, target.height, duration, Interpolation.smooth),
                Actions.rotateTo(target.rotation, duration, Interpolation.smooth)
            ),
            Actions.run(() -> {
                tableImpact.hit(
                    round.hand(mover).size(),
                    mover == Player.HUMAN
                );
                movingStone = false;
                refreshTurn();
            })
        ));
    }

    private void registerPassTap() {
        if (online) {
            registrarBatidaOnline();
            return;
        }

        if (!passButton.isVisible() || !canAct() || !round.canPass() || passButton.taps == 2) {
            return;
        }

        passButton.showTaps(passButton.taps + 1);
        playPassTap();

        if (passButton.taps == 2) {
            passButton.setTouchable(Touchable.disabled);
            passButton.addAction(Actions.sequence(
                Actions.delay(0.22f),
                Actions.run(this::finishPass)
            ));
        }
    }

    private void finishPass() {
        boolean passed = canAct() && round.pass();
        passButton.setAvailable(false);

        if (passed) {
            selectStone(null);
        }

        refreshTurn();
    }

    private void drawForCurrentPlayer() {
        Player player = round.turn();
        boolean useTorresmo = player == Player.HUMAN
            && torresmoArmed && canUseTorresmo();

        Stone stone = useTorresmo ? round.drawWithTorresmo() : round.draw();
        if (stone == null) {
            return;
        }

        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(drawSound, 0.65f);
        }

        if (player == Player.HUMAN) {
            humanDrewThisTurn = true;
        }

        if (useTorresmo) {
            torresmoArmed = false;
            snackUsed = true;
            snackActionView.showUsedSnack(Snack.TORRESMO);
        }

        selectStone(null);
        createHandActor(stone, player);
        handActors.get(stone).setBounds(CAVA_X + 70f * CAVA_SCALE, CAVA_Y + 30f * CAVA_SCALE, 44f, 82f);
        layoutHand(player);
        refreshTurn();

        if (useTorresmo && !round.isFinished()) {
            playerInfoView.setTurnPrompt(
                round.turn() == player ? "Escolha sua jogada" : "Sem encaixe"
            );
        }
    }

    private void playOpponentTurn() {
        if (movingStone || round.isFinished() || round.turn() != Player.OPPONENT) {
            return;
        }

        for (Stone stone : round.hand(Player.OPPONENT)) {
            if (round.preview(stone, Side.LEFT) != null) {
                playStone(stone, Side.LEFT);
                return;
            }
            if (round.preview(stone, Side.RIGHT) != null) {
                playStone(stone, Side.RIGHT);
                return;
            }
        }

        if (round.canDraw()) {
            drawForCurrentPlayer();
        } else if (round.pass()) {
            movingStone = true;
            playPassTap();

            tilesLayer.addAction(Actions.sequence(
                Actions.delay(0.18f),
                Actions.run(this::playPassTap),
                Actions.delay(0.22f),
                Actions.run(() -> {
                    movingStone = false;
                    refreshTurn();
                })
            ));
        }
    }

    private void refreshTurn() {
        if (online) {
            aplicarEstadoOnline(onlineState);
            return;
        }

        if (round.isFinished() && roundScored) {
            return;
        }

        Player currentTurn = round.turn();
        if (currentTurn != snackTurn) {
            choosingCoxinha = false;
            torresmoArmed = false;
            snackTurn = currentTurn;
            humanDrewThisTurn = false;
        }

        playerInfoView.setDisplayedCount(round.hand(Player.HUMAN).size());
        opponentInfoView.setDisplayedCount(round.hand(Player.OPPONENT).size());
        cavaView.setDisplayedCount(round.stockCount());
        cavaView.setVisible(round.stockCount() > 0);

        boolean human = canAct();
        if (human && prepareHumanTurn()) {
            return;
        }

        boolean opponent = entranceFinished && !movingStone && !round.isFinished()
            && round.turn() == Player.OPPONENT;
        playerInfoView.setActiveTurn(human);
        opponentInfoView.setActiveTurn(opponent);
        cavaView.setTouchable(human && !choosingCoxinha && round.canDraw() ? Touchable.enabled : Touchable.disabled);
        passButton.setAvailable(human && round.canPass());

        if (isTutorialGuided()) {
            return;
        }

        if (round.isFinished()) {
            showResult();
        } else if (opponent) {
            opponentInfoView.setTurnPrompt("Jogando...");
            tilesLayer.addAction(Actions.sequence(
                Actions.delay(0.45f),
                Actions.run(this::playOpponentTurn)
            ));
        } else if (human && choosingCoxinha) {
            playerInfoView.setTurnPrompt("Escolha a peça");
        } else if (human && torresmoArmed) {
            playerInfoView.setTurnPrompt("Cave uma pedra");
        } else if (human && round.canDraw()) {
            playerInfoView.setTurnPrompt("Toque na cava");
        } else if (human && round.canPass()) {
            playerInfoView.setTurnPrompt("Cava vazia");
        }
    }

    private void showResult() {
        clearEggReveal();
        snackActionView.setVisible(false);
        Player winner = round.winner();
        if (winner == Player.HUMAN) {
            humanCaps++;
        } else if (winner == Player.OPPONENT) {
            opponentCaps++;
        }

        boolean matchFinished = matchIsFinished();
        boolean showWinningBoard = winner != null && !round.isBlocked() && !matchFinished;
        boolean showClosedBoard = round.isBlocked() && !matchFinished;
        boolean showFinalSlam = matchFinished && winner == Player.HUMAN && !round.isBlocked();

        if (!showWinningBoard) {
            playerScoreView.setDisplayedScore(humanCaps);
            opponentScoreView.setDisplayedScore(opponentCaps);
        }

        roundScored = true;

        for (DominoTile tile : handActors.values()) {
            tile.setVisible(false);
        }
        if (!showWinningBoard && !showClosedBoard && !showFinalSlam) {
            for (DominoTile tile : chainActors.values()) {
                tile.setVisible(false);
            }
        }

        cavaView.setVisible(false);
        playerInfoView.setVisible(false);
        opponentInfoView.setVisible(false);

        if (matchFinished) {
            Runnable showVictory = () -> {
                for (DominoTile tile : chainActors.values()) {
                    tile.setVisible(false);
                }

                if (winner == Player.HUMAN) {
                    tableImpact.victoryPulse();
                }

                roundResultView.showMatchWinner(winner == Player.HUMAN, humanCaps, opponentCaps);
            };

            if (showFinalSlam) {
                playFinalSlam(showVictory);
            } else {
                showVictory.run();
            }

            return;
        }

        if (round.isBlocked()) {
            showRoundCounts(winner == null, winner == Player.HUMAN, round.handPoints(Player.HUMAN), round.handPoints(Player.OPPONENT));
        } else if (showWinningBoard) {
            boolean humanWon = winner == Player.HUMAN;
            roundResultView.showWinningPlay(humanWon);
            SequenceAction result = Actions.sequence(
                Actions.delay(1.5f),
                Actions.run(() -> {
                    playerScoreView.setDisplayedScore(humanCaps);
                    opponentScoreView.setDisplayedScore(opponentCaps);
                    roundResultView.showWinningCap(humanWon);

                    if (humanWon) {
                        playRoundVictorySound();
                    }
                }),
                Actions.delay(2f)
            );

            if (humanWon) {
                result.addAction(Actions.run(() -> {
                    humanCoins += 2;
                    showCoinReward();
                }));
                result.addAction(Actions.delay(2f));
            }

            finishRoundAfter(result);
            return;
        } else {
            roundResultView.showRoundWinner(winner == Player.HUMAN);

            if (winner == Player.HUMAN) {
                playRoundVictorySound();
            }
        }

        float delay = round.isBlocked() ? 4.5f : 3.5f;
        finishRoundAfter(Actions.sequence(Actions.delay(delay)));
    }

    private void previewFinalSlamDirect() {
        boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (Gdx.app.getType()
            != com.badlogic.gdx.Application.ApplicationType.Desktop
            || !alt
            || !Gdx.input.isKeyJustPressed(Input.Keys.B)
            || online
            || !isTutorialGuided()
            || tutorialStarted
            || !entranceFinished
            || movingStone
            || finalSlam.isActive()
            || torresmoDecision.isActive()
            || onlineRevealedTile != null
            || roundResultView.isVisible()
            || intervalView.isVisible()
            || stage.getActors().peek() != hudLayer) {
            return;
        }

        Group demo = new Group();
        tilesLayer.addActor(demo);

        List<DominoTile> samples = new ArrayList<>();

        for (int i = 0; i < 9; i++) {
            DominoTile tile = new DominoTile(
                dominoAssets,
                i % 7,
                (i + 1) % 7
            );

            tile.setSize(STONE_WIDTH, STONE_HEIGHT);
            tile.setRotation(i == 4 ? 0f : 90f);
            tile.setPosition(570f + i * 90f, 510f);

            demo.addActor(tile);
            samples.add(tile);
        }

        tutorialOverlay.setVisible(false);
        movingStone = true;

        finalSlamPreviewCleanup = () -> {
            demo.remove();

            movingStone = false;
            finalSlamPreviewCleanup = null;

            tutorialOverlay.setVisible(true);
        };

        finalSlam.play(
            samples,
            tableImpact::finalHit,
            () -> finalSlamPreviewCleanup.run()
        );
    }

    private boolean matchIsFinished() {
        return humanCaps >= CAPS_TO_WIN || opponentCaps >= CAPS_TO_WIN;
    }

    private static final float PLAY_LEFT = 526f;
    private static final float PLAY_RIGHT = 1420f;
    private static final float PLAY_BOTTOM = 240f;
    private static final float PLAY_TOP = 916f;


    private static final float OPENING_X = 974f;
    private static final float OPENING_Y = 542f;

    private static final float HUMAN_HAND_Y = 120f;
    private static final float OPPONENT_HAND_Y = 1000f;
    private static final float CAVA_X = 1314f;
    private static final float CAVA_Y = 864f;
    private static final float CAVA_SCALE = 0.86f;
    private static final Rectangle CAVA_AREA = new Rectangle(CAVA_X - 24f * CAVA_SCALE, CAVA_Y - 24f * CAVA_SCALE, 218f * CAVA_SCALE, 168f * CAVA_SCALE);
    private static final Rectangle OPPONENT_CAPS_AREA = new Rectangle(470f, 880f, 160f, 164f);

    private static final float BODY_WIDTH = STONE_WIDTH * 152f / 176f;
    private static final float BODY_LENGTH = STONE_HEIGHT * 297f / 328f;
    private static final float BODY_SHIFT = STONE_HEIGHT * 7.5f / 328f;
    private static final float PIP_OFFSET = STONE_HEIGHT * 30f / 164f;

    private static final int MIN_CHAIN_PERCENT = 10;
    private static final int CHAIN_SCALE_STEP = 5;
    private static final float CHAIN_MOVE_DURATION = 0.42f;

    private static Map<Placement, Pose> layoutChain(List<ChainMove> moves, int percent) {
        Map<Placement, Pose> poses = new IdentityHashMap<>();
        if (moves.isEmpty()) {
            return poses;
        }
        float scale = percent / 100f;
        Placement opening = moves.get(0).placement;
        float angle = opening.stone.isDouble() ? 0f : opening.stone.first == opening.left ? 90f : -90f;
        Pose center = chainPose(OPENING_X, OPENING_Y, angle, scale);
        poses.put(opening, center);

        ChainEnd left = new ChainEnd(opening, center, Direction.LEFT);
        ChainEnd right = new ChainEnd(opening, center, Direction.RIGHT);
        List<Rectangle> occupied = new ArrayList<>();
        occupied.add(CAVA_AREA);
        occupied.add(OPPONENT_CAPS_AREA);
        occupied.add(chainBody(center));

        for (int i = 1; i < moves.size(); i++) {
            ChainMove move = moves.get(i);
            ChainEnd end = move.side == Side.LEFT ? left : right;
            if (!extendChain(end, move, scale, occupied)) {
                return null;
            }
            poses.put(move.placement, end.pose);
            occupied.add(chainBody(end.pose));
        }
        return poses;
    }

    private static boolean extendChain(ChainEnd end, ChainMove move, float scale, List<Rectangle> occupied) {
        boolean bucha = move.placement.stone.isDouble();
        int incoming = move.side == Side.LEFT ? move.placement.right : move.placement.left;
        boolean firstIsIncoming = move.placement.stone.first == incoming;
        Rectangle previousBody = chainBody(end.pose);
        Direction direction = end.direction;
        float x = previousBody.x + previousBody.width / 2f;
        float y = previousBody.y + previousBody.height / 2f;
        float gap = 1.5f * scale;
        float halfAlong = (bucha ? BODY_WIDTH : BODY_LENGTH) * scale / 2f;
        float halfAcross = (bucha ? BODY_LENGTH : BODY_WIDTH) * scale / 2f;

        float straight = halfExtent(previousBody, direction) + gap + halfAlong;
        float angle = stoneAngle(direction, bucha, firstIsIncoming);
        float straightX = x + direction.x * straight;
        float straightY = y + direction.y * straight;
        Pose candidate = chainPose(straightX, straightY, angle, scale);
        float nextTurnOffset = bucha ? 0f
            : (PIP_OFFSET + (firstIsIncoming ? BODY_SHIFT : -BODY_SHIFT)) * scale;
        Direction preferred = preferredTurn(direction, move.side, x, y);
        float doubleHalfWidth = BODY_LENGTH * scale / 2f;
        boolean reserveCorner = direction.x != 0
            && Math.abs(straightY - OPENING_Y) <= BODY_WIDTH * scale;
        if (fitsOnTable(candidate, occupied)
            && (!reserveCorner || fitsDoubleAcross(straightX + direction.x * nextTurnOffset,
            straightY, preferred, doubleHalfWidth))) {
            end.place(move.placement, candidate, direction);
            return true;
        }

        boolean firstIsOutgoing = end.placement.stone.first
            == (move.side == Side.LEFT ? end.placement.left : end.placement.right);
        float outgoingOffset = end.placement.stone.isDouble() ? 0f
            : (PIP_OFFSET - (firstIsOutgoing ? BODY_SHIFT : -BODY_SHIFT)) * scale;
        for (Direction turn : new Direction[]{preferred, preferred.opposite()}) {
            angle = stoneAngle(turn, bucha, firstIsIncoming);

            // Na curva externa, a metade de entrada da peça nova toca a ponta antiga.
            float outward = halfExtent(previousBody, direction) + gap + halfAcross;
            float incomingOffset = bucha ? 0f : (PIP_OFFSET - (firstIsIncoming ? BODY_SHIFT : -BODY_SHIFT)) * scale;
            float turnX = x + direction.x * outward + turn.x * incomingOffset;
            float turnY = y + direction.y * outward + turn.y * incomingOffset;
            candidate = chainPose(turnX, turnY, angle, scale);
            if (!end.placement.stone.isDouble()
                && fitsDoubleAcross(turnX, turnY, turn, doubleHalfWidth)
                && fitsOnTable(candidate, occupied)) {
                end.place(move.placement, candidate, turn);
                return true;
            }

            // Junto ao friso, a próxima peça toca a lateral da metade que está livre.
            float inward = halfExtent(previousBody, turn) + gap + halfAlong;
            turnX = x + direction.x * outgoingOffset + turn.x * inward;
            turnY = y + direction.y * outgoingOffset + turn.y * inward;
            candidate = chainPose(turnX, turnY, angle, scale);
            if (fitsDoubleAcross(turnX, turnY, turn, doubleHalfWidth) && fitsOnTable(candidate, occupied)) {
                end.place(move.placement, candidate, turn);
                return true;
            }
        }
        return false;
    }

    private static boolean fitsDoubleAcross(float x, float y, Direction direction, float halfWidth) {
        // Reserva a largura da bucha transversal ao próximo trecho.
        return direction.x == 0
            ? x - halfWidth >= PLAY_LEFT && x + halfWidth <= PLAY_RIGHT
            : y - halfWidth >= PLAY_BOTTOM && y + halfWidth <= PLAY_TOP;
    }

    private static Direction preferredTurn(Direction direction, Side side, float x, float y) {
        if (direction.x == 0) {
            return x < OPENING_X ? Direction.RIGHT : Direction.LEFT;
        }
        if (Math.abs(y - OPENING_Y) <= BODY_WIDTH) {
            return side == Side.LEFT ? Direction.UP : Direction.DOWN;
        }
        return y < OPENING_Y ? Direction.UP : Direction.DOWN;
    }

    private static float halfExtent(Rectangle body, Direction direction) {
        return (direction.x == 0 ? body.height : body.width) / 2f;
    }

    private static float stoneAngle(Direction direction, boolean bucha, boolean firstIsIncoming) {
        if (direction.x != 0) {
            return bucha ? 0f : firstIsIncoming == (direction == Direction.RIGHT) ? 90f : -90f;
        }
        return bucha ? 90f : firstIsIncoming == (direction == Direction.DOWN) ? 0f : 180f;
    }

    private static boolean fitsOnTable(Pose pose, List<Rectangle> occupied) {
        Rectangle body = chainBody(pose);
        if (body.x < PLAY_LEFT || body.x + body.width > PLAY_RIGHT
            || body.y < PLAY_BOTTOM || body.y + body.height > PLAY_TOP) {
            return false;
        }
        for (Rectangle placed : occupied) {
            if (body.overlaps(placed)) {
                return false;
            }
        }
        return true;
    }

    private enum Direction {
        LEFT(-1, 0), RIGHT(1, 0), UP(0, 1), DOWN(0, -1);

        final int x;
        final int y;

        Direction(int x, int y) {
            this.x = x;
            this.y = y;
        }

        Direction opposite() {
            switch (this) {
                case LEFT: return RIGHT;
                case RIGHT: return LEFT;
                case UP: return DOWN;
                default: return UP;
            }
        }
    }

    private static final class ChainMove {
        final Placement placement;
        final Side side;

        ChainMove(Placement placement, Side side) {
            this.placement = placement;
            this.side = side;
        }
    }

    private static final class ChainEnd {
        Placement placement;
        Pose pose;
        Direction direction;

        ChainEnd(Placement placement, Pose pose, Direction direction) {
            place(placement, pose, direction);
        }

        void place(Placement placement, Pose pose, Direction direction) {
            this.placement = placement;
            this.pose = pose;
            this.direction = direction;
        }
    }

    private static Pose chainPose(float x, float y, float angle, float scale) {
        float shift = BODY_SHIFT * scale;
        float artX = angle == 90f ? -shift : angle == -90f ? shift : 0f;
        float artY = angle == 0f ? shift : angle == 180f ? -shift : 0f;
        float width = STONE_WIDTH * scale;
        float height = STONE_HEIGHT * scale;
        return new Pose(x - width / 2f - artX, y - height / 2f - artY, width, height, angle);
    }

    private static Rectangle chainBody(Pose pose) {
        float scale = pose.width / STONE_WIDTH;
        float shift = BODY_SHIFT * scale;
        boolean horizontal = Math.abs(pose.rotation) == 90f;
        float width = (horizontal ? BODY_LENGTH : BODY_WIDTH) * scale;
        float height = (horizontal ? BODY_WIDTH : BODY_LENGTH) * scale;
        float x = pose.x + pose.width / 2f;
        float y = pose.y + pose.height / 2f;
        x -= horizontal ? Math.copySign(shift, pose.rotation) : 0f;
        y += horizontal ? 0f : pose.rotation == 0f ? shift : -shift;
        return new Rectangle(x - width / 2f, y - height / 2f, width, height);
    }

    private void applyChainLayout(Map<Placement, Pose> poses, Placement moving) {
        for (Map.Entry<Placement, DominoTile> entry : chainActors.entrySet()) {
            if (entry.getKey() != moving) {
                Pose pose = poses.get(entry.getKey());
                DominoTile tile = entry.getValue();
                float rotation = tile.getRotation();
                float delta = (pose.rotation - rotation + 540f) % 360f - 180f;
                if (Math.abs(tile.getX() - pose.x) < 0.1f
                    && Math.abs(tile.getY() - pose.y) < 0.1f
                    && Math.abs(tile.getWidth() - pose.width) < 0.1f && Math.abs(delta) < 0.1f) {
                    continue;
                }
                tile.clearActions();
                tile.addAction(Actions.parallel(
                    Actions.moveTo(pose.x, pose.y, CHAIN_MOVE_DURATION, Interpolation.smooth),
                    Actions.sizeTo(pose.width, pose.height, CHAIN_MOVE_DURATION, Interpolation.smooth),
                    Actions.rotateTo(rotation + delta, CHAIN_MOVE_DURATION, Interpolation.smooth)
                ));
            }
        }
    }

    private static final class Pose {
        final float x;
        final float y;
        final float width;
        final float height;
        final float rotation;

        Pose(float x, float y, float width, float height, float rotation) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.rotation = rotation;
        }

        void applyTo(DominoTile tile) {
            tile.setBounds(x, y, width, height);
            tile.setRotation(rotation);
        }
    }

    private static final class PassButton extends Group implements Disposable {
        private static final float SIZE = 200f;
        private static final int FRAME_SIZE = 256;

        private final Texture texture;
        private final TextureRegionDrawable[] faces = new TextureRegionDrawable[3];
        private final Image face;
        private final Label count;

        private int taps;
        private boolean highlighted;

        PassButton(BitmapFont font) {
            setSize(SIZE, SIZE);
            texture = createTexture();

            for (int i = 0; i < faces.length; i++) {
                TextureRegion region = new TextureRegion(texture, i * FRAME_SIZE, 0, FRAME_SIZE, FRAME_SIZE);
                faces[i] = new TextureRegionDrawable(region);
            }

            face = new Image();
            face.setBounds(0f, 0f, SIZE, SIZE);
            face.setOrigin(Align.center);
            face.setTouchable(Touchable.disabled);
            addActor(face);

            Label.LabelStyle style = new Label.LabelStyle(font, Color.valueOf("234730"));
            Label title = new Label("PASSAR", style);
            title.setAlignment(Align.center);
            title.setBounds(0f, SIZE / 2f - 2f, SIZE, 28f);
            title.setTouchable(Touchable.disabled);
            addActor(title);

            count = new Label("", style);
            count.setAlignment(Align.center);
            count.setFontScale(0.8f);
            count.setBounds(0f, SIZE / 2f - 30f, SIZE, 24f);
            count.setTouchable(Touchable.disabled);
            addActor(count);

            showTaps(0);
        }

        void setAvailable(boolean available) {
            setVisible(available);

            if (!available) {
                clearActions();
                showTaps(0);
            }

            boolean canTap = available && taps < 2;

            setTouchable(canTap ? Touchable.enabled : Touchable.disabled);

            setHighlighted(canTap);
        }

        private void setHighlighted(boolean active) {
            if (highlighted == active) {
                return;
            }

            highlighted = active;

            face.clearActions();
            face.setScale(1f);

            if (active) {
                face.addAction(Actions.forever(
                    Actions.sequence(
                        Actions.scaleTo(1.06f, 1.06f, 0.65f, Interpolation.smooth),
                        Actions.scaleTo(1f, 1f, 0.65f, Interpolation.smooth)
                    )
                ));
            }
        }

        void showTaps(int taps) {
            this.taps = taps;
            face.setDrawable(faces[taps]);
            count.setText(taps == 0 ? "2 TOQUES" : taps + "/2");
        }

        @Override
        public Actor hit(float x, float y, boolean touchable) {
            float dx = x - SIZE / 2f;
            float dy = y - SIZE / 2f;
            float radius = 124f * SIZE / FRAME_SIZE;

            if (dx * dx + dy * dy > radius * radius) {
                return null;
            }

            return super.hit(x, y, touchable);
        }

        private static Texture createTexture() {
            Pixmap pixmap = new Pixmap(FRAME_SIZE * 3, FRAME_SIZE, Pixmap.Format.RGBA8888);
            try {
                pixmap.setBlending(Pixmap.Blending.None);

                for (int taps = 0; taps <= 2; taps++) {
                    drawFace(pixmap, taps);
                }

                Texture texture = new Texture(pixmap);
                texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                return texture;
            } finally {
                pixmap.dispose();
            }
        }

        private static void drawFace(Pixmap pixmap, int taps) {
            int centerX = taps * FRAME_SIZE + FRAME_SIZE / 2;
            int centerY = FRAME_SIZE / 2;
            Color cream = Color.valueOf("F0DCB2");
            Color gold = Color.valueOf("F5C54C");

            pixmap.setColor(Color.valueOf("3F2412"));
            pixmap.fillCircle(centerX, centerY, 124);
            pixmap.setColor(cream);
            pixmap.fillCircle(centerX, centerY, 115);
            pixmap.setColor(taps == 2 ? gold : Color.valueOf("80684B"));
            pixmap.fillCircle(centerX, centerY, 106);

            if (taps == 1) {
                pixmap.setColor(gold);

                for (int x = 0; x <= 106; x++) {
                    int extent = (int) Math.sqrt(106 * 106 - x * x);
                    pixmap.drawLine(centerX + x, centerY - extent,
                        centerX + x, centerY + extent);
                }
            }

            pixmap.setColor(cream);
            pixmap.fillCircle(centerX, centerY, 94);
        }

        @Override
        public void dispose() {
            texture.dispose();
        }
    }

    private BitmapFont createControlsFont() {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(
            Gdx.files.internal("fonts/NunitoSans-Regular.ttf")
        );
        try {
            FreeTypeFontGenerator.FreeTypeFontParameter config =
                new FreeTypeFontGenerator.FreeTypeFontParameter();
            config.size = 28;
            config.characters = FreeTypeFontGenerator.DEFAULT_CHARS
                + "áàâãéêíóôõúçÁÀÂÃÉÊÍÓÔÕÚÇ";
            config.minFilter = Texture.TextureFilter.Linear;
            config.magFilter = Texture.TextureFilter.Linear;
            return generator.generateFont(config);
        } finally {
            generator.dispose();
        }
    }

    @Override
    public void show() {
        if (entranceTime < ENTRANCE_DURATION && gameSettings.isSoundEffectsEnabled()) {
            GameAudio.setVolume(barAmbience, 0f);
            GameAudio.play(barAmbience);
        }
        updateEntrance();
        passButton.setAvailable(canAct() && round.canPass());

        Gdx.input.setInputProcessor(stage);
    }

    private void simulateReconnection() {
        if (!entranceFinished || round.isFinished() || matchSettings.isExitConfirmationOpen()) {
            return;
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.F6)) {
            matchSettings.openReconnection(stage, false);
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.F7)) {
            matchSettings.openReconnection(stage, true);
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.F8)) {
            matchSettings.closeReconnection();
        }
    }

    private MatchEndReason readMatchEndPreview() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.F4)) {
            return MatchEndReason.OPPONENT_LEFT;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F2)) {
            return MatchEndReason.OPPONENT_RECONNECT_EXPIRED;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F3)) {
            return MatchEndReason.OWN_RECONNECT_EXPIRED;
        }
        return null;
    }

    private void toggleClosedRoundPreview() {
        MatchEndReason endReason = readMatchEndPreview();
        boolean finalPreview = Gdx.input.isKeyJustPressed(Input.Keys.F11);
        boolean invitationPreview = Gdx.input.isKeyJustPressed(Input.Keys.F12);

        if (endReason == null && !finalPreview && !invitationPreview
            && !Gdx.input.isKeyJustPressed(Input.Keys.F9)) {
            return;
        }

        if (closedRoundPreview) {
            closeClosedRoundPreview();
            Gdx.input.setInputProcessor(stage);
            return;
        }

        if (!entranceFinished || movingStone || round.isFinished()
            || roundResultView.isVisible() || stage.getActors().peek() != hudLayer) {
            return;
        }

        boolean opponentWins = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);

        closedRoundPreview = true;
        stage.cancelTouchFocus();
        if (endReason != null) {
            roundResultView.showInterruptedMatch(endReason, 3, 2);
            Gdx.input.setInputProcessor(stage);
            return;
        }
        if (finalPreview || invitationPreview) {
            refuseRematchInPreview = finalPreview && !invitationPreview && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT));
            roundResultView.showMatchWinner(!opponentWins, opponentWins ? 3 : 5, opponentWins ? 5 : 3);

            if (invitationPreview) {
                roundResultView.showRematchInvitation(this::startAcceptedRematch);
            }

            Gdx.input.setInputProcessor(stage);
            return;
        }

        boolean coinPreview = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);

        if (coinPreview) {
            roundResultView.showWinningPlay(true);

            roundResultView.addAction(Actions.sequence(
                Actions.delay(0.30f),
                Actions.run(this::showCoinReward)
            ));

            Gdx.input.setInputProcessor(stage);
            return;
        }

        Gdx.input.setInputProcessor(null);
        boolean tiePreview = Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);

        if (tiePreview) {
            showRoundCounts(true, false, 15, 15);
        } else {
            showRoundCounts(false, !opponentWins, opponentWins ? 34 : 12, opponentWins ? 12 : 34);
        }
    }

    private boolean refuseRematchInPreview;

    private void closeClosedRoundPreview() {
        closedRoundPreview = false;
        refuseRematchInPreview = false;
        roundResultView.clearActions();
        roundResultView.setVisible(false);
        coinRewardSound.stop();
    }

    private boolean updateInterval(float delta) {
        if (intervalFade.getParent() != null) {
            intervalFade.act(delta);
            return true;
        }

        if (intervalView.isVisible()) {
            boolean closePreview = afterInterval == null && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);

            if (Gdx.input.isKeyJustPressed(Input.Keys.F6)) {
                stage.cancelTouchFocus();
                intervalView.setReconnecting(true);
            } else if (Gdx.input.isKeyJustPressed(Input.Keys.F8)) {
                intervalView.setReconnecting(false);
            }

            intervalView.act(delta);

            if (closePreview || (intervalView.isTimeUp() && !intervalView.isReconnecting())) {
                fadeInterval(() -> {
                    intervalView.setVisible(false);

                    Runnable resume = afterInterval;
                    afterInterval = null;
                    if (resume != null) {
                        resume.run();
                    }
                });
            }
            return true;
        }

        if (!Gdx.input.isKeyJustPressed(Input.Keys.F5)
            || !entranceFinished || movingStone || round.isFinished()
            || closedRoundPreview || roundResultView.isVisible()
            || stage.getActors().peek() != hudLayer) {
            return false;
        }

        boolean fullBalance = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
        boolean alreadyBought = Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
            || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);

        boolean refuseOrder = fullBalance && alreadyBought;
        Set<IntervalView.Snack> previewHistory = EnumSet.noneOf(IntervalView.Snack.class);

        if (alreadyBought && !refuseOrder) {
            previewHistory.add(IntervalView.Snack.OVO);
        }

        int previewBalance = !refuseOrder && (fullBalance || alreadyBought) ? 4 : 2;
        openInterval(previewBalance, previewHistory, false, refuseOrder, null);
        return true;
    }

    private boolean foiPasseAdversarioOnline(EstadoJogoResponse anterior, EstadoJogoResponse atual) {
        return anterior != null
            && !onlinePlayerName.equals(anterior.getJogadorDaVez())
            && !anterior.getJogadorDaVez().equals(atual.getJogadorDaVez())
            && anterior.getPecasBaralho() == atual.getPecasBaralho()
            && anterior.getMinhaMaoList().equals(atual.getMinhaMaoList())
            && anterior.getPecasMesaList().equals(atual.getPecasMesaList())
            && anterior.getJogadoresList().equals(atual.getJogadoresList());
    }

    private void renderOnline(float delta) {
        float dt = Math.max(0f, delta);
        float previousEntranceTime = entranceTime;

        entranceTime = Math.min(entranceTime + dt, PREPARATION_END);

        if (previousEntranceTime < ENTRANCE_DURATION && entranceTime >= ENTRANCE_DURATION) {
            playShuffleSound();
        }

        if (previousEntranceTime < BAR_AMBIENCE_END && entranceTime >= BAR_AMBIENCE_END) {
            GameAudio.stop(barAmbience);
        }

        updateEntrance();
        playDealSounds(previousEntranceTime);

        if (!entranceFinished && entranceTime >= PREPARATION_END) {
            entranceFinished = true;
            refreshTurn();
        }

        ScreenUtils.clear(0f, 0f, 0f, 1f);
        stage.getViewport().apply();
        stage.act(dt);
        atualizarLojaOnline();

        boolean ready = entranceTime >= PREPARATION_END;
        boolean comandaFinal = roundResultView.isFinalReceiptVisible();
        boolean lojaAberta = intervalView.isVisible();

        tilesLayer.setVisible(ready && !comandaFinal && !lojaAberta);
        hudLayer.setVisible(ready || lojaAberta);
        gameHud.setVisible(!comandaFinal && !lojaAberta);

        onlineHandsView.setVisible(
            !onlineShowingResult
                && !onlineFinalShown
                && !lojaAberta
        );

        redistributionMessage.setVisible(false);
        atualizarPetiscosOnline();
        atualizarPreparacaoOnline();
        atualizarTelaTorresmoOnline();
        refreshOnlinePreviews();
        atualizarControlesOnline();
        atualizarAvisoConexaoOnline();

        tableImpact.draw(stage, tableImage, tilesLayer, dt, isTableAmbienceAllowed());
    }

    public void showDisconnectionNotice(String title, String message, Runnable onReturn) {
        finalSlam.cancel();
        onlineFinalSlamPending = false;

        animatingLastOnlineStone = false;
        afterLastOnlineStone = null;

        onlineShowingEndNotice = false;
        onlineShowingResult = false;
        onlineFinalShown = true;

        entranceFinished = true;
        entranceTime = PREPARATION_END;
        movingStone = false;

        matchSettings.close();

        intervalFade.clearActions();
        intervalFade.remove();
        intervalView.closeOnline();
        afterInterval = null;

        torresmoDecision.cancel();
        limparAnimacaoTorresmoOnline();
        clearEggReveal();

        tableImpact.stop();
        GameAudio.stop(barAmbience);
        shuffleSound.stop();
        dealSound.stop();
        roundVictorySound.stop();
        coinRewardSound.stop();

        bloquearInteracaoOnline();
        onlineHandsView.setVisible(false);

        hudLayer.setVisible(true);
        hudLayer.toFront();
        roundResultView.toFront();
        roundResultView.showDisconnectionNotice(title, message, onReturn);
    }

    @Override
    public void render(float delta) {
        if (online) {
            renderOnline(delta);
            return;
        }

        float dt = Math.min(delta, 1f / 30f);

        float previousEntranceTime = entranceTime;
        entranceTime = Math.min(entranceTime + dt, PREPARATION_END);
        if (previousEntranceTime < ENTRANCE_DURATION && entranceTime >= ENTRANCE_DURATION) {
            playShuffleSound();
        }

        if (previousEntranceTime < BAR_AMBIENCE_END && entranceTime >= BAR_AMBIENCE_END) {
            GameAudio.stop(barAmbience);
        }

        updateEntrance();
        playDealSounds(previousEntranceTime);

        if (!entranceFinished && entranceTime >= PREPARATION_END) {
            entranceFinished = true;

            if (redistributingTie) {
                redistributingTie = false;
                for (DominoTile tile : handActors.values()) {
                    tile.setVisible(true);
                }
            }

            refreshTurn();
        }

        ScreenUtils.clear(0f, 0f, 0f, 1f);

        stage.getViewport().apply();

        if (isTutorialGuided()) {
            stage.act(dt);
            updateTutorial();
            tutorialOverlay.act(0f);
        } else if (!updateInterval(delta)) {
            toggleClosedRoundPreview();
            previewEgg();
            previewOtherSnacks();

            if (closedRoundPreview) {
                roundResultView.act(dt);
            } else {
                if (Gdx.input.isKeyJustPressed(Input.Keys.F10)
                    && entranceFinished && !movingStone && !round.isFinished()
                    && !roundResultView.isVisible() && stage.getActors().peek() == hudLayer) {
                    startTieRedistribution(roundOpeningPreference);
                }

                simulateReconnection();

                if (!matchSettings.isExitConfirmationOpen() && !matchSettings.isReconnectionOpen()) {
                    stage.act(dt);
                }
            }
        }

        boolean readyToPlay = entranceTime >= PREPARATION_END;
        boolean showRedistribution = redistributingTie && !readyToPlay;
        boolean showFinalReceipt = roundResultView.isFinalReceiptVisible();
        boolean showInterval = intervalView.isVisible();

        tilesLayer.setVisible(!showFinalReceipt && !showInterval && (readyToPlay || showRedistribution));
        hudLayer.setVisible(readyToPlay);
        gameHud.setVisible(!showFinalReceipt && !showInterval);

        previewFinalSlamDirect();
        previewTorresmoDirect();
        previewEggDirect();
        updateEggReveal(delta);

        redistributionMessage.setVisible(showRedistribution);
        snackActionView.setButtonEnabled(canUseEgg() || canUseCoxinha() || canUseTorresmo());
        tableImpact.draw(stage, tableImage, tilesLayer, dt, isTableAmbienceAllowed());
    }

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }

        viewport.update(width, height, true);

        viewport.cover(seatedBackground);
        viewport.cover(floorBackground);
        viewport.cover(intervalFade);

        updateEntrance();
        layoutSideControls();

        roundResultView.resize(viewport);
        intervalView.resize(viewport);
        torresmoDecision.resize(viewport);
    }

    @Override
    public void hide() {
        finalSlam.cancel();
        onlineFinalSlamPending = false;

        if (finalSlamPreviewCleanup != null) {
            finalSlamPreviewCleanup.run();
        }

        torresmoDecision.cancel();

        if (torresmoPreviewCleanup != null) {
            torresmoPreviewCleanup.run();
        }

        onlineShowingEndNotice = false;
        onlineLastMoveBoard = null;
        onlineLastMoveRound = -1;
        animatingLastOnlineStone = false;
        afterLastOnlineStone = null;
        tableImpact.stop();
        GameAudio.stop(barAmbience);
        limparAnimacaoTorresmoOnline();
        shuffleSound.stop();
        dealSound.stop();
        drawSound.stop();
        passTapSound.stop();
        roundVictorySound.stop();
        coinRewardSound.stop();
        snackPurchaseSound.stop();

        clearEggReveal();
        if (closedRoundPreview) {
            closeClosedRoundPreview();
        }

        if (Gdx.input.getInputProcessor() == stage) {
            Gdx.input.setInputProcessor(null);
        }
        passButton.setAvailable(false);
        intervalView.setVisible(false);
        afterInterval = null;
        intervalFade.clearActions();
        intervalFade.remove();
        matchSettings.close();
    }

    @Override
    public void dispose() {
        hide();

        if (tutorialOverlay != null) {
            tutorialOverlay.dispose();
        }

        torresmoDecision.dispose();
        tableImpact.dispose();
        GameAudio.dispose(snackPurchaseSound);
        GameAudio.dispose(coinRewardSound);
        GameAudio.dispose(roundVictorySound);
        GameAudio.dispose(passTapSound);
        GameAudio.dispose(drawSound);
        GameAudio.dispose(dealSound);
        GameAudio.dispose(shuffleSound);
        GameAudio.dispose(barAmbience);
        stage.dispose();
        roundResultView.dispose();
        intervalView.dispose();
        snackActionView.dispose();
        controlsFont.dispose();
        passButton.dispose();
        playerInfoView.dispose();
        opponentInfoView.dispose();
        playerScoreView.dispose();
        opponentScoreView.dispose();
        backgroundTexture.dispose();
        seatedTexture.dispose();
        floorTexture.dispose();
        tableTexture.dispose();
        dominoAssets.dispose();
        cavaView.dispose();
        matchSettings.dispose();
        matchButtons.dispose();
        dealCavaView.dispose();
    }

    private boolean isTutorialGuided() {
        return tutorialMode;
    }

    private void setupTutorial(Runnable onLeaveMatch) {
        tutorialExitAction = onLeaveMatch;

        tutorialHandFocus = new Actor();
        tutorialHandFocus.setTouchable(Touchable.disabled);
        gameHud.addActor(tutorialHandFocus);

        tutorialOverlay = new TutorialOverlay(() -> {
            onUiClick.run();
            tutorialExitAction.run();
        });

        tutorialOverlay.resize(viewport);
        hudLayer.addActor(tutorialOverlay);

        showTutorialIntro(0);
    }

    private void showTutorialIntro(int step) {
        if (step >= 4) {
            beginTutorialLesson(Lesson.OPENING);
            return;
        }

        String[] headings = {
            "BEM-VINDO À MESA",
            "SUAS PEDRAS",
            "OS NOMES DO DOMINÓ",
            "QUEM COMEÇA?"
        };

        String[] messages = {
            "Conheça a mesa, as jogadas e os petiscos do Desce Uma. "
                + "Você avança no seu ritmo, com exemplos guiados.",

            "Na partida, cada jogador recebe sete pedras. "
                + "Cada pedra tem duas metades. "
                + "Vamos usar alguns exemplos para aprender.",

            "Branca (0), ás (1), duque (2), terno (3), "
                + "quadra (4), quina (5) e sena (6).",

            "Na primeira rodada, abre quem tem a maior bucha distribuída. "
                + "A sena é a maior. "
                + "Depois, quem venceu abre a próxima rodada."
        };

        updateTutorialHandFocus();

        Actor target = step == 1
            ? tutorialHandFocus
            : step == 3
            ? handActors.get(tutorialExpectedStone())
            : null;

        tutorialOverlay.showExplanation(
            headings[step], messages[step], target
        );

        tutorialContinue(
            step == 0 ? "COMEÇAR" : "PRÓXIMA ETAPA",
            () -> showTutorialIntro(step + 1)
        );
    }

    private void updateTutorialHandFocus() {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        for (Stone stone : round.hand(Player.HUMAN)) {
            DominoTile tile = handActors.get(stone);

            if (tile == null) {
                continue;
            }

            minX = Math.min(minX, tile.getX());
            minY = Math.min(minY, tile.getY());

            maxX = Math.max(
                maxX, tile.getX() + tile.getWidth()
            );

            maxY = Math.max(
                maxY, tile.getY() + tile.getHeight()
            );
        }

        if (minX != Float.POSITIVE_INFINITY) {
            tutorialHandFocus.setBounds(
                minX, minY,
                maxX - minX, maxY - minY
            );
        }
    }

    private void installTutorialBoard() {
        int index = 0;

        for (Placement placement : round.chain()) {
            Side side = index++ == 0
                ? Side.LEFT : Side.RIGHT;

            chainMoves.add(
                new ChainMove(placement, side)
            );

            DominoTile tile = new DominoTile(
                dominoAssets,
                placement.stone.first,
                placement.stone.second
            );

            tile.setTouchable(Touchable.disabled);

            chainActors.put(placement, tile);
            tilesLayer.addActor(tile);
        }

        Map<Placement, Pose> poses =
            layoutChain(chainMoves, chainSizePercent);

        if (poses == null) {
            throw new IllegalStateException(
                "Não foi possível montar a mesa do tutorial."
            );
        }

        for (
            Map.Entry<Placement, DominoTile> entry
            : chainActors.entrySet()
        ) {
            poses.get(entry.getKey())
                .applyTo(entry.getValue());
        }
    }

    private void beginTutorialLesson(Lesson lesson) {
        tutorialLesson = lesson;
        tutorialStarted = true;
        tutorialAwaitingNext = false;
        tutorialOpponentScheduled = false;
        tutorialHintKey = null;

        movingStone = false;
        startRound(null);

        tutorialInitialStock = round.stockCount();
        tutorialInitialChain = round.chain().size();

        updateTutorial();
        tutorialOverlay.act(0f);
    }

    private void updateTutorial() {
        if (!isTutorialGuided()
            || !tutorialStarted
            || tutorialAwaitingNext
            || movingStone
            || tutorialOpponentScheduled) {
            return;
        }

        if (round.chain().size() > tutorialInitialChain) {
            if (tutorialLesson == Lesson.OPENING
                && round.turn() == Player.OPPONENT) {

                if (tutorialHint(
                    "opponent",
                    "VEZ DO ADVERSÁRIO",
                    "Agora é a vez do outro jogador. "
                        + "Veja uma resposta de exemplo.",
                    opponentInfoView
                )) {
                    tutorialOverlay.showExplanation(
                        "VEZ DO ADVERSÁRIO",
                        "Agora é a vez do outro jogador. "
                            + "Veja uma resposta de exemplo.",
                        opponentInfoView
                    );

                    tutorialContinue(
                        "VER JOGADA",
                        this::scheduleTutorialOpponent
                    );
                }

                return;
            }

            completeTutorialLesson();
            return;
        }

        if (tutorialLesson == Lesson.PASSING) {
            if (round.turn() != Player.HUMAN) {
                completeTutorialLesson();
                return;
            }

            String message = passButton.taps == 0
                ? "A cava está vazia e nenhuma pedra sua encaixa. "
                + "Toque duas vezes em PASSAR."
                : passButton.taps == 1
                ? "Uma batida! Toque mais uma vez para passar."
                : "Passando a vez...";

            playerInfoView.setTurnPrompt(
                passButton.taps == 1
                    ? "Mais um toque"
                    : "Toque em passar"
            );

            tutorialHint(
                "pass-" + passButton.taps,
                "PASSAR A VEZ",
                message,
                passButton
            );

            return;
        }

        if (tutorialLesson == Lesson.DRAWING
            && round.stockCount() == tutorialInitialStock) {

            tutorialHint(
                "draw",
                "HORA DE CAVAR",
                "Nenhuma pedra sua encaixa. "
                    + "Toque na cava para comprar uma pedra.",
                cavaView
            );

            return;
        }

        Stone expected = tutorialExpectedStone();

        if (expected == null) {
            throw new IllegalStateException(
                "A peça esperada não está na mão do tutorial."
            );
        }

        if (selectedStone == expected) {
            Actor preview = leftEndPreview.isVisible()
                ? leftEndPreview
                : rightEndPreview;

            tutorialHint(
                "place",
                "COLOQUE NA MESA",
                tutorialLesson == Lesson.OPENING
                    ? "Toque no encaixe transparente "
                    + "para colocar a bucha de sena na mesa."
                    : "Toque no encaixe transparente. "
                    + "A quina encontra a outra quina.",
                preview
            );

            return;
        }

        String message;

        switch (tutorialLesson) {
            case OPENING:
                message =
                    "As duas metades iguais formam uma bucha. "
                        + "Esta é a bucha de sena (6|6). "
                        + "Toque nela para selecionar.";
                break;

            case DRAWING:
                message =
                    "A pedra comprada tem branca (0) e quina (5). "
                        + "O lado de quina encaixa na mesa. "
                        + "Selecione a pedra.";
                break;

            case LAST_STONE:
                message =
                    "Falta uma pedra! "
                        + "Selecione a pedra com duque (2) e quina (5) "
                        + "para encerrar este exemplo de rodada.";
                break;

            default:
                message =
                    "Uma ponta da mesa é quina (5). "
                        + "Selecione a pedra com duque (2) e quina (5).";
                break;
        }

        tutorialHint(
            "select",
            "SUA VEZ",
            message,
            handActors.get(expected)
        );
    }

    private void scheduleTutorialOpponent() {
        tutorialOpponentScheduled = true;

        tutorialOverlay.showExplanation(
            "VEZ DO ADVERSÁRIO",
            "Ele vai ligar o lado de sena à sena da mesa. "
                + "Observe a pedra.",
            opponentInfoView
        );

        hudLayer.addAction(
            Actions.sequence(
                Actions.delay(0.9f),
                Actions.run(() -> {
                    if (tutorialOverlay.getStage() == null
                        || tutorialAwaitingNext
                        || tutorialLesson != Lesson.OPENING) {
                        return;
                    }

                    tutorialOpponentScheduled = false;

                    Stone stone =
                        round.hand(Player.OPPONENT).get(0);

                    Side side =
                        round.preview(stone, Side.LEFT) != null
                            ? Side.LEFT
                            : Side.RIGHT;

                    playStone(stone, side);

                    tutorialOverlay.showExplanation(
                        "VEZ DO ADVERSÁRIO",
                        "O lado de sena encontra a sena da mesa. "
                            + "A nova ponta é quina (5).",
                        lastTutorialPlacementActor()
                    );
                })
            )
        );
    }

    private Actor lastTutorialPlacementActor() {
        if (chainMoves.isEmpty()) {
            return null;
        }

        return chainActors.get(
            chainMoves.get(chainMoves.size() - 1).placement
        );
    }

    private Stone tutorialExpectedStone() {
        int first = tutorialLesson == Lesson.OPENING
            ? 6
            : tutorialLesson == Lesson.DRAWING ? 0 : 2;

        int second =
            tutorialLesson == Lesson.OPENING ? 6 : 5;

        for (Stone stone : round.hand(Player.HUMAN)) {
            if ((stone.first == first
                && stone.second == second)
                || (stone.first == second
                && stone.second == first)) {
                return stone;
            }
        }

        return null;
    }

    private boolean tutorialHint(
        String key,
        String heading,
        String message,
        Actor target
    ) {
        if (key.equals(tutorialHintKey)) {
            return false;
        }

        tutorialHintKey = key;

        tutorialOverlay.showStep(
            heading, message, target
        );

        return true;
    }

    private void tutorialContinue(
        String text,
        Runnable action
    ) {
        tutorialOverlay.showContinue(text, () -> {
            if (tutorialTransitionPending) {
                return;
            }

            tutorialTransitionPending = true;

            Gdx.app.postRunnable(() -> {
                tutorialTransitionPending = false;

                if (isTutorialGuided()
                    && tutorialOverlay.getStage() != null) {
                    action.run();
                }
            });
        });
    }

    private void completeTutorialLesson() {
        tutorialAwaitingNext = true;

        String[] headings = {
            "DE VOLTA A VOCÊ",
            "BOM ENCAIXE!",
            "PEDRA NA MESA!",
            "VEZ PASSADA",
            "RODADA SUA!"
        };

        String[] messages = {
            "A pedra do adversário ficou na mesa "
                + "e a vez voltou para você. "
                + "Confira o encaixe antes de avançar.",

            "A quina encontrou a quina. "
                + "O lado livre da pedra passa a ser "
                + "uma das pontas da mesa.",

            "A compra trouxe uma pedra com encaixe. "
                + "Você selecionou e jogou pelo lado de quina.",

            "Duas batidas confirmam a passagem. "
                + "O adversário recebe a vez de jogar.",

            "Ficar sem pedras vence a rodada "
                + "e rende uma tampinha. "
                + "O placar registra as rodadas vencidas."
        };

        boolean last =
            tutorialLesson == Lesson.LAST_STONE;

        if (last) {
            humanCaps = 1;
            roundScored = true;

            playerScoreView.setDisplayedScore(humanCaps);
            playRoundVictorySound();
        }

        Actor target = last
            ? playerScoreView
            : tutorialLesson == Lesson.PASSING
            ? opponentInfoView
            : lastTutorialPlacementActor();

        tutorialOverlay.showExplanation(
            headings[tutorialLesson.ordinal()],
            messages[tutorialLesson.ordinal()],
            target
        );

        if (last) {
            tutorialContinue(
                "ENTENDER O RESULTADO",
                () -> showTutorialResult(0)
            );
        } else {
            Lesson next =
                Lesson.values()[tutorialLesson.ordinal() + 1];

            tutorialContinue(
                "PRÓXIMA ETAPA",
                () -> beginTutorialLesson(next)
            );
        }
    }

    private void showTutorialResult(int step) {
        if (step >= 3) {
            beginTutorialShop();
            return;
        }

        String[] headings = {
            "MESA FECHADA",
            "E SE EMPATAR?",
            "VENCER A PARTIDA"
        };

        String[] messages = {
            "Quando os dois ficam sem jogada, a mesa fecha. "
                + "A menor soma de pontos nas pedras da mão "
                + "vence a rodada.",

            "Se a contagem da mesa fechada empatar, "
                + "ninguém ganha a tampinha. "
                + "A rodada é repetida.",

            "Cada rodada vencida vale uma tampinha. "
                + "Quem alcançar a meta da partida primeiro vence. "
                + "Agora vamos conhecer a loja."
        };

        tutorialOverlay.showExplanation(
            headings[step],
            messages[step],
            step == 2 ? playerScoreView : null
        );

        tutorialContinue(
            step == 2
                ? "CONHECER A LOJA"
                : "PRÓXIMA ETAPA",
            () -> showTutorialResult(step + 1)
        );
    }

    private void beginTutorialShop() {
        tutorialAwaitingNext = true;
        stage.cancelTouchFocus();

        intervalView.openTutorial(
            snack -> Gdx.app.postRunnable(() -> {
                if (tutorialOverlay.getStage() != null
                    && tutorialShopStep == 6) {
                    showTutorialShopStep(7);
                }
            })
        );

        intervalView.resize(viewport);
        showTutorialShopStep(0);
    }

    private void showTutorialShopStep(int step) {
        tutorialShopStep = step;

        Actor target = null;
        String heading;
        String message;

        switch (step) {
            case 0:
                heading = "UMA PAUSA NO BALCÃO";
                message =
                    "Em alguns intervalos entre rodadas, "
                        + "a loja abre para comprar petiscos. "
                        + "Aqui vamos fazer um pedido de demonstração.";
                break;

            case 1:
                heading = "SUAS MOEDAS";
                message =
                    "Vencer rodadas rende moedas "
                        + "para gastar na loja. "
                        + "Neste exemplo você recebeu seis moedas "
                        + "para experimentar uma compra.";
                target =
                    intervalView.getTutorialBalanceTarget();
                break;

            case 2:
                heading = "OLHO NO RELÓGIO";
                message =
                    "Na partida, o relógio limita a visita à loja. "
                        + "No tutorial, ele fica pausado "
                        + "para você ler com calma.";
                target =
                    intervalView.getTutorialTimerTarget();
                break;

            case 3:
                heading = "OVO COLORIDO";
                message =
                    "No início da sua vez, antes de jogar ou cavar, "
                        + "revele uma pedra aleatória do adversário "
                        + "por cinco segundos. Só você vê.";
                target =
                    intervalView.getTutorialSnackTarget(Snack.OVO);
                break;

            case 4:
                heading = "COXINHA";
                message =
                    "No início da sua vez, antes de jogar ou cavar, "
                        + "escolha uma pedra da mão para trocar "
                        + "por uma pedra aleatória da cava.";
                target =
                    intervalView.getTutorialSnackTarget(Snack.COXINHA);
                break;

            case 5:
                heading = "TORRESMO";
                message =
                    "Sem encaixe, ative antes de cavar. "
                        + "Você retira uma pedra. "
                        + "Se ela não encaixar, sua vez termina.";
                target =
                    intervalView.getTutorialSnackTarget(Snack.TORRESMO);
                break;

            case 6:
                intervalView.showTutorialOrder(Snack.OVO);

                tutorialOverlay.showStep(
                    "FAÇA UM PEDIDO",
                    "Confira o efeito e o preço. "
                        + "Toque em COMPRAR "
                        + "para usar as moedas deste exemplo.",
                    intervalView.getTutorialOrderTarget()
                );
                return;

            case 7:
                heading = "PEDIDO CONFIRMADO";
                message =
                    "Você pode comprar um petisco por intervalo. "
                        + "Ele fica reservado para a próxima rodada.";
                target =
                    intervalView.getTutorialOrderTarget();
                break;

            case 8:
                intervalView.setVisible(false);
                gameHud.setVisible(true);
                tilesLayer.setVisible(true);

                roundSnack = Snack.OVO;
                snackUsed = false;

                showRoundSnack();
                layoutSideControls();

                heading = "SEU PETISCO NA MESA";
                message =
                    "Na sua vez, toque em qualquer lugar desta faixa "
                        + "para ativar o petisco, "
                        + "quando o efeito estiver disponível.";

                target = snackActionView.findActor(
                    "barra-petisco"
                );
                break;

            case 9:
                snackUsed = true;
                snackActionView.showUsedEgg();

                heading = "JÁ FOI USADO";
                message =
                    "Depois do uso, toda a faixa fica cinza. "
                        + "Esse petisco não pode ser ativado "
                        + "novamente na rodada.";

                target = snackActionView.findActor(
                    "barra-petisco"
                );
                break;

            default:
                heading = "PRONTO PARA A MESA!";
                message =
                    "Você já conhece as jogadas, o placar e os petiscos. "
                        + "Volte ao menu para criar uma mesa "
                        + "ou entrar com o código de outra pessoa.";
                break;
        }

        tutorialOverlay.showExplanation(
            heading, message, target
        );

        if (step >= 10) {
            tutorialContinue(
                "FINALIZAR",
                this::finishTutorial
            );
        } else {
            tutorialContinue(
                step == 9
                    ? "CONCLUIR"
                    : "PRÓXIMA ETAPA",
                () -> showTutorialShopStep(step + 1)
            );
        }
    }

    private void finishTutorial() {
        gameSettings.setTutorialCompleted(true);

        stage.cancelTouchFocus();
        intervalView.setVisible(false);
        tutorialOverlay.setVisible(false);

        tutorialExitAction.run();
    }
}
