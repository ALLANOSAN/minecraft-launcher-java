package com.minelauncher.skin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Usa a skin no jogo sem conta Microsoft.
 *
 * <p>Numa conta offline o jogo não encontra perfil no servidor de sessão e cai
 * na skin padrão. Como essa textura padrão vem do resource pack, empacotar a
 * skin como pack e ligá-lo no {@code options.txt} faz o personagem aparecer
 * com ela — sem mod, sem servidor de skin alternativo e sem rede.
 *
 * <p><b>Alcance:</b> vale no seu cliente. Em servidor online os outros
 * jogadores continuam vendo o padrão, porque quem entrega a skin dos outros é
 * o servidor de sessão da Mojang.
 */
public final class OfflineSkinPack {

    private static final Logger LOG = LoggerFactory.getLogger(OfflineSkinPack.class);

    /** Nome fixo: trocar de skin sobrescreve o pack em vez de acumular. */
    public static final String PACK_FILE = "MineLauncher-Skin.zip";

    /**
     * Caminhos da textura padrão do jogador. Mudaram na 1.19.3, e a escolha
     * entre Steve e Alex vem do UUID — que numa conta offline não dá para
     * prever. Escrever os quatro cobre qualquer combinação.
     */
    private static final List<String> TEXTURE_PATHS = List.of(
            "assets/minecraft/textures/entity/steve.png",
            "assets/minecraft/textures/entity/alex.png",
            "assets/minecraft/textures/entity/player/wide/steve.png",
            "assets/minecraft/textures/entity/player/slim/alex.png");

    private static final Pattern RESOURCE_PACKS_LINE =
            Pattern.compile("(?m)^resourcePacks:\\[(.*)\\]$");

    /** Formato mais novo que conhecemos com certeza. */
    private static final int NEWEST_KNOWN_FORMAT = 34;

    private OfflineSkinPack() {}

    /**
     * Escreve o resource pack com a skin.
     *
     * @param resourcePacksDir pasta {@code resourcepacks} do perfil
     * @param skinPng          bytes do PNG da skin
     * @param mcVersion        versão do jogo, para o {@code pack_format}
     * @return caminho do pack gravado
     */
    public static Path write(Path resourcePacksDir, byte[] skinPng, String mcVersion) throws IOException {
        Files.createDirectories(resourcePacksDir);
        Path pack = resourcePacksDir.resolve(PACK_FILE);

        try (OutputStream out = Files.newOutputStream(pack,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
             ZipOutputStream zip = new ZipOutputStream(out)) {

            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(mcmeta(mcVersion).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();

            for (String path : TEXTURE_PATHS) {
                zip.putNextEntry(new ZipEntry(path));
                zip.write(skinPng);
                zip.closeEntry();
            }
        }

        LOG.info("Resource pack de skin gravado em {}", pack);
        return pack;
    }

    private static String mcmeta(String mcVersion) {
        return "{\n  \"pack\": {\n    \"pack_format\": " + packFormatFor(mcVersion)
                + ",\n    \"description\": \"Skin do MineLauncher\"\n  }\n}\n";
    }

    /**
     * {@code pack_format} da versão do jogo.
     *
     * <p>Errar o número só faz o jogo marcar o pack como "incompatível" na
     * lista — a textura continua funcionando quando o usuário ativa. Por isso
     * versões que não conhecemos recebem o formato conhecido mais novo em vez
     * de um chute preciso.
     */
    public static int packFormatFor(String mcVersion) {
        if (mcVersion == null) return NEWEST_KNOWN_FORMAT;

        Matcher m = Pattern.compile("^1\\.(\\d+)(?:\\.(\\d+))?").matcher(mcVersion);
        if (!m.find()) return NEWEST_KNOWN_FORMAT;

        int minor = Integer.parseInt(m.group(1));
        int patch = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;

        if (minor <= 8) return 1;
        if (minor <= 10) return 2;
        if (minor <= 12) return 3;
        if (minor <= 14) return 4;
        if (minor == 15) return 5;
        if (minor == 16) return patch <= 1 ? 5 : 6;
        if (minor == 17) return 7;
        if (minor == 18) return 8;
        if (minor == 19) {
            if (patch <= 2) return 9;
            return patch == 3 ? 12 : 13;
        }
        if (minor == 20) {
            if (patch <= 1) return 15;
            if (patch == 2) return 18;
            return 22;
        }
        return NEWEST_KNOWN_FORMAT;
    }

    /**
     * Liga o pack na lista do {@code options.txt}, preservando os packs que o
     * usuário já tinha.
     *
     * @return conteúdo novo do arquivo
     */
    public static String enableInOptions(String optionsContent, String packFileName) {
        String entry = "\"file/" + packFileName + "\"";
        String content = optionsContent == null ? "" : optionsContent;

        Matcher m = RESOURCE_PACKS_LINE.matcher(content);
        if (!m.find()) {
            String separator = content.isEmpty() || content.endsWith("\n") ? "" : "\n";
            return content + separator + "resourcePacks:[" + entry + "]\n";
        }

        String current = m.group(1).trim();
        if (current.contains(packFileName)) return content;

        String merged = current.isEmpty() ? entry : current + "," + entry;
        return new StringBuilder(content)
                .replace(m.start(), m.end(), "resourcePacks:[" + merged + "]")
                .toString();
    }
}
