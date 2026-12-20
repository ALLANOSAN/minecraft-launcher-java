package com.minelauncher.launcher;

import com.google.gson.Gson;
import com.minelauncher.models.VersionDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: "qual Java esse perfil precisa?" — respondido a partir de três
 * fontes, na ordem de confiança:
 * <ol>
 *   <li>o {@code javaVersion} do JSON da versão (vanilla e modded moderno);</li>
 *   <li>a versão do Minecraft, quando o JSON não declara (versões antigas);</li>
 *   <li>o bytecode dos jars em {@code mods/} — um mod compilado para Java 21
 *       não roda numa JVM 17, mesmo que o Minecraft rode.</li>
 * </ol>
 */
class JavaRequirementTest {

    private static final Gson GSON = new Gson();
    private File tempDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("javareq-test").toFile();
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

    // ===== 1. Versão do Minecraft =====

    @Test
    void forMinecraftVersion_mapsEraToJavaMajor() {
        assertEquals(8, JavaRequirement.forMinecraftVersion("1.7.10"));
        assertEquals(8, JavaRequirement.forMinecraftVersion("1.12.2"));
        assertEquals(8, JavaRequirement.forMinecraftVersion("1.16.5"));
        assertEquals(17, JavaRequirement.forMinecraftVersion("1.17"));
        assertEquals(17, JavaRequirement.forMinecraftVersion("1.18.2"));
        assertEquals(17, JavaRequirement.forMinecraftVersion("1.20.4"));
        assertEquals(21, JavaRequirement.forMinecraftVersion("1.20.5"));
        assertEquals(21, JavaRequirement.forMinecraftVersion("1.21.8"));
    }

    @Test
    void forMinecraftVersion_numeracaoPorAnoPedeJava25() {
        // Desde 2026 a Mojang numera pelo ano (26.1, 26.4.1); o JSON delas pede Java 25
        assertEquals(25, JavaRequirement.forMinecraftVersion("26.1"));
        assertEquals(25, JavaRequirement.forMinecraftVersion("26.4.1"));
        assertEquals(21, JavaRequirement.forMinecraftVersion("1.21.11"));
    }

    @Test
    void forMinecraftVersion_unparseableFallsBackToModernDefault() {
        assertEquals(JavaRequirement.DEFAULT_JAVA, JavaRequirement.forMinecraftVersion("24w14a"));
        assertEquals(JavaRequirement.DEFAULT_JAVA, JavaRequirement.forMinecraftVersion(null));
    }

    // ===== 2. JSON da versão =====

    @Test
    void forVersionDetail_prefersDeclaredJavaVersion() {
        VersionDetail detail = GSON.fromJson(
                "{\"javaVersion\":{\"component\":\"jre-legacy\",\"majorVersion\":8}}",
                VersionDetail.class);
        // Mesmo alegando 1.21, o JSON manda: essa versão roda em Java 8.
        assertEquals(8, JavaRequirement.forVersionDetail(detail, "1.21"));
    }

    @Test
    void forVersionDetail_fallsBackToMinecraftVersionWhenAbsent() {
        // JSONs de Forge/Fabric antigos não declaram javaVersion.
        VersionDetail detail = GSON.fromJson("{}", VersionDetail.class);
        assertEquals(8, JavaRequirement.forVersionDetail(detail, "1.12.2"));
        assertEquals(17, JavaRequirement.forVersionDetail(detail, "1.20.1"));
    }

    @Test
    void forVersionDetail_nullDetailUsesMinecraftVersion() {
        assertEquals(8, JavaRequirement.forVersionDetail(null, "1.8.9"));
    }

    // ===== 3. Bytecode dos mods =====

    @Test
    void classFileMajorToJava_mapsBytecodeVersion() {
        assertEquals(8, JavaRequirement.classFileMajorToJava(52));
        assertEquals(17, JavaRequirement.classFileMajorToJava(61));
        assertEquals(21, JavaRequirement.classFileMajorToJava(65));
    }

    @Test
    void forModJar_readsHighestBytecodeVersionInJar() throws IOException {
        File jar = new File(tempDir, "algummod.jar");
        writeJarWithClasses(jar, 52, 61);
        assertEquals(17, JavaRequirement.forModJar(jar),
                "o mod só roda na JVM que aceita a maior versão de bytecode");
    }

