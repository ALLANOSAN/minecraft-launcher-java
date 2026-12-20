package com.minelauncher.android.motor;

import java.io.File;

/**
 * O motor lê MinecraftProfile.gameDir relativo a Tools.DIR_GAME_HOME; o core
 * resolve a pasta do perfil relativa à .minecraft. Aqui fica a tradução.
 */
public final class CaminhoDoMotor {

    private CaminhoDoMotor() {}

    public static String relativo(File home, File pastaDoJogo) {
        return home.getAbsoluteFile().toPath()
                .relativize(pastaDoJogo.getAbsoluteFile().toPath()).toString();
    }
}
