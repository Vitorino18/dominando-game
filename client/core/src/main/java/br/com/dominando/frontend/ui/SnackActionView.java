package br.com.dominando.frontend.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import br.com.dominando.frontend.ui.IntervalView.Snack;

public final class SnackActionView extends Group implements Disposable {
    private final List<Texture> textures = new ArrayList<>();
    private final Map<Snack, TextureRegionDrawable> icons = new EnumMap<>(Snack.class);
    private final Map<Snack, TextureRegionDrawable> usedIcons = new EnumMap<>(Snack.class);
    private final TextureRegionDrawable usedEgg;
    private final Image button;
    private final Image revealGlow;
    private final Image revealTrack;
    private final Image revealProgress;
    private static final Color NORMAL_TEXT = Color.valueOf("3f2412");
    private static final Color USED_TEXT = Color.valueOf("5C5852");
    private final BitmapFont nameFont;
    private final Label nameLabel;
    private final Image separator;
    private final Actor activationArea;
    private final Image usedBackground;
    private final BitmapFont revealFont;
    private final Label revealTitle;

    public SnackActionView(Runnable onActivate) {
        setTouchable(Touchable.childrenOnly);
        setVisible(false);

        usedBackground = new Image(createUsedBackground());
        usedBackground.setTouchable(Touchable.disabled);
        usedBackground.setVisible(false);
        addActor(usedBackground);

        icons.put(Snack.OVO, load("ovo.png"));
        icons.put(Snack.COXINHA, load("coxinha.png"));
        icons.put(Snack.TORRESMO, load("torresmo.png"));
        usedEgg = load("ovo-usado.png");
        usedIcons.put(Snack.COXINHA, load("coxinha-usada.png"));
        usedIcons.put(Snack.TORRESMO, load("torresmo-usado.png"));

        button = new Image(icons.get(Snack.OVO));
        button.setName("icone-petisco");
        button.setScaling(Scaling.fit);
        button.setBounds(1756f, 156f, 120f, 120f);
        button.setTouchable(Touchable.disabled);
        addActor(button);

        activationArea = new Actor();
        activationArea.setName("barra-petisco");
        activationArea.setTouchable(Touchable.disabled);

        activationArea.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                onActivate.run();
            }
        });

        addActor(activationArea);

        nameFont = createFont("NunitoSans-SemiBold.ttf", 26);
        revealFont = createFont("LilitaOne-Regular.ttf", 40);

        nameLabel = new Label("", new Label.LabelStyle(nameFont, Color.WHITE));
        nameLabel.setColor(NORMAL_TEXT);
        nameLabel.setTouchable(Touchable.disabled);
        addActor(nameLabel);

        revealTitle = new Label("PEÇA REVELADA", new Label.LabelStyle(revealFont, Color.valueOf("F0DCB2")));

        revealTitle.setAlignment(Align.center);
        revealTitle.setTouchable(Touchable.disabled);

        addActor(revealTitle);

        revealGlow = new Image(createRevealGlow());
        revealGlow.setTouchable(Touchable.disabled);

        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.setColor(Color.WHITE);
        pixel.fill();
        TextureRegionDrawable bar = createDrawable(pixel);

        separator = new Image(bar);
        separator.setColor(0.25f, 0.14f, 0.07f, 0.45f);
        separator.setTouchable(Touchable.disabled);
        addActor(separator);

        revealTrack = new Image(createRevealBar(true));
        revealTrack.setTouchable(Touchable.disabled);
        addActor(revealTrack);

        revealProgress = new Image(createRevealBar(false));
        revealProgress.setColor(Color.valueOf("F2B632"));
        revealProgress.setTouchable(Touchable.disabled);
        addActor(revealProgress);

        setPlayerAnchor(1528f, 48f, PlayerInfoView.UI_SCALE);

        hideHighlight();
    }

    public void setPlayerAnchor(float x, float y, float scale) {
        button.setBounds(x + 12f * scale, y + 16f * scale, 60f * scale, 56f * scale);

        nameLabel.setFontScale(scale);
        nameLabel.setBounds(x + 84f * scale, y + 16f * scale, (PlayerInfoView.WIDTH - 100f) * scale, 56f * scale);

        separator.setBounds(x + 16f * scale, y + (PlayerInfoView.SNACK_FOOTER_HEIGHT - 5f) * scale, (PlayerInfoView.WIDTH - 32f) * scale, 2f * scale);

        activationArea.setBounds(x, y + 6f * scale, PlayerInfoView.WIDTH * scale, (PlayerInfoView.SNACK_FOOTER_HEIGHT - 6f) * scale);

        usedBackground.setBounds(x + 3f * scale, y + 9f * scale, (PlayerInfoView.WIDTH - 6f) * scale, (PlayerInfoView.SNACK_FOOTER_HEIGHT - 14f) * scale);
    }

    private TextureRegionDrawable createUsedBackground() {
        int width = Math.round(PlayerInfoView.WIDTH - 6f);
        int height = Math.round(PlayerInfoView.SNACK_FOOTER_HEIGHT - 14f);
        int radius = 19;

        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);

        pixmap.setColor(0f, 0f, 0f, 0f);
        pixmap.fill();

        pixmap.setColor(Color.valueOf("D0C9BA"));

        pixmap.fillRectangle(0, 0, width, height - radius);
        pixmap.fillRectangle(radius, height - radius, width - radius * 2, radius);

        pixmap.fillCircle(radius, height - radius - 1, radius);
        pixmap.fillCircle(width - radius - 1, height - radius - 1, radius);

        return createDrawable(pixmap);
    }

    private TextureRegionDrawable createRevealBar(boolean track) {
        int height = track ? 14 : 8;

        Pixmap pixmap = new Pixmap(
            160, height, Pixmap.Format.RGBA8888
        );

        pixmap.setColor(0f, 0f, 0f, 0f);
        pixmap.fill();

        fillCapsule(
            pixmap,
            track ? Color.valueOf("3F2412") : Color.WHITE,
            0, 0, 160, height
        );

        if (track) {
            fillCapsule(
                pixmap,
                Color.valueOf("234730"),
                3, 3, 154, 8
            );
        }

        return createDrawable(pixmap);
    }

    private void fillCapsule(Pixmap pixmap, Color color, int x, int y, int width, int height) {
        int radius = height / 2;
        pixmap.setColor(color);

        pixmap.fillRectangle(x + radius, y, width - radius * 2, height);

        pixmap.fillCircle(x + radius, y + radius, radius);
        pixmap.fillCircle(x + width - radius - 1, y + radius, radius);
    }

    public void showSnack(Snack snack) {
        setVisible(snack != null);
        usedBackground.setVisible(false);

        button.setColor(Color.WHITE);
        nameLabel.setColor(NORMAL_TEXT);

        if (snack == null) {
            return;
        }

        button.setDrawable(icons.get(snack));

        switch (snack) {
            case OVO:
                nameLabel.setText("Ovo colorido");
                break;
            case COXINHA:
                nameLabel.setText("Coxinha");
                break;
            case TORRESMO:
                nameLabel.setText("Torresmo");
                break;
        }
    }

    public void setButtonEnabled(boolean enabled) {
        button.setTouchable(Touchable.disabled);

        activationArea.setTouchable(
            enabled ? Touchable.enabled : Touchable.disabled
        );
    }

    public void showUsedEgg() {
        usedBackground.setVisible(true);
        button.setDrawable(usedEgg);
        nameLabel.setColor(USED_TEXT);
        setButtonEnabled(false);
    }

    public void showUsedSnack(Snack snack) {
        usedBackground.setVisible(true);
        button.setDrawable(usedIcons.get(snack));
        nameLabel.setColor(USED_TEXT);
        setButtonEnabled(false);
    }

    public void highlightTile(Actor tile, float progress) {
        progress = Math.max(0f, Math.min(1f, progress));
        Group tileLayer = tile.getParent();

        if (revealGlow.getParent() != tileLayer) {
            tileLayer.addActorBefore(
                tileLayer == getParent() ? this : tile,
                revealGlow
            );
        }

        revealGlow.setBounds(tile.getX() - tile.getWidth() * 0.55f, tile.getY() - tile.getHeight() * 0.15f, tile.getWidth() * 2.1f, tile.getHeight() * 1.3f);
        revealGlow.getColor().a = Math.min(1f, progress * 5f);

        revealTitle.setBounds(tile.getX() + (tile.getWidth() - PlayerInfoView.WIDTH) / 2f, tile.getY() + tile.getHeight() + 20f, PlayerInfoView.WIDTH, 44f);
        revealTitle.setVisible(true);

        float width = tile.getWidth() * 0.9f;
        float x = tile.getX() + (tile.getWidth() - width) / 2f;
        float y = tile.getY() - 32f;

        revealTrack.setBounds(x, y, width, 14f);

        revealProgress.setBounds(x + 3f, y + 3f, (width - 6f) * progress, 8f);

        revealTrack.setVisible(true);
        revealProgress.setVisible(progress > 0f);
    }

    public void hideHighlight() {
        revealGlow.remove();
        revealTitle.setVisible(false);
        revealTrack.setVisible(false);
        revealProgress.setVisible(false);
    }

    private TextureRegionDrawable createRevealGlow() {
        int size = 192;
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);

        for (int y = 0; y < size; y++) {
            float dy = (2f * y + 1f) / size - 1f;
            for (int x = 0; x < size; x++) {
                float dx = (2f * x + 1f) / size - 1f;
                float falloff = Math.max(0f, 1f - dx * dx - dy * dy);
                float alpha = 0.85f * falloff * falloff;
                pixmap.drawPixel(x, y, Color.rgba8888(1f, 0.73f, 0.30f, alpha));
            }
        }

        return createDrawable(pixmap);
    }

    private TextureRegionDrawable createDrawable(Pixmap pixmap) {
        try {
            Texture texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            textures.add(texture);
            return new TextureRegionDrawable(new TextureRegion(texture));
        } finally {
            pixmap.dispose();
        }
    }

    private TextureRegionDrawable load(String file) {
        Texture texture = new Texture(Gdx.files.internal("ui/snack/" + file));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(texture);
        return new TextureRegionDrawable(new TextureRegion(texture));
    }

    private BitmapFont createFont(String filename, int size) {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/" + filename));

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

    @Override
    public void dispose() {
        for (Texture texture : textures) {
            texture.dispose();
        }
        nameFont.dispose();
        revealFont.dispose();
    }
}
