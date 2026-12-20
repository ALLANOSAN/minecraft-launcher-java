package com.minelauncher.android.versoes;

import com.minelauncher.models.VersionInfo;

import java.util.ArrayList;
import java.util.List;

/** Versões que a tela mostra: releases e, se pedido, snapshots (como a opção do PC). */
public final class FiltroDeVersoes {

    private FiltroDeVersoes() {}

    public static List<VersionInfo> filtrar(List<VersionInfo> todas, boolean snapshots) {
        List<VersionInfo> r = new ArrayList<>();
        for (VersionInfo v : todas) {
            if ("release".equals(v.getType()) || (snapshots && "snapshot".equals(v.getType()))) {
                r.add(v);
            }
        }
        return r;
    }
}
