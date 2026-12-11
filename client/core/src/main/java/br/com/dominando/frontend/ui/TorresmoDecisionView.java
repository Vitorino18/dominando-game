package br.com.dominando.frontend.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class TorresmoDecisionView extends Group implements Disposable {

    public enum Choice {
        NONE, EXCHANGE, KEEP
    }

    private enum Phase {
        HIDDEN, ENTERING, CHOOSING, WAITING, LEAVING
    }

    private static final Color CREAM = Color.valueOf("F0DCB2");
    private static final Color GOLD = Color.valueOf("F2B632");
    private static final Color BROWN = Color.valueOf("3F2412");

    private final DominoAssets assets;
    private final Runnable onDeal;

    private final List<Texture> textures = new ArrayList<>();
    private final List<DominoTile> originalTiles = new ArrayList<>();
    private final List<DominoTile> raisedTiles = new ArrayList<>();

    private final Image dimmer;
    private final Group controls = new Group();
    private final Group cards = new Group();

    private final BitmapFont questionFont = font(
        "LilitaOne-Regular.ttf",
        88,
        "DESEJA TROCAR SUA MÃO?"
    );

    private final BitmapFont captionFont = font(
        "NunitoSans-SemiBold.ttf",
        38,
        "Uma nova chance com o Torresmo."
    );

    private final BitmapFont numberFont = font(
        "LilitaOne-Regular.ttf",
        128,
        "0123456789"
    );

    private final BitmapFont buttonFont = font(
        "LilitaOne-Regular.ttf",
        86,
        "SIMNÃO"
    );

    private final BitmapFont clockCaptionFont = font(
        "LilitaOne-Regular.ttf",
        32,
        "SEGUNDOS"
    );

    private final Label number;
    private final ClockArc clockArc;
    private final TextButton yes;
    private final TextButton no;
    private final Texture dot;

    private Phase phase = Phase.HIDDEN;
    private Choice choice = Choice.NONE;

    private BooleanSupplier requestExchange = () -> false;
    private BooleanSupplier requestKeep = () -> false;

    private final Rectangle stock = new Rectangle();

    private float remaining;
    private float duration;
    private int displayedSeconds = -1;
    private boolean suspended;
    private boolean previewClock;
    private boolean allowExchange = true;
    private boolean allowKeep = true;
    private int generation;

    public TorresmoDecisionView(
        DominoAssets assets,
        Runnable onDeal
    ) {
        this.assets = assets;
        this.onDeal = onDeal;

        setSize(1920f, 1080f);
        setTouchable(Touchable.childrenOnly);
        setVisible(false);

        Pixmap pixel = new Pixmap(
            1, 1, Pixmap.Format.RGBA8888
        );

        pixel.setColor(Color.WHITE);
        pixel.fill();

        dimmer = new Image(own(pixel));
        dimmer.setColor(0f, 0f, 0f, 0f);
        dimmer.setTouchable(Touchable.enabled);

        dimmer.addListener(new InputListener() {
            @Override
            public boolean touchDown(
                InputEvent event,
                float x,
                float y,
                int pointer,
                int button
            ) {
                return true;
            }
        });

        addActor(dimmer);
        addActor(controls);
        addActor(cards);

        controls.setSize(1920f, 1080f);
        cards.setTouchable(Touchable.disabled);

        Label question = label(
            "DESEJA TROCAR\nSUA MÃO?",
            questionFont,
            140f, 270f, 640f, 200f
        );

        question.setAlignment(Align.left);
        controls.addActor(question);

        Label caption = label(
            "Uma nova chance com o Torresmo.",
            captionFont,
            140f, 194f, 650f, 68f
        );

        caption.setAlignment(Align.left);
        controls.addActor(caption);

        Image dial = new Image(createDial());
        dial.setBounds(800f, 162f, 320f, 320f);
        dial.setTouchable(Touchable.disabled);
        controls.addActor(dial);

        dot = createDot();

        clockArc = new ClockArc();
        clockArc.setBounds(800f, 162f, 320f, 320f);
        controls.addActor(clockArc);

        number = label(
            "",
            numberFont,
            800f, 252f, 320f, 180f
        );

        controls.addActor(number);

        controls.addActor(label(
            "SEGUNDOS",
            clockCaptionFont,
            815f, 242f, 290f, 48f
        ));

        yes = button("SIM", GOLD, 1250f, 355f);
        no = button("NÃO", CREAM, 1250f, 205f);

        yes.addListener(new ClickListener() {
            @Override
            public void clicked(
                InputEvent event,
                float x,
                float y
            ) {
                choose(Choice.EXCHANGE, false);
            }
        });

        no.addListener(new ClickListener() {
            @Override
            public void clicked(
                InputEvent event,
                float x,
                float y
            ) {
                choose(Choice.KEEP, false);
            }
        });

        controls.addActor(yes);
        controls.addActor(no);
    }

    public boolean isActive() {
        return phase != Phase.HIDDEN;
    }

    public boolean isLeaving() {
        return phase == Phase.LEAVING;
    }

    public boolean isWaiting() {
        return phase == Phase.WAITING;
    }

    public Choice getChoice() {
        return choice;
    }

    public void resize(GameViewport viewport) {
        viewport.cover(dimmer);
    }

    public void open(
        List<DominoTile> hand,
        Rectangle stockBounds,
        float seconds,
        BooleanSupplier onExchange,
        BooleanSupplier onKeep,
        boolean preview
    ) {
        cancel();

        if (hand.isEmpty()) {
            return;
        }

        generation++;

        stock.set(stockBounds);
        requestExchange = onExchange;
        requestKeep = onKeep;
        previewClock = preview;

        duration = Math.max(1f, seconds);
        remaining = Math.max(0f, seconds);

        choice = Choice.NONE;
        phase = Phase.ENTERING;
        suspended = false;
        allowExchange = true;
        allowKeep = true;

        setVisible(true);

        dimmer.getColor().a = 0f;
        dimmer.addAction(
            Actions.alpha(0.67f, 0.24f)
        );

        controls.getColor().a = 0f;

        controls.addAction(Actions.sequence(
            Actions.delay(0.10f),
            Actions.fadeIn(0.24f)
        ));

        originalTiles.addAll(hand);

        for (int i = 0; i < hand.size(); i++) {
            DominoTile source = hand.get(i);
            Rectangle from = boundsOf(source);

            DominoTile tile = new DominoTile(
                assets,
                source.getUpperValue(),
                source.getLowerValue()
            );

            tile.setTouchable(Touchable.disabled);

            tile.setBounds(
                from.x,
                from.y,
                from.width,
                from.height
            );

            cards.addActor(tile);
            raisedTiles.add(tile);
            source.setVisible(false);

            Rectangle target = rowBounds(i, hand.size());

            tile.addAction(Actions.sequence(
                Actions.delay(i * 0.025f),
                Actions.parallel(
                    Actions.moveTo(
                        target.x,
                        target.y,
                        0.42f,
                        Interpolation.smooth
                    ),
                    Actions.sizeTo(
                        target.width,
                        target.height,
                        0.42f,
                        Interpolation.smooth
                    )
                )
            ));
        }

        final int token = generation;

        addAction(Actions.sequence(
            Actions.delay(
                0.44f + (hand.size() - 1) * 0.025f
            ),
            Actions.run(() -> {
                if (token == generation
                    && phase == Phase.ENTERING) {
                    phase = Phase.CHOOSING;
                    refreshButtons();
                }
            })
        ));

        setRemaining(seconds);
    }

    public void setRemaining(float seconds) {
        remaining = Math.max(0f, seconds);

        int rounded = (int) Math.ceil(remaining);

        if (rounded != displayedSeconds) {
            displayedSeconds = rounded;
            number.setText(Integer.toString(rounded));
        }

        refreshButtons();
    }

    public void setAllowed(
        boolean exchange,
        boolean keep
    ) {
        allowExchange = exchange;
        allowKeep = keep;
        refreshButtons();
    }

    public void setSuspended(boolean value) {
        suspended = value;
        setVisible(isActive() && !value);
        refreshButtons();
    }

    public void retry() {
        if (phase != Phase.WAITING) {
            return;
        }

        phase = Phase.CHOOSING;
        choice = Choice.NONE;

        yes.setText("SIM");
        no.setText("NÃO");

        refreshButtons();
    }

    private void choose(
        Choice requested,
        boolean timeout
    ) {
        if (phase != Phase.CHOOSING
            || suspended
            || (!timeout && remaining <= 0f)) {
            return;
        }

        if ((requested == Choice.EXCHANGE && !allowExchange)
            || (requested == Choice.KEEP && !allowKeep)) {
            return;
        }

        phase = Phase.WAITING;
        choice = requested;

        refreshButtons();

        boolean accepted = requested == Choice.EXCHANGE
            ? requestExchange.getAsBoolean()
            : requestKeep.getAsBoolean();

        if (!accepted && phase == Phase.WAITING) {
            retry();
        }
    }

    public void exchange(
        List<DominoTile> newHand,
        Runnable onFinished
    ) {
        leave(newHand, true, onFinished);
    }

    public void keep(
        List<DominoTile> sameHand,
        Runnable onFinished
    ) {
        leave(sameHand, false, onFinished);
    }

    private void leave(
        List<DominoTile> destinationHand,
        boolean exchanged,
        Runnable onFinished
    ) {
        if (!isActive() || phase == Phase.LEAVING) {
            return;
        }

        if (destinationHand.isEmpty()) {
            cancel();
            onFinished.run();
            return;
        }

        phase = Phase.LEAVING;
        refreshButtons();

        controls.clearActions();
        controls.addAction(Actions.fadeOut(0.16f));

        final int token = generation;
        int count = destinationHand.size();

        for (int i = 0; i < raisedTiles.size(); i++) {
            DominoTile old = raisedTiles.get(i);
            old.clearActions();

            old.addAction(Actions.sequence(
                Actions.delay(i * 0.025f),
                Actions.run(() -> old.setFaceDown(true)),
                Actions.parallel(
                    Actions.moveTo(
                        stock.x,
                        stock.y,
                        0.36f,
                        Interpolation.smooth
                    ),
                    Actions.sizeTo(
                        stock.width,
                        stock.height,
                        0.36f,
                        Interpolation.smooth
                    ),
                    Actions.rotateTo(
                        18f,
                        0.36f,
                        Interpolation.smooth
                    )
                ),
                Actions.removeActor()
            ));
        }

        float fromStock = 0.44f
            + Math.max(0, raisedTiles.size() - 1) * 0.025f;

        float rowArrival = fromStock
            + Math.max(0, count - 1) * 0.035f
            + 0.40f;

        float descend = rowArrival + 0.32f;

        for (int i = 0; i < count; i++) {
            DominoTile source = destinationHand.get(i);
            Rectangle destination = boundsOf(source);

            source.setVisible(false);

            DominoTile incoming = new DominoTile(
                assets,
                source.getUpperValue(),
                source.getLowerValue()
            );

            incoming.setTouchable(Touchable.disabled);
            incoming.setFaceDown(true);

            incoming.setBounds(
                stock.x,
                stock.y,
                stock.width,
                stock.height
            );

            incoming.setVisible(false);
            cards.addActor(incoming);

            if (exchanged) {
                Rectangle raised = rowBounds(i, count);

                incoming.addAction(Actions.sequence(
                    Actions.delay(
                        fromStock + i * 0.035f
                    ),
                    Actions.visible(true),
                    Actions.run(onDeal),
                    Actions.parallel(
                        Actions.moveTo(
                            raised.x,
                            raised.y,
                            0.40f,
                            Interpolation.smooth
                        ),
                        Actions.sizeTo(
                            raised.width,
                            raised.height,
                            0.40f,
                            Interpolation.smooth
                        )
                    ),
                    Actions.run(() ->
                        incoming.setFaceDown(false)
                    )
                ));

                incoming.addAction(Actions.sequence(
                    Actions.delay(
                        descend + i * 0.025f
                    ),
                    Actions.parallel(
                        Actions.moveTo(
                            destination.x,
                            destination.y,
                            0.42f,
                            Interpolation.smooth
                        ),
                        Actions.sizeTo(
                            destination.width,
                            destination.height,
                            0.42f,
                            Interpolation.smooth
                        )
                    )
                ));
            } else {
                incoming.addAction(Actions.sequence(
                    Actions.delay(
                        fromStock + i * 0.035f
                    ),
                    Actions.visible(true),
                    Actions.run(onDeal),
                    Actions.run(() ->
                        incoming.setFaceDown(false)
                    ),
                    Actions.parallel(
                        Actions.moveTo(
                            destination.x,
                            destination.y,
                            0.42f,
                            Interpolation.smooth
                        ),
                        Actions.sizeTo(
                            destination.width,
                            destination.height,
                            0.42f,
                            Interpolation.smooth
                        )
                    )
                ));
            }
        }

        float end = (exchanged ? descend : fromStock)
            + Math.max(0, count - 1) * 0.035f
            + 0.45f;

        addAction(Actions.sequence(
            Actions.delay(end),
            Actions.run(() ->
                dimmer.addAction(Actions.fadeOut(0.18f))
            ),
            Actions.delay(0.18f),
            Actions.run(() -> {
                if (token != generation
                    || phase != Phase.LEAVING) {
                    return;
                }

                cancel();
                onFinished.run();
            })
        ));
    }

    public void cancel() {
        generation++;

        clearActions();
        dimmer.clearActions();
        controls.clearActions();
        cards.clearChildren();

        for (DominoTile tile : originalTiles) {
            tile.setVisible(true);
        }

        originalTiles.clear();
        raisedTiles.clear();

        phase = Phase.HIDDEN;
        choice = Choice.NONE;
        previewClock = false;
        suspended = false;

        setVisible(false);

        requestExchange = () -> false;
        requestKeep = () -> false;
    }

    @Override
    public void act(float delta) {
        if (suspended) {
            return;
        }

        super.act(delta);

        if (previewClock
            && isActive()
            && phase != Phase.LEAVING) {
            setRemaining(
                remaining - Math.max(0f, delta)
            );

            if (remaining <= 0f) {
                choose(Choice.KEEP, true);
            }
        }
    }

    private void refreshButtons() {
        boolean ready = phase == Phase.CHOOSING
            && !suspended
            && remaining > 0f;

        yes.setDisabled(!ready || !allowExchange);
        no.setDisabled(!ready || !allowKeep);

        yes.setTouchable(
            ready && allowExchange
                ? Touchable.enabled
                : Touchable.disabled
        );

        no.setTouchable(
            ready && allowKeep
                ? Touchable.enabled
                : Touchable.disabled
        );

        yes.getColor().a =
            ready && allowExchange ? 1f : 0.55f;

        no.getColor().a =
            ready && allowKeep ? 1f : 0.55f;
    }

    private Rectangle boundsOf(Actor actor) {
        Vector2 point = actor.localToStageCoordinates(
            new Vector2()
        );

        stageToLocalCoordinates(point);

        return new Rectangle(
            point.x,
            point.y,
            actor.getWidth(),
            actor.getHeight()
        );
    }

    private Rectangle rowBounds(
        int index,
        int count
    ) {
        float natural = count * 164f
            + Math.max(0, count - 1) * 32f;

        float scale = Math.min(
            1f, 1340f / natural
        );

        float width = 164f * scale;
        float height = width * 164f / 88f;

        return new Rectangle(
            960f - natural * scale / 2f
                + index * 196f * scale,
            710f - height / 2f,
            width,
            height
        );
    }

    private TextButton button(
        String text,
        Color fill,
        float x,
        float y
    ) {
        Pixmap pixmap = new Pixmap(
            420, 124, Pixmap.Format.RGBA8888
        );

        pixmap.setColor(0f, 0f, 0f, 0f);
        pixmap.fill();

        rounded(
            pixmap,
            Color.valueOf("24180D"),
            0, 0, 420, 124, 28
        );

        rounded(
            pixmap,
            BROWN,
            0, 8, 420, 116, 28
        );

        rounded(
            pixmap,
            fill,
            6, 16, 408, 102, 22
        );

        TextureRegionDrawable up =
            new TextureRegionDrawable(
                new TextureRegion(own(pixmap))
            );

        TextButton.TextButtonStyle style =
            new TextButton.TextButtonStyle(
                up,
                up.tint(Color.valueOf("D6C3A0")),
                up,
                buttonFont
            );

        style.fontColor = BROWN;
        style.disabledFontColor = BROWN;
        style.pressedOffsetY = -4f;

        TextButton result = new TextButton(
            text, style
        );

        result.pad(0f);
        result.padTop(16f);

        result.getLabel().setAlignment(Align.center);
        result.getLabelCell().expand().fill();
        result.setBounds(x, y, 420f, 124f);

        return result;
    }

    private Label label(
        String text,
        BitmapFont font,
        float x,
        float y,
        float width,
        float height
    ) {
        Label result = new Label(
            text,
            new Label.LabelStyle(font, CREAM)
        );

        result.setAlignment(Align.center);
        result.setTouchable(Touchable.disabled);
        result.setBounds(x, y, width, height);

        return result;
    }

    private Texture createDial() {
        int size = 384;

        Pixmap pixmap = new Pixmap(
            size, size, Pixmap.Format.RGBA8888
        );

        pixmap.setBlending(Pixmap.Blending.None);

        Color color = new Color();

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx =
                    (x + 0.5f - size / 2f) / (size / 2f);

                float dy =
                    (y + 0.5f - size / 2f) / (size / 2f);

                float radius = (float) Math.sqrt(
                    dx * dx + dy * dy
                );

                if (radius > 1f) {
                    continue;
                }

                float noise = (
                    ((x * 73856093) ^ (y * 19349663)) & 255
                ) / 255f;

                if (radius > 0.975f) {
                    color.set(
                        0.22f, 0.12f, 0.04f, 1f
                    );
                } else if (radius > 0.93f) {
                    float shine = 0.78f
                        + 0.12f * (float) Math.sin(radius * 420f)
                        - 0.1f * dx
                        - 0.08f * dy
                        + noise * 0.08f;

                    color.set(
                        Math.min(1f, shine + 0.14f),
                        Math.min(1f, shine * 0.72f),
                        shine * 0.25f,
                        1f
                    );
                } else if (radius > 0.91f) {
                    color.set(
                        0.25f, 0.16f, 0.05f, 1f
                    );
                } else {
                    float light = (1f - radius) * 0.04f
                        + noise * 0.025f;

                    color.set(
                        0.09f + light,
                        0.22f + light,
                        0.14f + light,
                        1f
                    );
                }

                color.a = Math.min(
                    1f,
                    (1f - radius) * size / 2f
                );

                pixmap.drawPixel(
                    x,
                    y,
                    Color.rgba8888(color)
                );
            }
        }

        return own(pixmap);
    }

    private Texture createDot() {
        int size = 24;

        Pixmap pixmap = new Pixmap(
            size, size, Pixmap.Format.RGBA8888
        );

        pixmap.setBlending(Pixmap.Blending.None);

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = x + 0.5f - size / 2f;
                float dy = y + 0.5f - size / 2f;

                float alpha = Math.max(
                    0f,
                    Math.min(
                        1f,
                        size / 2f - (float) Math.sqrt(
                            dx * dx + dy * dy
                        )
                    )
                );

                pixmap.drawPixel(
                    x,
                    y,
                    Color.rgba8888(
                        1f, 1f, 1f, alpha
                    )
                );
            }
        }

        return own(pixmap);
    }

    private final class ClockArc extends Actor {

        private final Color saved = new Color();

        @Override
        public void draw(
            Batch batch,
            float parentAlpha
        ) {
            saved.set(batch.getColor());

            batch.setColor(
                GOLD.r,
                GOLD.g,
                GOLD.b,
                parentAlpha * getColor().a
            );

            float fraction = Math.max(
                0f,
                Math.min(1f, remaining / duration)
            );

            int segments = (int) Math.ceil(
                fraction * 180f
            );

            for (int i = 0;
                 i <= segments && fraction > 0f;
                 i++) {

                float angle = (float) Math.toRadians(
                    90f
                        - Math.min(i / 180f, fraction)
                        * 360f
                );

                float px = getX() + 160f
                    + (float) Math.cos(angle) * 138f;

                float py = getY() + 160f
                    + (float) Math.sin(angle) * 138f;

                batch.draw(
                    dot,
                    px - 8f,
                    py - 8f,
                    16f,
                    16f
                );
            }

            batch.setColor(saved);
        }
    }

    private void rounded(
        Pixmap pixmap,
        Color color,
        int x,
        int y,
        int width,
        int height,
        int radius
    ) {
        pixmap.setColor(color);

        pixmap.fillRectangle(
            x + radius,
            y,
            width - radius * 2,
            height
        );

        pixmap.fillRectangle(
            x,
            y + radius,
            width,
            height - radius * 2
        );

        pixmap.fillCircle(
            x + radius,
            y + radius,
            radius
        );

        pixmap.fillCircle(
            x + width - radius - 1,
            y + radius,
            radius
        );

        pixmap.fillCircle(
            x + radius,
            y + height - radius - 1,
            radius
        );

        pixmap.fillCircle(
            x + width - radius - 1,
            y + height - radius - 1,
            radius
        );
    }

    private Texture own(Pixmap pixmap) {
        try {
            Texture texture = new Texture(pixmap);

            texture.setFilter(
                Texture.TextureFilter.Linear,
                Texture.TextureFilter.Linear
            );

            textures.add(texture);
            return texture;
        } finally {
            pixmap.dispose();
        }
    }

    private BitmapFont font(
        String file,
        int size,
        String characters
    ) {
        FreeTypeFontGenerator generator =
            new FreeTypeFontGenerator(
                Gdx.files.internal("fonts/" + file)
            );

        try {
            FreeTypeFontGenerator.FreeTypeFontParameter p =
                new FreeTypeFontGenerator.FreeTypeFontParameter();

            p.size = size;
            p.characters = characters;
            p.minFilter = Texture.TextureFilter.Linear;
            p.magFilter = Texture.TextureFilter.Linear;

            return generator.generateFont(p);
        } finally {
            generator.dispose();
        }
    }

    @Override
    public void dispose() {
        cancel();

        for (Texture texture : textures) {
            texture.dispose();
        }

        questionFont.dispose();
        captionFont.dispose();
        numberFont.dispose();
        buttonFont.dispose();
        clockCaptionFont.dispose();
    }
}
