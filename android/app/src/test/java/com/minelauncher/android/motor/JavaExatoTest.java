package com.minelauncher.android.motor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class JavaExatoTest {

    @Test
    public void usaOJavaQueAVersaoPede() {
        assertEquals(17, JavaExato.para("java-runtime-gamma", 17));
        assertEquals(25, JavaExato.para("java-runtime-epsilon", 25));
    }

    @Test
    public void versoesAntigasPedemJava8() {
        // jre-legacy (1.16.5 e anteriores) é o Java 8, como no launcher oficial
        assertEquals(8, JavaExato.para("jre-legacy", 8));
        assertEquals(8, JavaExato.para(null, 0)); // JSON muito antigo, sem javaVersion
    }
}
