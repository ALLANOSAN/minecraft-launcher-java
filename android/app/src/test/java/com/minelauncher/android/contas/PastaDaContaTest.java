package com.minelauncher.android.contas;

import org.junit.Test;

import java.io.File;
import java.util.UUID;

import static org.junit.Assert.assertEquals;

public class PastaDaContaTest {

    private static final UUID ID = UUID.fromString("2795c4b4-1ca4-3ec3-b9e1-710a2039743b");

    @Test
    public void cadaContaTemSuaPasta() {
        File mc = new File("/x/.minecraft");
        assertEquals(new File(mc, "contas/2795c4b4-1ca4-3ec3-b9e1-710a2039743b"), PastaDaConta.de(mc, ID));
    }

    @Test
    public void semContaUsaAPastaDoConvidado() {
        File mc = new File("/x/.minecraft");
        assertEquals(new File(mc, "contas/convidado"), PastaDaConta.de(mc, null));
    }

    @Test
    public void pastaDoPerfilFicaDentroDaConta() {
        assertEquals("contas/2795c4b4-1ca4-3ec3-b9e1-710a2039743b/profiles/Addon Dragões",
                PastaDaConta.pastaDoPerfil(ID, "Addon Dragões"));
        assertEquals("contas/convidado/profiles/Teste", PastaDaConta.pastaDoPerfil(null, "Teste"));
    }
}
