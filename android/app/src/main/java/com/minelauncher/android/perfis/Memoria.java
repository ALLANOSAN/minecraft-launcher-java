package com.minelauncher.android.perfis;

/** Limites de memória do Java no celular. */
public final class Memoria {

    public static final int MIN_PADRAO = 512;
    public static final int PASSO = 256;
    private static final int PISO_MINIMO = 256;
    private static final int PISO_MAXIMO = 1024;

    private Memoria() {}

    /** Metade da RAM do aparelho, no passo de 256 MB, nunca abaixo de 1 GB. */
    public static int limiteMaximoMb(long totalMb) {
        int metade = (int) ((totalMb / 2) / PASSO * PASSO);
        return Math.max(PISO_MAXIMO, metade);
    }

    /** Corrige mínimo e máximo: dentro dos pisos e do limite, mínimo nunca acima do máximo. */
    public static int[] ajustar(int min, int max, int limite) {
        int mx = Math.max(PISO_MAXIMO, Math.min(max, limite));
        int mn = Math.max(PISO_MINIMO, Math.min(min, mx));
        return new int[]{mn, mx};
    }
}
