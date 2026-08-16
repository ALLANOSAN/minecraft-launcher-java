package com.minelauncher.ui.services;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minelauncher.launcher.HttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import java.util.zip.ZipFile;

/**
 * Auto-update: checa a versão publicada, baixa o novo JAR e troca o
 * arquivo em disco através de um script que roda depois que a JVM sai
 * (não dá para sobrescrever o próprio JAR em execução no Windows).
 *
 * <p>Pontos que faziam a atualização falhar em silêncio e que agora são
 * tratados explicitamente:
 * <ul>
 *   <li>a comparação era {@code !equals}, então qualquer diferença — inclusive
 *       uma build local mais nova — disparava "atualização";</li>
 *   <li>o download não era validado: uma página de erro HTTP 200 substituía o
 *       JAR e o launcher parava de abrir;</li>
 *   <li>o {@code chmod +x} era assíncrono e o script era executado na linha
 *       seguinte, então corria contra o próprio chmod;</li>
 *   <li>o {@code System.exit(0)} acontecia mesmo quando o script não subia,
 *       fechando o launcher sem atualizar nada.</li>
 * </ul>
 */
public class UpdateService {
    private static final Logger LOG = LoggerFactory.getLogger(UpdateService.class);
    private static final String VERSION_URL = "https://raw.githubusercontent.com/allanosan/minecraft-launcher-java/main/version.json";
    // ponytail: deduplicated — was identical in both createUnixSwapper and createWindowsSwapper
    private static final String JAVA_ARGS = "--add-opens javafx.graphics/com.sun.javafx.application=ALL-UNNAMED " +
                     "--add-opens javafx.graphics/com.sun.glass.ui=ALL-UNNAMED " +
                     "--add-opens javafx.graphics/com.sun.javafx.stage=ALL-UNNAMED " +
                     "--add-opens javafx.graphics/com.sun.javafx.tk=ALL-UNNAMED " +
                     "--add-opens javafx.graphics/com.sun.javafx.scene=ALL-UNNAMED " +
                     "--add-opens javafx.graphics/com.sun.javafx.util=ALL-UNNAMED " +
                     "--add-opens javafx.base/com.sun.javafx.binding=ALL-UNNAMED " +
                     "--add-opens javafx.base/com.sun.javafx.event=ALL-UNNAMED " +
                     "--add-opens javafx.base/com.sun.javafx.collections=ALL-UNNAMED " +
                     "--add-opens javafx.controls/com.sun.javafx.scene.control=ALL-UNNAMED " +
                     "--add-opens javafx.controls/com.sun.javafx.scene.control.skin=ALL-UNNAMED " +
                     "--add-opens javafx.fxml/com.sun.javafx.fxml=ALL-UNNAMED";

    private String getCurrentVersion() {
        String version = getClass().getPackage().getImplementationVersion();
        return (version != null) ? version : com.minelauncher.utils.AppConstants.APP_VERSION;
    }

    /**
     * URL da nova versão, ou {@code null} se já estiver atualizado (ou se a
     * checagem falhar — atualização nunca deve travar a abertura do launcher).
     */
    public String checkVersion() {
        String currentVersion = getCurrentVersion();
        LOG.info("Versão atual detectada: {}", currentVersion);
        try {
            Request request = new Request.Builder().url(VERSION_URL).build();
            try (Response response = HttpClient.getInstance().newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                JsonObject json = JsonParser.parseString(response.body().string()).getAsJsonObject();
                String remoteVersion = json.get("version").getAsString();
                LOG.info("Versão remota disponível: {}", remoteVersion);

                if (isNewerVersion(remoteVersion, currentVersion)) {
                    return json.get("downloadUrl").getAsString();
                }
            }
        } catch (Exception e) {
            LOG.warn("Falha ao checar atualizações", e);
        }
        return null;
    }

    /**
     * {@code remote} é estritamente mais novo que {@code current}?
     * Compara segmento a segmento; entradas não numéricas devolvem
     * {@code false} (na dúvida, não atualiza).
     */
    public static boolean isNewerVersion(String remote, String current) {
        int[] r = parseVersion(remote);
        int[] c = parseVersion(current);
        if (r == null || c == null) return false;

        int len = Math.max(r.length, c.length);
        for (int i = 0; i < len; i++) {
            int a = i < r.length ? r[i] : 0;
            int b = i < c.length ? c[i] : 0;
            if (a != b) return a > b;
        }
        return false;
    }

