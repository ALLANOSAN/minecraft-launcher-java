package com.minelauncher.skin;

import javafx.animation.AnimationTimer;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Translate;

/**
 * Visualizador 3D da skin: mostra o boneco, gira sozinho e responde ao
 * arrasto do mouse.
 *
 * <p>Renderização nativa do JavaFX — sem WebView. A alternativa era embutir
 * o skinview3d num {@code WebView}, o que arrasta o WebKit inteiro
 * ({@code javafx-web}), depende de rede na primeira carga e já tinha sido
 * revertido neste projeto.
 *
 * <p>A animação só roda enquanto o nó está visível: um launcher parado não
 * deve queimar CPU girando um boneco em aba escondida.
 */
public class SkinViewer3D extends Pane {

    /** Distância da câmera: com FOV padrão, enquadra os 32 px do modelo. */
    private static final double CAMERA_DISTANCE = 72;

    /** Giro por quadro quando ninguém está arrastando (graus). */
    private static final double IDLE_SPIN_PER_FRAME = 0.28;

    /** Quanto o arrasto gira, em graus por pixel. */
    private static final double DRAG_SENSITIVITY = 0.55;

    /** Limite de inclinação vertical, para o boneco não capotar. */
    private static final double MAX_PITCH = 45;

    private final Group modelHolder = new Group();
    private final Rotate spin = new Rotate(-20, Rotate.Y_AXIS);
    private final Rotate pitch = new Rotate(0, Rotate.X_AXIS);
    private final AnimationTimer idleSpin;

    private double lastDragX;
    private double lastDragY;
    private boolean dragging;

    public SkinViewer3D() {
        modelHolder.getTransforms().addAll(pitch, spin);

        Group world = new Group(modelHolder, new AmbientLight(Color.WHITE));

        PerspectiveCamera camera = new PerspectiveCamera(true);
        camera.getTransforms().add(new Translate(0, 0, -CAMERA_DISTANCE));
        camera.setNearClip(0.1);
        camera.setFarClip(1000);

        SubScene subScene = new SubScene(world, 1, 1, true, SceneAntialiasing.BALANCED);
        subScene.setCamera(camera);
        subScene.setFill(Color.TRANSPARENT);
        subScene.widthProperty().bind(widthProperty());
        subScene.heightProperty().bind(heightProperty());
        getChildren().add(subScene);

        idleSpin = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (!dragging) spin.setAngle(spin.getAngle() + IDLE_SPIN_PER_FRAME);
            }
        };

        // Nada de animar aba escondida.
        visibleProperty().addListener((obs, was, isVisible) -> {
            if (isVisible) idleSpin.start(); else idleSpin.stop();
        });

        setOnMousePressed(e -> {
            dragging = true;
            lastDragX = e.getSceneX();
            lastDragY = e.getSceneY();
        });
        setOnMouseDragged(e -> {
            spin.setAngle(spin.getAngle() + (e.getSceneX() - lastDragX) * DRAG_SENSITIVITY);
            pitch.setAngle(clamp(pitch.getAngle() - (e.getSceneY() - lastDragY) * DRAG_SENSITIVITY));
            lastDragX = e.getSceneX();
            lastDragY = e.getSceneY();
        });
        setOnMouseReleased(e -> dragging = false);
    }

    /** Troca a skin exibida. {@code null} limpa o visualizador. */
    public void setSkin(Image skin) {
        modelHolder.getChildren().clear();
        if (skin == null || skin.getPixelReader() == null) return;
        modelHolder.getChildren().add(PlayerModel3D.build(skin));
    }

    /** Volta o boneco para a pose inicial. */
    public void resetView() {
        setYaw(-20);
        pitch.setAngle(0);
    }

    /** Ângulo de giro em torno do eixo vertical, em graus. */
    public void setYaw(double degrees) {
        spin.setAngle(degrees);
    }

    public double getYaw() {
        return spin.getAngle();
    }

    private static double clamp(double angle) {
        return Math.max(-MAX_PITCH, Math.min(MAX_PITCH, angle));
    }
}
