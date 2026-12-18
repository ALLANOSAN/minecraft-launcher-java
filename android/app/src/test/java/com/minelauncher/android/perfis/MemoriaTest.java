package com.minelauncher.android.perfis;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class MemoriaTest {

    @Test
    public void limiteEMetadeDaRamArredondadaNoPasso() {
        assertEquals(5888, Memoria.limiteMaximoMb(11_800)); // POCO X7 Pro (~12 GB)
        assertEquals(1024, Memoria.limiteMaximoMb(1_500));  // nunca abaixo de 1 GB
    }

    @Test
    public void ajustarMantemMinimoAbaixoDoMaximoEDentroDoLimite() {
        assertArrayEquals(new int[]{512, 2048}, Memoria.ajustar(512, 2048, 5888));
        assertArrayEquals(new int[]{512, 5888}, Memoria.ajustar(512, 9000, 5888));
        assertArrayEquals(new int[]{2048, 2048}, Memoria.ajustar(4096, 2048, 5888));
        assertArrayEquals(new int[]{256, 1024}, Memoria.ajustar(100, 300, 5888));
    }
}
