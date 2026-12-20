package com.minelauncher.android.contas;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class NomeDeJogadorTest {

    @Test
    public void aceitaNomeDoMinecraft() {
        assertNull(NomeDeJogador.validar("Steve_123"));
    }

    @Test
    public void recusaCurtoOuLongo() {
        assertEquals("Use de 3 a 16 caracteres.", NomeDeJogador.validar("ab"));
        assertEquals("Use de 3 a 16 caracteres.", NomeDeJogador.validar("abcdefghijklmnopq"));
    }

    @Test
    public void recusaEspacoEAcento() {
        assertEquals("Use só letras, números e _.", NomeDeJogador.validar("João Silva"));
    }
}
