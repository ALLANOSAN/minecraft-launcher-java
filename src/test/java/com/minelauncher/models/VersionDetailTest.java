package com.minelauncher.models;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: o JSON de versão (Mojang / Forge / Fabric / Quilt) traduzido para
 * o que o launcher precisa — caminho e URL de cada library, e a lista de
 * argumentos do jogo.
 *
 * <p>Cobre dois formatos reais que o launcher precisa aceitar:
 * <ul>
 *   <li><b>Mojang/Forge moderno</b> — {@code downloads.artifact} com
 *       {@code path}/{@code url}/{@code sha1};</li>
 *   <li><b>Fabric/Quilt/Forge legado</b> — só {@code name} (coordenada
 *       maven) + {@code url} do repositório. Sem esse formato o classpath
 *       sai sem o fabric-loader e o jogo morre com ClassNotFoundException.</li>
 * </ul>
 */
class VersionDetailTest {

    private static final Gson GSON = new Gson();

    // ===== Libraries formato Mojang (downloads.artifact) =====

    @Test
    void library_mojangFormatUsesArtifactPathAndUrl() {
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[{
                  "name":"com.mojang:patchy:2.2.10",
                  "downloads":{"artifact":{
                    "path":"com/mojang/patchy/2.2.10/patchy-2.2.10.jar",
                    "sha1":"abc123",
                    "url":"https://libraries.minecraft.net/com/mojang/patchy/2.2.10/patchy-2.2.10.jar"
                  }}
                }]}""", VersionDetail.class);

        VersionDetail.Library lib = detail.getLibraries().get(0);
        assertEquals("com/mojang/patchy/2.2.10/patchy-2.2.10.jar", lib.resolvePath());
        assertEquals("https://libraries.minecraft.net/com/mojang/patchy/2.2.10/patchy-2.2.10.jar",
                lib.resolveUrl());
        assertEquals("abc123", lib.resolveSha1());
    }

    @Test
    void library_forgeLocalArtifactHasNoDownloadUrl() {
        // Forge instala esse jar localmente; url vem como "" no JSON.
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[{
                  "name":"net.minecraftforge:forge:1.20.1-47.4.10:client",
                  "downloads":{"artifact":{
                    "path":"net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-client.jar",
                    "sha1":"","url":""
                  }}
                }]}""", VersionDetail.class);

        VersionDetail.Library lib = detail.getLibraries().get(0);
        assertEquals("net/minecraftforge/forge/1.20.1-47.4.10/forge-1.20.1-47.4.10-client.jar",
                lib.resolvePath());
        assertNull(lib.resolveUrl(), "url vazia não é URL de download");
        assertNull(lib.resolveSha1(), "sha1 vazio não deve virar verificação");
    }

    // ===== Libraries formato maven (Fabric / Quilt / Forge legado) =====

    @Test
    void library_fabricMavenCoordinateBuildsPathAndUrl() {
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[
                  {"name":"org.ow2.asm:asm:9.9","url":"https://maven.fabricmc.net/"},
                  {"name":"net.fabricmc:fabric-loader:0.19.2","url":"https://maven.fabricmc.net/"}
                ]}""", VersionDetail.class);

        VersionDetail.Library asm = detail.getLibraries().get(0);
        assertEquals("org/ow2/asm/asm/9.9/asm-9.9.jar", asm.resolvePath());
        assertEquals("https://maven.fabricmc.net/org/ow2/asm/asm/9.9/asm-9.9.jar", asm.resolveUrl());
        assertNull(asm.resolveSha1(), "formato maven não traz sha1");

        VersionDetail.Library loader = detail.getLibraries().get(1);
        assertEquals("net/fabricmc/fabric-loader/0.19.2/fabric-loader-0.19.2.jar", loader.resolvePath());
    }

    @Test
    void library_mavenCoordinateWithoutUrlFallsBackToMojangRepo() {
        // Forge legado (1.12.2) lista libraries só com "name".
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[{"name":"net.minecraft:launchwrapper:1.12"}]}""",
                VersionDetail.class);

        VersionDetail.Library lib = detail.getLibraries().get(0);
        assertEquals("net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar", lib.resolvePath());
        assertEquals("https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar",
                lib.resolveUrl());
    }

    @Test
    void library_mavenCoordinateWithClassifierAndExtension() {
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[
                  {"name":"net.minecraftforge:forge:1.12.2-14.23.5:universal"},
                  {"name":"de.oceanlabs.mcp:mcp_config:1.20.1-20230612.114412@zip"}
                ]}""", VersionDetail.class);

        assertEquals("net/minecraftforge/forge/1.12.2-14.23.5/forge-1.12.2-14.23.5-universal.jar",
                detail.getLibraries().get(0).resolvePath());
        assertEquals("de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/mcp_config-1.20.1-20230612.114412.zip",
                detail.getLibraries().get(1).resolvePath());
    }

    @Test
    void library_malformedCoordinateResolvesToNull() {
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[{"name":"semDoisPontos"}]}""", VersionDetail.class);
        assertNull(detail.getLibraries().get(0).resolvePath());
    }

    // ===== Natives =====

    @Test
    void library_nativeClassifierPathIsResolved() {
        VersionDetail detail = GSON.fromJson("""
                {"libraries":[{
                  "name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.1",
                  "natives":{"linux":"natives-linux","windows":"natives-windows"},
                  "downloads":{"classifiers":{"natives-linux":{
                    "path":"org/lwjgl/lwjgl/lwjgl-platform/2.9.1/lwjgl-platform-2.9.1-natives-linux.jar",
                    "sha1":"aa9","url":"https://libraries.minecraft.net/x.jar"}}}
                }]}""", VersionDetail.class);

        VersionDetail.Library lib = detail.getLibraries().get(0);
        assertEquals("org/lwjgl/lwjgl/lwjgl-platform/2.9.1/lwjgl-platform-2.9.1-natives-linux.jar",
                lib.resolveNativePath("linux"));
        assertNull(lib.resolveNativePath("osx"), "sem classifier para o OS → sem native");
    }

    // ===== Argumentos do jogo: formato novo e legado =====

    @Test
    void gameArgs_modernArgumentsBlock() {
        VersionDetail detail = GSON.fromJson("""
                {"arguments":{"game":["--username","${auth_player_name}"]}}""",
                VersionDetail.class);
        assertEquals(List.of("--username", "${auth_player_name}"), detail.resolveGameArgs(GSON));
    }

    @Test
    void gameArgs_legacyMinecraftArgumentsIsSplitIntoTokens() {
        // MC <= 1.12.2 e Forge <= 1.12.2 usam essa chave. Sem suporte,
        // o --tweakClass do Forge some e o jogo não carrega os mods.
        VersionDetail detail = GSON.fromJson("""
                {"minecraftArguments":"--username ${auth_player_name} --version ${version_name} \
--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker"}""",
                VersionDetail.class);

        List<String> args = detail.resolveGameArgs(GSON);
        assertEquals("--username", args.get(0));
        assertEquals("${auth_player_name}", args.get(1));
        assertTrue(args.contains("--tweakClass"));
        assertTrue(args.contains("net.minecraftforge.fml.common.launcher.FMLTweaker"));
    }

    @Test
    void gameArgs_emptyWhenNeitherFormatPresent() {
        VersionDetail detail = GSON.fromJson("{}", VersionDetail.class);
        assertTrue(detail.resolveGameArgs(GSON).isEmpty());
    }
}
