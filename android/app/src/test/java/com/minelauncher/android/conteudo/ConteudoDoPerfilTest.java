package com.minelauncher.android.conteudo;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ConteudoDoPerfilTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File arquivo(File pasta, String nome) throws IOException {
        pasta.mkdirs();
        File f = new File(pasta, nome);
        assertTrue(f.createNewFile());
        return f;
    }

    @Test
    public void mundosSaoAsPastasComLevelDatEmOrdem() throws IOException {
        File jogo = tmp.getRoot();
        arquivo(new File(jogo, "saves/Zeta"), "level.dat");
        arquivo(new File(jogo, "saves/alfa"), "level.dat");
        new File(jogo, "saves/sem-level").mkdirs();
        arquivo(new File(jogo, "saves"), "solto.txt");

        assertEquals(Arrays.asList("alfa", "Zeta"), ConteudoDoPerfil.mundos(jogo));
    }

    @Test
    public void semPastaNaoTemNada() {
        assertEquals(Collections.emptyList(), ConteudoDoPerfil.mundos(tmp.getRoot()));
        assertEquals(Collections.emptyList(), ConteudoDoPerfil.resourcePacks(tmp.getRoot()));
        assertEquals(Collections.emptyList(), ConteudoDoPerfil.screenshots(tmp.getRoot()));
    }

    @Test
    public void resourcePacksSaoZipEJarEmOrdem() throws IOException {
        File rp = new File(tmp.getRoot(), "resourcepacks");
        arquivo(rp, "b.zip");
        arquivo(rp, "A.jar");
        arquivo(rp, "leia.txt");

        assertEquals(Arrays.asList("A.jar", "b.zip"), ConteudoDoPerfil.resourcePacks(tmp.getRoot()));
    }

    @Test
    public void screenshotsDaMaisNovaParaAMaisVelha() throws IOException {
        File ss = new File(tmp.getRoot(), "screenshots");
        arquivo(ss, "velha.png").setLastModified(1_000_000L);
        arquivo(ss, "nova.jpg").setLastModified(3_000_000L);
        arquivo(ss, "meio.png").setLastModified(2_000_000L);
        arquivo(ss, "nota.txt");

        assertEquals(Arrays.asList("nova.jpg", "meio.png", "velha.png"), nomes(ConteudoDoPerfil.screenshots(tmp.getRoot())));
    }

    @Test
    public void filtrarIgnoraMaiusculasEEspacos() {
        assertEquals(Arrays.asList("Meu Mundo", "mundo 2"),
                ConteudoDoPerfil.filtrar(Arrays.asList("Meu Mundo", "Casa", "mundo 2"), "  MUNDO "));
        assertEquals(Arrays.asList("a", "b"), ConteudoDoPerfil.filtrar(Arrays.asList("a", "b"), ""));
    }

    private static java.util.List<String> nomes(java.util.List<File> arquivos) {
        java.util.List<String> n = new java.util.ArrayList<>();
        for (File f : arquivos) n.add(f.getName());
        return n;
    }
}
