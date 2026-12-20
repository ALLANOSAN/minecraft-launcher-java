package com.minelauncher.android.versoes;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AcaoDaVersaoTest {

    @Test
    public void naoBaixadaSempreInstala() {
        assertEquals(AcaoDaVersao.INSTALAR, AcaoDaVersao.para("1.21", false, "1.20.1"));
        assertEquals(AcaoDaVersao.INSTALAR, AcaoDaVersao.para("1.21", false, null));
    }

    @Test
    public void baixadaMasDeOutroPerfilPodeSerUsada() {
        assertEquals(AcaoDaVersao.USAR, AcaoDaVersao.para("1.21", true, "1.20.1"));
        assertEquals(AcaoDaVersao.USAR, AcaoDaVersao.para("1.21", true, null)); // perfil vazio
    }

    @Test
    public void versaoDoPerfilAtivoNaoTemAcao() {
        assertEquals(AcaoDaVersao.NESTE_PERFIL, AcaoDaVersao.para("1.21", true, "1.21"));
    }
}
