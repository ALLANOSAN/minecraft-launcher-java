package com.minelauncher.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TelaTest {

    @Test
    public void ordemIgualABarraLateralDoPc() {
        assertEquals(8, Tela.values().length);
        assertEquals(Tela.INICIO, Tela.values()[0]);
        assertEquals(Tela.CONFIGURACOES, Tela.values()[7]);
    }

    @Test
    public void restaurarVoltaParaInicioQuandoNaoReconhece() {
        assertEquals(Tela.MUNDOS, Tela.restaurar("MUNDOS"));
        assertEquals(Tela.INICIO, Tela.restaurar(null));
        assertEquals(Tela.INICIO, Tela.restaurar("NAO_EXISTE"));
    }
}
