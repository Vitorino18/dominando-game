package br.com.dominando.frontend.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

public final class TutorialOverlay extends Group
    implements Disposable {

    public enum Position {
        AUTO, CENTER, LEFT, RIGHT, ABOVE, BELOW
    }

    private static final Color CHALK =
        Color.valueOf("FFF5DD");

    private static final float MARGIN = 48f;

    private final Texture pixelTexture;
    private final TextureRegion pixel;

    private final BitmapFont titleFont;
    private final BitmapFont chalkFont;
    private final BitmapFont controlsFont;

    private final OpeningButtons buttons;
    private final Group messageGroup = new Group();

    private final Label title;
    private final Label explanation;
    private final TextButton continueButton;
    private final TextButton exitButton;

    private final Rectangle focus = new Rectangle();
    private final Rectangle messageBounds = new Rectangle();

    private final Vector2 corner = new Vector2();
    private final Vector2 arrowStart = new Vector2();
    private final Vector2 arrowEnd = new Vector2();

    private Actor target;
    private Runnable onContinue;

    private boolean allowTargetInput;
    private boolean layoutReady;

    private float destinationX;
    private float destinationY;

    private Position position = Position.AUTO;

    public TutorialOverlay(Runnable onExit) {
        setSize(1920f, 1080f);
        setTouchable(Touchable.enabled);

        Pixmap pixmap =
            new Pixmap(1, 1, Pixmap.Format.RGBA8888);

        try {
            pixmap.setColor(Color.WHITE);
            pixmap.fill();
            pixelTexture = new Texture(pixmap);
        } finally {
            pixmap.dispose();
        }

        pixel = new TextureRegion(pixelTexture);

        titleFont = createFont(
            "fonts/LilitaOne-Regular.ttf", 48
        );

        chalkFont = createFont(
            "fonts/WalterTurncoat-Regular.ttf", 46
        );

        controlsFont = createFont(
            "fonts/NunitoSans-SemiBold.ttf", 24
        );

        buttons = new OpeningButtons();

        Actor shade = new Actor() {
            @Override
            public void draw(
                Batch batch, float parentAlpha
            ) {
                float previousColor =
                    batch.getPackedColor();

                batch.setColor(
                    0.025f, 0.035f, 0.025f,
                    0.76f * parentAlpha
                );

                drawShade(batch);
                drawArrow(batch, parentAlpha);

                batch.setPackedColor(previousColor);
            }
        };

        shade.setTouchable(Touchable.disabled);
        addActor(shade);

        messageGroup.setTouchable(
            Touchable.childrenOnly
        );
        addActor(messageGroup);

        title = new Label(
            "",
            new Label.LabelStyle(titleFont, CHALK)
        );

        title.setAlignment(Align.center);
        title.setTouchable(Touchable.disabled);
        messageGroup.addActor(title);

        explanation = new Label(
            "",
            new Label.LabelStyle(chalkFont, CHALK)
        );

        explanation.setAlignment(Align.center);
        explanation.setWrap(true);
        explanation.setTouchable(Touchable.disabled);
        messageGroup.addActor(explanation);

        continueButton = buttons.createEnterButton(
            this::activateContinue
        );

        messageGroup.addActor(continueButton);

        TextButton.TextButtonStyle exitStyle =
            new TextButton.TextButtonStyle();

        exitStyle.font = controlsFont;
        exitStyle.fontColor =
            Color.valueOf("C6BFAD");
        exitStyle.downFontColor = CHALK;

        exitButton = new TextButton(
            "PULAR", exitStyle
        );

        exitButton.addListener(new ClickListener() {
            @Override
            public void clicked(
                InputEvent event, float x, float y
            ) {
                onExit.run();
            }
        });

        addActor(exitButton);
        setVisible(false);
    }

    public void showStep(
        String heading,
        String message,
        Actor highlightedActor
    ) {
        title.setText(heading);
        explanation.setText(message);

        target = highlightedActor;
        allowTargetInput = true;
        position = Position.AUTO;

        onContinue = null;

        continueButton.setVisible(false);
        continueButton.setDisabled(false);
        setVisible(true);
    }

    public void showExplanation(
        String heading,
        String message,
        Actor highlightedActor
    ) {
        showStep(heading, message, highlightedActor);
        allowTargetInput = false;
    }

    public void setPositionHint(Position position) {
        this.position = position == null
            ? Position.AUTO
            : position;
    }

    public void showContinue(
        String buttonText,
        Runnable callback
    ) {
        onContinue = callback;

        continueButton.setText(buttonText);
        continueButton.setDisabled(false);
        continueButton.setVisible(true);
    }

    private void activateContinue() {
        Runnable callback = onContinue;

        if (callback == null) {
            return;
        }

        onContinue = null;
        continueButton.setDisabled(true);
        callback.run();
    }

    public void resize(GameViewport viewport) {
        setBounds(
            viewport.getLeft(),
            viewport.getBottom(),
            viewport.getWorldWidth(),
            viewport.getWorldHeight()
        );

        messageGroup.clearActions();
        layoutReady = false;
    }

    @Override
    public void act(float delta) {
        super.act(delta);

        if (!isVisible()) {
            return;
        }

        updateFocus();
        layoutMessage();

        exitButton.setBounds(
            getWidth() - 176f,
            getHeight() - 120f,
            144f,
            88f
        );
    }

    private void updateFocus() {
        focus.set(0f, 0f, 0f, 0f);

        if (target == null
            || target.getStage() == null
            || target.getStage() != getStage()) {
            return;
        }

        for (
            Actor actor = target;
            actor != null;
            actor = actor.getParent()
        ) {
            if (!actor.isVisible()) {
                return;
            }
        }

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < 4; i++) {
            corner.set(
                i == 1 || i == 2
                    ? target.getWidth() : 0f,
                i >= 2
                    ? target.getHeight() : 0f
            );

            target.localToActorCoordinates(
                this, corner
            );

            minX = Math.min(minX, corner.x);
            minY = Math.min(minY, corner.y);
            maxX = Math.max(maxX, corner.x);
            maxY = Math.max(maxY, corner.y);
        }

        float left = MathUtils.clamp(
            minX - 14f, 0f, getWidth()
        );

        float bottom = MathUtils.clamp(
            minY - 14f, 0f, getHeight()
        );

        float right = MathUtils.clamp(
            maxX + 14f, 0f, getWidth()
        );

        float top = MathUtils.clamp(
            maxY + 14f, 0f, getHeight()
        );

        focus.set(
            left, bottom,
            right - left, top - bottom
        );
    }

    private void layoutMessage() {
        float width = Math.min(
            700f, getWidth() - MARGIN * 2f
        );

        explanation.setWidth(width);

        float bodyHeight = Math.max(
            chalkFont.getLineHeight(),
            explanation.getPrefHeight()
        );

        float footer =
            continueButton.isVisible() ? 144f : 0f;

        float height =
            bodyHeight + 90f + footer;

        explanation.setBounds(
            0f, footer, width, bodyHeight
        );

        title.setBounds(
            0f,
            footer + bodyHeight + 20f,
            width,
            70f
        );

        continueButton.setBounds(
            (width - 500f) / 2f,
            0f,
            500f,
            120f
        );

        messageGroup.setSize(width, height);

        Position chosen = position;

        float centerX =
            focus.x + focus.width / 2f;

        float centerY =
            focus.y + focus.height / 2f;

        if (focus.width <= 0f
            || focus.height <= 0f) {
            chosen = Position.CENTER;
        }

        if (chosen == Position.AUTO) {
            if (centerY < getHeight() * 0.40f) {
                chosen = Position.ABOVE;
            } else if (
                centerY > getHeight() * 0.72f
            ) {
                chosen = Position.BELOW;
            } else if (
                focus.x >= width + MARGIN + 64f
            ) {
                chosen = Position.LEFT;
            } else if (
                getWidth() - focus.x - focus.width
                    >= width + MARGIN + 64f
            ) {
                chosen = Position.RIGHT;
            } else {
                chosen = centerY < getHeight() / 2f
                    ? Position.ABOVE
                    : Position.BELOW;
            }
        }

        float x = (getWidth() - width) / 2f;
        float y = (getHeight() - height) / 2f;

        switch (chosen) {
            case LEFT:
                x = focus.x - width - 72f;
                y = centerY - height / 2f;
                break;

            case RIGHT:
                x = focus.x + focus.width + 72f;
                y = centerY - height / 2f;
                break;

            case ABOVE:
                x = centerX - width / 2f;
                y = focus.y + focus.height + 72f;
                break;

            case BELOW:
                x = centerX - width / 2f;
                y = focus.y - height - 72f;
                break;

            default:
                break;
        }

        x = MathUtils.clamp(
            x,
            MARGIN,
            Math.max(
                MARGIN,
                getWidth() - width - MARGIN
            )
        );

        y = MathUtils.clamp(
            y,
            MARGIN,
            Math.max(
                MARGIN,
                getHeight() - height - MARGIN
            )
        );

        if (!layoutReady) {
            messageGroup.setPosition(x, y);

            destinationX = x;
            destinationY = y;
            layoutReady = true;
        } else if (
            Math.abs(x - destinationX) > 1f
                || Math.abs(y - destinationY) > 1f
        ) {
            destinationX = x;
            destinationY = y;

            messageGroup.clearActions();

            messageGroup.addAction(
                Actions.moveTo(
                    x, y, 0.24f,
                    Interpolation.smooth
                )
            );
        }
    }

    private float focusRadius() {
        return Math.min(
            26f,
            Math.min(
                focus.width, focus.height
            ) / 2f
        );
    }

    private void rect(
        Batch batch,
        float x, float y,
        float width, float height
    ) {
        if (width > 0f && height > 0f) {
            batch.draw(
                pixel, x, y, width, height
            );
        }
    }

    private void drawShade(Batch batch) {
        if (focus.width <= 0f
            || focus.height <= 0f) {
            rect(
                batch, 0f, 0f,
                getWidth(), getHeight()
            );
            return;
        }

        float right = focus.x + focus.width;
        float top = focus.y + focus.height;

        rect(
            batch, 0f, 0f,
            focus.x, getHeight()
        );

        rect(
            batch, right, 0f,
            getWidth() - right, getHeight()
        );

        rect(
            batch, focus.x, 0f,
            focus.width, focus.y
        );

        rect(
            batch, focus.x, top,
            focus.width, getHeight() - top
        );

        float radius = focusRadius();

        for (
            float offset = 0f;
            offset < radius;
            offset += 1f
        ) {
            float strip = Math.min(
                1f, radius - offset
            );

            float dy =
                radius - offset - strip / 2f;

            float inset = radius
                - (float) Math.sqrt(
                Math.max(
                    0f,
                    radius * radius - dy * dy
                )
            );

            rect(
                batch,
                focus.x,
                focus.y + offset,
                inset,
                strip
            );

            rect(
                batch,
                right - inset,
                focus.y + offset,
                inset,
                strip
            );

            rect(
                batch,
                focus.x,
                top - offset - strip,
                inset,
                strip
            );

            rect(
                batch,
                right - inset,
                top - offset - strip,
                inset,
                strip
            );
        }
    }

    private boolean arrowEndpoints() {
        if (focus.width <= 0f
            || focus.height <= 0f
            || !layoutReady) {
            return false;
        }

        messageBounds.set(
            messageGroup.getX(),
            messageGroup.getY(),
            messageGroup.getWidth(),
            messageGroup.getHeight()
        );

        float right =
            messageBounds.x + messageBounds.width;

        float top =
            messageBounds.y + messageBounds.height;

        float fx = focus.x + focus.width / 2f;
        float fy = focus.y + focus.height / 2f;

        if (right <= focus.x) {
            float y = MathUtils.clamp(
                fy,
                messageBounds.y + 24f,
                top - 24f
            );

            arrowStart.set(right + 12f, y);

            arrowEnd.set(
                focus.x - 12f,
                MathUtils.clamp(
                    y,
                    focus.y + 12f,
                    focus.y + focus.height - 12f
                )
            );
        } else if (
            messageBounds.x >= focus.x + focus.width
        ) {
            float y = MathUtils.clamp(
                fy,
                messageBounds.y + 24f,
                top - 24f
            );

            arrowStart.set(
                messageBounds.x - 12f, y
            );

            arrowEnd.set(
                focus.x + focus.width + 12f,
                MathUtils.clamp(
                    y,
                    focus.y + 12f,
                    focus.y + focus.height - 12f
                )
            );
        } else if (top <= focus.y) {
            float x = MathUtils.clamp(
                fx,
                messageBounds.x + 24f,
                right - 24f
            );

            arrowStart.set(x, top + 12f);

            arrowEnd.set(
                MathUtils.clamp(
                    x,
                    focus.x + 12f,
                    focus.x + focus.width - 12f
                ),
                focus.y - 12f
            );
        } else if (
            messageBounds.y >= focus.y + focus.height
        ) {
            float x = MathUtils.clamp(
                fx,
                messageBounds.x + 24f,
                right - 24f
            );

            arrowStart.set(
                x, messageBounds.y - 12f
            );

            arrowEnd.set(
                MathUtils.clamp(
                    x,
                    focus.x + 12f,
                    focus.x + focus.width - 12f
                ),
                focus.y + focus.height + 12f
            );
        } else {
            return false;
        }

        return arrowStart.dst(arrowEnd) >= 24f;
    }

    private void drawArrow(Batch batch, float alpha) {
        if (!arrowEndpoints()) {
            return;
        }

        float distance = arrowStart.dst(arrowEnd);

        corner.set(arrowEnd).sub(arrowStart).nor();

        float bend = Math.min(18f, distance * 0.06f);

        float cx = (arrowStart.x + arrowEnd.x) / 2f - corner.y * bend;
        float cy = (arrowStart.y + arrowEnd.y) / 2f + corner.x * bend;
        float px = arrowStart.x;
        float py = arrowStart.y;

        for (int i = 1; i <= 24; i++) {
            float t = i / 24f;
            float u = 1f - t;
            float x = u * u * arrowStart.x + 2f * u * t * cx + t * t * arrowEnd.x;
            float y = u * u * arrowStart.y + 2f * u * t * cy + t * t * arrowEnd.y;

            batch.setColor(CHALK.r, CHALK.g, CHALK.b, alpha * (0.78f + 0.16f * MathUtils.sin(i * 1.7f)));

            drawLine(batch, px, py, x, y);

            px = x;
            py = y;
        }

        corner.set(arrowEnd.x - cx, arrowEnd.y - cy).nor();

        float head = Math.min(24f, distance * 0.30f);

        batch.setColor(CHALK.r, CHALK.g, CHALK.b, alpha);

        drawLine(batch, arrowEnd.x, arrowEnd.y, arrowEnd.x - corner.x * head + corner.y * head * 0.48f, arrowEnd.y - corner.y * head - corner.x * head * 0.48f);
        drawLine(batch, arrowEnd.x, arrowEnd.y, arrowEnd.x - corner.x * head - corner.y * head * 0.48f, arrowEnd.y - corner.y * head + corner.x * head * 0.48f);
    }

    private void drawLine(Batch batch, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float angle = MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees;

        batch.draw(pixel, x1, y1 - 1.8f, 0f, 1.8f, length, 3.6f, 1f, 1f, angle);
    }

    @Override
    public Actor hit(float x, float y, boolean touchable) {
        if (!isVisible()
            || (touchable
            && getTouchable() != Touchable.enabled)
            || x < 0f || y < 0f
            || x >= getWidth()
            || y >= getHeight()) {
            return null;
        }

        Actor child = super.hit(x, y, touchable);

        if (child != null && child != this) {
            return child;
        }

        if (allowTargetInput && focus.width > 0f && focus.height > 0f && focus.contains(x, y)) {
            float r = focusRadius();
            float cx = MathUtils.clamp(x, focus.x + r, focus.x + focus.width - r);
            float cy = MathUtils.clamp(y, focus.y + r, focus.y + focus.height - r);

            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) {
                return null;
            }
        }

        return this;
    }

    private static BitmapFont createFont(String path, int size) {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal(path));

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

    @Override
    public void dispose() {
        remove();

        messageGroup.clearActions();

        pixelTexture.dispose();
        titleFont.dispose();
        chalkFont.dispose();
        controlsFont.dispose();
        buttons.dispose();
    }
}
