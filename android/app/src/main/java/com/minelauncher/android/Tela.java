package com.minelauncher.android;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import net.kdt.pojavlaunch.R;

/** Itens da barra lateral, na mesma ordem do launcher de PC (main.fxml). */
public enum Tela {
    INICIO(R.string.ml_tela_inicio, R.string.ml_sub_inicio, R.drawable.ml_ic_inicio),
    VERSOES(R.string.ml_tela_versoes, R.string.ml_sub_versoes, R.drawable.ml_ic_versoes),
    MODS(R.string.ml_tela_mods, R.string.ml_sub_mods, R.drawable.ml_ic_mods),
    RESOURCE_PACKS(R.string.ml_tela_resource_packs, R.string.ml_sub_resource_packs, R.drawable.ml_ic_resource_packs),
    MUNDOS(R.string.ml_tela_mundos, R.string.ml_sub_mundos, R.drawable.ml_ic_mundos),
    SCREENSHOTS(R.string.ml_tela_screenshots, R.string.ml_sub_screenshots, R.drawable.ml_ic_screenshots),
    APARENCIA(R.string.ml_tela_aparencia, R.string.ml_sub_aparencia, R.drawable.ml_ic_aparencia),
    CONFIGURACOES(R.string.ml_tela_configuracoes, R.string.ml_sub_configuracoes, R.drawable.ml_ic_configuracoes);

    private final int titulo;
    private final int subtitulo;
    private final int icone;

    Tela(@StringRes int titulo, @StringRes int subtitulo, @DrawableRes int icone) {
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        this.icone = icone;
    }

    public int titulo() { return titulo; }
    public int subtitulo() { return subtitulo; }
    public int icone() { return icone; }

    /** Tela salva no estado da Activity; desconhecida ou ausente volta ao Início. */
    public static Tela restaurar(String nome) {
        if (nome == null) return INICIO;
        for (Tela t : values()) {
            if (t.name().equals(nome)) return t;
        }
        return INICIO;
    }
}
