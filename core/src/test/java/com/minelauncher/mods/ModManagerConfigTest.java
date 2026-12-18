package com.minelauncher.mods;

import com.minelauncher.core.CoreConfig;
import com.minelauncher.models.ModInfo;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModManagerConfigTest {

    @TempDir
    File tempDir;

    @Test
    void buscaNoModrinthUsaAUrlDoCoreConfig() throws Exception {
        String hits = "{\"hits\":[{\"project_id\":\"abc\",\"title\":\"Sodium\","
                + "\"description\":\"desempenho\",\"icon_url\":\"http://x/i.png\"}]}";
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/v2/search", troca -> {
            byte[] corpo = hits.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            try (OutputStream os = troca.getResponseBody()) { os.write(corpo); }
        });
        servidor.start();
        try {
            String base = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/v2";
            CoreConfig config = new CoreConfig() {
                @Override public int downloadThreads() { return 2; }
                @Override public String modrinthApiUrl() { return base; }
                @Override public String curseForgeProxyUrl() { return "http://127.0.0.1:1"; }
                @Override public void reportarErro(Throwable erro, String contexto) { }
            };

            List<ModInfo> mods = new ModManager(tempDir, config).searchModrinth("sodium", null, 5, null);

            assertEquals(1, mods.size());
            assertEquals("Sodium", mods.get(0).getName());
        } finally {
            servidor.stop(0);
        }
    }
}
