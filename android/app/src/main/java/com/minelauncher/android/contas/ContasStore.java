package com.minelauncher.android.contas;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.minelauncher.models.GameProfile;
import com.minelauncher.utils.FileUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Contas do app (offline e Microsoft), como a lista de contas do PC. Fica num
 * JSON na pasta privada do app: os tokens não vão para a .minecraft pública.
 */
public final class ContasStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File arquivo;
    private final List<GameProfile> contas = new ArrayList<>();
    private UUID ativa;

    /** Formato em disco. */
    private static final class Dados {
        List<GameProfile> contas = new ArrayList<>();
        String ativa;
    }

    public ContasStore(File arquivo) throws IOException {
        this.arquivo = arquivo;
        if (arquivo.isFile()) {
            Dados d = GSON.fromJson(FileUtils.readString(arquivo.toPath()), Dados.class);
            if (d != null && d.contas != null) contas.addAll(d.contas);
            if (d != null && d.ativa != null) ativa = UUID.fromString(d.ativa);
        }
    }

    public synchronized List<GameProfile> contas() {
        return Collections.unmodifiableList(new ArrayList<>(contas));
    }

    public synchronized GameProfile ativa() {
        for (GameProfile c : contas) {
            if (c.getUuid().equals(ativa)) return c;
        }
        return null;
    }

    /** Adiciona (ou substitui a de mesma UUID) e deixa ativa. */
    public synchronized void adicionar(GameProfile conta) throws IOException {
        removerDaLista(conta.getUuid());
        contas.add(conta);
        ativa = conta.getUuid();
        salvar();
    }

    /** Remove; se era a ativa, a primeira restante vira ativa. */
    public synchronized void remover(UUID uuid) throws IOException {
        removerDaLista(uuid);
        if (uuid.equals(ativa)) ativa = contas.isEmpty() ? null : contas.get(0).getUuid();
        salvar();
    }

    public synchronized void ativar(UUID uuid) throws IOException {
        ativa = uuid;
        salvar();
    }

    /** Grava de novo (depois de renovar os tokens de uma conta, por exemplo). */
    public synchronized void salvar() throws IOException {
        Dados d = new Dados();
        d.contas = contas;
        d.ativa = ativa == null ? null : ativa.toString();
        arquivo.getParentFile().mkdirs();
        FileUtils.writeString(arquivo.toPath(), GSON.toJson(d));
    }

    private void removerDaLista(UUID uuid) {
        for (Iterator<GameProfile> it = contas.iterator(); it.hasNext(); ) {
            if (it.next().getUuid().equals(uuid)) it.remove();
        }
    }
}
