package com.minelauncher.android;

import com.minelauncher.android.contas.ContasStore;
import com.minelauncher.launcher.VersionManager;
import com.minelauncher.profiles.ProfileManager;

import net.kdt.pojavlaunch.Tools;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * O core do launcher dentro do app: perfis e versões na .minecraft do motor,
 * com o mesmo arquivo de perfis do PC (mine_launcher_profiles.json).
 */
public final class Nucleo {

    private static Nucleo instancia;

    private final File pastaDoJogo;
    private final ProfileManager perfis;
    private final VersionManager versoes;
    private final ContasStore contas;
    private final ExecutorService trabalho = Executors.newFixedThreadPool(2);

    private Nucleo() {
        // O PojavApplication já inicializou as pastas do motor neste processo
        pastaDoJogo = new File(Tools.DIR_GAME_NEW);
        pastaDoJogo.mkdirs();
        perfis = new ProfileManager(pastaDoJogo); // o construtor já carrega o arquivo
        versoes = new VersionManager(pastaDoJogo, new AndroidCoreConfig());
        // Pasta privada do app (Tools.DIR_DATA): tokens fora da .minecraft pública
        ContasStore c;
        try {
            c = new ContasStore(new File(Tools.DIR_DATA, "ml_contas.json"));
        } catch (java.io.IOException e) {
            android.util.Log.e("MineLauncher", "Contas ilegíveis; começando vazio", e);
            new File(Tools.DIR_DATA, "ml_contas.json").delete();
            try {
                c = new ContasStore(new File(Tools.DIR_DATA, "ml_contas.json"));
            } catch (java.io.IOException impossivel) {
                throw new IllegalStateException(impossivel);
            }
        }
        contas = c;
    }

    public static synchronized Nucleo get() {
        if (instancia == null) instancia = new Nucleo();
        return instancia;
    }

    public File pastaDoJogo() { return pastaDoJogo; }
    public ProfileManager perfis() { return perfis; }
    public VersionManager versoes() { return versoes; }
    public ContasStore contas() { return contas; }

    /** Rede e disco ficam fora da thread de UI. */
    public void executar(Runnable tarefa) { trabalho.execute(tarefa); }
}
