package com.minelauncher.skin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: usar a skin no jogo sem conta Microsoft.
 *
 * <p>Com conta offline o jogo não acha perfil no servidor de sessão e desenha
 * a skin padrão. Essa textura padrão vem do resource pack — então empacotar a
 * skin como resource pack e ligá-la no {@code options.txt} faz o personagem
 * aparecer com ela, sem mod e sem rede.
 */
class OfflineSkinPackTest {

    private static final byte[] FAKE_PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 7, 7};

    private Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("skinpack-test");
    }

    @AfterEach
    void tearDown() throws IOException {
        try (var walk = Files.walk(tempDir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    private List<String> entriesOf(Path zip) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipFile file = new ZipFile(zip.toFile())) {
            var entries = file.entries();
            while (entries.hasMoreElements()) names.add(entries.nextElement().getName());
        }
        return names;
    }

    private byte[] readEntry(Path zip, String name) throws IOException {
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry entry = file.getEntry(name);
            assertNotNull(entry, "entrada ausente no pack: " + name);
            try (var in = file.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    // ===== O pacote =====

    @Test
    void writesAZipInsideTheResourcePacksFolder() throws IOException {
        Path pack = OfflineSkinPack.write(tempDir, FAKE_PNG, "1.21.1");

        assertTrue(Files.isRegularFile(pack), "pack não foi criado");
        assertEquals(tempDir, pack.getParent());
        assertTrue(pack.getFileName().toString().endsWith(".zip"));
    }

    @Test
    void createsTheResourcePacksFolderWhenMissing() throws IOException {
        Path missing = tempDir.resolve("perfil-novo/resourcepacks");
        Path pack = OfflineSkinPack.write(missing, FAKE_PNG, "1.21.1");

        assertTrue(Files.isRegularFile(pack));
    }

    @Test
    void packCarriesTheSkinInEveryDefaultTexturePath() throws IOException {
        // O jogo mudou o caminho da textura padrão na 1.19.3, e escolhe entre
        // Steve e Alex pelo UUID — que numa conta offline não dá para prever.
        // Escrever os quatro caminhos garante que a skin apareça em qualquer caso.
        Path pack = OfflineSkinPack.write(tempDir, FAKE_PNG, "1.21.1");
        List<String> entries = entriesOf(pack);

        assertTrue(entries.contains("assets/minecraft/textures/entity/steve.png"), entries.toString());
        assertTrue(entries.contains("assets/minecraft/textures/entity/alex.png"), entries.toString());
        assertTrue(entries.contains("assets/minecraft/textures/entity/player/wide/steve.png"), entries.toString());
        assertTrue(entries.contains("assets/minecraft/textures/entity/player/slim/alex.png"), entries.toString());
    }

    @Test
    void texturesAreTheSkinItself() throws IOException {
        Path pack = OfflineSkinPack.write(tempDir, FAKE_PNG, "1.20.1");

        assertArrayEquals(FAKE_PNG, readEntry(pack, "assets/minecraft/textures/entity/player/wide/steve.png"));
        assertArrayEquals(FAKE_PNG, readEntry(pack, "assets/minecraft/textures/entity/alex.png"));
    }

    @Test
    void packMcmetaDeclaresTheFormatForTheGameVersion() throws IOException {
        Path pack = OfflineSkinPack.write(tempDir, FAKE_PNG, "1.20.1");
        String mcmeta = new String(readEntry(pack, "pack.mcmeta"));

        assertTrue(mcmeta.contains("\"pack_format\""), mcmeta);
        assertTrue(mcmeta.contains("15"), "1.20.1 usa pack_format 15: " + mcmeta);
        assertTrue(mcmeta.contains("description"), mcmeta);
    }

    @Test
    void rewritingReplacesThePreviousPack() throws IOException {
        OfflineSkinPack.write(tempDir, FAKE_PNG, "1.21.1");
        byte[] other = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        Path pack = OfflineSkinPack.write(tempDir, other, "1.21.1");

        assertArrayEquals(other, readEntry(pack, "assets/minecraft/textures/entity/steve.png"),
                "trocar de skin tem que sobrescrever o pack, não acumular");
    }

    // ===== Formato do pack =====

    @Test
    void packFormatFollowsTheGameEra() {
        assertEquals(1, OfflineSkinPack.packFormatFor("1.8.9"));
        assertEquals(3, OfflineSkinPack.packFormatFor("1.12.2"));
        assertEquals(6, OfflineSkinPack.packFormatFor("1.16.5"));
        assertEquals(7, OfflineSkinPack.packFormatFor("1.17.1"));
        assertEquals(8, OfflineSkinPack.packFormatFor("1.18.2"));
        assertEquals(9, OfflineSkinPack.packFormatFor("1.19.2"));
        assertEquals(15, OfflineSkinPack.packFormatFor("1.20.1"));
    }

    @Test
    void unknownVersionsGetTheNewestKnownFormat() {
        // Número errado só faz o jogo marcar o pack como "incompatível";
        // a textura continua funcionando quando o usuário ativa.
        assertTrue(OfflineSkinPack.packFormatFor("1.99") >= 34);
        assertTrue(OfflineSkinPack.packFormatFor(null) >= 34);
        assertTrue(OfflineSkinPack.packFormatFor("24w14a") >= 34);
    }

    // ===== Ligar no options.txt =====

    @Test
    void addsThePackToAnExistingResourcePacksLine() {
        String options = "lang:pt_br\nresourcePacks:[\"vanilla\"]\nfov:0.0\n";

        String updated = OfflineSkinPack.enableInOptions(options, "MineLauncher-Skin.zip");

        assertTrue(updated.contains("resourcePacks:[\"vanilla\",\"file/MineLauncher-Skin.zip\"]"), updated);
        assertTrue(updated.contains("lang:pt_br"), "as outras opções não podem sumir");
        assertTrue(updated.contains("fov:0.0"), updated);
    }

    @Test
    void doesNotDuplicateWhenAlreadyEnabled() {
        String options = "resourcePacks:[\"vanilla\",\"file/MineLauncher-Skin.zip\"]\n";

        String updated = OfflineSkinPack.enableInOptions(options, "MineLauncher-Skin.zip");

        assertEquals(1, updated.split("MineLauncher-Skin", -1).length - 1,
                "o pack não pode entrar duas vezes: " + updated);
    }

    @Test
    void createsTheLineWhenTheFileHasNoResourcePacksYet() {
        String updated = OfflineSkinPack.enableInOptions("lang:pt_br\n", "MineLauncher-Skin.zip");

        assertTrue(updated.contains("resourcePacks:[\"file/MineLauncher-Skin.zip\"]"), updated);
        assertTrue(updated.contains("lang:pt_br"), updated);
    }

    @Test
    void handlesAnEmptyOptionsFile() {
        String updated = OfflineSkinPack.enableInOptions("", "MineLauncher-Skin.zip");
        assertTrue(updated.contains("resourcePacks:[\"file/MineLauncher-Skin.zip\"]"), updated);
    }

    @Test
    void keepsOtherPacksTheUserHadEnabled() {
        String options = "resourcePacks:[\"vanilla\",\"file/Faithful.zip\"]\n";

        String updated = OfflineSkinPack.enableInOptions(options, "MineLauncher-Skin.zip");

        assertTrue(updated.contains("Faithful.zip"), "pack do usuário foi removido: " + updated);
        assertTrue(updated.contains("MineLauncher-Skin.zip"), updated);
    }
}
