package com.minelauncher.launcher;

import com.google.gson.Gson;
import com.minelauncher.models.VersionDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: o pipeline completo por mod loader — JSON em disco →
 * {@code getVersionDetail} (com merge de {@code inheritsFrom}) →
 * classpath e argumentos do jogo.
 *
 * <p>Um teste por loader suportado, com o formato de JSON que cada um
 * realmente publica. É o que responde "esse loader sobe ou não":
 * <ul>
 *   <li><b>Forge moderno</b> e <b>NeoForge</b> — {@code downloads.artifact};</li>
 *   <li><b>Fabric</b> e <b>Quilt</b> — coordenada maven + {@code url};</li>
 *   <li><b>Forge legado</b> (1.12.2) — maven + {@code minecraftArguments}
 *       com o {@code --tweakClass}.</li>
 * </ul>
 */
class LoaderSupportTest {

    private static final Gson GSON = new Gson();

    private File tempDir;
    private VersionManager versionManager;
    private LibraryVerifier libraryVerifier;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("loader-support-test").toFile();
        versionManager = new VersionManager(tempDir);
        libraryVerifier = new LibraryVerifier(tempDir, new DownloadManager());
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

    /** JSON da versão base (vanilla), no formato da Mojang. */
    private void writeVanilla(String id, String javaMajor) throws IOException {
        writeVersionJson(id, """
                {"id":"%s","mainClass":"net.minecraft.client.main.Main",
                 "assets":"%s","javaVersion":{"component":"java-runtime","majorVersion":%s},
                 "arguments":{"game":["--username","${auth_player_name}"],
                              "jvm":["-Djava.library.path=${natives_directory}","-cp","${classpath}"]},
                 "libraries":[{"name":"com.mojang:logging:1.1.1",
                   "downloads":{"artifact":{"path":"com/mojang/logging/1.1.1/logging-1.1.1.jar",
                     "sha1":"","url":"https://libraries.minecraft.net/com/mojang/logging/1.1.1/logging-1.1.1.jar"}}}]}
                """.formatted(id, id, javaMajor));
        touchLibrary("com/mojang/logging/1.1.1/logging-1.1.1.jar");
        touchClientJar(id);
    }

    private void writeVersionJson(String id, String json) throws IOException {
        File dir = new File(tempDir, "versions/" + id);
        dir.mkdirs();
        Files.writeString(new File(dir, id + ".json").toPath(), json);
    }

    private void touchLibrary(String relativePath) throws IOException {
        File file = new File(tempDir, "libraries/" + relativePath);
        file.getParentFile().mkdirs();
        Files.writeString(file.toPath(), "jar falso");
    }

    private void touchClientJar(String versionId) throws IOException {
        File jar = new File(tempDir, "versions/" + versionId + "/" + versionId + ".jar");
        jar.getParentFile().mkdirs();
        Files.writeString(jar.toPath(), "client falso");
    }

    // ===== Forge moderno =====

    @Test
    void forgeModern_classpathAndMainClassAreResolved() throws IOException {
        writeVanilla("1.20.1", "17");
        writeVersionJson("1.20.1-forge-47.4.10", """
                {"id":"1.20.1-forge-47.4.10","inheritsFrom":"1.20.1",
                 "mainClass":"cpw.mods.bootstraplauncher.BootstrapLauncher",
                 "libraries":[{"name":"net.minecraftforge:forge:1.20.1-47.4.10:universal",
                   "downloads":{"artifact":{
                     "path":"net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-universal.jar",
                     "sha1":"","url":""}}}]}""");
        touchLibrary("net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-universal.jar");
        touchClientJar("1.20.1-forge-47.4.10");

        VersionDetail detail = versionManager.getVersionDetail("1.20.1-forge-47.4.10");
        String classpath = libraryVerifier.buildClasspath(detail, "1.20.1-forge-47.4.10");

        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", detail.getMainClass());
        assertTrue(classpath.contains("forge-1.20.1-47.4.10-universal.jar"),
                "jar do Forge tem que entrar no classpath: " + classpath);
        assertTrue(classpath.contains("logging-1.1.1.jar"), "libraries herdadas do vanilla também");
        assertEquals(17, JavaRequirement.forVersionDetail(detail, "1.20.1"));
    }

