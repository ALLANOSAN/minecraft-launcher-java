package com.minelauncher.utils;

import com.minelauncher.models.LaunchProfile;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: "onde ficam os arquivos deste perfil?" — resposta única para
 * launcher, backup, instalação de mod e abertura de pasta.
 *
 * <p>Antes cada chamador resolvia sozinho, de três formas diferentes, e duas
 * delas erravam: {@code new File(base, gameDirAbsoluto)} concatena os dois
 * caminhos, e {@code new File(gameDirRelativo)} resolve contra o diretório de
 * trabalho do processo em vez da pasta do launcher.
 */
class ProfilePathsTest {

    private static final File BASE = new File("/home/jogador/.minecraft");

    private static LaunchProfile profileWithDir(String gameDir) {
        LaunchProfile p = new LaunchProfile("Teste", "1.21.1");
        p.setGameDir(gameDir);
        return p;
    }

    @Test
    void gameDir_absolutePathIsUsedAsIs() {
        LaunchProfile p = profileWithDir("/home/jogador/.minecraft/modpacks/AllTheMods");
        assertEquals(new File("/home/jogador/.minecraft/modpacks/AllTheMods"),
                ProfilePaths.gameDir(BASE, p));
    }

    @Test
    void gameDir_relativePathIsResolvedAgainstBaseDir() {
        LaunchProfile p = profileWithDir("profiles/Survival");
        assertEquals(new File("/home/jogador/.minecraft/profiles/Survival"),
                ProfilePaths.gameDir(BASE, p));
    }

    @Test
    void gameDir_emptyOrNullFallsBackToBaseDir() {
        assertEquals(BASE, ProfilePaths.gameDir(BASE, profileWithDir(null)));
        assertEquals(BASE, ProfilePaths.gameDir(BASE, profileWithDir("")));
        assertEquals(BASE, ProfilePaths.gameDir(BASE, profileWithDir("   ")));
        assertEquals(BASE, ProfilePaths.gameDir(BASE, null));
    }

    @Test
    void modsDir_isAlwaysInsideGameDir() {
        assertEquals(new File("/home/jogador/.minecraft/modpacks/ATM/mods"),
                ProfilePaths.modsDir(BASE, profileWithDir("/home/jogador/.minecraft/modpacks/ATM")));
        assertEquals(new File("/home/jogador/.minecraft/profiles/Survival/mods"),
                ProfilePaths.modsDir(BASE, profileWithDir("profiles/Survival")));
    }

    @Test
    void modsDir_absoluteGameDirIsNotConcatenatedWithBaseDir() {
        // Regressão: new File(base, "/abs/caminho/mods") produzia
        // "/home/jogador/.minecraft/home/jogador/.minecraft/..." — pasta que
        // não existe, então "abrir pasta de mods" e remover mod erravam o alvo.
        File mods = ProfilePaths.modsDir(BASE, profileWithDir("/opt/packs/RLCraft"));
        assertEquals(new File("/opt/packs/RLCraft/mods"), mods);
        assertFalse(mods.getPath().contains(".minecraft/opt"),
                "caminho absoluto não pode ser concatenado à baseDir: " + mods);
    }

    @Test
    void savesDir_isInsideGameDir() {
        assertEquals(new File("/opt/packs/RLCraft/saves"),
                ProfilePaths.savesDir(BASE, profileWithDir("/opt/packs/RLCraft")));
    }
}
