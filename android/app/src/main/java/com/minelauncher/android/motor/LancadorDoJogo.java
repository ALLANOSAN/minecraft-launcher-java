package com.minelauncher.android.motor;

import android.app.Activity;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.NewJREUtil;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.lifecycle.ContextAwareDoneListener;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.tasks.MinecraftDownloader;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Ponte entre as nossas telas e o motor do Amethyst: prepara conta offline e
 * perfil e entrega para o fluxo de lançamento dele. O motor abre o jogo no
 * processo ":game" e encerra o processo do launcher, então durante o jogo
 * só o jogo ocupa memória.
 */
public final class LancadorDoJogo {

    /** Chave fixa em formato UUID: o Amethyst troca chaves que não são UUID ao carregar. */
    private static final String CHAVE_PERFIL = "6d696e65-6c61-756e-6368-6572706f6301";
    public static final String RENDERER_PADRAO = "opengles_mobileglues";

    public interface Status {
        void mostrar(String texto);
    }

    private LancadorDoJogo() {}

    public static void lancar(Activity activity, String versao, String conta, String renderer, Status status) {
        File json = new File(Tools.DIR_HOME_VERSION + "/" + versao + "/" + versao + ".json");
        if (!json.isFile()) {
            status.mostrar("Minecraft " + versao + " não está no aparelho.\n"
                    + "Rode no PC: android/scripts/enviar-versao.sh");
            return;
        }
        try {
            prepararConta(activity, versao, conta);
            prepararPerfil(versao, renderer);
        } catch (Exception e) {
            status.mostrar("Falha ao preparar conta/perfil: " + e);
            return;
        }
        status.mostrar("Iniciando Minecraft " + versao + " com " + renderer + "...");
        // Com conta local o MinecraftDownloader não instala o Java; fazemos aqui.
        // Fora da thread de UI porque pode baixar o JRE (~28 MB).
        new Thread(() -> {
            try {
                JMinecraftVersionList.Version info = Tools.getVersionInfo(versao);
                if (!NewJREUtil.installNewJreIfNeeded(activity, info)) {
                    status.mostrar("Não foi possível preparar o Java para o " + versao + ".");
                    return;
                }
            } catch (Exception e) {
                status.mostrar("Falha ao preparar o Java: " + e);
                return;
            }
            activity.runOnUiThread(() -> new MinecraftDownloader().start(activity, null, versao,
                    new ContextAwareDoneListener(activity, versao)));
        }, "ml-jre").start();
    }

    private static void prepararConta(Activity activity, String versao, String nome) throws Exception {
        new File(Tools.DIR_ACCOUNT_NEW).mkdirs();
        MinecraftAccount conta = new MinecraftAccount();
        conta.username = nome;
        conta.accessToken = "0"; // "0" = conta local para o Amethyst
        conta.profileId = UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + nome).getBytes(StandardCharsets.UTF_8)).toString();
        conta.selectedVersion = versao;
        conta.save();
        PojavProfile.setCurrentProfile(activity, nome);
    }

    private static void prepararPerfil(String versao, String renderer) {
        LauncherProfiles.load();
        MinecraftProfile perfil = new MinecraftProfile();
        perfil.name = "MineLauncher " + versao;
        perfil.lastVersionId = versao;
        perfil.pojavRendererName = renderer;
        LauncherProfiles.mainProfileJson.profiles.put(CHAVE_PERFIL, perfil);
        LauncherProfiles.write();
        LauncherPreferences.DEFAULT_PREF.edit()
                .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, CHAVE_PERFIL)
                .apply();
    }
}
