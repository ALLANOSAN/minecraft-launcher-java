package com.minelauncher.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Configuração usada quando o aplicativo não passa a sua. */
final class ConfigPadrao implements CoreConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigPadrao.class);
    static final ConfigPadrao INSTANCIA = new ConfigPadrao();

    private ConfigPadrao() {}

    @Override public int downloadThreads() { return THREADS_PADRAO; }
    @Override public String modrinthApiUrl() { return MODRINTH_API_PADRAO; }
    @Override public String curseForgeProxyUrl() { return CURSEFORGE_PROXY_PADRAO; }

    @Override
    public void reportarErro(Throwable erro, String contexto) {
        LOG.error("Contexto: {} | Erro: {}", contexto, erro.getMessage(), erro);
    }
}
