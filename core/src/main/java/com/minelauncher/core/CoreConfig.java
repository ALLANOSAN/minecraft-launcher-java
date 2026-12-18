package com.minelauncher.core;

/**
 * O que a lógica do core precisa saber do aplicativo que a usa.
 * No PC vem do SettingsManager; no Android, das preferências do app.
 * Os métodos são chamados a cada uso, então uma configuração alterada
 * com o launcher aberto vale já na próxima operação.
 */
public interface CoreConfig {

    String MODRINTH_API_PADRAO = "https://api.modrinth.com/v2";
    String CURSEFORGE_PROXY_PADRAO = "https://minecraft-launcher-java.vercel.app/api/cf";
    int THREADS_PADRAO = 8;

    int downloadThreads();

    String modrinthApiUrl();

    String curseForgeProxyUrl();

    /** Recebe erros que não interrompem a operação (ex.: um mod que falhou num modpack). */
    void reportarErro(Throwable erro, String contexto);

    /** Threads de download entre 1 e 32; fora disso, o padrão. */
    default int threadsDeDownload() {
        int n = downloadThreads();
        return (n <= 0 || n > 32) ? THREADS_PADRAO : n;
    }

    /** Servidores oficiais, 8 threads e erros só no log. */
    static CoreConfig padrao() {
        return ConfigPadrao.INSTANCIA;
    }
}
