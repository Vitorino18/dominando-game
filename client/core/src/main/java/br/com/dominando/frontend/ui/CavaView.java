package br.com.dominando.frontend.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.math.Interpolation;

public class CavaView extends Group implements Disposable {

    private final BitmapFont counterFont;
    private final Texture counterTexture;
    private final Label counterLabel;
    private final Array<DominoTile> pile = new Array<>();
    private int previousCount = -1;
    private final Texture drawHintTexture;
    private final Image drawHint;
    private boolean highlighted;

    public CavaView(DominoAssets assets, int displayedCount) {
        setSize(170f, 120f);
        setTouchable(Touchable.disabled);
        drawHintTexture = createDrawHintTexture();

        drawHint = new Image(drawHintTexture);
        drawHint.setBounds(-24f, -24f, 218f, 168f);
        drawHint.setTouchable(Touchable.disabled);
        drawHint.setVisible(false);

        addActor(drawHint);

        addBack(assets, 40.04f, 66.68f, 82f, -12f);
        addBack(assets, 69.83f, 51.38f, 82f, 7f);
        addBack(assets, 101.49f, 67.76f, 82f, -5f);
        addBack(assets, 138.34f, 55.53f, 79.2f, 13f);

        counterTexture = createCounterTexture();

        Image badge = new Image(counterTexture);
        badge.setBounds(116f, 4f, 54f, 36f);
        badge.setTouchable(Touchable.disabled);
        addActor(badge);

        counterFont = createCounterFont();

        Label.LabelStyle style = new Label.LabelStyle(counterFont, Color.valueOf("234730"));
        counterLabel = new Label("", style);
        counterLabel.setAlignment(Align.center);
        counterLabel.setBounds(116f, 4f, 54f, 36f);
        counterLabel.setTouchable(Touchable.disabled);
        addActor(counterLabel);

        setDisplayedCount(displayedCount);
    }

    private void addBack(DominoAssets assets, float centerX, float centerFromTop, float height, float rotation) {
        DominoTile tile = new DominoTile(assets, 0, 0);
        tile.setFaceDown(true);
        tile.setBounds(centerX - 22f, 120f - centerFromTop - height / 2f, 44f, height);
        tile.setRotation(rotation);
        pile.add(tile);
        addActor(tile);
    }

    @Override
    public void act(float delta) {
        setHighlighted(
            isVisible()
                && getTouchable() == Touchable.enabled
                && previousCount > 0
        );

        super.act(delta);
    }

    private void setHighlighted(boolean active) {
        if (highlighted == active) {
            return;
        }

        highlighted = active;

        drawHint.clearActions();
        drawHint.setVisible(active);
        drawHint.getColor().a = 0.4f;

        if (active) {
            drawHint.addAction(Actions.forever(
                Actions.sequence(
                    Actions.alpha(
                        1f, 0.65f, Interpolation.smooth
                    ),
                    Actions.alpha(
                        0.4f, 0.65f, Interpolation.smooth
                    )
                )
            ));
        }
    }

    private Texture createDrawHintTexture() {
        int size = 128;
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);

        try {
            pixmap.setBlending(Pixmap.Blending.None);

            for (int y = 0; y < size; y++) {
                float dy = (2f * y + 1f) / size - 1f;

                for (int x = 0; x < size; x++) {
                    float dx = (2f * x + 1f) / size - 1f;
                    float falloff = Math.max(0f, 1f - dx * dx - dy * dy);
                    float alpha = 0.75f * falloff * falloff;

                    pixmap.drawPixel(x, y, Color.rgba8888(240f / 255f, 182f / 255f, 57f / 255f, alpha));
                }
            }

            Texture texture = new Texture(pixmap);
            texture.setFilter(
                Texture.TextureFilter.Linear,
                Texture.TextureFilter.Linear
            );

            return texture;
        } finally {
            pixmap.dispose();
        }
    }

    @Override
    public Actor hit(float x, float y, boolean touchable) {
        if (!isVisible()) {
            return null;
        }

        if (touchable && getTouchable() != Touchable.enabled) {
            return null;
        }

        float margin = 24f;

        if (x >= -margin && x <= getWidth() + margin && y >= -margin && y <= getHeight() + margin) {
            return this;
        }

        return null;
    }

    public void setDisplayedCount(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("A quantidade exibida nao pode ser negativa.");
        }

        if (count == previousCount) {
            return;
        }
        boolean decreased = previousCount >= 0 && count < previousCount;
        previousCount = count;
        counterLabel.setText(Integer.toString(count));
        counterLabel.clearActions();
        counterLabel.getColor().a = decreased ? 0.5f : 1f;
        if (decreased) {
            counterLabel.addAction(Actions.fadeIn(0.18f));
        }
        int visibleStones = Math.min(pile.size, (count + 3) / 4);
        for (int i = 0; i < pile.size; i++) {
            pile.get(i).setVisible(i < visibleStones);
        }
    }

    private BitmapFont createCounterFont() {
        FreeTypeFontGenerator generator =
            new FreeTypeFontGenerator(Gdx.files.internal("fonts/NunitoSans-Regular.ttf"));

        try {
            FreeTypeFontGenerator.FreeTypeFontParameter parameter = new FreeTypeFontGenerator.FreeTypeFontParameter();
            parameter.size = 28;
            parameter.characters = "0123456789";
            parameter.minFilter = Texture.TextureFilter.Linear;
            parameter.magFilter = Texture.TextureFilter.Linear;

            return generator.generateFont(parameter);
        } finally {
            generator.dispose();
        }
    }

    private Texture createCounterTexture() {
        Pixmap pixmap = new Pixmap(84, 56, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(Color.valueOf("3F2412"));
            fillRounded(pixmap, 0, 0, 84, 56, 12);
            pixmap.setColor(Color.valueOf("F0DCB2"));
            fillRounded(pixmap, 4, 4, 76, 48, 8);
            Texture texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

            return texture;
        } finally {
            pixmap.dispose();
        }
    }

    private void fillRounded(Pixmap pixmap, int x,int y, int width, int height, int radius) {
        pixmap.fillRectangle(x + radius, y, width - radius * 2, height);
        pixmap.fillRectangle(x, y + radius, width, height - radius * 2);
        pixmap.fillCircle(x + radius, y + radius, radius);
        pixmap.fillCircle(x + width - radius - 1, y + radius, radius);
        pixmap.fillCircle(x + radius, y + height - radius - 1, radius);
        pixmap.fillCircle(x + width - radius - 1, y + height - radius - 1, radius);
    }

    @Override
    public void dispose() {
        counterFont.dispose();
        counterTexture.dispose();
        drawHintTexture.dispose();
    }
}
