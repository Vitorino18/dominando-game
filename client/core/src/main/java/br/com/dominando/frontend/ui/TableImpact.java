package br.com.dominando.frontend.ui;

import br.com.dominando.frontend.audio.GameAudio;
import br.com.dominando.frontend.settings.GameSettings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Disposable;

public final class TableImpact implements Disposable {
    private final Sound knock;
    private final GameSettings settings = new GameSettings();

    private float shakeTime;
    private float shakeDuration;
    private float shakeForce;
    private float jumpHeight;

    public TableImpact() {
        knock = GameAudio.newSound(
            Gdx.files.internal("audio/batida-mesa.mp3")
        );
    }

    public void hit(int stonesRemaining, boolean localMove) {
        if (stonesRemaining < 0) {
            return;
        }

        float excitement = Math.max(
            0f, Math.min(1f, (6f - stonesRemaining) / 6f)
        );

        long id = GameAudio.play(
            knock,
            0.45f + 0.55f * excitement
        );

        if (id >= 0L) {
            knock.setPitch(id, 1f - 0.12f * excitement);
        }

        if (!localMove || stonesRemaining > 3) {
            return;
        }

        beginImpact(excitement);

        vibrate(
            Math.round(30f + 90f * excitement),
            Math.round(90f + 165f * excitement)
        );
    }

    public void passTap() {
        beginImpact(0.55f);
        vibrate(80, 210);
    }

    public void finalHit() {
        long id = GameAudio.play(knock, 1f);

        if (id >= 0L) {
            knock.setPitch(id, 0.78f);
        }

        beginImpact(1f);

        shakeDuration = 0.48f;
        shakeForce = 30f;
        jumpHeight = 0f;

        vibrate(200, 255);
    }

    public void victoryPulse() {
        vibrate(150, 255);
    }

    private void beginImpact(float excitement) {
        shakeTime = 0f;
        shakeDuration = 0.22f + 0.18f * excitement;
        shakeForce = 3f + 14f * excitement;
        jumpHeight = 3f + 23f * excitement;
    }

    private void vibrate(int milliseconds, int amplitude) {
        if (!settings.isVibrationEnabled()
            || Gdx.app.getType() != ApplicationType.Android
            || !Gdx.input.isPeripheralAvailable(
            Input.Peripheral.Vibrator
        )) {
            return;
        }

        try {
            Gdx.input.vibrate(milliseconds, amplitude, true);
        } catch (RuntimeException error) {
            Gdx.app.error(
                "Vibracao",
                "Não foi possível vibrar.",
                error
            );
        }
    }

    public void draw(
        Stage stage,
        Actor table,
        Actor stones,
        float delta,
        boolean active
    ) {
        if (!active) {
            stop();
        } else {
            shakeTime += Math.max(0f, delta);
        }

        float offsetX = 0f;
        float offsetY = 0f;
        float jump = 0f;

        if (active && shakeTime < shakeDuration) {
            float progress = shakeTime / shakeDuration;
            float decay = 1f - progress;
            float force = shakeForce * decay * decay;

            offsetX = (float) Math.sin(shakeTime * 95f)
                * force * 0.45f;

            offsetY = (float) Math.sin(shakeTime * 120f)
                * force;

            jump = (float) Math.sin(Math.PI * progress)
                * jumpHeight;
        }

        float tableX = table.getX();
        float tableY = table.getY();
        float stonesX = stones.getX();
        float stonesY = stones.getY();

        try {
            table.setPosition(
                tableX + offsetX,
                tableY + offsetY
            );

            stones.setPosition(
                stonesX + offsetX,
                stonesY + offsetY + jump
            );

            stage.draw();
        } finally {
            table.setPosition(tableX, tableY);
            stones.setPosition(stonesX, stonesY);
        }
    }

    public void stop() {
        shakeTime = 0f;
        shakeDuration = 0f;
        shakeForce = 0f;
        jumpHeight = 0f;
        knock.stop();
    }

    @Override
    public void dispose() {
        stop();
        GameAudio.dispose(knock);
    }
}
