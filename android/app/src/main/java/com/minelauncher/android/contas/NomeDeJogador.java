package com.minelauncher.android.contas;

/** Regra do nome de jogador offline: a mesma do Minecraft (3 a 16, letras, números e _). */
public final class NomeDeJogador {

    private NomeDeJogador() {}

    /** Devolve null se o nome serve; senão, a mensagem para o usuário. */
    public static String validar(String nome) {
        String n = nome == null ? "" : nome.trim();
        if (n.length() < 3 || n.length() > 16) return "Use de 3 a 16 caracteres.";
        if (!n.matches("[A-Za-z0-9_]+")) return "Use só letras, números e _.";
        return null;
    }
}
