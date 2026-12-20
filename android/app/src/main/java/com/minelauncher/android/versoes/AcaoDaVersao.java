package com.minelauncher.android.versoes;

/**
 * O que o botão de cada versão faz na tela Versões. O perfil é uma "caixa"
 * com nome; a versão instalada vai para o perfil ativo.
 */
public enum AcaoDaVersao {
    /** Ainda não baixada: baixa e coloca no perfil ativo. */
    INSTALAR,
    /** Já baixada, mas o perfil ativo usa outra (ou nenhuma): só coloca no perfil. */
    USAR,
    /** É a versão do perfil ativo: nada a fazer. */
    NESTE_PERFIL;

    public static AcaoDaVersao para(String id, boolean baixada, String versaoDoPerfil) {
        if (!baixada) return INSTALAR;
        return id.equals(versaoDoPerfil) ? NESTE_PERFIL : USAR;
    }
}
