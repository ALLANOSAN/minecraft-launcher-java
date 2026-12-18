package com.minelauncher.android.perfis;

import java.util.Collection;
import java.util.Locale;

/** Regras do nome de perfil: vira o nome da pasta profiles/<nome>, como no PC. */
public final class NomeDePerfil {

    private static final String PROIBIDOS = "/\\:*?\"<>|";

    private NomeDePerfil() {}

    /** Devolve null se o nome serve; senão, a mensagem para o usuário. */
    public static String validar(String nome, Collection<String> existentes) {
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty()) return "Dê um nome ao perfil.";
        for (char c : n.toCharArray()) {
            if (PROIBIDOS.indexOf(c) >= 0) return "O nome não pode ter / \\ : * ? \" < > |";
        }
        String chave = n.toLowerCase(Locale.ROOT);
        for (String e : existentes) {
            if (e != null && e.trim().toLowerCase(Locale.ROOT).equals(chave)) {
                return "Já existe um perfil com esse nome.";
            }
        }
        return null;
    }
}
