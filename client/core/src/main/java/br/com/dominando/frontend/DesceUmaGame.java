package br.com.dominando.frontend;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;

import br.com.dominando.frontend.settings.GameSettings;

import br.com.dominando.frontend.screens.OpeningScreen;
import br.com.dominando.frontend.screens.PairingScreen;
import br.com.dominando.frontend.screens.WaitingScreen;
import br.com.dominando.frontend.screens.MatchIntroScreen;
import br.com.dominando.frontend.screens.MatchScreen;
import br.com.dominando.frontend.screens.GameModesScreen;

import br.com.dominando.frontend.audio.GameAudio;
import br.com.dominando.frontend.audio.TableAmbience;

import br.com.dominando.frontend.network.ClienteJogo;

import br.com.dominando.frontend.ui.IntervalView.Snack;

import br.com.dominando.grpc.EstadoJogoResponse;
import br.com.dominando.grpc.LadoJogada;
import br.com.dominando.grpc.TipoPetiscoMensagem;
import br.com.dominando.grpc.FasePartidaMensagem;
import br.com.dominando.grpc.MotivoEncerramentoMensagem;

import io.grpc.Status;


public class DesceUmaGame extends Game {

    private OpeningScreen openingScreen;
    private PairingScreen pairingScreen;
    private WaitingScreen waitingScreen;
    private MatchIntroScreen matchIntroScreen;
    private MatchScreen matchScreen;
    private GameModesScreen gameModesScreen;

    private GameSettings gameSettings;
    private Music menuMusic;
    private Sound uiClickSound;
    private boolean menuMusicStarted;

    private ClienteJogo clienteJogo;
    private String codigoSala;
    private String tokenJogador;
    private String nomeJogador;
    private boolean criadorSala;

    private float tempoConsultaSala;
    private boolean consultaSalaEmAndamento;
    private boolean consultaSalaSuspensa;

    private boolean salaPodeIniciar;
    private boolean iniciandoPartida;
    private boolean partidaIniciada;

    private EstadoJogoResponse ultimoEstadoJogo;
    private boolean acompanhandoJogo;
    private boolean falhaStreamingDefinitiva;
    private float tempoReconexaoStreaming;

    private float tempoVerificacaoConexao;
    private boolean verificacaoConexaoEmAndamento;
    private boolean conexaoInterrompida;
    private boolean heartbeatConfirmado;

    private int versaoSessao;

    private TableAmbience tableAmbience;

    private volatile boolean primeiroQuadroPronto;

    private MatchScreen tutorialScreen;

    public boolean isPrimeiroQuadroPronto() {
        return primeiroQuadroPronto;
    }

    @Override
    public void create() {
        gameSettings = new GameSettings();
        GameAudio.init(gameSettings);
        clienteJogo = new ClienteJogo("overtime-cinema-untidy.ngrok-free.dev", 443, true);
        uiClickSound = GameAudio.newSound(Gdx.files.internal("audio/clique-botao.wav"));
        menuMusic = Gdx.audio.newMusic(Gdx.files.internal("audio/samba-menu-loop.ogg"));
        menuMusic.setLooping(true);
        openingScreen = new OpeningScreen(() -> Gdx.app.postRunnable(this::showGameModes));
        openingScreen.setOnTutorial(() -> Gdx.app.postRunnable(this::showTutorial));
        setScreen(openingScreen);
        tableAmbience = new TableAmbience(gameSettings);
    }

    private void showGameModes() {
        if (gameModesScreen == null) {
            gameModesScreen = new GameModesScreen(
                () -> Gdx.app.postRunnable(this::showOpening),
                () -> Gdx.app.postRunnable(this::showPairing),
                this::playUiClickSound);
        }

        setScreen(gameModesScreen);
    }

    private void showTutorial() {
        if (tutorialScreen != null) {
            return;
        }

        tutorialScreen = new MatchScreen(() -> Gdx.app.postRunnable(this::leaveTutorial), this::playUiClickSound, null, null, true);
        setScreen(tutorialScreen);
    }

