package com.minelauncher.utils;

import com.minelauncher.models.LaunchProfile;

import java.io.File;

/**
 * Resolve os diretórios de um perfil. Fonte única para launcher, backup,
 * instalação de mods e abertura de pastas na UI.
 *
 * <p>O {@code gameDir} do perfil pode ser absoluto (modpacks importados) ou
 * relativo à pasta do launcher (perfis criados aqui: {@code profiles/<nome>}).
 * Tratar os dois casos em cada chamador produzia dois bugs recorrentes:
 * concatenar um caminho absoluto na baseDir, e resolver um caminho relativo
 * contra o diretório de trabalho do processo.
 */
public final class ProfilePaths {

    private ProfilePaths() {}

    /** Diretório do jogo do perfil (onde ficam mods/, saves/, config/). */
    public static File gameDir(File baseDir, LaunchProfile profile) {
        if (profile == null) return baseDir;
        String configured = profile.getGameDir();
        if (configured == null || configured.isBlank()) return baseDir;

        File dir = new File(configured);
        return dir.isAbsolute() ? dir : new File(baseDir, configured);
    }

    /** Diretório de mods do perfil. */
    public static File modsDir(File baseDir, LaunchProfile profile) {
        return new File(gameDir(baseDir, profile), "mods");
    }

    /** Diretório de mundos do perfil. */
    public static File savesDir(File baseDir, LaunchProfile profile) {
        return new File(gameDir(baseDir, profile), "saves");
    }
}
