package com.minelauncher.settings;

import com.minelauncher.core.CoreConfig;
import com.minelauncher.ui.services.ErrorReporter;

/** Configuração do core no PC: lê o SettingsManager a cada chamada. */
public final class DesktopCoreConfig implements CoreConfig {

    @Override public int downloadThreads() { return SettingsManager.getInstance().getDownloadThreads(); }
    @Override public String modrinthApiUrl() { return SettingsManager.getInstance().getModrinthApiUrl(); }
    @Override public String curseForgeProxyUrl() { return SettingsManager.getInstance().getCurseForgeProxyUrl(); }

    @Override
    public void reportarErro(Throwable erro, String contexto) {
        ErrorReporter.report(erro, contexto);
    }
}