    private void leaveTutorial() {
        MatchScreen previous = tutorialScreen;

        if (previous == null || getScreen() != previous) {
            return;
        }

        setScreen(openingScreen);
        tutorialScreen = null;
        previous.dispose();
    }

    private void showPairing() {
        versaoSessao++;
        clienteJogo.pararAcompanhamento();
        tempoVerificacaoConexao = 0f;
        verificacaoConexaoEmAndamento = false;
        conexaoInterrompida = false;
        acompanhandoJogo = false;
        ultimoEstadoJogo = null;
        partidaIniciada = false;
        heartbeatConfirmado = false;

        if (pairingScreen == null) {
            pairingScreen = new PairingScreen(
                () -> Gdx.app.postRunnable(this::showGameModes), clienteJogo, this::showWaiting
            );
        }

        setScreen(pairingScreen);
    }

    private void iniciarPartida() {
        if (!criadorSala
            || !salaPodeIniciar
            || iniciandoPartida
            || partidaIniciada
            || !heartbeatConfirmado
            || getScreen() != waitingScreen) {
            return;
        }

        iniciandoPartida = true;
        salaPodeIniciar = false;

        WaitingScreen telaSolicitante = waitingScreen;

        telaSolicitante.atualizarInicio(false, true);
        telaSolicitante.atualizarStatus(
            "Solicitando início da partida..."
        );

        clienteJogo.iniciarPartida(
            codigoSala,
            tokenJogador,
            resposta -> {
                if (getScreen() != telaSolicitante
                    || waitingScreen != telaSolicitante) {
                    return;
                }

                iniciandoPartida = false;
                partidaIniciada =
                    partidaIniciada || resposta.getIniciada();

                tempoConsultaSala = 0f;
                telaSolicitante.atualizarInicio(false, false);

                if (!partidaIniciada) {
                    telaSolicitante.atualizarStatus(
                        "Início não confirmado.\nConsultando o servidor..."
                    );
                }
            },
            erro -> {
                if (getScreen() != telaSolicitante
                    || waitingScreen != telaSolicitante) {
                    return;
                }

                iniciandoPartida = false;
                tempoConsultaSala = 0f;

                telaSolicitante.atualizarInicio(false, false);

                if (!partidaIniciada) {
                    telaSolicitante.atualizarStatus(
                        "Não foi possível confirmar o início.\n"
                            + "Consultando o servidor..."
                    );
                }
            }
        );
    }

    private void verificarConexaoPartida() {
        if (!emFluxoPartida()
            || codigoSala == null
            || tokenJogador == null
            || falhaStreamingDefinitiva
            || (ultimoEstadoJogo != null
            && ultimoEstadoJogo.getCompeticaoEncerrada())) {
            return;
        }

        tempoVerificacaoConexao -= Gdx.graphics.getDeltaTime();

        if (verificacaoConexaoEmAndamento
            || tempoVerificacaoConexao > 0f) {
            return;
        }

        verificacaoConexaoEmAndamento = true;
        tempoVerificacaoConexao = 2f;

        int sessao = versaoSessao;

        clienteJogo.heartbeat(
            codigoSala,
            tokenJogador,
            resposta -> {
                if (sessao != versaoSessao || !emFluxoPartida()) {
                    return;
                }

                verificacaoConexaoEmAndamento = false;

                if (falhaStreamingDefinitiva
                    || (ultimoEstadoJogo != null
                    && ultimoEstadoJogo.getCompeticaoEncerrada())) {
                    return;
                }

                if (!resposta.getRecebido()) {
                    tratarFalhaHeartbeat(
                        Status.UNAVAILABLE
                            .withDescription("Heartbeat não confirmado.")
                            .asRuntimeException()
                    );
                    return;
                }

                heartbeatConfirmado = true;

                boolean precisaSincronizar = conexaoInterrompida;
                conexaoInterrompida = false;

                if (precisaSincronizar && partidaIniciada) {
                    clienteJogo.pararAcompanhamento();
                    acompanhandoJogo = false;
                    tempoReconexaoStreaming = 0f;

                    if (matchScreen != null) {
                        matchScreen.setOnlineConnectionMessage(
                            "Sincronizando..."
                        );
                    }
                }
            },
            erro -> {
                if (sessao != versaoSessao || !emFluxoPartida()) {
                    return;
                }

                verificacaoConexaoEmAndamento = false;
                tratarFalhaHeartbeat(erro);
            }
        );
    }

