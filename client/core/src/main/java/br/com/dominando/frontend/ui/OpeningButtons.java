package br.com.dominando.frontend.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.audio.Sound;


import br.com.dominando.frontend.settings.GameSettings;

import br.com.dominando.frontend.audio.GameAudio;

public class OpeningButtons implements Disposable {
    private final Color brown = Color.valueOf("3F2412");
    private final Array<Texture> textures = new Array<>();
    private final BitmapFont font;
    private final GameSettings gameSettings = new GameSettings();
    private final Sound clickSound;

    public OpeningButtons() {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/LilitaOne-Regular.ttf"));
        try {
            FreeTypeFontGenerator.FreeTypeFontParameter parameters = new FreeTypeFontGenerator.FreeTypeFontParameter();
            parameters.size = 36;
            parameters.minFilter = Texture.TextureFilter.Linear;
            parameters.magFilter = Texture.TextureFilter.Linear;

            font = generator.generateFont(parameters);
        } finally {
            generator.dispose();
        }

        clickSound = GameAudio.newSound(Gdx.files.internal("audio/clique-botao.wav"));
    }

    private void playClickSound() {
        if (gameSettings.isSoundEffectsEnabled()) {
            GameAudio.play(clickSound, 1f);
        }
    }

    public TextButton createTutorialButton(Runnable onClick) {
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle();

        style.font = font;
        style.fontColor = brown;
        style.up = createTutorialBackground(false);
        style.down = createTutorialBackground(true);
        style.pressedOffsetY = -4f;

        TextButton button = new TextButton("APRENDA A JOGAR", style);
        button.padBottom(6f);
        button.getLabel().setFontScale(0.86f);
        button.setBounds(765f, 166f, 390f, 72f);
        button.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y){
                playClickSound();
                onClick.run();
            }
        });

        return button;
    }

    private TextureRegionDrawable createTutorialBackground(boolean pressed) {
        Pixmap pixmap = new Pixmap(390, 72, Pixmap.Format.RGBA8888);

        pixmap.setColor(brown);
        fillRoundedRectangle(pixmap, 0, 6, 390, 66, 12);

        int top = pressed ? 4 : 0;
        fillRoundedRectangle(pixmap, 0, top, 390, 66, 12);

        pixmap.setColor(Color.valueOf(pressed ? "DDA027" : "F0B639"));
        fillRoundedRectangle(pixmap, 3, top + 3, 384, 60, 9);

        return createDrawable(pixmap);
    }

    public TextButton createEnterButton(Runnable onClick) {
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle();
        style.font = font;
        style.fontColor = brown;
        style.up = createEnterBackground(false);
        style.down = createEnterBackground(true);
        style.pressedOffsetY = -6f;

        TextButton button = new TextButton("ENTRAR NO BAR", style);
        button.pad(0f,0f,8f,0f);
        button.setBounds(710f, 250f, 500f,120f);

        button.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                playClickSound();
                onClick.run();
            }
        });
        return button;
    }

    public ImageButton createSettingsButton(Runnable onClick) {
        Texture cap = new Texture(Gdx.files.internal("ui/score/tampinha-amarela.png"));
        cap.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(cap);

        Texture icon = new Texture(Gdx.files.internal("ui/icons/engrenagem.png"));
        icon.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(icon);

        TextureRegionDrawable capDrawable = new TextureRegionDrawable(new TextureRegion(cap));
        ImageButton.ImageButtonStyle style = new ImageButton.ImageButtonStyle();

        style.up = capDrawable;
        style.down = capDrawable.tint(Color.valueOf("D3A954"));
        style.imageUp = new TextureRegionDrawable(new TextureRegion(icon));
        style.pressedOffsetY = -3f;

        ImageButton button = new ImageButton(style);
        button.padBottom(8f);
        button.getImageCell().size(44f, 44f);
        button.setBounds(1756f, 924f, 112f, 120f);

        button.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                playClickSound();
                onClick.run();
            }
        });

        return button;
    }

    private TextureRegionDrawable createEnterBackground(boolean pressed) {
        Pixmap pixmap = new Pixmap(500,120, Pixmap.Format.RGBA8888);
        pixmap.setColor(brown);
        fillRoundedRectangle(pixmap, 0, 8, 500, 112,18);

        int top = pressed ? 6 : 0;

        fillRoundedRectangle(pixmap, 0, top, 500, 112, 18);
        pixmap.setColor(Color.valueOf("F0B639"));
        fillRoundedRectangle(pixmap, 5, top + 5, 490, 102, 13);
        return createDrawable(pixmap);
    }

    private TextureRegionDrawable createCircleBackground(String fill) {
        Pixmap pixmap = new Pixmap(96,96, Pixmap.Format.RGBA8888);

        pixmap.setColor(brown);
        pixmap.fillCircle(48,48,47);

        pixmap.setColor(Color.valueOf(fill));
        pixmap.fillCircle(48,48,43);

        return createDrawable(pixmap);
    }

    private void fillRoundedRectangle(Pixmap pixmap, int x, int y, int width, int height, int radius) {
        pixmap.fillRectangle(x + radius, y, width - radius * 2 ,height);
        pixmap.fillRectangle(x, y + radius, width, height - radius * 2);

        pixmap.fillCircle(x + radius, y + radius, radius);
        pixmap.fillCircle(x + width - radius - 1, y + radius, radius);
        pixmap.fillCircle(x + radius, y + height - radius - 1, radius);
        pixmap.fillCircle(x + width - radius - 1, y + height - radius - 1, radius);
    }

    private TextureRegionDrawable createDrawable(Pixmap pixmap) {
        Texture texture;

        try {
            texture = new Texture(pixmap);
        } finally {
            pixmap.dispose();
        }

        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        textures.add(texture);
        return new TextureRegionDrawable(new TextureRegion(texture));
    }

    @Override
    public void dispose() {
        GameAudio.dispose(clickSound);
        font.dispose();
        for (Texture texture : textures) {
            texture.dispose();
        }
        textures.clear();
    }
}