    // ===== NeoForge =====

    @Test
    void neoforge_classpathAndInheritedJavaVersion() throws IOException {
        writeVanilla("1.21.1", "21");
        writeVersionJson("neoforge-21.1.228", """
                {"id":"neoforge-21.1.228","inheritsFrom":"1.21.1",
                 "mainClass":"cpw.mods.bootstraplauncher.BootstrapLauncher",
                 "libraries":[{"name":"net.neoforged:neoforge:21.1.228:universal",
                   "downloads":{"artifact":{
                     "path":"net/neoforged/neoforge/21.1.228/neoforge-21.1.228-universal.jar",
                     "sha1":"","url":""}}}]}""");
        touchLibrary("net/neoforged/neoforge/21.1.228/neoforge-21.1.228-universal.jar");

        VersionDetail detail = versionManager.getVersionDetail("neoforge-21.1.228");
        String classpath = libraryVerifier.buildClasspath(detail, "neoforge-21.1.228");

        assertTrue(classpath.contains("neoforge-21.1.228-universal.jar"), classpath);
        assertEquals(21, JavaRequirement.forVersionDetail(detail, "1.21.1"),
                "javaVersion tem que ser herdada do vanilla");
    }

    // ===== Fabric =====

    @Test
    void fabric_mavenLibrariesEnterClasspath() throws IOException {
        writeVanilla("1.21.1", "21");
        writeVersionJson("fabric-loader-0.19.2-1.21.1", """
                {"id":"fabric-loader-0.19.2-1.21.1","inheritsFrom":"1.21.1",
                 "mainClass":"net.fabricmc.loader.impl.launch.knot.KnotClient",
                 "libraries":[
                   {"name":"org.ow2.asm:asm:9.9","url":"https://maven.fabricmc.net/"},
                   {"name":"net.fabricmc:fabric-loader:0.19.2","url":"https://maven.fabricmc.net/"}]}""");
        touchLibrary("org/ow2/asm/asm/9.9/asm-9.9.jar");
        touchLibrary("net/fabricmc/fabric-loader/0.19.2/fabric-loader-0.19.2.jar");

        VersionDetail detail = versionManager.getVersionDetail("fabric-loader-0.19.2-1.21.1");
        String classpath = libraryVerifier.buildClasspath(detail, "fabric-loader-0.19.2-1.21.1");

        assertEquals("net.fabricmc.loader.impl.launch.knot.KnotClient", detail.getMainClass());
        assertTrue(classpath.contains("fabric-loader-0.19.2.jar"),
                "sem o fabric-loader no classpath o jogo morre em ClassNotFoundException: " + classpath);
        assertTrue(classpath.contains("asm-9.9.jar"), classpath);
    }

    // ===== Quilt =====

    @Test
    void quilt_mavenLibrariesEnterClasspath() throws IOException {
        writeVanilla("1.20.1", "17");
        writeVersionJson("quilt-loader-0.23.1-1.20.1", """
                {"id":"quilt-loader-0.23.1-1.20.1","inheritsFrom":"1.20.1",
                 "mainClass":"org.quiltmc.loader.impl.launch.knot.KnotClient",
                 "libraries":[{"name":"org.quiltmc:quilt-loader:0.23.1","url":"https://maven.quiltmc.org/repository/release/"}]}""");
        touchLibrary("org/quiltmc/quilt-loader/0.23.1/quilt-loader-0.23.1.jar");

        VersionDetail detail = versionManager.getVersionDetail("quilt-loader-0.23.1-1.20.1");
        String classpath = libraryVerifier.buildClasspath(detail, "quilt-loader-0.23.1-1.20.1");

        assertEquals("org.quiltmc.loader.impl.launch.knot.KnotClient", detail.getMainClass());
        assertTrue(classpath.contains("quilt-loader-0.23.1.jar"), classpath);
    }

