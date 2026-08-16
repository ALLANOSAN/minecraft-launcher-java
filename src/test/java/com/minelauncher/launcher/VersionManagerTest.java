package com.minelauncher.launcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: "esta versão está instalada de verdade?" e o preparo do diretório
 * para os instaladores de mod loader.
 */
class VersionManagerTest {

    private File tempDir;
    private VersionManager versionManager;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("versionmanager-test").toFile();
        versionManager = new VersionManager(tempDir);
    }

    @AfterEach
    void tearDown() {
        deleteRecursively(tempDir);
    }

    private static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursively(k);
        }
        f.delete();
    }

    private File writeVersion(String id, String json) throws IOException {
        File dir = new File(tempDir, "versions/" + id);
        dir.mkdirs();
        Files.writeString(new File(dir, id + ".json").toPath(), json);
        return dir;
    }

    // ===== Instalação completa vs. pela metade =====

    @Test
    void isVersionComplete_falseWhenOnlyJsonExists() throws IOException {
        // O JSON é gravado ANTES do jar/assets/libs. Um download interrompido
        // deixa exatamente esse estado — e antes o launcher considerava
        // "instalado", pulava o download e o jogo abria sem o client jar.
        writeVersion("1.20.1", "{\"id\":\"1.20.1\"}");

        assertTrue(versionManager.getInstalledVersions().contains("1.20.1"),
                "continua aparecendo na lista da UI");
        assertFalse(versionManager.isVersionComplete("1.20.1"),
                "mas não conta como pronta para jogar");
    }

    @Test
    void isVersionComplete_trueWhenJsonAndJarExist() throws IOException {
        File dir = writeVersion("1.20.1", "{\"id\":\"1.20.1\"}");
        Files.writeString(new File(dir, "1.20.1.jar").toPath(), "jar falso");

        assertTrue(versionManager.isVersionComplete("1.20.1"));
    }

    @Test
    void isVersionComplete_moddedVersionUsesParentJar() throws IOException {
        // Forge/Fabric não têm jar próprio: rodam com o jar da versão base.
        File base = writeVersion("1.20.1", "{\"id\":\"1.20.1\"}");
        Files.writeString(new File(base, "1.20.1.jar").toPath(), "jar falso");
        writeVersion("1.20.1-forge-47.4.10",
                "{\"id\":\"1.20.1-forge-47.4.10\",\"inheritsFrom\":\"1.20.1\"}");

        assertTrue(versionManager.isVersionComplete("1.20.1-forge-47.4.10"));
    }

    @Test
    void isVersionComplete_moddedVersionWithIncompleteParentIsIncomplete() throws IOException {
        writeVersion("1.20.1", "{\"id\":\"1.20.1\"}"); // sem jar
        writeVersion("1.20.1-forge-47.4.10",
                "{\"id\":\"1.20.1-forge-47.4.10\",\"inheritsFrom\":\"1.20.1\"}");

        assertFalse(versionManager.isVersionComplete("1.20.1-forge-47.4.10"));
    }

    @Test
    void isVersionComplete_falseForUnknownVersion() {
        assertFalse(versionManager.isVersionComplete("naoexiste"));
        assertFalse(versionManager.isVersionComplete(null));
    }

    // ===== Preparo para os instaladores de loader =====

    @Test
    void ensureLauncherProfiles_createsStubWhenMissing() throws IOException {
        // O instalador do Forge/NeoForge aborta se não achar esse arquivo —
        // é o erro clássico de instalar Forge num .minecraft que nunca rodou
        // o launcher oficial.
        File profiles = new File(tempDir, "launcher_profiles.json");
        assertFalse(profiles.exists());

        versionManager.ensureLauncherProfiles();

        assertTrue(profiles.exists());
        assertTrue(Files.readString(profiles.toPath()).contains("profiles"));
    }

    @Test
    void ensureLauncherProfiles_doesNotOverwriteExistingFile() throws IOException {
        File profiles = new File(tempDir, "launcher_profiles.json");
        Files.writeString(profiles.toPath(), "{\"profiles\":{\"meu\":{}}}");

        versionManager.ensureLauncherProfiles();

        assertTrue(Files.readString(profiles.toPath()).contains("meu"),
                "arquivo do launcher oficial não pode ser sobrescrito");
    }
}