    private static int[] parseVersion(String version) {
        if (version == null || version.isBlank()) return null;
        String cleaned = version.trim().startsWith("v") ? version.trim().substring(1) : version.trim();
        String[] parts = cleaned.split("\\.");
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                numbers[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return numbers;
    }

    /** O arquivo baixado é mesmo um JAR (e não uma página de erro)? */
    public static boolean isUsableJar(File file) {
        if (file == null || !file.isFile() || file.length() == 0) return false;
        try (ZipFile zip = new ZipFile(file)) {
            return zip.size() > 0;
        } catch (IOException e) {
            LOG.warn("Arquivo baixado não é um JAR válido: {}", file.getName());
            return false;
        }
    }

    /**
     * Baixa a nova versão e agenda a troca. Só encerra o launcher se o
     * download for válido e o script de troca subir.
     *
     * @return {@code false} se a atualização foi abortada (nesse caso o
     *         launcher continua rodando na versão atual)
     */
    public boolean downloadAndUpdate(String downloadUrl) {
        LOG.info("Baixando atualização: {}", downloadUrl);
        File newJar = null;
        try {
            File currentJar = locateCurrentJar();
            newJar = new File(currentJar.getParentFile(), currentJar.getName() + ".new");

            Request request = new Request.Builder().url(downloadUrl).build();
            try (Response response = HttpClient.getInstance().newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    LOG.warn("Download da atualização falhou: HTTP {}", response.code());
                    return false;
                }
                Files.copy(response.body().byteStream(), newJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            if (!isUsableJar(newJar)) {
                LOG.warn("Atualização abortada: download inválido ({} bytes)", newJar.length());
                newJar.delete();
                return false;
            }

            if (System.getProperty("os.name").toLowerCase().contains("win")) {
                createWindowsSwapper(currentJar, newJar);
            } else {
                createUnixSwapper(currentJar, newJar);
            }

            LOG.info("Atualização pronta; reiniciando launcher");
            System.exit(0);
            return true;
        } catch (IOException e) {
            ErrorReporter.report(e, "UpdateService: download");
            if (newJar != null) newJar.delete();
            return false;
        }
    }

    private File locateCurrentJar() {
        try {
            return new File(UpdateService.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
        } catch (Exception e) {
            // Fallback quando rodando pela IDE
            LOG.warn("Não foi possível detectar o caminho do JAR atual, usando fallback");
            return new File("minecraft-launcher.jar");
        }
    }

    private void createUnixSwapper(File currentJar, File newJar) throws IOException {
        String script = "#!/bin/bash\n" +
                        "sleep 2\n" +
                        "mv \"" + newJar.getAbsolutePath() + "\" \"" + currentJar.getAbsolutePath() + "\"\n" +
                        "java " + JAVA_ARGS + " -jar \"" + currentJar.getAbsolutePath() + "\" > update_log.txt 2>&1 &";

        File scriptFile = new File(currentJar.getParentFile(), "update_swap.sh");
        Files.writeString(scriptFile.toPath(), script);

        // chmod síncrono: antes era um ProcessBuilder("chmod") sem waitFor,
        // então o script podia ser executado antes de virar executável.
        try {
            Files.setPosixFilePermissions(scriptFile.toPath(), Set.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException e) {
            LOG.debug("Sistema de arquivos sem POSIX; seguindo via bash explícito");
        }

        // Chamar via bash não depende do bit de execução.
        new ProcessBuilder("bash", scriptFile.getAbsolutePath())
                .directory(currentJar.getParentFile())
                .start();
    }

    private void createWindowsSwapper(File currentJar, File newJar) throws IOException {
        String script = "@echo off\n" +
                        "timeout /t 2 /nobreak > nul\n" +
                        "move /y \"" + newJar.getAbsolutePath() + "\" \"" + currentJar.getAbsolutePath() + "\"\n" +
                        "start javaw " + JAVA_ARGS + " -jar \"" + currentJar.getAbsolutePath() + "\"";

        File scriptFile = new File(currentJar.getParentFile(), "update_swap.bat");
        Files.writeString(scriptFile.toPath(), script);
        new ProcessBuilder("cmd", "/c", "start", "\"MineLauncher Update\"", scriptFile.getAbsolutePath())
                .directory(currentJar.getParentFile())
                .start();
    }
}
