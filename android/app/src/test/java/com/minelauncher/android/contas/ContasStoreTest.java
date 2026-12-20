package com.minelauncher.android.contas;

import com.minelauncher.auth.OfflineAuth;
import com.minelauncher.models.GameProfile;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ContasStoreTest {

    @Rule
    public TemporaryFolder pasta = new TemporaryFolder();

    @Test
    public void adicionarDeixaAtivaEPersiste() throws Exception {
        File arquivo = new File(pasta.getRoot(), "contas.json");
        ContasStore loja = new ContasStore(arquivo);
        GameProfile steve = OfflineAuth.createOfflineProfile("Steve");
        loja.adicionar(steve);

        ContasStore relida = new ContasStore(arquivo);
        assertEquals(1, relida.contas().size());
        assertEquals("Steve", relida.ativa().getName());
        assertEquals(steve.getUuid(), relida.ativa().getUuid());
    }

    @Test
    public void mesmaUuidSubstitui() throws Exception {
        ContasStore loja = new ContasStore(new File(pasta.getRoot(), "contas.json"));
        GameProfile a = OfflineAuth.createOfflineProfile("Steve");
        loja.adicionar(a);
        GameProfile b = OfflineAuth.createOfflineProfile("Steve"); // mesma UUID offline
        b.setAccessToken("novo");
        loja.adicionar(b);
        assertEquals(1, loja.contas().size());
        assertEquals("novo", loja.ativa().getAccessToken());
    }

    @Test
    public void removerAAtivaPassaParaAPrimeiraRestante() throws Exception {
        ContasStore loja = new ContasStore(new File(pasta.getRoot(), "contas.json"));
        GameProfile steve = OfflineAuth.createOfflineProfile("Steve");
        GameProfile alex = OfflineAuth.createOfflineProfile("Alex");
        loja.adicionar(steve);
        loja.adicionar(alex);
        assertEquals("Alex", loja.ativa().getName());
        loja.remover(alex.getUuid());
        assertEquals("Steve", loja.ativa().getName());
        loja.remover(steve.getUuid());
        assertNull(loja.ativa());
        assertTrue(loja.contas().isEmpty());
    }

    @Test
    public void ativarTrocaAConta() throws Exception {
        ContasStore loja = new ContasStore(new File(pasta.getRoot(), "contas.json"));
        GameProfile steve = OfflineAuth.createOfflineProfile("Steve");
        loja.adicionar(steve);
        loja.adicionar(OfflineAuth.createOfflineProfile("Alex"));
        loja.ativar(steve.getUuid());
        assertEquals("Steve", loja.ativa().getName());
    }
}
