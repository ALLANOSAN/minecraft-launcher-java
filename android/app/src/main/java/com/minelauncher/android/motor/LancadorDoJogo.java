package com.minelauncher.android.motor;

import android.app.Activity;

import com.minelauncher.android.Nucleo;
import com.minelauncher.auth.MicrosoftAuth;
import com.minelauncher.models.GameProfile;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.utils.ProfilePaths;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.NewJREUtil;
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
    /** Memória mínima do Java; o motor (patch 0007) lê no processo ":game". */
    public static final String PREF_RAM_MINIMA = "ml_ram_minima";

    public interface Status {
        void mostrar(String texto);
    }

    private LancadorDoJogo() {}

    public static void lancar(Activity activity, LaunchProfile perfil, GameProfile conta, String renderer, Status status) {
        String versao = perfil.getGameVersion();
        if (versao == null) {
            status.mostrar("O perfil \"" + perfil.getName() + "\" ainda não tem versão. Instale uma em Versões.");
            return;
        }
        File json = new File(Tools.DIR_HOME_VERSION + "/" + versao + "/" + versao + ".json");
        if (!json.isFile()) {
            status.mostrar("Minecraft " + versao + " não está instalado. Instale na tela Versões.");
            return;
        }
        // O jogo roda no processo ":game", que lê a memória das preferências
        // do motor; commit() síncrono para valer já neste lançamento.
        LauncherPreferences.DEFAULT_PREF.edit()
                .putInt("allocation", perfil.getMaxRam())
                .putInt(PREF_RAM_MINIMA, perfil.getMinRam())
                .commit();
        LauncherPreferences.PREF_RAM_ALLOCATION = perfil.getMaxRam();
        status.mostrar("Iniciando Minecraft " + versao + " com " + renderer + "...");
        // Fora da thread de UI: renovar a sessão Microsoft e baixar o JRE (~28 MB) usam rede.
        new Thread(() -> {
            try {
                renovarSeExpirou(conta);
            } catch (Exception e) {
                status.mostrar(activity.getString(net.kdt.pojavlaunch.R.string.ml_sessao_expirou));
                return;
            }
            // Java exato da versão (o motor aceitaria qualquer um mais novo já instalado)
            JMinecraftVersionList.Version info;
            String javaDoPerfil;
            try {
                info = Tools.getVersionInfo(versao);
                int java = JavaExato.para(info.javaVersion != null ? info.javaVersion.component : null,
                        info.javaVersion != null ? info.javaVersion.majorVersion : 8);
                status.mostrar("Preparando o Java " + java + " para o Minecraft " + versao + "…");
                javaDoPerfil = garantirJava(activity, java);
            } catch (Exception e) {
                status.mostrar("Falha ao preparar o Java: " + e.getMessage());
                return;
            }
            try {
                prepararConta(activity, versao, conta);
                prepararPerfil(perfil, renderer, javaDoPerfil);
            } catch (Exception e) {
                status.mostrar("Falha ao preparar conta/perfil: " + e);
                return;
            }
            // Com conta local o MinecraftDownloader não instala o Java; o motor confere aqui.
            try {
                if (!NewJREUtil.installNewJreIfNeeded(activity, info)) {
                    status.mostrar("Não foi possível preparar o Java para o " + versao + ".");
                    return;
                }
            } catch (Exception e) {
                status.mostrar("Falha ao preparar o Java: " + e);
                return;
            }
            // Última sessão, como o PC registra
            perfil.setLastUsed(java.time.Instant.now().toString());
            Nucleo.get().perfis().save();
            activity.runOnUiThread(() -> new MinecraftDownloader().start(activity, null, versao,
                    new ContextAwareDoneListener(activity, versao)));
        }, "ml-jre").start();
    }

    /** Conta Microsoft com token vencido: renova pelo core (MS → Xbox → Minecraft) e salva. */
    private static void renovarSeExpirou(GameProfile conta) throws Exception {
        if (!conta.isMicrosoft() || !conta.isTokenExpired()) return;
        new MicrosoftAuth().refreshTokens(conta);
        Nucleo.get().contas().salvar();
    }

    /** Traduz a conta do launcher para a conta do motor (MinecraftAccount). */
    private static void prepararConta(Activity activity, String versao, GameProfile origem) throws Exception {
        new File(Tools.DIR_ACCOUNT_NEW).mkdirs();
        MinecraftAccount conta = new MinecraftAccount();
        conta.username = origem.getName();
        conta.selectedVersion = versao;
        if (origem.isMicrosoft()) {
            conta.isMicrosoft = true;
            conta.accessToken = origem.getAccessToken();
            conta.msaRefreshToken = origem.getRefreshToken();
            conta.expiresAt = origem.getTokenExpiry();
            conta.profileId = origem.getUuid().toString();
        } else {
            conta.accessToken = "0"; // "0" = conta local para o Amethyst
            conta.profileId = origem.getUuid() != null ? origem.getUuid().toString()
                    : UUID.nameUUIDFromBytes(("OfflinePlayer:" + origem.getName()).getBytes(StandardCharsets.UTF_8)).toString();
        }
        conta.save();
        // O motor guarda a conta escolhida com apply() (assíncrono) e mata o
        // processo do launcher quando o jogo abre: a gravação se perdia e o
        // jogo entrava com a conta anterior. commit() grava antes de seguir.
        activity.getSharedPreferences("pojav_profile", android.content.Context.MODE_PRIVATE)
                .edit().putString("file", origem.getName()).commit();
    }

    /**
     * Baixa o Java exato se o celular não tem (o motor mostra o progresso em
     * UNPACK_RUNTIME) e devolve o nome dele (ex.: External-17), ou null se essa
     * versão do Java não existe para download (aí o motor escolhe sozinho).
     */
    private static String garantirJava(Activity activity, int java) {
        String nome = net.kdt.pojavlaunch.multirt.MultiRTUtils.getExactJreName(java);
        if (nome != null) return nome;
        if (!NewJREUtil.isJavaVersionAvailableForDownload(java)) return null;
        NewJREUtil.tryDownloadRuntime(activity, java);
        return net.kdt.pojavlaunch.multirt.MultiRTUtils.getExactJreName(java);
    }

    private static void prepararPerfil(LaunchProfile perfil, String renderer, String java) {
        LauncherProfiles.load();
        // Pasta do perfil (profiles/<nome>, como no PC), no formato que o motor lê
        File pasta = ProfilePaths.gameDir(new File(Tools.DIR_GAME_NEW), perfil);
        pasta.mkdirs();
        MinecraftProfile mp = new MinecraftProfile();
        mp.name = "MineLauncher " + perfil.getName();
        mp.lastVersionId = perfil.getGameVersion();
        mp.gameDir = CaminhoDoMotor.relativo(new File(Tools.DIR_GAME_HOME), pasta);
        mp.pojavRendererName = renderer;
        if (java != null) mp.javaDir = Tools.LAUNCHERPROFILES_RTPREFIX + java;
        LauncherProfiles.mainProfileJson.profiles.put(CHAVE_PERFIL, mp);
        LauncherProfiles.write();
        // commit(): o processo do launcher morre quando o jogo abre (ver prepararConta)
        LauncherPreferences.DEFAULT_PREF.edit()
                .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, CHAVE_PERFIL)
                .commit();
    }
}
