package com.minelauncher.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FileUtilsTextoTest {

    @TempDir
    Path dir;

    @Test
    void gravaELeTextoEmUtf8() throws Exception {
        Path f = dir.resolve("a.json");
        FileUtils.writeString(f, "{\"nome\":\"ação ✓\"}");
        assertArrayEquals("{\"nome\":\"ação ✓\"}".getBytes(StandardCharsets.UTF_8), Files.readAllBytes(f));
        assertEquals("{\"nome\":\"ação ✓\"}", FileUtils.readString(f));
    }

    @Test
    void gravarSubstituiOConteudo() throws Exception {
        Path f = dir.resolve("b.txt");
        FileUtils.writeString(f, "longo demais");
        FileUtils.writeString(f, "curto");
        assertEquals("curto", FileUtils.readString(f));
    }

    @Test
    void copiaTodoOFluxo() throws Exception {
        byte[] dados = new byte[100_000];
        for (int i = 0; i < dados.length; i++) dados[i] = (byte) i;
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        long n = FileUtils.copy(new ByteArrayInputStream(dados), saida);
        assertEquals(dados.length, n);
        assertArrayEquals(dados, saida.toByteArray());
    }
}