    private void tratarFalhaHeartbeat(Throwable erro) {
        if (falhaStreamingDefinitiva
            || (ultimoEstadoJogo != null
            && ultimoEstadoJogo.getCompeticaoEncerrada())) {
            return;
        }

        heartbeatConfirmado = false;

        clienteJogo.pararAcompanhamento();
        acompanhandoJogo = false;
        tempoReconexaoStreaming = 0f;

        Status.Code codigo = Status.fromThrowable(erro).getCode();

        boolean temporario =
            codigo == Status.Code.UNAVAILABLE
                || codigo == Status.Code.DEADLINE_EXCEEDED
                || codigo == Status.Code.CANCELLED
                || codigo == Status.Code.RESOURCE_EXHAUSTED;

        conexaoInterrompida = temporario;
        falhaStreamingDefinitiva = !temporario;

        if (matchScreen != null) {
            matchScreen.setOnlineConnectionMessage(
                temporario
                    ? "Reconectando..."
                    : "Mesa indisponível. Volte."
            );
        } else if (waitingScreen != null) {
            salaPodeIniciar = false;
            waitingScreen.atualizarInicio(false, false);
            waitingScreen.atualizarStatus(
                temporario
                    ? "Conexão interrompida.\nTentando reconectar..."
                    : "Mesa indisponível.\nVolte e conecte novamente."
            );

            if (!temporario) {
                consultaSalaSuspensa = true;
            }
        }

        Gdx.app.log("Rede", "Falha no heartbeat: " + codigo);
    }

    private void atualizarStreaming() {
        if (waitingScreen == null
            || !emFluxoPartida()
            || !heartbeatConfirmado
            || acompanhandoJogo
            || falhaStreamingDefinitiva) {
            return;
        }

        if (ultimoEstadoJogo != null
            && ultimoEstadoJogo.getCompeticaoEncerrada()) {
            return;
        }

        tempoReconexaoStreaming -= Gdx.graphics.getDeltaTime();

        if (tempoReconexaoStreaming > 0f) {
            return;
        }

        acompanhandoJogo = true;

        int sessao = versaoSessao;
        WaitingScreen telaAcompanhada = waitingScreen;

        if (partidaIniciada) {
            iniciandoPartida = false;
            salaPodeIniciar = false;

            telaAcompanhada.atualizarInicio(false, false);
            telaAcompanhada.atualizarStatus(
                "Recebendo estado da partida..."
            );
        }

        clienteJogo.acompanharJogo(
            codigoSala,
            tokenJogador,
            estado -> {
                if (sessao != versaoSessao || !emFluxoPartida()) {
                    return;
                }

                partidaIniciada = true;
                iniciandoPartida = false;
                salaPodeIniciar = false;

                conexaoInterrompida = false;
                ultimoEstadoJogo = estado;

                if (matchScreen == null) {
                    if (estado.getCompeticaoEncerrada()) {
                        boolean porDesconexao =
                            estado.getMotivoEncerramento()
                                == MotivoEncerramentoMensagem.DESCONEXAO;

                        telaAcompanhada.atualizarStatus(
                            porDesconexao
                                ? "Partida encerrada por desconexão.\nCrie uma nova mesa."
                                : "Partida encerrada.\nCampeão: " + estado.getCampeao()
                        );
                    } else {
                        showMatchIntro();
                    }
                } else {
                    matchScreen.setOnlineConnectionMessage(null);
                    matchScreen.aplicarEstadoOnline(estado);
                }

                Gdx.app.log(
                    "Rede",
                    "Estado recebido: mao=" + estado.getMinhaMaoCount()
                        + ", mesa=" + estado.getPecasMesaCount()
                        + ", cava=" + estado.getPecasBaralho()
                );
            },
            erro -> {
                if (sessao != versaoSessao || !emFluxoPartida()) {
                    return;
                }

                acompanhandoJogo = false;

                if (ultimoEstadoJogo != null
                    && ultimoEstadoJogo.getCompeticaoEncerrada()) {
                    return;
                }

                Status.Code codigo =
                    Status.fromThrowable(erro).getCode();

                boolean temporario =
                    codigo == Status.Code.UNAVAILABLE
                        || codigo == Status.Code.DEADLINE_EXCEEDED
                        || codigo == Status.Code.CANCELLED;

                falhaStreamingDefinitiva = !temporario;
                tempoReconexaoStreaming = 3f;

                if (matchScreen != null) {
                    matchScreen.setOnlineConnectionMessage(
                        temporario ? "Reconectando..." : "Sem conexão"
                    );
                } else {
                    telaAcompanhada.atualizarStatus(
                        temporario
                            ? "Conexão de jogo interrompida.\nReconectando..."
                            : "Não foi possível acompanhar a partida.\n"
                            + "Volte e conecte novamente."
                    );
                }
            }
        );
    }

