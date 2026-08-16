package com.minelauncher.skin;

import com.minelauncher.skin.SkinLayout.Face;
import com.minelauncher.skin.SkinLayout.Part;
import com.minelauncher.skin.SkinLayout.Rect;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: o que aparece na tela.
 *
 * <p>Os testes de layout e de malha garantem os números; este garante a
 * imagem. A skin de teste pinta cada face de uma cor, então basta contar
 * pixels do render para saber qual face está virada para a câmera — é como
 * se pega o erro clássico de "o boneco nasce de costas" ou de textura
 * embaralhada entre as faces.
 */
class SkinViewer3DTest {

    private static final Map<Face, Color> FACE_COLORS = new EnumMap<>(Map.of(
            Face.FRONT, Color.rgb(0, 200, 0),
            Face.BACK, Color.rgb(200, 0, 0),
            Face.RIGHT, Color.rgb(0, 0, 200),
            Face.LEFT, Color.rgb(200, 200, 0),
            Face.UP, Color.rgb(200, 0, 200),
            Face.DOWN, Color.rgb(0, 200, 200)));

    private static boolean toolkitStarted = false;

    private static void startToolkit() throws InterruptedException {
        if (toolkitStarted) return;
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(30, TimeUnit.SECONDS), "toolkit JavaFX não iniciou");
        toolkitStarted = true;
    }

    /** Roda o bloco na thread do JavaFX e devolve o resultado. */
    private <T> T onFxThread(Supplier<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                result.set(work.get());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS), "bloco na thread do JavaFX travou");
        if (failure.get() != null) fail("falhou na thread do JavaFX: " + failure.get(), failure.get());
        return result.get();
    }

    /** Skin 64×64 com uma cor por face, em todas as partes do corpo. */
    private static Image paintedSkin() {
        WritableImage skin = new WritableImage(64, 64);
        PixelWriter writer = skin.getPixelWriter();
        for (Part part : Part.values()) {
            for (Face face : Face.values()) {
                Rect r = SkinLayout.uv(part, face, false, false, false);
                for (int y = r.y(); y < r.y() + r.h(); y++) {
                    for (int x = r.x(); x < r.x() + r.w(); x++) {
                        writer.setColor(x, y, FACE_COLORS.get(face));
                    }
                }
            }
        }
        return skin;
    }

    /** Qual cor de face domina o render neste ângulo. */
    private Face dominantFace(double yaw) throws Exception {
        WritableImage shot = onFxThread(() -> {
            SkinViewer3D viewer = new SkinViewer3D();
            viewer.setPrefSize(300, 340);
            viewer.setSkin(paintedSkin());
            viewer.setYaw(yaw);

            Group root = new Group(viewer);
            new Scene(root, 300, 340);
            root.applyCss();
            root.layout();

            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.BLACK);
            return viewer.snapshot(params, null);
        });

        Map<Face, Integer> counts = new EnumMap<>(Face.class);
        PixelReader reader = shot.getPixelReader();
        for (int y = 0; y < shot.getHeight(); y++) {
            for (int x = 0; x < shot.getWidth(); x++) {
                Face face = closestFace(reader.getColor(x, y));
                if (face != null) counts.put(face, counts.getOrDefault(face, 0) + 1);
            }
        }

        assertFalse(counts.isEmpty(), "nada foi desenhado no ângulo " + yaw);
        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .orElseThrow()
                .getKey();
    }

    /** Casa a cor do pixel com a face que a pintou, ignorando o fundo. */
    private static Face closestFace(Color color) {
        if (color.getOpacity() < 0.5) return null;
        Face best = null;
        double bestDistance = 0.25; // tolerância para antialiasing das bordas
        for (Map.Entry<Face, Color> entry : FACE_COLORS.entrySet()) {
            Color c = entry.getValue();
            double distance = Math.pow(color.getRed() - c.getRed(), 2)
                    + Math.pow(color.getGreen() - c.getGreen(), 2)
                    + Math.pow(color.getBlue() - c.getBlue(), 2);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entry.getKey();
            }
        }
        return best;
    }

    @Test
    void modelFacesTheCameraAtZeroYaw() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o render 3D");
        startToolkit();

        assertEquals(Face.FRONT, dominantFace(0),
                "no ângulo inicial o boneco tem que estar de frente, não de costas");
    }

    @Test
    void turningHalfATurnShowsTheBack() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o render 3D");
        startToolkit();

        assertEquals(Face.BACK, dominantFace(180));
    }

    @Test
    void quarterTurnsShowTheTwoDifferentSides() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o render 3D");
        startToolkit();

        Face atNinety = dominantFace(90);
        Face atTwoSeventy = dominantFace(270);

        assertTrue(atNinety == Face.LEFT || atNinety == Face.RIGHT, "esperava um perfil, veio " + atNinety);
        assertTrue(atTwoSeventy == Face.LEFT || atTwoSeventy == Face.RIGHT, "esperava um perfil, veio " + atTwoSeventy);
        assertNotEquals(atNinety, atTwoSeventy, "os dois perfis não podem mostrar a mesma face");
    }

    @Test
    void renderedModelIsTallerThanItIsWide() throws Exception {
        // Proporção de gente: se sair achatado ou esticado, a montagem das
        // peças ou a escala está errada.
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o render 3D");
        startToolkit();

        WritableImage shot = onFxThread(() -> {
            SkinViewer3D viewer = new SkinViewer3D();
            viewer.setPrefSize(300, 340);
            viewer.setSkin(paintedSkin());
            viewer.setYaw(0);
            Group root = new Group(viewer);
            new Scene(root, 300, 340);
            root.applyCss();
            root.layout();
            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.BLACK);
            return viewer.snapshot(params, null);
        });

        int minX = Integer.MAX_VALUE, maxX = -1, minY = Integer.MAX_VALUE, maxY = -1;
        PixelReader reader = shot.getPixelReader();
        for (int y = 0; y < shot.getHeight(); y++) {
            for (int x = 0; x < shot.getWidth(); x++) {
                if (closestFace(reader.getColor(x, y)) == null) continue;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
        }

        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        assertTrue(height > width, "boneco mais largo que alto: " + width + "x" + height);
        assertTrue(height > 150, "boneco pequeno demais no visor: " + height + "px");

        ImageIO.write(SwingFXUtils.fromFXImage(shot, null), "png", new File("target/ui-skin3d.png"));
    }
}
