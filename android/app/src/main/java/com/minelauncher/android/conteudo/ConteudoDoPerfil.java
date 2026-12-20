package com.minelauncher.android.conteudo;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * O que há na pasta do perfil, com as mesmas regras do PC (MainController):
 * mundo = pasta em saves/ com level.dat; resource pack = .zip ou .jar em
 * resourcepacks/; screenshot = .png ou .jpg em screenshots/, a mais nova primeiro.
 */
public final class ConteudoDoPerfil {

    private ConteudoDoPerfil() {}

    public static List<String> mundos(File pastaDoPerfil) {
        List<String> nomes = new ArrayList<>();
        for (File f : listar(new File(pastaDoPerfil, "saves"))) {
            if (f.isDirectory() && new File(f, "level.dat").isFile()) nomes.add(f.getName());
        }
        Collections.sort(nomes, String.CASE_INSENSITIVE_ORDER);
        return nomes;
    }

    public static List<String> resourcePacks(File pastaDoPerfil) {
        List<String> nomes = new ArrayList<>();
        for (File f : listar(new File(pastaDoPerfil, "resourcepacks"))) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isFile() && (n.endsWith(".zip") || n.endsWith(".jar"))) nomes.add(f.getName());
        }
        Collections.sort(nomes, String.CASE_INSENSITIVE_ORDER);
        return nomes;
    }

    public static List<File> screenshots(File pastaDoPerfil) {
        List<File> fotos = new ArrayList<>();
        for (File f : listar(new File(pastaDoPerfil, "screenshots"))) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isFile() && (n.endsWith(".png") || n.endsWith(".jpg"))) fotos.add(f);
        }
        Collections.sort(fotos, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return fotos;
    }

    /** O campo "Filtrar" do PC: contém o texto, sem diferenciar maiúsculas. */
    public static List<String> filtrar(List<String> nomes, String texto) {
        String t = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return new ArrayList<>(nomes);
        List<String> r = new ArrayList<>();
        for (String n : nomes) {
            if (n.toLowerCase(Locale.ROOT).contains(t)) r.add(n);
        }
        return r;
    }

    private static List<File> listar(File pasta) {
        File[] f = pasta.listFiles();
        return f == null ? Collections.<File>emptyList() : Arrays.asList(f);
    }
}
