package br.com.dominando.frontend.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;

import java.util.Locale;

public class PlayerInfoView extends Group implements Disposable {

    public static final float UI_SCALE = 1f;
    public static final float WIDTH = 344f;
    public static final float BODY_HEIGHT = 112f;
    public static final float SHADOW_HEIGHT = 6f;
    public static final float HEADER_HEIGHT = 54f;
    public static final float SNACK_FOOTER_HEIGHT = 84f;

    public static final float TOTAL_HEIGHT = BODY_HEIGHT + HEADER_HEIGHT + SHADOW_HEIGHT;

    private static final Color CREAM = Color.valueOf("F0DCB2");
    private static final Color GREEN = Color.valueOf("234730");
    private static final Color BROWN = Color.valueOf("3F2412");
    private static final Color GOLD = Color.valueOf("F0B639");

    private final boolean localPlayer;

    private final Texture idleCardTexture;
    private final Texture activeCardTexture;
    private final Texture greenCapTexture;
    private final Texture goldCapTexture;

    private final NinePatchDrawable idleCardDrawable;
    private final NinePatchDrawable activeCardDrawable;
    private final TextureRegionDrawable greenCapDrawable;
    private final TextureRegionDrawable goldCapDrawable;

    private final BitmapFont nameFont;
    private final BitmapFont countFont;
    private final BitmapFont turnFont;

    private final Image background;
    private final Image avatar;

    private final Label initialLabel;
    private final Label nameLabel;
    private final Label countLabel;
    private final Label turnLabel;
    private final Label opponentMessageLabel;

    private int displayedCount;
    private boolean activeTurn;
    private boolean snackVisible;

    public PlayerInfoView(boolean avatarOnRight, String playerName, int displayedCount) {
        localPlayer = avatarOnRight;

        float height = localPlayer ? TOTAL_HEIGHT : BODY_HEIGHT + SHADOW_HEIGHT;

        setSize(WIDTH, height);
        setTouchable(Touchable.disabled);

        idleCardTexture = createCardTexture(false);
        activeCardTexture = createCardTexture(true);

        greenCapTexture = loadTexture("ui/score/tampinha-verde.png");
        goldCapTexture = loadTexture("ui/score/tampinha-amarela.png");

        idleCardDrawable = new NinePatchDrawable(
            new NinePatch(idleCardTexture, 24, 24, localPlayer ? 60 : 24, 28)
        );

        activeCardDrawable = new NinePatchDrawable(
            new NinePatch(activeCardTexture, 24, 24, localPlayer ? 60 : 24, 28)
        );
        greenCapDrawable = new TextureRegionDrawable(greenCapTexture);
        goldCapDrawable = new TextureRegionDrawable(goldCapTexture);

        nameFont = createFont("LilitaOne-Regular.ttf", 42);
        countFont = createFont("NunitoSans-Regular.ttf", 28);
        turnFont = createFont("LilitaOne-Regular.ttf", 32);

        background = new Image(idleCardDrawable);
        background.setBounds(0f, 0f, WIDTH, height);
        addActor(background);

        avatar = new Image(greenCapDrawable);
        avatar.setBounds(18f, 20f, 76f, 81f);
        addActor(avatar);

        initialLabel = new Label(
            "",
            new Label.LabelStyle(nameFont, CREAM)
        );
        initialLabel.setAlignment(Align.center);
        initialLabel.setBounds(18f, 20f, 76f, 81f);
        initialLabel.setFontScale(0.85f);
        addActor(initialLabel);

        nameLabel = new Label("", new Label.LabelStyle(nameFont, BROWN));
        nameLabel.setEllipsis(true);
        nameLabel.setBounds(112f, 58f, 212f, 44f);
        addActor(nameLabel);

        countLabel = new Label("", new Label.LabelStyle(countFont, BROWN));
        countLabel.setBounds(112f, 28f, 212f, 30f);
        addActor(countLabel);

        turnLabel = new Label("", new Label.LabelStyle(turnFont, CREAM));
        turnLabel.setAlignment(Align.center);
        turnLabel.setWrap(true);
        turnLabel.setBounds(12f, BODY_HEIGHT, WIDTH - 24f, HEADER_HEIGHT);
        turnLabel.setVisible(localPlayer);
        addActor(turnLabel);

        opponentMessageLabel = new Label("", new Label.LabelStyle(countFont, GREEN));
        opponentMessageLabel.setFontScale(0.8f);
        opponentMessageLabel.setAlignment(Align.center);
        opponentMessageLabel.setEllipsis(true);
        opponentMessageLabel.setBounds(112f, 5f, 212f, 20f);
        opponentMessageLabel.setVisible(false);
        addActor(opponentMessageLabel);

        setPlayerName(playerName);
        setDisplayedCount(displayedCount);
        setActiveTurn(false);
    }

    public void setSnackVisible(boolean visible) {
        if (!localPlayer || snackVisible == visible) {
            return;
        }

        snackVisible = visible;

        float footerHeight = visible ? SNACK_FOOTER_HEIGHT : 0f;
        float identityOffset = footerHeight - (visible ? 8f : 0f);

        setHeight(TOTAL_HEIGHT + footerHeight);

        background.setVisible(true);
        background.setBounds(0f, 0f, WIDTH, getHeight());

        avatar.setY(20f + identityOffset);
        initialLabel.setY(20f + identityOffset);
        nameLabel.setY(58f + identityOffset);
        countLabel.setY(28f + identityOffset);
        opponentMessageLabel.setY(5f + identityOffset);

        turnLabel.setY(BODY_HEIGHT + footerHeight);
    }

