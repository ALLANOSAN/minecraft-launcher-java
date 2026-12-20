package com.minelauncher.launcher;

import com.minelauncher.models.VersionDetail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Responde "qual versão do Java esse perfil precisa?" — para vanilla,
 * modded e modpack.
 *
 * <p>Três fontes, em ordem de confiança:
 * <ol>
 *   <li><b>JSON da versão</b> ({@code javaVersion.majorVersion}). É o que a
 *       Mojang publica e o que o instalador do Forge/NeoForge propaga via
 *       {@code inheritsFrom}. Quando existe, manda.</li>
 *   <li><b>Versão do Minecraft</b>, quando o JSON não declara (comum em
 *       Forge/Fabric antigos): &lt;1.17 → 8, 1.17–1.20.4 → 17, ≥1.20.5 → 21.</li>
 *   <li><b>Bytecode dos mods</b> em {@code mods/}. Um mod compilado para
 *       Java 21 lança {@code UnsupportedClassVersionError} numa JVM 17,
 *       mesmo que o Minecraft rode nela. É a causa mais comum de modpack
 *       que "abre e fecha sozinho" sem erro visível na UI.</li>
 * </ol>
 *
 * <p>A leitura do bytecode usa só o cabeçalho do {@code .class}
 * (CAFEBABE + minor + major), então custa alguns KB por jar, não o jar todo.
 */
public final class JavaRequirement {

    private static final Logger LOG = LoggerFactory.getLogger(JavaRequirement.class);

    /** Usado quando não dá para determinar (versão desconhecida, jar sem classes). */
    public static final int UNKNOWN = 0;

    /** Padrão para versões que não conseguimos interpretar (snapshots recentes). */
    public static final int DEFAULT_JAVA = 21;

    /** Offset entre a major version do class file e a versão do Java (52 = Java 8). */
    private static final int CLASS_MAJOR_OFFSET = 44;

    /** Quantos .class inspecionar por jar — o suficiente para pegar o alvo do compilador. */
    private static final int CLASSES_SAMPLED_PER_JAR = 12;

    private JavaRequirement() {}

    /** Converte a major version do class file na versão do Java (52 → 8, 65 → 21). */
    public static int classFileMajorToJava(int classMajor) {
        return classMajor - CLASS_MAJOR_OFFSET;
    }

    /**
     * Java exigido pela versão do Minecraft, quando o JSON não declara.
     * Retorna {@link #DEFAULT_JAVA} para versões que não dá para interpretar.
     */
    public static int forMinecraftVersion(String mcVersion) {
        if (mcVersion == null || mcVersion.isBlank()) return DEFAULT_JAVA;

        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(mcVersion);
        if (!m.find()) return DEFAULT_JAVA;

        // Numeração por ano (26.1, 26.4.1...): o JSON dessas versões pede Java 25
        if (Integer.parseInt(m.group(1)) >= 26) return 25;

        int minor = Integer.parseInt(m.group(2));
        int patch = m.group(3) != null ? Integer.parseInt(m.group(3)) : 0;

        if (minor < 17) return 8;
        if (minor < 20) return 17;
        if (minor == 20 && patch < 5) return 17;
        return 21;
    }

    /** Java exigido pela versão (JSON quando declara, senão heurística por versão do MC). */
    public static int forVersionDetail(VersionDetail detail, String mcVersion) {
        if (detail != null && detail.getJavaVersion() != null
                && detail.getJavaVersion().getMajorVersion() > 0) {
            return detail.getJavaVersion().getMajorVersion();
        }
        return forMinecraftVersion(mcVersion);
    }

    /**
     * Maior versão de bytecode dentro de um jar de mod, convertida em versão
     * do Java. Retorna {@link #UNKNOWN} se o jar não tiver classes ou estiver
     * corrompido — um mod ilegível não deve derrubar o launch.
     */
    public static int forModJar(File jar) {
        if (jar == null || !jar.isFile()) return UNKNOWN;

        int highest = UNKNOWN;
        try (ZipFile zip = new ZipFile(jar)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int sampled = 0;
            while (entries.hasMoreElements() && sampled < CLASSES_SAMPLED_PER_JAR) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.endsWith(".class")) continue;
                // Overlays multi-release são opcionais em runtime: a JVM só os
                // usa se já for daquela versão. Não elevam o mínimo exigido.
                if (name.startsWith("META-INF/versions/")) continue;

                int major = readClassMajor(zip, entry);
                if (major > 0) {
                    highest = Math.max(highest, classFileMajorToJava(major));
                    sampled++;
                }
            }
        } catch (Exception e) {
            LOG.debug("Não foi possível ler o bytecode de {}: {}", jar.getName(), e.getMessage());
            return UNKNOWN;
        }
        return highest;
    }

    /** Maior versão de Java exigida pelos mods ativos do diretório. */
    public static int forModsDir(File modsDir) {
        if (modsDir == null || !modsDir.isDirectory()) return UNKNOWN;

        File[] jars = modsDir.listFiles((dir, name) -> name.endsWith(".jar"));
        if (jars == null || jars.length == 0) return UNKNOWN;

        int highest = UNKNOWN;
        for (File jar : jars) {
            highest = Math.max(highest, forModJar(jar));
        }
        if (highest > UNKNOWN) {
            LOG.info("Mods em {} exigem no mínimo Java {}", modsDir.getName(), highest);
        }
        return highest;
    }

    /**
     * Requisito final: o maior entre o que a versão pede e o que os mods pedem.
     *
     * @param modsDir diretório {@code mods/} do perfil, ou {@code null} para vanilla
     */
    public static int resolve(VersionDetail detail, String mcVersion, File modsDir) {
        int fromVersion = forVersionDetail(detail, mcVersion);
        int fromMods = forModsDir(modsDir);
        if (fromMods > fromVersion) {
            LOG.info("Java elevado de {} para {} por causa dos mods instalados", fromVersion, fromMods);
            return fromMods;
        }
        return fromVersion;
    }

    private static int readClassMajor(ZipFile zip, ZipEntry entry) {
        try (InputStream is = zip.getInputStream(entry);
             DataInputStream data = new DataInputStream(is)) {
            if (data.readInt() != 0xCAFEBABE) return UNKNOWN;
            data.readUnsignedShort(); // minor
            return data.readUnsignedShort();
        } catch (Exception e) {
            return UNKNOWN;
        }
    }
}
