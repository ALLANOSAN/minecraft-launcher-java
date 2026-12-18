package com.minelauncher.mods;

import com.minelauncher.utils.FileUtils;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/**
 * O que um modpack declara sobre como deve ser executado: versão do
 * Minecraft, loader e versão do loader.
 *
 * <p>Os dois formatos guardam a mesma informação em lugares diferentes:
 * <ul>
 *   <li><b>Modrinth</b> — {@code modrinth.index.json}, chave
 *       {@code dependencies} ({@code {"minecraft":"1.20.1","fabric-loader":"0.15.7"}});</li>
 *   <li><b>CurseForge</b> — {@code manifest.json}, chave
 *       {@code minecraft.modLoaders} ({@code [{"id":"forge-47.2.0","primary":true}]}).</li>
 * </ul>
 *
 * <p>Sem a <b>versão</b> do loader o launcher não instala o loader, e o
 * modpack abre como vanilla — com a pasta de mods cheia e nenhum mod carregado.
 */
public record ModpackMetadata(String minecraftVersion, String loader, String loaderVersion) {

    private static final Logger LOG = LoggerFactory.getLogger(ModpackMetadata.class);

    public static final String VANILLA = "vanilla";

    /** Tem o suficiente para montar um perfil que realmente sobe com mods? */
    public boolean isComplete() {
        if (minecraftVersion == null || minecraftVersion.isBlank()) return false;
        if (VANILLA.equals(loader)) return true;
        return loaderVersion != null && !loaderVersion.isBlank();
    }

    /** Lê o manifesto que existir dentro do diretório do modpack. */
    public static ModpackMetadata fromDirectory(File modpackDir) {
        if (modpackDir == null) return null;

        ModpackMetadata modrinth = fromModrinthIndex(readOrNull(new File(modpackDir, "modrinth.index.json")));
        if (modrinth != null) return modrinth;

        return fromCurseForgeManifest(readOrNull(new File(modpackDir, "manifest.json")));
    }

    /** Interpreta {@code modrinth.index.json}. Devolve {@code null} se não der. */
    public static ModpackMetadata fromModrinthIndex(String json) {
        JsonObject root = parse(json);
        if (root == null || !root.has("dependencies")) return null;

        JsonObject deps = root.getAsJsonObject("dependencies");
        String mcVersion = asString(deps, "minecraft");

        // Ordem importa: nomes de chave são distintos aqui, mas mantemos a
        // mesma precedência usada no CurseForge para não divergir.
        if (deps.has("neoforge")) return new ModpackMetadata(mcVersion, "neoforge", asString(deps, "neoforge"));
        if (deps.has("forge")) return new ModpackMetadata(mcVersion, "forge", asString(deps, "forge"));
        if (deps.has("fabric-loader")) return new ModpackMetadata(mcVersion, "fabric", asString(deps, "fabric-loader"));
        if (deps.has("quilt-loader")) return new ModpackMetadata(mcVersion, "quilt", asString(deps, "quilt-loader"));

        return new ModpackMetadata(mcVersion, VANILLA, "");
    }

    /** Interpreta {@code manifest.json} do CurseForge. Devolve {@code null} se não der. */
    public static ModpackMetadata fromCurseForgeManifest(String json) {
        JsonObject root = parse(json);
        if (root == null || !root.has("minecraft")) return null;

        JsonObject mc = root.getAsJsonObject("minecraft");
        String mcVersion = asString(mc, "version");

        String loaderId = primaryLoaderId(mc);
        if (loaderId == null) return new ModpackMetadata(mcVersion, VANILLA, "");

        // "neoforge-" antes de "forge-": o segundo é sufixo do primeiro.
        for (String prefix : new String[]{"neoforge-", "forge-", "fabric-", "quilt-"}) {
            if (loaderId.startsWith(prefix)) {
                String loader = prefix.substring(0, prefix.length() - 1);
                return new ModpackMetadata(mcVersion, loader, loaderId.substring(prefix.length()));
            }
        }

        LOG.warn("Loader não reconhecido no manifest do modpack: {}", loaderId);
        return new ModpackMetadata(mcVersion, VANILLA, "");
    }

    private static String primaryLoaderId(JsonObject mc) {
        if (!mc.has("modLoaders")) return null;
        JsonArray loaders = mc.getAsJsonArray("modLoaders");
        if (loaders == null || loaders.isEmpty()) return null;

        String first = null;
        for (JsonElement el : loaders) {
            JsonObject entry = el.getAsJsonObject();
            String id = asString(entry, "id");
            if (id == null) continue;
            if (first == null) first = id;
            if (entry.has("primary") && entry.get("primary").getAsBoolean()) return id;
        }
        return first;
    }

    private static JsonObject parse(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (Exception e) {
            LOG.debug("Manifesto de modpack ilegível: {}", e.getMessage());
            return null;
        }
    }

    private static String asString(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : null;
    }

    private static String readOrNull(File file) {
        if (file == null || !file.isFile()) return null;
        try {
            return FileUtils.readString(file.toPath());
        } catch (Exception e) {
            LOG.debug("Não foi possível ler {}: {}", file.getName(), e.getMessage());
            return null;
        }
    }
}
