package com.minelauncher.android;

import android.util.Log;

import com.minelauncher.core.CoreConfig;

/** Configuração do core no Android: servidores oficiais, 8 threads, erros no logcat. */
final class AndroidCoreConfig implements CoreConfig {

    @Override public int downloadThreads() { return THREADS_PADRAO; }
    @Override public String modrinthApiUrl() { return MODRINTH_API_PADRAO; }
    @Override public String curseForgeProxyUrl() { return CURSEFORGE_PROXY_PADRAO; }

    @Override
    public void reportarErro(Throwable erro, String contexto) {
        Log.e("MineLauncher", contexto, erro);
    }
}
