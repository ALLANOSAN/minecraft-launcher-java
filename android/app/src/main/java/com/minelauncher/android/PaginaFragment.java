package com.minelauncher.android;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;

/** Página de uma tela da barra lateral. Na 2a mostra só título e subtítulo do PC. */
public class PaginaFragment extends Fragment {

    private static final String ARG_TELA = "tela";

    public static PaginaFragment de(Tela tela) {
        PaginaFragment f = new PaginaFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TELA, tela.name());
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_pagina, container, false);
        Tela tela = Tela.restaurar(requireArguments().getString(ARG_TELA));
        ((TextView) v.findViewById(R.id.ml_titulo)).setText(tela.titulo());
        ((TextView) v.findViewById(R.id.ml_subtitulo)).setText(tela.subtitulo());
        return v;
    }
}
