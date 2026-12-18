package com.minelauncher.ui;

import com.google.inject.Guice;
import com.google.inject.Injector;
import com.minelauncher.di.GuiceControllerFactory;
import com.minelauncher.di.LauncherModule;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: a janela realmente monta?
 *
 * <p>Carrega o FXML de verdade, com o controller de verdade, injetado pelo
 * Guice de verdade, aplica o CSS e força o layout. Pega a classe de falha
 * que nem o compilador nem os testes de contrato veem: erro de CSS que
 * derruba o skin, {@code initialize()} estourando, nó que não existe.
 *
 * <p>Também grava {@code target/ui-preview.png} — é assim que a tela é
 * conferida sem abrir o launcher.
 *
 * <p>Precisa de display; em CI sem tela o teste se pula sozinho.
 */
class UiSmokeTest {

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

    @Test
    void mainWindowBuildsAndRenders() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o smoke da UI");

        startToolkit();

        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<WritableImage> snapshot = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                Injector injector = Guice.createInjector(new LauncherModule());
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/fxml/main.fxml"));
                loader.setControllerFactory(new GuiceControllerFactory(injector));

                Parent root = loader.load();
                Scene scene = new Scene(root, 1210, 750);
                scene.getStylesheets().add(
                        getClass().getResource("/css/dark-theme.css").toExternalForm());

                root.applyCss();
                root.layout();
                snapshot.set(scene.snapshot(null));
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });

        assertTrue(done.await(60, TimeUnit.SECONDS), "montagem da janela travou");

        if (failure.get() != null) {
            fail("janela não montou: " + failure.get(), failure.get());
        }

        WritableImage image = snapshot.get();
        assertNotNull(image, "nenhuma imagem renderizada");
        assertEquals(1210, (int) image.getWidth());
        assertEquals(750, (int) image.getHeight());

        File out = new File("target/ui-preview.png");
        ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", out);
        assertTrue(out.length() > 0, "preview vazio");
    }

    /**
     * Renderiza cada aba. Uma tela só é conferida se for desenhada — e as
     * abas escondidas são justamente onde um erro de layout passa batido.
     */
    @Test
    void everyTabRenders() throws Exception {
        Assumptions.assumeFalse(java.awt.GraphicsEnvironment.isHeadless(),
                "sem display: pulando o smoke da UI");

        startToolkit();

        String[] panes = {"homePane", "versionsPane", "modsPane", "resourcePacksPane",
                "savesPane", "screenshotsPane", "skinsPane", "settingsPane"};

        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                Injector injector = Guice.createInjector(new LauncherModule());
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main.fxml"));
                loader.setControllerFactory(new GuiceControllerFactory(injector));

                Parent root = loader.load();
                Scene scene = new Scene(root, 1210, 750);
                scene.getStylesheets().add(
                        getClass().getResource("/css/dark-theme.css").toExternalForm());

                // O conteúdo do ScrollPane só entra no grafo depois que o
                // skin é criado — sem esta passada, lookup() não acha nada.
                root.applyCss();
                root.layout();

                for (String paneId : panes) {
                    for (String other : panes) {
                        javafx.scene.Node node = scene.lookup("#" + other);
                        assertNotNull(node, "pane não encontrado no FXML: " + other);
                        node.setVisible(other.equals(paneId));
                        node.setManaged(other.equals(paneId));
                    }
                    root.applyCss();
                    root.layout();
                    WritableImage shot = scene.snapshot(null);
                    ImageIO.write(SwingFXUtils.fromFXImage(shot, null), "png",
                            new File("target/ui-" + paneId.replace("Pane", "") + ".png"));
                }
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });

        assertTrue(done.await(120, TimeUnit.SECONDS), "renderização das abas travou");
        if (failure.get() != null) {
            fail("aba não renderizou: " + failure.get(), failure.get());
        }

        for (String paneId : panes) {
            File shot = new File("target/ui-" + paneId.replace("Pane", "") + ".png");
            assertTrue(shot.isFile() && shot.length() > 0, "sem preview para " + paneId);
        }
    }
}