    public void setPlayerName(String name) {
        String value = name == null ? "" : name.trim();

        if (value.isEmpty()) {
            value = "Jogador";
        }

        nameLabel.setFontScale(1f);
        nameLabel.setText(value.toUpperCase(Locale.ROOT));

        float naturalWidth = nameLabel.getPrefWidth();

        float availableWidth = nameLabel.getWidth();

        if (naturalWidth > availableWidth) {
            nameLabel.setFontScale(
                Math.max(0.7f, availableWidth / naturalWidth)
            );
        }

        int firstCharacter = value.codePointAt(0);
        String initial = new String(
            Character.toChars(firstCharacter)
        );

        initialLabel.setText(
            initial.toUpperCase(Locale.ROOT)
        );
    }

    public void setDisplayedCount(int count) {
        if (count < 0) {
            throw new IllegalArgumentException(
                "A quantidade de pedras não pode ser negativa."
            );
        }

        displayedCount = count;

        String suffix = displayedCount == 1 ? "pedra" : "pedras";
        countLabel.setText(displayedCount + " " + suffix);
    }

    public void setActiveTurn(boolean active) {
        activeTurn = active;

        avatar.setDrawable(active ? goldCapDrawable : greenCapDrawable);

        initialLabel.setColor(active ? BROWN : CREAM);

        background.setDrawable(
            active ? activeCardDrawable : idleCardDrawable
        );

        opponentMessageLabel.setVisible(false);

        if (localPlayer) {
            turnLabel.setColor(active ? BROWN : CREAM);
            setHeaderText(
                active ? "SUA VEZ" : "VEZ DO ADVERSÁRIO"
            );
        }
    }

    public void setTurnPrompt(String prompt) {
        String message = prompt == null ? "" : prompt.trim();

        if (localPlayer) {
            if (message.isEmpty()) {message = activeTurn ? "SUA VEZ" : "VEZ DO ADVERSÁRIO";}
            setHeaderText(message);
        } else {
            opponentMessageLabel.setText(message);
            opponentMessageLabel.setVisible(!message.isEmpty());
        }
    }

    public void setBackgroundVisible(boolean visible) {
        background.setVisible(visible);
    }

    private void setHeaderText(String text) {
        String value = text.toUpperCase(Locale.ROOT);
        turnLabel.setFontScale(value.length() > 24 ? 0.78f : 1f);
        turnLabel.setText(value);
    }

    private Texture loadTexture(String path) {
        Texture texture = new Texture(Gdx.files.internal(path));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return texture;
    }

    private BitmapFont createFont(String filename, int size) {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(
            Gdx.files.internal("fonts/" + filename)
        );

        try {
            FreeTypeFontGenerator.FreeTypeFontParameter config = new FreeTypeFontGenerator.FreeTypeFontParameter();

            config.size = size;
            config.characters = FreeTypeFontGenerator.DEFAULT_CHARS + "áàâãéêíóôõúüçÁÀÂÃÉÊÍÓÔÕÚÜÇ";
            config.minFilter = Texture.TextureFilter.Linear;
            config.magFilter = Texture.TextureFilter.Linear;

            return generator.generateFont(config);
        } finally {
            generator.dispose();
        }
    }

    private Texture createCardTexture(boolean active) {
        int width = Math.round(WIDTH);
        int body = Math.round(BODY_HEIGHT);
        int header = localPlayer ? Math.round(HEADER_HEIGHT) : 0;
        int height = body + header;

        Pixmap pixmap = new Pixmap(width, height + Math.round(SHADOW_HEIGHT), Pixmap.Format.RGBA8888);

        try {
            pixmap.setColor(0f, 0f, 0f, 0f);
            pixmap.fill();

            pixmap.setColor(0.12f, 0.06f, 0.02f, 0.4f);
            fillRounded(pixmap, 0, 6, width, height, 22);

            pixmap.setColor(BROWN);
            fillRounded(pixmap, 0, 0, width, height, 22);
            pixmap.setColor(CREAM);
            fillRounded(pixmap, 3, 3, width - 6, height - 6, 19);

            if (localPlayer) {
                pixmap.setColor(active ? GOLD : GREEN);
                fillRounded(pixmap, 3, 3, width - 6, header, 19);
                pixmap.fillRectangle(3, 25, width - 6, header - 22);
            }

            Texture texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

            return texture;
        } finally {
            pixmap.dispose();
        }
    }

    private void fillRounded(Pixmap pixmap, int x, int y, int width, int height, int radius) {
        pixmap.fillRectangle(x + radius, y, width - radius * 2, height);
        pixmap.fillRectangle(x, y + radius, width, height - radius * 2);

        pixmap.fillCircle(x + radius, y + radius, radius);
        pixmap.fillCircle(x + width - radius - 1, y + radius, radius);
        pixmap.fillCircle(x + radius, y + height - radius - 1, radius);
        pixmap.fillCircle(x + width - radius - 1, y + height - radius - 1, radius);
    }

    @Override
    public void dispose() {
        idleCardTexture.dispose();
        activeCardTexture.dispose();
        greenCapTexture.dispose();
        goldCapTexture.dispose();

        nameFont.dispose();
        countFont.dispose();
        turnFont.dispose();
    }
}
