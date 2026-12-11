package br.com.dominando.frontend.screens;

import br.com.dominando.frontend.ui.GameViewport;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;

public final class GameModesScreen extends ScreenAdapter {

    private static final Color CREAM = Color.valueOf("F0DCB2");
    private static final Color BROWN = Color.valueOf("3F2412");
    private static final Color GREEN = Color.valueOf("234730");
    private static final Color GOLD = Color.valueOf("F0B639");

    private static final float CARD_WIDTH = 340f;
    private static final float ART_HEIGHT = 216f;
    private static final float INFO_HEIGHT = 248f;
    private static final float BORDER = 8f;
    private static final float DIVIDER = 3f;
    private static final float GAP = 40f;
    private static final float ROW_TOP = 730f;
    private static final float CARD_RADIUS = 32f;

    private final GameViewport viewport = new GameViewport(1920f, 1080f);

    private final Stage stage;

    private final Array<Texture> textures = new Array<>();
    private final Array<Group> cards = new Array<>();

    private final BitmapFont cardFont;
    private final BitmapFont bodyFont;
    private final ShaderProgram cardShader;
    private final Texture stickerTexture;

    private final TextureRegion pixel;
    private final Image background;
    private final TextButton backButton;
    private final Runnable onUiClick;

    public GameModesScreen(Runnable onBack, Runnable onCustomGame, Runnable onUiClick) {
        this.onUiClick = onUiClick;

        stage = new Stage(viewport);

        background = new Image(load("fundo-modos.png"));

        background.setScaling(Scaling.fill);
        background.setTouchable(Touchable.disabled);
        stage.addActor(background);

        cardFont = createFont("LilitaOne-Regular.ttf", 40);
        bodyFont = createFont("NunitoSans-Regular.ttf", 28);
        cardShader = createCardShader();
        stickerTexture = load("adesivo-em-breve.png");

        Pixmap dot = new Pixmap(1, 1, Pixmap.Format.RGBA8888);

        try {
            dot.setColor(Color.WHITE);
            dot.fill();

            Texture texture = new Texture(dot);

            textures.add(texture);
            pixel = new TextureRegion(texture);
        } finally {
            dot.dispose();
        }

        Image heading = new Image(load("titulo-modos.png"));
        heading.setScaling(Scaling.fit);
        heading.setBounds(480f, 830f, 960f, 240f);
        heading.setTouchable(Touchable.disabled);

        stage.addActor(heading);

        addMode(
            0,
            "X1 COM BOT",
            "Treine suas jogadas em uma partida contra o bot.",
            "modo-bot.png",
            false,
            null
        );

        addMode(
            1,
            "JOGO ONLINE",
            "Encontre um adversário e comece a próxima rodada.",
            "modo-online.png",
            false,
            null
        );

        addMode(
            2,
            "RANQUEADO",
            "Vença partidas e conquiste seu lugar no ranking.",
            "modo-ranqueado.png",
            false,
            null
        );

        addMode(
            3,
            "JOGO\nPERSONALIZADO",
            "Crie sua mesa e convide os amigos com um código.",
            "modo-personalizado.png",
            true,
            onCustomGame
        );

        TextButton.TextButtonStyle backStyle = new TextButton.TextButtonStyle();

        backStyle.font = cardFont;
        backStyle.fontColor = CREAM;
        backStyle.downFontColor = GOLD;

        backButton = new TextButton("VOLTAR", backStyle);

        backButton.getLabel().setFontScale(0.8f);

        backButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                onUiClick.run();
                onBack.run();
            }
        });

        stage.addActor(backButton);
    }

    private void addMode(int index, String name, String description, String filename, final boolean available, Runnable action) {
        float height = BORDER * 2f + ART_HEIGHT + DIVIDER + INFO_HEIGHT;

        float rowWidth = CARD_WIDTH * 4f + GAP * 3f;

        float x = (1920f - rowWidth) / 2f + index * (CARD_WIDTH + GAP);

        Group card = new Group();

        card.setBounds(x, ROW_TOP - height, CARD_WIDTH, height);
        card.setOrigin(CARD_WIDTH / 2f, height / 2f);
        card.setTouchable(available ? Touchable.enabled : Touchable.disabled);

        Image shadow = new Image(createFrame(Color.valueOf("00000055"), Color.valueOf("00000055")));

        place(card, shadow, 0f, -8f, CARD_WIDTH, height);

        Group content = new Group() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                ShaderProgram previous = batch.getShader();
                batch.setShader(cardShader);

                cardShader.setUniformf("u_cardSize", getWidth(), getHeight());
                cardShader.setUniformf("u_radius", CARD_RADIUS);
                cardShader.setUniformf("u_inset", 0f);
                cardShader.setUniformf("u_grayscale", available ? 0f : 1f);

                try {
                    super.draw(batch, parentAlpha);
                } finally {
                    batch.flush();
                    batch.setShader(previous);
                }
            }
        };

        place(card, content, 0f, 0f, CARD_WIDTH, height);

        Image frame = new Image(createFrame(available ? GOLD : BROWN, CREAM));

        place(content, frame, 0f, 0f, CARD_WIDTH, height);

        float artY = height - BORDER - ART_HEIGHT;

        Image art = new Image(load(filename)) {
            @Override
            public void draw(
                Batch batch,
                float parentAlpha
            ) {
                batch.flush();

                cardShader.setUniformf(
                    "u_inset", BORDER
                );

                try {
                    super.draw(batch, parentAlpha);
                } finally {
                    batch.flush();

                    cardShader.setUniformf(
                        "u_inset", 0f
                    );
                }
            }
        };

        art.setScaling(Scaling.fill);

        place(content, art, BORDER, artY, CARD_WIDTH - BORDER * 2f, ART_HEIGHT);

        float infoTop = artY - DIVIDER;
        float infoBottom = infoTop - INFO_HEIGHT;

        place(content, solid(BROWN), BORDER, infoTop, CARD_WIDTH - BORDER * 2f, DIVIDER);
        Label nameLabel = label(name, cardFont, BROWN);
        place(content, nameLabel, 24f, infoTop - 108f, CARD_WIDTH - 48f, 88f);
        Label descriptionLabel = label(description, bodyFont, BROWN);
        descriptionLabel.setWrap(true);
        place(content, descriptionLabel, 24f, infoBottom + 20f, CARD_WIDTH - 48f, 112f);

        if (!available) {
            float stickerWidth = CARD_WIDTH * 1.12f;
            float stickerHeight = stickerWidth * stickerTexture.getHeight() / stickerTexture.getWidth();

            Image sticker = new Image(stickerTexture);
            sticker.setScaling(Scaling.fit);

            place(card, sticker, (CARD_WIDTH - stickerWidth) / 2f, (height - stickerHeight) / 2f, stickerWidth, stickerHeight);

            sticker.setOrigin(Align.center);
            sticker.setRotation(35f);
        } else {
            card.addListener(new ClickListener() {
                @Override
                public boolean touchDown(InputEvent event, float px, float py, int pointer, int button) {
                    if (!super.touchDown(event, px, py, pointer, button)) {
                        return false;
                    }

                    card.clearActions();
                    card.addAction(Actions.scaleTo(0.985f, 0.985f, 0.08f));

                    return true;
                }

                @Override
                public void touchUp(InputEvent event, float px, float py, int pointer, int button) {
                    super.touchUp(event, px, py, pointer, button);
                    card.clearActions();
                    card.addAction(Actions.scaleTo(1f, 1f, 0.12f));
                }

                @Override
                public void clicked(
                    InputEvent event,
                    float px,
                    float py
                ) {
                    onUiClick.run();
                    action.run();
                }
            });
        }

        cards.add(card);
        stage.addActor(card);
    }

    private static void place(Group group, Actor actor, float x, float y, float width, float height) {
        actor.setBounds(x, y, width, height);
        actor.setTouchable(Touchable.disabled);

        group.addActor(actor);
    }

    private static Label label(String text, BitmapFont font, Color color) {
        Label label = new Label(text, new Label.LabelStyle(font, color));
        label.setAlignment(Align.center);
        label.setTouchable(Touchable.disabled);

        return label;
    }

    private Image solid(Color color) {
        Image image = new Image(pixel);
        image.setColor(color);

        return image;
    }

    private Texture load(String filename) {
        Texture texture = new Texture(Gdx.files.internal("ui/modes/" + filename));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(texture);

        return texture;
    }

    private NinePatchDrawable createFrame(Color border, Color fill) {
        int radius = Math.round(CARD_RADIUS);
        int size = radius * 2 + 32;
        int split = radius + 4;

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        pixmap.setColor(border);
        rounded(pixmap, 0, 0, size, size, radius);
        pixmap.setColor(fill);
        rounded(pixmap, 4, 4, size - 8, size - 8, radius - 4);

        Texture texture;

        try {
            texture = new Texture(pixmap);
        } finally {
            pixmap.dispose();
        }

        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(texture);

        return new NinePatchDrawable(new NinePatch(new TextureRegion(texture), split, split, split, split));
    }

    private static void rounded(Pixmap p, int x, int y, int width, int height, int radius) {
        p.fillRectangle(x + radius, y, width - radius * 2, height);
        p.fillRectangle(x, y + radius, width, height - radius * 2);

        p.fillCircle(x + radius, y + radius, radius);
        p.fillCircle(x + width - radius - 1, y + radius, radius);
        p.fillCircle(x + radius, y + height - radius - 1, radius);
        p.fillCircle(x + width - radius - 1, y + height - radius - 1, radius);
    }

    private static BitmapFont createFont(String filename, int size) {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/" + filename));

        try {
            FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();

            p.size = size;
            p.characters = FreeTypeFontGenerator.DEFAULT_CHARS + "ÁÀÂÃÉÊÍÓÔÕÚÜÇáàâãéêíóôõúüç";
            p.minFilter = Texture.TextureFilter.Linear;
            p.magFilter = Texture.TextureFilter.Linear;

            return generator.generateFont(p);
        } finally {
            generator.dispose();
        }
    }

    private static ShaderProgram createCardShader() {
        String vertex = String.join("\n",
            "attribute vec4 a_position;",
            "attribute vec4 a_color;",
            "attribute vec2 a_texCoord0;",
            "uniform mat4 u_projTrans;",
            "varying vec4 v_color;",
            "varying vec2 v_texCoords;",
            "varying vec2 v_local;",
            "void main() {",
            "    v_color = a_color;",
            "    v_color.a *= 255.0 / 254.0;",
            "    v_texCoords = a_texCoord0;",
            "    v_local = a_position.xy;",
            "    gl_Position = u_projTrans * a_position;",
            "}"
        );

        String fragment = String.join("\n",
            "#ifdef GL_ES",
            "precision mediump float;",
            "#endif",
            "varying vec4 v_color;",
            "varying vec2 v_texCoords;",
            "varying vec2 v_local;",
            "uniform sampler2D u_texture;",
            "uniform vec2 u_cardSize;",
            "uniform float u_radius;",
            "uniform float u_inset;",
            "uniform float u_grayscale;",
            "void main() {",
            "    float radius = max(0.0, u_radius - u_inset);",
            "    vec2 halfSize = u_cardSize * 0.5 - vec2(u_inset);",
            "    vec2 q = abs(v_local - u_cardSize * 0.5)",
            "        - (halfSize - vec2(radius));",
            "    float distance = length(max(q, vec2(0.0)))",
            "        + min(max(q.x, q.y), 0.0) - radius;",
            "    float coverage = 1.0 - smoothstep(-0.8, 0.8, distance);",
            "    if (coverage <= 0.0) discard;",
            "    vec4 color = texture2D(u_texture, v_texCoords) * v_color;",
            "    float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));",
            "    color.rgb = mix(color.rgb, vec3(gray), u_grayscale);",
            "    gl_FragColor = vec4(color.rgb, color.a * coverage);",
            "}"
        );

        ShaderProgram shader = new ShaderProgram(
            vertex, fragment
        );

        if (!shader.isCompiled()) {
            String log = shader.getLog();

            shader.dispose();

            throw new IllegalStateException(
                "Falha no efeito dos cards: " + log
            );
        }

        return shader;
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void render(float delta) {
        ScreenUtils.clear(GREEN);
        viewport.apply();

        stage.act(Math.min(delta, 1f / 30f));
        stage.draw();
    }

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }

        viewport.update(width, height, true);
        viewport.cover(background);

        backButton.setBounds(viewport.getLeft() + 48f, viewport.getBottom() + viewport.getWorldHeight() - 132f, 220f, 80f);
    }

    @Override
    public void hide() {
        stage.cancelTouchFocus();

        for (Group card : cards) {
            card.clearActions();
            card.setScale(1f);
        }

        if (Gdx.input.getInputProcessor() == stage) {
            Gdx.input.setInputProcessor(null);
        }
    }

    @Override
    public void dispose() {
        hide();
        stage.dispose();

        cardFont.dispose();
        bodyFont.dispose();
        cardShader.dispose();

        for (Texture texture : textures) {
            texture.dispose();
        }
    }
}
