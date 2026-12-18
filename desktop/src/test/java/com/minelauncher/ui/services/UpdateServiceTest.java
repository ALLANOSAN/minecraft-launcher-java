package com.minelauncher.ui.services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: as duas decisões do auto-update — "esta versão remota é mais nova?"
 * e "o arquivo baixado é um JAR utilizável?".
 *
 * <p>As duas eram feitas de forma frágil: comparação por
 * {@code !equals} (que dispara update ao rodar uma build local mais nova) e
 * nenhuma validação do download (que trocava o JAR bom por um HTML de erro
 * e deixava o usuário sem launcher).
 */
class UpdateServiceTest {

    private File tempDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("update-test").toFile();
    }

    @AfterEach
    void tearDown() {
        File[] kids = tempDir.listFiles();
        if (kids != null) for (File k : kids) k.delete();
        tempDir.delete();
    }

    // ===== Comparação de versões =====

    @Test
    void isNewerVersion_detectsUpgrade() {
        assertTrue(UpdateService.isNewerVersion("1.1.6", "1.1.5"));
        assertTrue(UpdateService.isNewerVersion("1.2.0", "1.1.9"));
        assertTrue(UpdateService.isNewerVersion("2.0.0", "1.9.9"));
        assertTrue(UpdateService.isNewerVersion("1.2", "1.1.5"));
    }

    @Test
    void isNewerVersion_falseForSameVersion() {
        assertFalse(UpdateService.isNewerVersion("1.1.5", "1.1.5"));
        assertFalse(UpdateService.isNewerVersion("v1.1.5", "1.1.5"), "prefixo 'v' não muda a versão");
    }

    @Test
    void isNewerVersion_falseForOlderRemote() {
        // Rodar uma build local mais nova não pode "atualizar" para trás.
        assertFalse(UpdateService.isNewerVersion("1.1.4", "1.1.5"));
        assertFalse(UpdateService.isNewerVersion("1.0.0", "1.1.5"));
    }

    @Test
    void isNewerVersion_handlesDifferentSegmentCounts() {
        assertFalse(UpdateService.isNewerVersion("1.1", "1.1.0"));
        assertTrue(UpdateService.isNewerVersion("1.1.0.1", "1.1.0"));
    }

    @Test
    void isNewerVersion_falseForGarbageInput() {
        assertFalse(UpdateService.isNewerVersion(null, "1.1.5"));
        assertFalse(UpdateService.isNewerVersion("1.1.6", null));
        assertFalse(UpdateService.isNewerVersion("versão-nova", "1.1.5"));
    }

    // ===== Validação do download =====

    @Test
    void isUsableJar_trueForRealZipArchive() throws IOException {
        File jar = new File(tempDir, "novo.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Main-Class: com.minelauncher.Main\n".getBytes());
            zip.closeEntry();
        }
        assertTrue(UpdateService.isUsableJar(jar));
    }

    @Test
    void isUsableJar_falseForHtmlErrorPage() throws IOException {
        // Release removida → o servidor devolve HTML com 200. Sobrescrever o
        // JAR com isso deixa o usuário sem launcher.
        File fake = new File(tempDir, "erro.jar");
        Files.writeString(fake.toPath(), "<!DOCTYPE html><html><body>404</body></html>");
        assertFalse(UpdateService.isUsableJar(fake));
    }

    @Test
    void isUsableJar_falseForEmptyOrMissingFile() throws IOException {
        File empty = new File(tempDir, "vazio.jar");
        empty.createNewFile();
        assertFalse(UpdateService.isUsableJar(empty));
        assertFalse(UpdateService.isUsableJar(new File(tempDir, "naoexiste.jar")));
        assertFalse(UpdateService.isUsableJar(null));
    }

    @Test
    void isUsableJar_falseForTruncatedArchive() throws IOException {
        // Download cortado no meio: começa com PK mas não abre como zip.
        File truncated = new File(tempDir, "cortado.jar");
        Files.write(truncated.toPath(), new byte[]{'P', 'K', 3, 4, 0, 0, 0, 0});
        assertFalse(UpdateService.isUsableJar(truncated));
    }
}
