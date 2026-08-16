package com.minelauncher.launcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: assets no formato antigo.
 *
 * <p>Até 1.7.2 o jogo não lê {@code assets/objects/<hash>}; ele espera os
 * arquivos com o nome real dentro de {@code assets/virtual/legacy}. Sem essa
 * cópia o jogo abre mudo e sem traduções — e nada no log denuncia o motivo.
 */
class LegacyAssetsTest {

    private File tempDir;
    private VersionManager versionManager;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("legacy-assets-test").toFile();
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

    /** Cria assets/objects/<pre>/<hash> com conteúdo. */
    private void writeObject(String hash, String content) throws IOException {
        File obj = new File(tempDir, "assets/objects/" + hash.substring(0, 2) + "/" + hash);
        obj.getParentFile().mkdirs();
        Files.writeString(obj.toPath(), content);
    }

    private File writeIndex(String id, String json) throws IOException {
        File index = new File(tempDir, "assets/indexes/" + id + ".json");
        index.getParentFile().mkdirs();
        Files.writeString(index.toPath(), json);
        return index;
    }

    @Test
    void virtualIndex_copiesObjectsToNamedFiles() throws IOException {
        writeObject("aa11bb22", "conteúdo do som");
        File index = writeIndex("pre-1.6", """
                {"virtual":true,"objects":{
                  "minecraft/sounds/random/click.ogg":{"hash":"aa11bb22","size":10}}}""");

        versionManager.materializeVirtualAssets(index);

        File materialized = new File(tempDir, "assets/virtual/legacy/minecraft/sounds/random/click.ogg");
        assertTrue(materialized.isFile(), "asset legado tem que existir com o nome real");
        assertEquals("conteúdo do som", Files.readString(materialized.toPath()));
    }

    @Test
    void modernIndex_doesNotCreateVirtualDirectory() throws IOException {
        writeObject("cc33dd44", "textura");
        File index = writeIndex("17", """
                {"objects":{"minecraft/textures/block/stone.png":{"hash":"cc33dd44","size":10}}}""");

        versionManager.materializeVirtualAssets(index);

        assertFalse(new File(tempDir, "assets/virtual").exists(),
                "índice moderno não usa assets virtuais");
    }

    @Test
    void virtualIndex_isIdempotentAndSkipsMissingObjects() throws IOException {
        writeObject("ee55ff66", "lang");
        File index = writeIndex("legacy", """
                {"map_to_resources":true,"objects":{
                  "minecraft/lang/pt_BR.lang":{"hash":"ee55ff66","size":4},
                  "minecraft/lang/faltando.lang":{"hash":"00000000","size":4}}}""");

        versionManager.materializeVirtualAssets(index);
        versionManager.materializeVirtualAssets(index); // roda de novo: não pode explodir

        assertTrue(new File(tempDir, "assets/virtual/legacy/minecraft/lang/pt_BR.lang").isFile());
        assertFalse(new File(tempDir, "assets/virtual/legacy/minecraft/lang/faltando.lang").exists(),
                "objeto ausente é pulado, não quebra a instalação");
    }

    @Test
    void malformedIndexDoesNotThrow() throws IOException {
        File index = writeIndex("quebrado", "isso não é json");
        assertDoesNotThrow(() -> versionManager.materializeVirtualAssets(index));
    }
}
