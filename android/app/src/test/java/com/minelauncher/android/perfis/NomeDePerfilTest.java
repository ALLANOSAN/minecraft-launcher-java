package com.minelauncher.android.perfis;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class NomeDePerfilTest {

    @Test
    public void aceitaNomeNovo() {
        assertNull(NomeDePerfil.validar("Meu Fabric 1.21.1", Arrays.asList("1.21.1")));
    }

    @Test
    public void recusaVazio() {
        assertEquals("Dê um nome ao perfil.", NomeDePerfil.validar("   ", Arrays.<String>asList()));
    }

    @Test
    public void recusaRepetidoSemDiferenciarMaiusculas() {
        assertEquals("Já existe um perfil com esse nome.", NomeDePerfil.validar("Survival", Arrays.asList("survival")));
    }

    @Test
    public void recusaCaracteresQueNaoViramPasta() {
        assertEquals("O nome não pode ter / \\ : * ? \" < > |", NomeDePerfil.validar("a/b", Arrays.<String>asList()));
    }
}
