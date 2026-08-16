package com.minelauncher.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: os manifestos de modpack (Modrinth e CurseForge) traduzidos para o
 * que o perfil precisa — versão do Minecraft, loader e versão do loader.
 *
 * <p>Sem a versão do loader o launcher pulava a instalação dele e o modpack
 * abria como vanilla, sem nenhum mod carregado.
 */
class ModpackMetadataTest {

    // ===== Modrinth (.mrpack → modrinth.index.json) =====

    @Test
    void modrinth_readsFabricLoaderFromDependencies() {
        ModpackMetadata meta = ModpackMetadata.fromModrinthIndex("""
                {"formatVersion":1,"name":"Pack Teste",
                 "dependencies":{"minecraft":"1.20.1","fabric-loader":"0.15.7"}}""");

        assertEquals("1.20.1", meta.minecraftVersion());
        assertEquals("fabric", meta.loader());
        assertEquals("0.15.7", meta.loaderVersion());
    }

    @Test
    void modrinth_readsNeoforgeAndQuiltAndForge() {
        assertEquals("neoforge", ModpackMetadata.fromModrinthIndex(
                "{\"dependencies\":{\"minecraft\":\"1.21.1\",\"neoforge\":\"21.1.66\"}}").loader());
        assertEquals("21.1.66", ModpackMetadata.fromModrinthIndex(
                "{\"dependencies\":{\"minecraft\":\"1.21.1\",\"neoforge\":\"21.1.66\"}}").loaderVersion());

        assertEquals("quilt", ModpackMetadata.fromModrinthIndex(
                "{\"dependencies\":{\"minecraft\":\"1.20.1\",\"quilt-loader\":\"0.23.1\"}}").loader());

        assertEquals("forge", ModpackMetadata.fromModrinthIndex(
                "{\"dependencies\":{\"minecraft\":\"1.20.1\",\"forge\":\"47.2.0\"}}").loader());
    }

    @Test
    void modrinth_packWithoutLoaderIsVanilla() {
        ModpackMetadata meta = ModpackMetadata.fromModrinthIndex(
                "{\"dependencies\":{\"minecraft\":\"1.21.1\"}}");
        assertEquals("vanilla", meta.loader());
        assertEquals("", meta.loaderVersion());
        assertEquals("1.21.1", meta.minecraftVersion());
    }

    @Test
    void modrinth_malformedJsonReturnsNull() {
        assertNull(ModpackMetadata.fromModrinthIndex("isso não é json"));
        assertNull(ModpackMetadata.fromModrinthIndex(null));
        assertNull(ModpackMetadata.fromModrinthIndex("{}"), "sem dependencies não há o que aproveitar");
    }

    // ===== CurseForge (.zip → manifest.json) =====

    @Test
    void curseforge_readsLoaderIdAndVersion() {
        ModpackMetadata meta = ModpackMetadata.fromCurseForgeManifest("""
                {"minecraft":{"version":"1.20.1",
                  "modLoaders":[{"id":"forge-47.2.0","primary":true}]}}""");

        assertEquals("1.20.1", meta.minecraftVersion());
        assertEquals("forge", meta.loader());
        assertEquals("47.2.0", meta.loaderVersion());
    }

    @Test
    void curseforge_neoforgeIsNotConfusedWithForge() {
        // "neoforge-21.1.66".contains("forge") é true — a ordem do teste
        // importa: neoforge tem que ser detectado antes de forge.
        ModpackMetadata meta = ModpackMetadata.fromCurseForgeManifest("""
                {"minecraft":{"version":"1.21.1",
                  "modLoaders":[{"id":"neoforge-21.1.66","primary":true}]}}""");

        assertEquals("neoforge", meta.loader());
        assertEquals("21.1.66", meta.loaderVersion());
    }

    @Test
    void curseforge_fabricPackKeepsLoaderVersion() {
        // Este era o furo: o loader era detectado mas a versão ficava vazia,
        // então o launcher pulava a instalação do Fabric e abria vanilla.
        ModpackMetadata meta = ModpackMetadata.fromCurseForgeManifest("""
                {"minecraft":{"version":"1.20.1",
                  "modLoaders":[{"id":"fabric-0.15.7","primary":true}]}}""");

        assertEquals("fabric", meta.loader());
        assertEquals("0.15.7", meta.loaderVersion());
    }

    @Test
    void curseforge_prefersPrimaryLoader() {
        ModpackMetadata meta = ModpackMetadata.fromCurseForgeManifest("""
                {"minecraft":{"version":"1.20.1","modLoaders":[
                  {"id":"forge-47.0.1","primary":false},
                  {"id":"forge-47.2.0","primary":true}]}}""");

        assertEquals("47.2.0", meta.loaderVersion());
    }

    @Test
    void curseforge_withoutModLoadersIsVanilla() {
        ModpackMetadata meta = ModpackMetadata.fromCurseForgeManifest(
                "{\"minecraft\":{\"version\":\"1.20.1\",\"modLoaders\":[]}}");
        assertEquals("vanilla", meta.loader());
        assertEquals("1.20.1", meta.minecraftVersion());
    }

    @Test
    void curseforge_malformedJsonReturnsNull() {
        assertNull(ModpackMetadata.fromCurseForgeManifest("{{{"));
        assertNull(ModpackMetadata.fromCurseForgeManifest("{}"));
    }

    // ===== Completude =====

    @Test
    void isComplete_requiresVersionAndLoaderVersionWhenModded() {
        assertTrue(new ModpackMetadata("1.20.1", "vanilla", "").isComplete());
        assertTrue(new ModpackMetadata("1.20.1", "forge", "47.2.0").isComplete());
        assertFalse(new ModpackMetadata("1.20.1", "fabric", "").isComplete(),
                "loader sem versão não instala nada");
        assertFalse(new ModpackMetadata(null, "vanilla", "").isComplete());
    }
}
