package com.minelauncher.android.contas;

import java.io.File;
import java.util.UUID;

/**
 * Cada conta tem os seus perfis: .minecraft/contas/<uuid>/ guarda o arquivo de
 * perfis dela, e cada perfil fica em contas/<uuid>/profiles/<nome> (mundos,
 * mods, configurações). Versões, bibliotecas e assets continuam na .minecraft,
 * compartilhados (não baixa de novo). Sem conta, usa a pasta "convidado".
 */
public final class PastaDaConta {

    private static final String CONVIDADO = "convidado";

    private PastaDaConta() {}

    public static File de(File minecraft, UUID conta) {
        return new File(minecraft, "contas/" + nome(conta));
    }

    /** Caminho do perfil relativo à .minecraft (o formato do gameDir do core). */
    public static String pastaDoPerfil(UUID conta, String perfil) {
        return "contas/" + nome(conta) + "/profiles/" + perfil;
    }

    private static String nome(UUID conta) {
        return conta == null ? CONVIDADO : conta.toString();
    }
}
