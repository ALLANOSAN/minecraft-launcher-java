package com.minelauncher.android.motor;

/**
 * O Java que a versão pede (javaVersion do JSON), como o launcher oficial e o
 * de PC usam. O motor sozinho aceita qualquer Java mais novo já instalado, o
 * que quebra mods e loaders antigos.
 */
public final class JavaExato {

    private JavaExato() {}

    /** @param componente javaVersion.component do JSON (null em JSON muito antigo) */
    public static int para(String componente, int versaoMaior) {
        if (componente == null || "jre-legacy".equalsIgnoreCase(componente) || versaoMaior <= 0) return 8;
        return versaoMaior;
    }
}