    // ===== Forge legado (1.12.2) =====

    @Test
    void forgeLegacy_keepsTweakClassAndMavenLibraries() throws IOException {
        // Vanilla 1.12.2 usa minecraftArguments, e o Forge sobrescreve a
        // string inteira acrescentando o --tweakClass.
        writeVersionJson("1.12.2", """
                {"id":"1.12.2","mainClass":"net.minecraft.client.main.Main","assets":"1.12",
                 "javaVersion":{"component":"jre-legacy","majorVersion":8},
                 "minecraftArguments":"--username ${auth_player_name} --version ${version_name}",
                 "libraries":[{"name":"net.minecraft:launchwrapper:1.12"}]}""");
        touchLibrary("net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar");
        touchClientJar("1.12.2");

        writeVersionJson("1.12.2-forge-14.23.5.2860", """
                {"id":"1.12.2-forge-14.23.5.2860","inheritsFrom":"1.12.2",
                 "mainClass":"net.minecraft.launchwrapper.Launch",
                 "minecraftArguments":"--username ${auth_player_name} --version ${version_name} \
--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker",
                 "libraries":[{"name":"net.minecraftforge:forge:1.12.2-14.23.5.2860"}]}""");
        touchLibrary("net/minecraftforge/forge/1.12.2-14.23.5.2860/forge-1.12.2-14.23.5.2860.jar");

        VersionDetail detail = versionManager.getVersionDetail("1.12.2-forge-14.23.5.2860");
        String classpath = libraryVerifier.buildClasspath(detail, "1.12.2-forge-14.23.5.2860");
        List<String> gameArgs = detail.resolveGameArgs(GSON);

        assertEquals("net.minecraft.launchwrapper.Launch", detail.getMainClass());
        assertTrue(classpath.contains("forge-1.12.2-14.23.5.2860.jar"), classpath);
        assertTrue(classpath.contains("launchwrapper-1.12.jar"), "library herdada do vanilla: " + classpath);
        assertTrue(gameArgs.contains("--tweakClass"),
                "sem --tweakClass o Forge antigo não carrega nenhum mod: " + gameArgs);
        assertTrue(gameArgs.contains("net.minecraftforge.fml.common.launcher.FMLTweaker"), gameArgs.toString());
        assertEquals(8, JavaRequirement.forVersionDetail(detail, "1.12.2"));
    }

    // ===== Vanilla =====

    @Test
    void vanillaModern_classpathAndArgs() throws IOException {
        writeVanilla("1.21.1", "21");

        VersionDetail detail = versionManager.getVersionDetail("1.21.1");
        String classpath = libraryVerifier.buildClasspath(detail, "1.21.1");

        assertTrue(classpath.contains("logging-1.1.1.jar"), classpath);
        assertTrue(classpath.contains("1.21.1.jar"), "client jar no fim do classpath: " + classpath);
        assertEquals(List.of("--username", "${auth_player_name}"), detail.resolveGameArgs(GSON));
        assertEquals(21, JavaRequirement.forVersionDetail(detail, "1.21.1"));
    }

    @Test
    void vanillaLegacy_usesMinecraftArgumentsAndJava8() throws IOException {
        writeVersionJson("1.7.10", """
                {"id":"1.7.10","mainClass":"net.minecraft.client.main.Main","assets":"1.7.10",
                 "javaVersion":{"component":"jre-legacy","majorVersion":8},
                 "minecraftArguments":"--username ${auth_player_name} --userProperties ${user_properties}",
                 "libraries":[]}""");
        touchClientJar("1.7.10");

        VersionDetail detail = versionManager.getVersionDetail("1.7.10");

        assertTrue(detail.resolveGameArgs(GSON).contains("--userProperties"),
                "1.7.10 não sobe sem --userProperties");
        assertEquals(8, JavaRequirement.forVersionDetail(detail, "1.7.10"));
    }
}