    private void showWaiting(String codigo, String token, String nome, boolean criador) {
        versaoSessao++;
        clienteJogo.pararAcompanhamento();
        tempoVerificacaoConexao = 0f;
        verificacaoConexaoEmAndamento = false;
        conexaoInterrompida = false;
        ultimoEstadoJogo = null;
        acompanhandoJogo = false;
        falhaStreamingDefinitiva = false;
        tempoReconexaoStreaming = 0f;
        codigoSala = codigo;
        tokenJogador = token;
        nomeJogador = nome;
        criadorSala = criador;
        tempoConsultaSala = 0f;
        consultaSalaEmAndamento = false;
        consultaSalaSuspensa = false;
        salaPodeIniciar = false;
        iniciandoPartida = false;
        partidaIniciada = false;
        heartbeatConfirmado = false;

        WaitingScreen previousWaiting = waitingScreen;

        waitingScreen = new WaitingScreen(codigoSala, criadorSala, () -> Gdx.app.postRunnable(this::showPairing), this::iniciarPartida);

        setScreen(waitingScreen);

        if (previousWaiting != null) {
            previousWaiting.dispose();
        }
    }

    private boolean emFluxoPartida() {
        Screen atual = getScreen();

        return atual != null
            && (atual == waitingScreen
            || atual == matchIntroScreen
            || atual == matchScreen);
    }

    private void showOpening() {
        setScreen(openingScreen);
    }

    private void atualizarEspera() {
        if (waitingScreen == null || getScreen() != waitingScreen || consultaSalaEmAndamento || consultaSalaSuspensa || partidaIniciada) {
            return;
        }

        tempoConsultaSala -= Gdx.graphics.getDeltaTime();

        if (tempoConsultaSala > 0f) {
            return;
        }

        consultaSalaEmAndamento = true;
        WaitingScreen telaConsultada = waitingScreen;

        clienteJogo.consultarSala(codigoSala, tokenJogador, resposta -> {
                if (getScreen() != telaConsultada || waitingScreen != telaConsultada || partidaIniciada) {
                    return;
                }

                consultaSalaEmAndamento = false;
                tempoConsultaSala = 1f;

                partidaIniciada = partidaIniciada || resposta.getIniciada();
                salaPodeIniciar = resposta.getPodeIniciar() && !partidaIniciada;

                if (partidaIniciada) {
                    iniciandoPartida = false;
                }

                telaConsultada.atualizarInicio(
                    salaPodeIniciar,
                    iniciandoPartida
                );

                if (partidaIniciada) {
                    telaConsultada.atualizarStatus("Partida iniciada no servidor.");
                } else if (iniciandoPartida) {
                    telaConsultada.atualizarStatus("Solicitando início da partida...");
                } else if (resposta.getNomesJogadoresCount() == 2) {
                    telaConsultada.atualizarStatus(criadorSala ? "Adversário conectado. Mesa pronta!" : "Conectados! Aguardando o criador.");
                } else {
                    telaConsultada.atualizarStatus("Aguardando o outro jogador...");
                }
            },
            erro -> {
                if (getScreen() != telaConsultada || waitingScreen != telaConsultada || partidaIniciada) {
                    return;
                }

                consultaSalaEmAndamento = false;
                Status.Code codigo = Status.fromThrowable(erro).getCode();

                salaPodeIniciar = false;
                telaConsultada.atualizarInicio(false, iniciandoPartida);

                if (codigo == Status.Code.UNAVAILABLE || codigo == Status.Code.DEADLINE_EXCEEDED) {
                    tempoConsultaSala = 3f;
                    telaConsultada.atualizarStatus("Conexão indisponível.\nTentando novamente...");
                } else {
                    consultaSalaSuspensa = true;
                    telaConsultada.atualizarStatus("Não foi possível consultar a mesa.\n" + "Volte e conecte novamente.");
                }
            }
        );
    }

