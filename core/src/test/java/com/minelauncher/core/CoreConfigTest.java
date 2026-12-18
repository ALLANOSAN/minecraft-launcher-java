package com.minelauncher.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoreConfigTest {

    private static CoreConfig comThreads(int n) {
        return new CoreConfig() {
            @Override public int downloadThreads() { return n; }
            @Override public String modrinthApiUrl() { return ""; }
            @Override public String curseForgeProxyUrl() { return ""; }
            @Override public void reportarErro(Throwable erro, String contexto) { }
        };
    }

    @Test
    void threadsForaDeUmA32UsamOPadrao() {
        assertEquals(8, comThreads(0).threadsDeDownload());
        assertEquals(8, comThreads(-3).threadsDeDownload());
        assertEquals(8, comThreads(33).threadsDeDownload());
        assertEquals(1, comThreads(1).threadsDeDownload());
        assertEquals(32, comThreads(32).threadsDeDownload());
    }

    @Test
    void padraoUsaOsServidoresOficiais() {
        CoreConfig c = CoreConfig.padrao();
        assertEquals(8, c.downloadThreads());
        assertEquals("https://api.modrinth.com/v2", c.modrinthApiUrl());
        assertEquals("https://minecraft-launcher-java.vercel.app/api/cf", c.curseForgeProxyUrl());
    }
}
