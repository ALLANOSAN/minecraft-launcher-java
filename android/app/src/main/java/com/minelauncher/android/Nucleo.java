package com.minelauncher.android;

import com.minelauncher.android.contas.ContasStore;
import com.minelauncher.android.contas.PastaDaConta;
import com.minelauncher.models.GameProfile;
import com.minelauncher.models.LaunchProfile;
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
    private ProfileManager perfis;
    /** Conta dona dos perfis carregados (null = convidado). */
    private java.util.UUID perfisDaConta;
    private final VersionManager versoes;
    private final ContasStore contas;
    private final ExecutorService trabalho = Executors.newFixedThreadPool(2);

    private Nucleo() {
        // O PojavApplication já inicializou as pastas do motor neste processo
        pastaDoJogo = new File(Tools.DIR_GAME_NEW);
        pastaDoJogo.mkdirs();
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
    /** Perfis da conta ativa: cada conta tem os seus (trocar de conta troca a lista). */
    public synchronized ProfileManager perfis() {
        GameProfile ativa = contas.ativa();
        java.util.UUID id = ativa == null ? null : ativa.getUuid();
        if (perfis == null || !java.util.Objects.equals(id, perfisDaConta)) {
            File pasta = PastaDaConta.de(pastaDoJogo, id);
            migrarPerfisAntigos(pasta);
            comecarVazia(pasta);
            perfis = new ProfileManager(pasta); // o construtor já carrega o arquivo
            perfisDaConta = id;
        }
        return perfis;
    }

    /** Cria um perfil na conta ativa (pasta contas/<uuid>/profiles/<nome>) e o deixa ativo. */
    public synchronized LaunchProfile novoPerfil(String nome, String versao) {
        LaunchProfile p = new LaunchProfile(nome, versao);
        p.setGameDir(PastaDaConta.pastaDoPerfil(perfisDaConta(), nome));
        perfis().addProfile(p);
        perfis().setActiveProfile(nome);
        return p;
    }

    private java.util.UUID perfisDaConta() {
        perfis();
        return perfisDaConta;
    }

    /**
     * Conta nova começa sem perfis. Sem arquivo, o ProfileManager do core cria
     * um "Default" com a 1.21 (comportamento do PC); um arquivo vazio evita isso.
     */
    private static void comecarVazia(File pastaDaConta) {
        File arquivo = new File(pastaDaConta, "mine_launcher_profiles.json");
        if (arquivo.exists()) return;
        pastaDaConta.mkdirs();
        try {
            com.minelauncher.utils.FileUtils.writeString(arquivo.toPath(), "{\"profiles\":[]}");
        } catch (java.io.IOException e) {
            android.util.Log.e("MineLauncher", "Não foi possível criar " + arquivo, e);
        }
    }

    /**
     * Antes de cada conta ter seus perfis, o arquivo ficava na raiz da
     * .minecraft. Na primeira vez, ele passa para a conta ativa (as pastas
     * profiles/<nome> desses perfis continuam onde estão).
     */
    private void migrarPerfisAntigos(File pastaDaConta) {
        File antigo = new File(pastaDoJogo, "mine_launcher_profiles.json");
        File novo = new File(pastaDaConta, "mine_launcher_profiles.json");
        if (antigo.isFile() && !novo.exists()) {
            pastaDaConta.mkdirs();
            if (!antigo.renameTo(novo)) {
                android.util.Log.e("MineLauncher", "Não foi possível mover " + antigo + " para " + novo);
            }
        }
    }
    public VersionManager versoes() { return versoes; }
    public ContasStore contas() { return contas; }

    /** Rede e disco ficam fora da thread de UI. */
    public void executar(Runnable tarefa) { trabalho.execute(tarefa); }
}
