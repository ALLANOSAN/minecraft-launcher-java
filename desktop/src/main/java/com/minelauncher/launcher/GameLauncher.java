package com.minelauncher.launcher;

import com.google.gson.Gson;
import com.minelauncher.models.GameProfile;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.models.VersionDetail;
import com.minelauncher.utils.PlatformUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orquestra o lançamento do Minecraft.
 *
 * <p>Composição por delegação (refactor por decomposição). Cada
 * responsabilidade vive na sua própria classe:
 * <ul>
 *     <li>{@link LibraryVerifier} — verifica SHA1, baixa libraries
 *     faltantes e monta o classpath;</li>
 *     <li>{@link NativesExtractor} — extrai as libraries nativas
 *     (.so/.dll/.dylib) com marker cache;</li>
 *     <li>{@link ProcessSpawner} — inicia o processo, encaminha o
 *     log via callback, e gerencia o ciclo de vida (kill, shutdown
 *     hook, isRunning).</li>
 * </ul>
 *
 * <p>O que sobrou aqui é puramente orquestração + decisões que
 * envolvem mais de uma dessas peças: resolução de versão
 * (vanilla/forge/fabric/neoforge/quilt), resolução do Java runtime,
 * montagem dos argumentos JVM/game, e os placeholders de substituição.
 *
 * <p>A API pública é mantida estável para que {@code GameLaunchService},
 * {@code WindowService}, {@code MainController} e os testes não
 * precisem ser alterados: {@link #launch}, {@link #resolveVersionId},
 * {@link #registerShutdownHook}, {@link #killGame}, {@link #kill},
 * {@link #killAll}, {@link #isRunning}.
 */
public class GameLauncher {

    private static final Logger LOG = LoggerFactory.getLogger(GameLauncher.class);

    /**
     * Pattern matching {@code ${placeholder}} tokens. Compiled once and
     * reused by {@link #replacePlaceholders}.
     */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([^}]+)\\}");

    private final File baseDir;
    private final VersionManager versionManager;
    private final LibraryVerifier libraryVerifier;
    private final NativesExtractor nativesExtractor;
    private final ProcessSpawner processSpawner;
    private final Gson gson = new Gson();

    public GameLauncher(File baseDir, VersionManager versionManager) {
        this(baseDir, versionManager, new DownloadManager());
    }

    public GameLauncher(File baseDir, VersionManager versionManager, DownloadManager downloader) {
        this.baseDir = baseDir;
        this.versionManager = versionManager;
        this.libraryVerifier = new LibraryVerifier(baseDir, downloader);
        this.nativesExtractor = new NativesExtractor(baseDir);
        this.processSpawner = new ProcessSpawner();
        // HIGH-11: NÃO registra shutdown hook aqui. A hook só deve ser
        // registrada UMA VEZ pelo entry point (MineLauncher.java), não
        // por cada GameLauncher instanciado. Caso contrário, testes de
        // unidade que instanciam GameLauncher poluem a sequência de
        // shutdown da JVM, e em produção rodar mais de uma vez acarreta
        // hooks duplicados tentando matar os mesmos processos.
    }

    /**
     * HIGH-11: deve ser chamado UMA VEZ pelo entry point (não pelo
     * construtor) para registrar a cleanup em caso de crash.
     */
    public void registerShutdownHook() {
        processSpawner.registerShutdownHook();
    }

    /**
     * Lança o Minecraft
     */
    public void launch(LaunchProfile profile, GameProfile account,
                       Consumer<String> logCallback) throws IOException {

        String versionId = resolveVersionId(profile);
        LOG.info("Preparando lançamento: {} com {} (versão real: {})", profile.getName(), profile.getGameVersion(), versionId);

        VersionDetail detail = versionManager.getVersionDetail(versionId);
        if (detail == null) {
            throw new IOException("Versão não encontrada: " + versionId);
        }

        File gameDir = resolveGameDir(profile);
        String javaPath = resolveJavaPath(profile, detail, gameDir);
        libraryVerifier.verifyAndDownload(detail, versionId);
        String classpath = libraryVerifier.buildClasspath(detail, versionId);
        List<String> args = buildLaunchArgs(detail, profile, account, classpath, javaPath, gameDir);

        LOG.info("=== COMANDO COMPLETO ({} args) ===", args.size());
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (i > 0 && (args.get(i - 1).equals("--accessToken") || args.get(i - 1).equals("--auth_session"))) {
                LOG.info("[{}] ********** (masked)", i);
            } else if (arg.contains("accessToken=") || arg.contains("session=")) {
                 LOG.info("[{}] (masked token arg)", i);
            } else {
                LOG.info("[{}] {}", i, arg);
            }
        }
        LOG.info("=== FIM DO COMANDO ===");

        processSpawner.spawn(args, gameDir, logCallback);
    }

    /**
     * Escolhe o executável Java para o lançamento.
     *
     * <p>O requisito vem de {@link JavaRequirement}, que combina o JSON da
     * versão, a versão do Minecraft e o bytecode dos mods instalados — um
     * modpack com mod compilado em Java 21 precisa de JVM 21 mesmo rodando
     * num Minecraft de Java 17.
     */
    private String resolveJavaPath(LaunchProfile profile, VersionDetail detail, File gameDir) {
        if (profile.getJavaPath() != null && !profile.getJavaPath().isEmpty()) {
            LOG.info("Usando Java configurado no perfil: {}", profile.getJavaPath());
            return profile.getJavaPath();
        }

        int targetJava = JavaRequirement.resolve(detail, profile.getGameVersion(),
                new File(gameDir, "mods"));
        LOG.info("Java exigido por este perfil: {}", targetJava);

        // Runtime da Mojang só serve se for a versão certa; um modpack que
        // subiu o requisito por causa dos mods não pode usar o jre-legacy.
        if (detail.getJavaVersion() != null && detail.getJavaVersion().getComponent() != null
                && detail.getJavaVersion().getMajorVersion() == targetJava) {
            String component = detail.getJavaVersion().getComponent();
            String home = System.getProperty("user.home");

            String osKey = PlatformUtil.getMojangOSKey();
            String ext = PlatformUtil.getJavaExecutableExtension();

            String[] candidates = {
                java.nio.file.Paths.get(home, ".minecraft", "runtime", component, osKey, component, "bin", "java" + ext).toString(),
                java.nio.file.Paths.get(home, ".minecraft", "runtime", component, osKey, "bin", "java" + ext).toString(),
            };

            for (String candidate : candidates) {
                File javaFile = new File(candidate);
                if (javaFile.exists() && javaFile.canExecute()) {
                    LOG.info("Java do modpack encontrado: {} (componente: {}, Java {})",
                        javaFile.getAbsolutePath(), component, detail.getJavaVersion().getMajorVersion());
                    return javaFile.getAbsolutePath();
                }
            }

            LOG.warn("Java do modpack NÃO encontrado! componente={}, os={}", component, osKey);
            LOG.warn("Verifique se o Java runtime foi instalado em: {}/.minecraft/runtime/{}", home, component);
            LOG.warn("Você pode instalar abrindo o launcher oficial da Mojang e iniciando o Minecraft uma vez.");
        }

        LOG.info("Procurando Java {} instalado no sistema...", targetJava);

        List<JavaDetector.JavaInstall> installs = JavaDetector.detectAll();
        for (JavaDetector.JavaInstall install : installs) {
            if (install.getMajorVersion() == targetJava) {
                LOG.info("Java {} encontrado: {}", targetJava, install.getPath());
                return install.getPath();
            }
        }

        // Sem a versão exata: a menor JVM que ainda atende ao mínimo.
        // Java 8 é exceção — versões antigas quebram em JVM moderna, então
        // não aceitamos "maior ou igual" nesse caso.
        if (targetJava > 8) {
            JavaDetector.JavaInstall best = installs.stream()
                    .filter(i -> i.getMajorVersion() >= targetJava)
                    .min(java.util.Comparator.<JavaDetector.JavaInstall>comparingInt(
                            install -> install.getMajorVersion()))
                    .orElse(null);
            if (best != null) {
                LOG.warn("Java {} exato não encontrado; usando Java {} ({})",
                        targetJava, best.getMajorVersion(), best.getPath());
                return best.getPath();
            }
        }

        LOG.warn("Nenhum Java {} encontrado no sistema — usando 'java' do PATH (pode falhar)", targetJava);
        return "java";
    }

    private File resolveGameDir(LaunchProfile profile) {
        File dir = com.minelauncher.utils.ProfilePaths.gameDir(baseDir, profile);
        dir.mkdirs();
        return dir;
    }

    private List<String> buildLaunchArgs(VersionDetail detail, LaunchProfile profile,
                                          GameProfile account, String classpath,
                                          String javaPath, File gameDir) throws IOException {

        List<String> args = new ArrayList<>();

        // HIGH-1 (code review): nativos resolvidos uma única vez. Antes era
        // chamado 3x (aqui, no else abaixo, e em buildPlaceholders) — cada
        // chamada relia o marker e resolvia getCanonicalPath. Como
        // getNativesDir é a única port de extração de natives, cachear
        // também elimina o risco de comportamento não-determinístico se
        // o marker for invalidado entre as chamadas.
        String nativesDir = nativesExtractor.getNativesDir(detail, profile.getGameVersion());

        Map<String, String> placeholders = buildPlaceholders(detail, profile, account, gameDir, nativesDir);
        placeholders.put("classpath", classpath);
        placeholders.put("natives_directory", nativesDir);
        placeholders.put("classpath_separator", File.pathSeparator);
        placeholders.put("library_directory", new File(baseDir, "libraries").getAbsolutePath());

        args.add(javaPath);
        args.add("-Xmx" + profile.getMaxRam() + "M");
        args.add("-Xms" + profile.getMinRam() + "M");
        args.add("-XX:+UseG1GC");
        args.add("-XX:MaxGCPauseMillis=50");

        List<String> jvmArgs = detail.resolveJvmArgs(gson);
        if (!jvmArgs.isEmpty()) {
            boolean skipNext = false;
            for (String raw : jvmArgs) {
                if (skipNext) { skipNext = false; continue; }
                if (raw.equals("-cp") || raw.equals("--class-path")) { skipNext = true; continue; }
                if (raw.startsWith("-Xmx") || raw.startsWith("-Xms") || raw.startsWith("-XX:")) continue;
                // Forge module fix: o modulo automatico derivado do JAR
                // "1.20.1-forge-47.4.10.jar" tem nome tipo "_1._20._1.forge"
                // (Java prefixa com _ quando o nome começa com digito).
                // A "-DignoreList" original tem "forge-" que só casa com
                // nomes contendo "forge-" (com traço). Modulos Java usam
                // ponto/underline, então "forge-" nunca casa. Adicionamos
                // o ID da versão (que casa com o filename) e "_1." (que
                // casa com o prefixo do modulo derivado).
                if (raw.startsWith("-DignoreList=")) {
                    raw = raw.replace("-DignoreList=", "-DignoreList=" + detail.getId() + ",_1.,");
                }
                args.add(replacePlaceholders(raw, placeholders));
            }

            args.add("-cp");
            args.add(classpath);
        } else {
            args.add("-Djava.library.path=" + nativesDir);
            args.add("-cp");
            args.add(classpath);
        }

        String mainClass = detail.getMainClass();
        if (mainClass == null || mainClass.isEmpty()) {
            mainClass = "net.minecraft.client.main.Main";
        }
        args.add(mainClass);

        // Aceita arguments.game (1.13+) e minecraftArguments (<= 1.12.2).
        // O formato legado é o que carrega o --tweakClass do Forge antigo.
        List<String> gameArgs = detail.resolveGameArgs(gson);
        if (!gameArgs.isEmpty()) {
            for (String arg : gameArgs) {
                args.add(replacePlaceholders(arg, placeholders));
            }
        } else {
            args.addAll(Arrays.asList(
                    "--username", account.getName(),
                    "--version", profile.getGameVersion(),
                    "--gameDir", gameDir.getAbsolutePath(),
                    "--assetsDir", new File(baseDir, "assets").getAbsolutePath(),
                    "--assetIndex", detail.getAssets() != null ? detail.getAssets() : "17",
                    "--uuid", account.getUuid().toString().replace("-", ""),
                    "--accessToken", account.getAccessToken(),
                    "--userType", account.isMicrosoft() ? "msa" : "legacy",
                    "--versionType", "MineLauncher"
            ));
        }

        if (!profile.isFullscreen()) {
            args.add("--width");
            args.add(String.valueOf(profile.getWidth()));
            args.add("--height");
            args.add(String.valueOf(profile.getHeight()));
        }

        return args;
    }

    private Map<String, String> buildPlaceholders(VersionDetail detail, LaunchProfile profile,
                                                   GameProfile account, File gameDir,
                                                   String nativesDir) {
        Map<String, String> map = new HashMap<>();
        map.put("auth_player_name", account.getName());
        map.put("version_name", profile.getGameVersion());
        map.put("game_directory", gameDir.getAbsolutePath());
        map.put("assets_root", new File(baseDir, "assets").getAbsolutePath());
        map.put("assets_index_name", detail.getAssets());
        map.put("auth_uuid", account.getUuid().toString().replace("-", ""));
        map.put("auth_access_token", account.getAccessToken());
        map.put("auth_session", account.getAccessToken());
        map.put("user_type", account.isMicrosoft() ? "msa" : "legacy");
        map.put("version_type", "MineLauncher");
        map.put("clientid", "");
        map.put("auth_xuid", "");
        map.put("natives_directory", nativesDir);
        map.put("launcher_name", "MineLauncher");
        map.put("launcher_version", com.minelauncher.utils.AppConstants.APP_VERSION);
        map.put("library_directory", new File(baseDir, "libraries").getAbsolutePath());
        map.put("classpath_separator", File.pathSeparator);
        map.put("version", profile.getGameVersion());
        // Placeholders do formato legado (minecraftArguments, MC <= 1.12.2)
        map.put("user_properties", "{}");
        map.put("profile_name", profile.getName());
        map.put("game_assets", new File(baseDir, "assets/virtual/legacy").getAbsolutePath());
        return map;
    }

    /**
     * Substitui tokens {@code ${key}} no input pelos valores do mapa, em
     * passada única (sem substituição recursiva).
     *
     * <p>MEDIUM do code-review: a versão anterior usava
     * {@link String#replace(CharSequence, CharSequence)} em loop — global
     * replace que, se um valor contivesse {@code ${outra_chave}}, era
     * re-substituído pela próxima iteração. Single-pass via
     * {@link Matcher} resolve. Tokens desconhecidos são preservados como
     * estão no output (em vez de virar {@code null}).
     */
    private String replacePlaceholders(String input, Map<String, String> placeholders) {
        Matcher m = PLACEHOLDER_PATTERN.matcher(input);
        StringBuilder out = new StringBuilder(input.length());
        while (m.find()) {
            String key = m.group(1);
            String value = placeholders.get(key);
            if (value != null) {
                m.appendReplacement(out, Matcher.quoteReplacement(value));
            } else {
                // Preserva o token original
                m.appendReplacement(out, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(out);
        return out.toString();
    }

    public String resolveVersionId(LaunchProfile profile) {
        String loader = profile.getModLoader();
        String loaderVersion = profile.getModLoaderVersion();
        String mcVersion = profile.getGameVersion();

        if (loader == null || "vanilla".equals(loader)) {
            return assertSafeVersionId(mcVersion, "mcVersion (perfil: " + profile.getName() + ")");
        }

        // Fabric/Quilt vindos de modpack costumam não trazer a versão do
        // loader; nesse caso o id só pode vir do que está instalado.
        if (loaderVersion == null || loaderVersion.isBlank()) {
            String installed = findInstalledLoaderVersion(loader, mcVersion);
            if (installed != null) return installed;
            loaderVersion = "";
        }

        String candidate;
        switch (loader) {
            case "forge":
                candidate = mcVersion + "-forge-" + loaderVersion;
                break;
            case "fabric":
                candidate = "fabric-loader-" + loaderVersion + "-" + mcVersion;
                break;
            case "neoforge":
                candidate = "neoforge-" + loaderVersion;
                break;
            case "quilt":
                candidate = "quilt-loader-" + loaderVersion + "-" + mcVersion;
                break;
            default:
                return assertSafeVersionId(mcVersion, "mcVersion (perfil: " + profile.getName() + ")");
        }

        // MEDIUM do code-review: valida o candidate antes de usar em
        // construção de File. Se o usuário configurou um versionId com
        // path traversal (ex: "../../etc"), o assertSafeVersionId aborta
        // aqui em vez de deixar LibraryVerifier/NativesExtractor escreverem
        // arquivos fora de versions/.
        candidate = assertSafeVersionId(candidate, "candidate (loader=" + loader + ")");

        File versionDir = new File(baseDir, "versions/" + candidate);
        if (versionDir.exists() && new File(versionDir, candidate + ".json").exists()) {
            return candidate;
        }

        // Fallback: a versão do loader salva no perfil quase nunca é a que o
        // instalador gravou (Fabric/Quilt instalam sempre a mais recente).
        // Aceitamos outra versão do MESMO loader para o MESMO Minecraft.
        //
        // O match é por padrão, não por substring: "neoforge-21.1.228"
        // contém "forge", e "1.20.1-forge-x" contém "1.20" — os dois casavam
        // errado antes e faziam o launcher subir a versão errada.
        File versionsDir = new File(baseDir, "versions");
        File[] versionDirs = versionsDir.listFiles(f -> f.isDirectory());
        if (versionDirs != null) {
            File bestMatch = null;
            int matchCount = 0;
            for (File dir : versionDirs) {
                String name = dir.getName();
                if (!matchesLoader(name, loader, mcVersion)) continue;
                if (!new File(dir, name + ".json").exists()) continue;
                matchCount++;
                if (name.equals(candidate)) {
                    // Match exato tem prioridade absoluta
                    return name;
                }
                if (bestMatch == null || dir.lastModified() > bestMatch.lastModified()) {
                    bestMatch = dir;
                }
            }
            if (matchCount > 1) {
                LOG.warn("Múltiplas versões candidatas para {} ({}); usando a mais recente: {}",
                        candidate, matchCount, bestMatch != null ? bestMatch.getName() : "?");
            }
            if (bestMatch != null) {
                return bestMatch.getName();
            }
        }

        // Sem nada instalado: devolve o id modded para o chamador instalar.
        // (findInstalledLoaderVersion cobre o caso sem versão de loader.)
        // NUNCA cair para vanilla aqui — isso fazia o jogo abrir sem os mods
        // e o usuário não tinha como perceber que o loader não subiu.
        LOG.info("Versão modded {} ainda não instalada localmente", candidate);
        return candidate;
    }

    /** Id da versão já instalada para esse loader + Minecraft, ou {@code null}. */
    private String findInstalledLoaderVersion(String loader, String mcVersion) {
        File[] dirs = new File(baseDir, "versions").listFiles(f -> f.isDirectory());
        if (dirs == null) return null;

        File best = null;
        for (File dir : dirs) {
            String name = dir.getName();
            if (!matchesLoader(name, loader, mcVersion)) continue;
            if (!new File(dir, name + ".json").exists()) continue;
            if (best == null || dir.lastModified() > best.lastModified()) best = dir;
        }
        return best != null ? best.getName() : null;
    }

    /**
     * Um diretório em {@code versions/} é do mesmo loader e do mesmo
     * Minecraft que o perfil?
     */
    private static boolean matchesLoader(String dirName, String loader, String mcVersion) {
        return switch (loader) {
            case "forge" -> dirName.startsWith(mcVersion + "-forge-");
            case "neoforge" -> dirName.startsWith("neoforge-" + neoForgeLinePrefix(mcVersion));
            case "fabric" -> dirName.startsWith("fabric-loader-") && dirName.endsWith("-" + mcVersion);
            case "quilt" -> dirName.startsWith("quilt-loader-") && dirName.endsWith("-" + mcVersion);
            default -> false;
        };
    }

    /**
     * NeoForge versiona como {@code <minor do MC>.<patch do MC>.<build>}:
     * 1.21.1 vira "21.1.", 1.21 vira "21.0.". Serve para não aceitar o
     * NeoForge de outra linha do Minecraft.
     */
    private static String neoForgeLinePrefix(String mcVersion) {
        Matcher m = Pattern.compile("^1\\.(\\d+)(?:\\.(\\d+))?").matcher(mcVersion);
        if (!m.find()) return "";
        String patch = m.group(2) != null ? m.group(2) : "0";
        return m.group(1) + "." + patch + ".";
    }

    /**
     * Valida que um id de versão é seguro para usar em construção de
     * {@link File}. Rejeita null, vazio, e qualquer id que contenha
     * sequências de path traversal ({@code ..}) ou separadores de
     * path ({@code /}, {@code \\}, NUL).
     *
     * <p>MEDIUM do code-review: protege contra path traversal quando o
     * usuário configura uma versão com nome malicioso (ou quando um
     * modloader produz um id estranho).
     *
     * <p>M2 do code-review (commit 655ae88): esta validação é uma
     * breaking change semântica — antes, {@code resolveVersionId}
     * retornava {@code mcVersion} mesmo quando ele era null/empty, o
     * que causava NPE mais tarde em {@code getVersionDetail(null)}.
     * Agora joga {@link IllegalArgumentException} cedo com mensagem
     * clara, o que o chamador (GameLaunchService) propaga para a UI
     * via callback de erro.
     *
     * @param context rótulo curto de onde veio o id (ex: "mcVersion",
     *                "candidate") — incluído na mensagem de erro para
     *                facilitar debug de perfis legados corrompidos.
     */
    static String assertSafeVersionId(String versionId, String context) {
        if (versionId == null || versionId.isEmpty()) {
            throw new IllegalArgumentException(
                    "versionId vazio (campo: " + context + ")");
        }
        if (versionId.contains("..")
                || versionId.contains("/")
                || versionId.contains("\\")
                || versionId.contains("\0")) {
            throw new IllegalArgumentException(
                    "versionId inválido (path traversal?) campo=" + context
                            + " valor=" + versionId);
        }
        return versionId;
    }

    /** Compatibilidade: overload sem contexto. */
    static String assertSafeVersionId(String versionId) {
        return assertSafeVersionId(versionId, "versionId");
    }

    /**
     * HIGH-11: mata UM processo específico e remove do set de ativos.
     * Usado quando o usuário clica em "Encerrar jogo" — não afeta
     * outros jogos que porventura estejam rodando.
     */
    public void killGame(Process p) {
        processSpawner.kill(p);
    }

    /**
     * HIGH-11: mata TODOS os processos ativos. Só deve ser chamado pelo
     * shutdown hook registrado em {@link #registerShutdownHook()}, ou
     * explicitamente pelo usuário via menu "Encerrar tudo".
     */
    public void killAll() {
        processSpawner.killAll();
    }

    // ponytail: removed kill() alias — identical to killAll(), zero callers

    public boolean isRunning() {
        return processSpawner.isRunning();
    }
}