    private void showMatchIntro() {
        if (matchScreen == null) {
            matchScreen = new MatchScreen(
                () -> Gdx.app.postRunnable(this::leaveMatch),
                this::playUiClickSound,
                nomeJogador,
                ultimoEstadoJogo
            );

            matchScreen.setOnJogarPecaOnline(this::jogarPecaOnline);
            matchScreen.setOnComprarPecaOnline(this::comprarPecaOnline);
            matchScreen.setOnPassarVezOnline(this::passarVezOnline);
            matchScreen.setOnComprarPetiscoOnline(this::comprarPetiscoOnline);
            matchScreen.setOnUsarOvoOnline(this::usarOvoOnline);
            matchScreen.setOnUsarCoxinhaOnline(this::usarCoxinhaOnline);
            matchScreen.setOnUsarTorresmoOnline(this::usarTorresmoOnline);
            matchScreen.setOnConfirmarPreparacaoOnline(this::confirmarPreparacaoOnline);
        }

        if (matchIntroScreen == null) {
            matchIntroScreen = new MatchIntroScreen(
                gameSettings,
                () -> Gdx.app.postRunnable(this::showMatch)
            );
        }

        setScreen(matchIntroScreen);
    }

    private void usarOvoOnline() {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null
            || getScreen() != tela
            || ultimoEstadoJogo == null) {
            return;
        }

        int rodada = ultimoEstadoJogo.getNumeroRodada();