    @Test
    void forModJar_ignoresMultiReleaseOverlays() throws IOException {
        // META-INF/versions/* são opcionais em runtime — não elevam o mínimo.
        File jar = new File(tempDir, "multirelease.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
            putClass(zip, "com/exemplo/Mod.class", 52);
            putClass(zip, "META-INF/versions/21/com/exemplo/Mod.class", 65);
        }
        assertEquals(8, JavaRequirement.forModJar(jar));
    }

    @Test
    void forModJar_jarWithoutClassesReturnsUnknown() throws IOException {
        File jar = new File(tempDir, "recursos.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
            zip.putNextEntry(new ZipEntry("assets/icone.png"));
            zip.write(new byte[]{1, 2, 3});
            zip.closeEntry();
        }
        assertEquals(JavaRequirement.UNKNOWN, JavaRequirement.forModJar(jar));
    }

    @Test
    void forModJar_corruptedJarReturnsUnknownInsteadOfThrowing() throws IOException {
        File notAJar = new File(tempDir, "quebrado.jar");
        Files.writeString(notAJar.toPath(), "isso não é um zip");
        assertEquals(JavaRequirement.UNKNOWN, JavaRequirement.forModJar(notAJar));
    }

    @Test
    void forModsDir_returnsHighestAcrossEnabledMods() throws IOException {
        File modsDir = new File(tempDir, "mods");
        modsDir.mkdirs();
        writeJarWithClasses(new File(modsDir, "a.jar"), 52);
        writeJarWithClasses(new File(modsDir, "b.jar"), 65);
        // Mod desativado não conta — não é carregado pelo jogo.
        writeJarWithClasses(new File(modsDir, "c.jar.disabled"), 66);

        assertEquals(21, JavaRequirement.forModsDir(modsDir));
    }

    @Test
    void forModsDir_missingOrEmptyDirReturnsUnknown() throws IOException {
        assertEquals(JavaRequirement.UNKNOWN, JavaRequirement.forModsDir(new File(tempDir, "naoexiste")));
        File vazio = new File(tempDir, "vazio");
        vazio.mkdirs();
        assertEquals(JavaRequirement.UNKNOWN, JavaRequirement.forModsDir(vazio));
    }

    // ===== Resolução final =====

    @Test
    void resolve_takesHighestBetweenVersionAndMods() throws IOException {
        VersionDetail detail = GSON.fromJson(
                "{\"javaVersion\":{\"majorVersion\":17}}", VersionDetail.class);
        File modsDir = new File(tempDir, "mods");
        modsDir.mkdirs();
        writeJarWithClasses(new File(modsDir, "moderno.jar"), 65);

        assertEquals(21, JavaRequirement.resolve(detail, "1.20.1", modsDir),
                "mod em Java 21 num MC de Java 17 exige a JVM maior");
    }

    @Test
    void resolve_ignoresModsWhenTheyAreOlderThanTheGame() throws IOException {
        VersionDetail detail = GSON.fromJson(
                "{\"javaVersion\":{\"majorVersion\":21}}", VersionDetail.class);
        File modsDir = new File(tempDir, "mods");
        modsDir.mkdirs();
        writeJarWithClasses(new File(modsDir, "antigo.jar"), 52);

        assertEquals(21, JavaRequirement.resolve(detail, "1.21.1", modsDir));
    }

    @Test
    void resolve_withoutModsDirUsesVersionOnly() {
        VersionDetail detail = GSON.fromJson("{}", VersionDetail.class);
        assertEquals(8, JavaRequirement.resolve(detail, "1.12.2", null));
    }

    // ===== Helpers =====

    private static void writeJarWithClasses(File jar, int... majors) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar.toPath()))) {
            int i = 0;
            for (int major : majors) {
                putClass(zip, "com/exemplo/Classe" + (i++) + ".class", major);
            }
        }
    }

    private static void putClass(ZipOutputStream zip, String entryName, int major) throws IOException {
        zip.putNextEntry(new ZipEntry(entryName));
        writeClassHeader(zip, major);
        zip.closeEntry();
    }

    /** Cabeçalho mínimo de .class: CAFEBABE + minor + major. */
    private static void writeClassHeader(OutputStream out, int major) throws IOException {
        out.write(new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE});
        out.write(new byte[]{0x00, 0x00});
        out.write(new byte[]{(byte) ((major >> 8) & 0xFF), (byte) (major & 0xFF)});
        out.write(new byte[16]); // corpo irrelevante para a detecção
    }
}
