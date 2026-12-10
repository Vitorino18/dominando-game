package br.com.dominando.frontend.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class FinalSlamView extends Group {
    private static final float HOLD = 0.14f;
    private static final float FLIGHT = 1.12f;
    private static final float CAMERA = 1100f;

    private final DominoAssets assets;
    private final TextureRegion front;
    private final TextureRegion back;
    private final TextureRegion pixel;

    private final List<FlyingStone> stones = new ArrayList<>();
    private final float[] vertices = new float[20];
    private final Color tint = new Color();

    private boolean active;
    private boolean struck;
    private float elapsed;

    private Runnable impact;
    private Runnable finished;

    private float cx;
    private float cy;
    private float depth;
    private float scale;
    private float cr;
    private float sr;
    private float cp;
    private float sp;
    private float ct;
    private float st;

    private boolean faceUp;

    private static final class FlyingStone {
        DominoTile original;
        TextureRegion upper;
        TextureRegion lower;

        float x;
        float y;
        float width;
        float height;
        float angle;

        float vx;
        float vy;
        float targetDepth;
        float roll;
        float pitch;
        float yaw;
    }

    public FinalSlamView(DominoAssets assets) {
        this.assets = assets;

        front = region(assets.getFront());
        back = region(assets.getBack());

        pixel = new TextureRegion(
            front.getTexture(),
            front.getRegionX() + front.getRegionWidth() / 2,
            front.getRegionY() + front.getRegionHeight() / 4,
            1,
            1
        );

        setTouchable(Touchable.enabled);
        setVisible(false);
    }

    private TextureRegion region(Drawable drawable) {
        return ((TextureRegionDrawable) drawable).getRegion();
    }

    public boolean isActive() {
        return active;
    }

    public void play(
        Iterable<DominoTile> originals,
        Runnable impact,
        Runnable finished
    ) {
        cancel();

        Random random = new Random();
        int index = 0;

        for (DominoTile original : originals) {
            if (!original.isVisible()
                || original.getStage() == null) {
                continue;
            }

            FlyingStone s = new FlyingStone();
            s.original = original;

            Vector2 center = point(
                original,
                original.getWidth() / 2f,
                original.getHeight() / 2f
            );

            Vector2 right = point(
                original,
                original.getWidth(),
                original.getHeight() / 2f
            ).sub(center);

            Vector2 top = point(
                original,
                original.getWidth() / 2f,
                original.getHeight()
            ).sub(center);

            s.x = center.x;
            s.y = center.y;
            s.width = right.len() * 2f;
            s.height = top.len() * 2f;
            s.angle = right.angleDeg();

            if (original.getUpperValue() > 0) {
                s.upper = region(
                    assets.getValue(original.getUpperValue())
                );
            }

            if (original.getLowerValue() > 0) {
                s.lower = region(
                    assets.getValue(original.getLowerValue())
                );
            }

            int plane = index++ % 3;

            s.targetDepth = plane == 0
                ? 900f + random.nextFloat() * 40f
                : plane == 1
                ? 530f + random.nextFloat() * 140f
                : 100f + random.nextFloat() * 170f;

            s.vx = (s.x - 960f) * 0.45f
                + (random.nextFloat() - 0.5f) * 220f;

            s.vy = 220f + random.nextFloat() * 200f;

            s.roll = (random.nextBoolean() ? 1f : -1f)
                * (90f + random.nextFloat() * 150f);

            s.pitch = (random.nextFloat() - 0.5f) * 110f;
            s.yaw = (random.nextFloat() - 0.5f) * 340f;

            if (plane == 0) {
                int shot = ((index - 1) / 3) % 3;

                s.vx = shot == 0 ? -240f : 350f;
                s.vy = shot == 1 ? 350f : -180f;

                s.yaw = shot == 0
                    ? 270f
                    : shot == 1 ? 65f : 150f;

                s.pitch = shot == 2 ? 60f : 25f;
            }

            stones.add(s);
        }

        if (stones.isEmpty()) {
            if (finished != null) {
                finished.run();
            }

            return;
        }

        stones.sort(
            Comparator.comparingDouble(s -> s.targetDepth)
        );

        for (FlyingStone s : stones) {
            s.original.setVisible(false);
        }

        this.impact = impact;
        this.finished = finished;

        elapsed = 0f;
        struck = false;
        active = true;

        setVisible(true);
        toFront();
    }

    private Vector2 point(
        DominoTile tile,
        float x,
        float y
    ) {
        return stageToLocalCoordinates(
            tile.localToStageCoordinates(new Vector2(x, y))
        );
    }

    @Override
    public Actor hit(float x, float y, boolean touchable) {
        return active ? this : null;
    }

    @Override
    public void act(float delta) {
        super.act(delta);

        if (!active) {
            return;
        }

        elapsed += Math.max(0f, delta);

        if (elapsed < HOLD) {
            return;
        }

        if (!struck) {
            struck = true;

            if (impact != null) {
                impact.run();
            }

            if (!active) {
                return;
            }
        }

        if (elapsed >= HOLD + FLIGHT) {
            Runnable next = finished;

            cancel();

            if (next != null) {
                next.run();
            }
        }
    }

    private void pose(FlyingStone s, float t) {
        float p = MathUtils.clamp(t / FLIGHT, 0f, 1f);

        float ease = 1f
            - (1f - p) * (1f - p) * (1f - p);

        cx = s.x + s.vx * t;
        cy = s.y + s.vy * t - 100f * t * t;

        depth = s.targetDepth * ease;
        scale = CAMERA / (CAMERA - depth);

        float roll = s.angle + s.roll * t;
        float pitch = s.pitch * t;
        float yaw = s.yaw * t;

        cr = MathUtils.cosDeg(roll);
        sr = MathUtils.sinDeg(roll);

        cp = MathUtils.cosDeg(pitch);
        sp = MathUtils.sinDeg(pitch);

        ct = MathUtils.cosDeg(yaw);
        st = MathUtils.sinDeg(yaw);

        faceUp = cp * ct >= 0f;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (!active) {
            return;
        }

        applyTransform(batch, computeTransform());

        try {
            float t = Math.max(0f, elapsed - HOLD);
            float p = MathUtils.clamp(t / FLIGHT, 0f, 1f);

            float alpha = parentAlpha * getColor().a
                * (1f - MathUtils.clamp(
                (p - 0.84f) / 0.16f,
                0f,
                1f
            ));

            // As sombras permanecem próximas à mesa.
            for (FlyingStone s : stones) {
                pose(s, 0f);

                cx += s.vx * t * 0.45f;
                cy -= 6f;

                quad(
                    batch,
                    front,
                    -s.width / 2f,
                    -s.height / 2f,
                    s.width / 2f,
                    s.height / 2f,
                    0f,
                    tint.set(
                        0f, 0f, 0f,
                        0.20f * (1f - p) * alpha
                    ).toFloatBits()
                );
            }

            // Desenha do plano mais distante para o mais próximo.
            for (FlyingStone s : stones) {
                pose(s, t);

                if (t > 0f) {
                    trail(batch, s, t, alpha);
                }

                // Pequenos ecos nas peças que passam perto da câmera.
                if (scale > 2f && t > 0.04f) {
                    for (int echo = 2; echo >= 1; echo--) {
                        pose(
                            s,
                            Math.max(0f, t - echo * 0.018f)
                        );

                        quad(
                            batch,
                            faceUp ? front : back,
                            -s.width / 2f,
                            -s.height / 2f,
                            s.width / 2f,
                            s.height / 2f,
                            0f,
                            tint.set(
                                1f, 0.92f, 0.7f,
                                alpha * 0.065f / echo
                            ).toFloatBits()
                        );
                    }
                }

                pose(s, t);

                boolean edgeOn = Math.abs(cp * ct) < 0.12f;

// Metade da espessura: aumenta o volume da pedra.
                float face = (faceUp ? 1f : -1f)
                    * s.width * 0.10f;

                float edgeColor = tint.set(
                    0.85f, 0.72f, 0.50f, alpha
                ).toFloatBits();

// Preenche a espessura também durante a virada.
                for (int layer = 0; layer < 12; layer++) {
                    quad(
                        batch,
                        edgeOn ? pixel : front,
                        -s.width / 2f,
                        -s.height / 2f,
                        s.width / 2f,
                        s.height / 2f,
                        -face + 2f * face * layer / 11f,
                        edgeColor
                    );
                }

                if (edgeOn) {
                    continue;
                }

                float color = tint.set(
                    1f, 1f, 1f, alpha
                ).toFloatBits();

                quad(
                    batch,
                    faceUp ? front : back,
                    -s.width / 2f,
                    -s.height / 2f,
                    s.width / 2f,
                    s.height / 2f,
                    face,
                    color
                );

                if (faceUp) {
                    float left = -s.width / 2f
                        + s.width * 16f / 88f;

                    float right = left
                        + s.width * 56f / 88f;

                    if (s.upper != null) {
                        quad(
                            batch,
                            s.upper,
                            left,
                            -s.height / 2f
                                + s.height * 84f / 164f,
                            right,
                            -s.height / 2f
                                + s.height * 140f / 164f,
                            face + 0.1f,
                            color
                        );
                    }

                    if (s.lower != null) {
                        quad(
                            batch,
                            s.lower,
                            left,
                            -s.height / 2f
                                + s.height * 24f / 164f,
                            right,
                            -s.height / 2f
                                + s.height * 80f / 164f,
                            face + 0.1f,
                            color
                        );
                    }
                }
            }
        } finally {
            resetTransform(batch);
        }
    }

    private void quad(
        Batch batch,
        TextureRegion texture,
        float left,
        float bottom,
        float right,
        float top,
        float z,
        float color
    ) {
        for (int corner = 0; corner < 4; corner++) {
            float x = corner < 2 ? left : right;

            float y = corner == 0 || corner == 3
                ? bottom
                : top;

            float rx = x * ct + z * st;
            float rz = -x * st + z * ct;

            float ry = y * cp - rz * sp;
            rz = y * sp + rz * cp;

            float perspective = CAMERA / Math.max(
                100f,
                CAMERA - depth - rz
            );

            int i = corner * 5;

            vertices[i] = cx
                + (rx * cr - ry * sr) * perspective;

            vertices[i + 1] = cy
                + (rx * sr + ry * cr) * perspective;

            vertices[i + 2] = color;

            vertices[i + 3] = corner < 2
                ? texture.getU()
                : texture.getU2();

            vertices[i + 4] = corner == 0 || corner == 3
                ? texture.getV2()
                : texture.getV();
        }

        batch.draw(
            texture.getTexture(),
            vertices,
            0,
            vertices.length
        );
    }

    private void trail(
        Batch batch,
        FlyingStone s,
        float t,
        float alpha
    ) {
        float dx = s.vx;
        float dy = s.vy - 200f * t;

        float length = (float) Math.sqrt(
            dx * dx + dy * dy
        );

        if (length < 1f) {
            return;
        }

        dx /= length;
        dy /= length;

        float distance = Math.min(
            360f,
            32f + 52f * scale
        );

        float strength = MathUtils.clamp(
            t * 8f, 0f, 1f
        ) * alpha;

        for (int line = -1; line <= 1; line++) {
            float offset = line
                * s.width * scale * 0.22f;

            float x = cx - dy * offset;
            float y = cy + dx * offset;

            for (int part = 0; part < 8; part++) {
                float a = part / 8f;
                float b = (part + 1f) / 8f;

                float width = (1.1f + scale * 0.45f)
                    * (1f - a);

                float color = tint.set(
                    1f, 0.78f, 0.30f,
                    strength * 0.34f * (1f - a)
                ).toFloatBits();

                ribbon(
                    batch,
                    x - dx * distance * a,
                    y - dy * distance * a,
                    x - dx * distance * b,
                    y - dy * distance * b,
                    width,
                    color
                );
            }
        }
    }

    private void ribbon(
        Batch batch,
        float x1,
        float y1,
        float x2,
        float y2,
        float width,
        float color
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;

        float length = (float) Math.sqrt(
            dx * dx + dy * dy
        );

        if (length < 0.01f) {
            return;
        }

        float previous = batch.getPackedColor();

        batch.setPackedColor(color);

        batch.draw(
            pixel,
            x1,
            y1 - width,
            0f,
            width,
            length,
            width * 2f,
            1f,
            1f,
            MathUtils.atan2(dy, dx)
                * MathUtils.radiansToDegrees
        );

        batch.setPackedColor(previous);
    }

    public void cancel() {
        active = false;
        impact = null;
        finished = null;

        for (FlyingStone s : stones) {
            s.original.setVisible(true);
        }

        stones.clear();
        setVisible(false);
    }
}