        clienteJogo.utilizarPetisco(codigoSala, tokenJogador, TipoPetiscoMensagem.OVO_COLORIDO, null, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarUsoOvoOnline(rodada, resposta);
            },
            erro -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                Gdx.app.log("Rede", "Uso do Ovo sem confirmação: " + Status.fromThrowable(erro).getCode());
                tela.falharUsoOvoOnline(rodada);
            }
        );
    }

    private void usarTorresmoOnline() {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null
            || getScreen() != tela
            || ultimoEstadoJogo == null) {
            return;
        }

        int rodada = ultimoEstadoJogo.getNumeroRodada();

        clienteJogo.utilizarPetisco(codigoSala, tokenJogador, TipoPetiscoMensagem.TORRESMO, null, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarUsoTorresmoOnline(rodada, resposta.getResultado());
            },
            erro -> sincronizarPreparacaoAposFalha(tela, sessao, rodada, erro)
        );
    }

    private void confirmarPreparacaoOnline() {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null
            || getScreen() != tela
            || ultimoEstadoJogo == null) {
            return;
        }

        int rodada = ultimoEstadoJogo.getNumeroRodada();

        clienteJogo.confirmarPreparacao(codigoSala, tokenJogador, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarPreparacaoOnline(rodada, resposta.getConfirmado());
            },
            erro -> sincronizarPreparacaoAposFalha(tela, sessao, rodada, erro)
        );
    }

    private void sincronizarPreparacaoAposFalha(MatchScreen tela, int sessao, int rodada, Throwable erro) {
        if (sessao != versaoSessao || matchScreen != tela || !tela.falharPreparacaoOnline(rodada)) {
            return;
        }

        Gdx.app.log("Rede", "Preparação sem confirmação: " + Status.fromThrowable(erro).getCode());
        tela.setOnlineConnectionMessage("Sincronizando...");

        clienteJogo.pararAcompanhamento();
        acompanhandoJogo = false;
        tempoReconexaoStreaming = 0f;
    }

    private void usarCoxinhaOnline(int indicePeca) {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null
            || getScreen() != tela
            || ultimoEstadoJogo == null) {
            return;
        }

        int rodada = ultimoEstadoJogo.getNumeroRodada();

        clienteJogo.utilizarPetisco(codigoSala, tokenJogador, TipoPetiscoMensagem.COXINHA, indicePeca, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarUsoCoxinhaOnline(rodada, resposta.getResultado());
            },
            erro -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                Gdx.app.log("Rede", "Uso da Coxinha sem confirmação: " + Status.fromThrowable(erro).getCode());

                if (!tela.falharUsoCoxinhaOnline(rodada)) {
                    return;
                }

                tela.setOnlineConnectionMessage("Sincronizando...");
                clienteJogo.pararAcompanhamento();
                acompanhandoJogo = false;
                tempoReconexaoStreaming = 0f;
            }
        );
    }

    private void passarVezOnline() {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null || getScreen() != tela) {
            return;
        }

        clienteJogo.passarVez(codigoSala, tokenJogador, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarJogadaOnline(resposta.getResultado());
            },
            erro -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                Gdx.app.log("Rede", "Falha ao confirmar passe: " + Status.fromThrowable(erro).getCode());
                tela.falharJogadaOnline();
            }
        );
    }

    private void comprarPetiscoOnline(Snack snack) {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null
            || getScreen() != tela
            || ultimoEstadoJogo == null
            || ultimoEstadoJogo.getFase()
            != FasePartidaMensagem.LOJA_PETISCOS) {
            return;
        }

        int rodada = ultimoEstadoJogo.getNumeroRodada();

        TipoPetiscoMensagem tipo;

        switch (snack) {
            case OVO:
                tipo = TipoPetiscoMensagem.OVO_COLORIDO;
                break;
            case COXINHA:
                tipo = TipoPetiscoMensagem.COXINHA;
                break;
            case TORRESMO:
                tipo = TipoPetiscoMensagem.TORRESMO;
                break;
            default:
                return;
        }

        clienteJogo.comprarPetisco(codigoSala, tokenJogador, tipo, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarCompraPetiscoOnline(rodada, resposta.getResultado());
            },
            erro -> {
                if (sessao != versaoSessao
                    || matchScreen != tela
                    || ultimoEstadoJogo == null
                    || ultimoEstadoJogo.getNumeroRodada() != rodada
                    || ultimoEstadoJogo.getFase()
                    != FasePartidaMensagem.LOJA_PETISCOS) {
                    return;
                }

                Gdx.app.log("Rede", "Compra sem confirmação: " + Status.fromThrowable(erro).getCode());
                clienteJogo.pararAcompanhamento();
                acompanhandoJogo = false;
                tempoReconexaoStreaming = 0f;
            }
        );
    }

    private void jogarPecaOnline(int indice, LadoJogada lado) {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null || getScreen() != tela) {
            return;
        }

        clienteJogo.jogarPeca(
            codigoSala,
            tokenJogador,
            indice,
            lado,
            resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                tela.confirmarJogadaOnline(
                    resposta.getResultado()
                );
            },
            erro -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                Gdx.app.log(
                    "Rede",
                    "Falha ao confirmar jogada: "
                        + Status.fromThrowable(erro).getCode()
                );

                tela.falharJogadaOnline();
            }
        );
    }

    private void comprarPecaOnline() {
        MatchScreen tela = matchScreen;
        int sessao = versaoSessao;

        if (tela == null || getScreen() != tela) {
            return;
        }

        clienteJogo.comprarPeca(codigoSala, tokenJogador, resposta -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }
                tela.confirmarJogadaOnline(resposta.getResultado());
            },
            erro -> {
                if (sessao != versaoSessao || matchScreen != tela) {
                    return;
                }

                Gdx.app.log("Rede", "Falha ao confirmar compra: " + Status.fromThrowable(erro).getCode());
                tela.falharJogadaOnline();
            }
        );
    }

    private void showMatch() {
        if (matchScreen != null) {
            setScreen(matchScreen);
        }
    }

    private void playUiClickSound() {
        if (audioInForeground && gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(uiClickSound, 1f);
        }
    }

    private void leaveMatch() {
        if (matchScreen == null || getScreen() != matchScreen) {
            return;
        }

        playUiClickSound();
        MatchScreen previousMatch = matchScreen;
        showPairing();
        matchScreen = null;
        previousMatch.dispose();
    }

    @Override
    public void render() {
        super.render();
        atualizarEspera();
        verificarConexaoPartida();
        atualizarStreaming();
        updateMenuMusic();
        GameAudio.update();
        MatchScreen currentMatch = getScreen() == matchScreen ? matchScreen : getScreen() == tutorialScreen ? tutorialScreen : null;
        boolean mesaAtiva = currentMatch != null && audioInForeground && currentMatch.isTableAmbienceAllowed();

        tableAmbience.update(Gdx.graphics.getDeltaTime(), mesaAtiva);
        primeiroQuadroPronto = true;
    }

    private boolean audioInForeground = true;

    public void setAudioInForeground(boolean foreground) {
        audioInForeground = foreground;
        GameAudio.setForeground(foreground);

        if (!foreground && menuMusic != null && menuMusic.isPlaying()) {
            menuMusic.pause();
        }

        if (!foreground && tableAmbience != null) {
            tableAmbience.stop();
        }
    }

    @Override
    public void pause() {
        setAudioInForeground(false);
        super.pause();
    }

    @Override
    public void resume() {
        super.resume();
        setAudioInForeground(true);

        heartbeatConfirmado = false;
        tempoVerificacaoConexao = 0f;
    }

    private void updateMenuMusic() {
        Screen currentScreen = getScreen();
        float level = 0f;

        if (currentScreen == openingScreen
            || currentScreen == gameModesScreen
            || currentScreen == pairingScreen
            || currentScreen == waitingScreen) {
            level = 1f;
        } else if (currentScreen instanceof MatchIntroScreen) {
            MatchIntroScreen intro = (MatchIntroScreen) currentScreen;
            level = 1f - intro.getEntranceFade();
        }

        if (level <= 0f) {
            if (menuMusicStarted) {
                menuMusic.stop();
                menuMusicStarted = false;
            }
            return;
        }

        if (!audioInForeground || !gameSettings.isMusicEnabled()) {
            if (menuMusic.isPlaying()) {
                menuMusic.pause();
            }
            return;
        }

        menuMusic.setVolume((gameSettings.getMusicVolume() / 100f) * level);
        if (!menuMusic.isPlaying()) {
            menuMusic.play();
            menuMusicStarted = true;
        }
    }

    @Override
    public void dispose() {
        setScreen(null);

        if (tableAmbience != null) {
            tableAmbience.dispose();
        }

        if (clienteJogo != null) {
            clienteJogo.dispose();
        }

        menuMusic.dispose();
        GameAudio.dispose(uiClickSound);

        if (matchIntroScreen != null) {
            matchIntroScreen.dispose();
        }

        if (waitingScreen != null) {
            waitingScreen.dispose();
        }

        if (pairingScreen != null) {
            pairingScreen.dispose();
        }

        if (openingScreen != null) {
            openingScreen.dispose();
        }

        if (matchScreen != null) {
            matchScreen.dispose();
        }

        if (tutorialScreen != null) {
            tutorialScreen.dispose();
        }

        if (gameModesScreen != null) {
            gameModesScreen.dispose();
        }

        GameAudio.dispose();
    }
}
