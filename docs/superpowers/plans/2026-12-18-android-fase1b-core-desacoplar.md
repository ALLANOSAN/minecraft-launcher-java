# Fase 1b — Desacoplar e levar ao `core` versões, mods e login — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development ou superpowers:executing-plans. Passos com checkbox (`- [ ]`).

**Objetivo:** levar para o `core` `VersionManager`, `GameLauncher`, `LibraryVerifier`, `NativesExtractor`, `ModManager` e `MicrosoftAuth`, sem que eles leiam o `SettingsManager`, chamem o `ErrorReporter` ou usem `java.net.http`.

**Arquitetura:** uma interface nova `com.minelauncher.core.CoreConfig` entrega ao core o número de threads, as URLs do Modrinth e do proxy CurseForge e um destino para erros. O PC implementa com `DesktopCoreConfig`, que lê o `SettingsManager` **a cada chamada**. Assim, mudar a configuração com o launcher aberto continua valendo na próxima operação, como hoje. O `MicrosoftAuth` passa a usar o OkHttp compartilhado (`com.minelauncher.launcher.HttpClient`).

**Tecnologias:** Maven, Java 17 (core) / 21 (desktop), OkHttp 4.12.0, JUnit 5, `com.sun.net.httpserver` (só em teste, vem no JDK).

**Spec:** `docs/superpowers/specs/2026-12-17-android-fase1-core-design.md` (linha **1b** da tabela de PRs)

## Restrições globais

- Tudo em português do Brasil (comentários, commits). Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- `core`: `--release 17`; dependências só OkHttp, Gson, slf4j-api (+ JUnit/Mockito em teste). Nada de dependência nova.
- Proibido no `core`: `javafx.*`, `java.awt.*`, `javax.swing.*`, `javax.imageio.*`, `java.net.http.*`, `com.minelauncher.ui.*`, `com.minelauncher.settings.*` (o `ImportsProibidosTest` confere).
- Pacotes Java das classes movidas não mudam (só o módulo). Mover com `git mv`.
- Sem mudança de comportamento no launcher de PC.
- Linha de base: 158 testes em `android` (fd6c7a1). Este plano soma 5 → **163**.
- Contar testes (sempre depois de `clean`, senão sobram relatórios de testes movidos): `cat core/target/surefire-reports/TEST-*.xml desktop/target/surefire-reports/TEST-*.xml | grep -o '<testsuite [^>]*' | grep -o ' tests="[0-9]*"' | awk -F'"' '{s+=$2} END {print s}'`

---

### Tarefa 1: `CoreConfig` e o grupo de versões no core

**Arquivos:**
- Criar: `core/src/main/java/com/minelauncher/core/CoreConfig.java`, `core/src/main/java/com/minelauncher/core/ConfigPadrao.java`, `core/src/test/java/com/minelauncher/core/CoreConfigTest.java`, `desktop/src/main/java/com/minelauncher/settings/DesktopCoreConfig.java`
- Mover (`desktop/src/main/java/...` → `core/src/main/java/...`): `launcher/{VersionManager,GameLauncher,LibraryVerifier,NativesExtractor}.java`
- Mover (`desktop/src/test/java/...` → `core/src/test/java/...`): `launcher/{VersionManagerTest,LegacyAssetsTest,GameLauncherTest,LoaderSupportTest}.java`
- Modificar: `VersionManager.java` (construtor e as duas leituras de threads, linhas ~291 e ~349), `desktop/.../di/LauncherModule.java`, `desktop/.../settings/SettingsManager.java` (linhas 75, 76, 103, 104: usar as constantes)

**Interfaces:**
- Produz:
  - `interface CoreConfig { int downloadThreads(); String modrinthApiUrl(); String curseForgeProxyUrl(); void reportarErro(Throwable erro, String contexto); default int threadsDeDownload(); static CoreConfig padrao(); }` com as constantes `MODRINTH_API_PADRAO`, `CURSEFORGE_PROXY_PADRAO`, `THREADS_PADRAO`.
  - `new VersionManager(File baseDir, CoreConfig config)`; `new VersionManager(File)` continua existindo e usa `CoreConfig.padrao()`.
  - `new DesktopCoreConfig()` (pacote `com.minelauncher.settings`, no desktop).

- [ ] **Passo 1: Teste que falha.** Criar `core/src/test/java/com/minelauncher/core/CoreConfigTest.java`:

```java
package com.minelauncher.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoreConfigTest {

    private static CoreConfig comThreads(int n) {
        return new CoreConfig() {
            @Override public int downloadThreads() { return n; }
            @Override public String modrinthApiUrl() { return ""; }
            @Override public String curseForgeProxyUrl() { return ""; }
            @Override public void reportarErro(Throwable erro, String contexto) { }
        };
    }

    @Test
    void threadsForaDeUmA32UsamOPadrao() {
        assertEquals(8, comThreads(0).threadsDeDownload());
        assertEquals(8, comThreads(-3).threadsDeDownload());
        assertEquals(8, comThreads(33).threadsDeDownload());
        assertEquals(1, comThreads(1).threadsDeDownload());
        assertEquals(32, comThreads(32).threadsDeDownload());
    }

    @Test
    void padraoUsaOsServidoresOficiais() {
        CoreConfig c = CoreConfig.padrao();
        assertEquals(8, c.downloadThreads());
        assertEquals("https://api.modrinth.com/v2", c.modrinthApiUrl());
        assertEquals("https://minecraft-launcher-java.vercel.app/api/cf", c.curseForgeProxyUrl());
    }
}
```

- [ ] **Passo 2: Ver falhar.** `mvn -B -q -pl core test -Dtest=CoreConfigTest` → erro de compilação, `CoreConfig` não existe.

- [ ] **Passo 3: Implementar.** `core/src/main/java/com/minelauncher/core/CoreConfig.java`:

```java
package com.minelauncher.core;

/**
 * O que a lógica do core precisa saber do aplicativo que a usa.
 * No PC vem do SettingsManager; no Android, das preferências do app.
 * Os métodos são chamados a cada uso, então uma configuração alterada
 * com o launcher aberto vale já na próxima operação.
 */
public interface CoreConfig {

    String MODRINTH_API_PADRAO = "https://api.modrinth.com/v2";
    String CURSEFORGE_PROXY_PADRAO = "https://minecraft-launcher-java.vercel.app/api/cf";
    int THREADS_PADRAO = 8;

    int downloadThreads();

    String modrinthApiUrl();

    String curseForgeProxyUrl();

    /** Recebe erros que não interrompem a operação (ex.: um mod que falhou num modpack). */
    void reportarErro(Throwable erro, String contexto);

    /** Threads de download entre 1 e 32; fora disso, o padrão. */
    default int threadsDeDownload() {
        int n = downloadThreads();
        return (n <= 0 || n > 32) ? THREADS_PADRAO : n;
    }

    /** Servidores oficiais, 8 threads e erros só no log. */
    static CoreConfig padrao() {
        return ConfigPadrao.INSTANCIA;
    }
}
```

`core/src/main/java/com/minelauncher/core/ConfigPadrao.java`:

```java
package com.minelauncher.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Configuração usada quando o aplicativo não passa a sua. */
final class ConfigPadrao implements CoreConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigPadrao.class);
    static final ConfigPadrao INSTANCIA = new ConfigPadrao();

    private ConfigPadrao() {}

    @Override public int downloadThreads() { return THREADS_PADRAO; }
    @Override public String modrinthApiUrl() { return MODRINTH_API_PADRAO; }
    @Override public String curseForgeProxyUrl() { return CURSEFORGE_PROXY_PADRAO; }

    @Override
    public void reportarErro(Throwable erro, String contexto) {
        LOG.error("Contexto: {} | Erro: {}", contexto, erro.getMessage(), erro);
    }
}
```

- [ ] **Passo 4: Ver passar.** `mvn -B -q -pl core test -Dtest=CoreConfigTest` → 2 testes, 0 falhas.

- [ ] **Passo 5: Mover o grupo de versões.** `git mv` das 4 classes e dos 4 testes listados em **Arquivos**.

- [ ] **Passo 6: Ajustar `VersionManager`.** Novo campo e construtores (o corpo antigo vai para o de dois argumentos):

```java
    private final CoreConfig config;

    public VersionManager(File baseDir) {
        this(baseDir, CoreConfig.padrao());
    }

    public VersionManager(File baseDir, CoreConfig config) {
        this.baseDir = baseDir;
        this.downloader = new DownloadManager();
        this.config = config;
    }
```

Acrescentar `import com.minelauncher.core.CoreConfig;`. Nas duas ocorrências (em `downloadAssets` e no download de bibliotecas), trocar as 4 linhas

```java
        int threadCount = com.minelauncher.settings.SettingsManager.getInstance().getDownloadThreads();
        if (threadCount <= 0 || threadCount > 32) {
            threadCount = 8;
        }
```

por

```java
        int threadCount = config.threadsDeDownload();
```

Conferir: `grep -n "SettingsManager" core/src/main/java/com/minelauncher/launcher/VersionManager.java` → nada.

- [ ] **Passo 7: Desktop.** Criar `desktop/src/main/java/com/minelauncher/settings/DesktopCoreConfig.java`:

```java
package com.minelauncher.settings;

import com.minelauncher.core.CoreConfig;
import com.minelauncher.ui.services.ErrorReporter;

/** Configuração do core no PC: lê o SettingsManager a cada chamada. */
public final class DesktopCoreConfig implements CoreConfig {

    @Override public int downloadThreads() { return SettingsManager.getInstance().getDownloadThreads(); }
    @Override public String modrinthApiUrl() { return SettingsManager.getInstance().getModrinthApiUrl(); }
    @Override public String curseForgeProxyUrl() { return SettingsManager.getInstance().getCurseForgeProxyUrl(); }

    @Override
    public void reportarErro(Throwable erro, String contexto) {
        ErrorReporter.report(erro, contexto);
    }
}
```

Em `LauncherModule.configure()`, trocar a linha do `VersionManager` por:

```java
        CoreConfig coreConfig = new DesktopCoreConfig();
        bind(CoreConfig.class).toInstance(coreConfig);
        bind(VersionManager.class).toInstance(new VersionManager(SettingsManager.getInstance().getBaseDir(), coreConfig));
```

(imports `com.minelauncher.core.CoreConfig` e `com.minelauncher.settings.DesktopCoreConfig`). No `SettingsManager`, trocar os literais `"https://api.modrinth.com/v2"` e `"https://minecraft-launcher-java.vercel.app/api/cf"` (linhas 75, 76, 103 e 104) por `CoreConfig.MODRINTH_API_PADRAO` e `CoreConfig.CURSEFORGE_PROXY_PADRAO`.

- [ ] **Passo 8: Verificar.** `mvn -B -q clean verify` na raiz passa; total de testes = **160**. `grep -rn "new VersionManager(" desktop/src/main` → só o do `LauncherModule`, com `coreConfig`.

- [ ] **Passo 9: Commit.** `git add -A && git commit -m "refactor(core): VersionManager e GameLauncher no core com CoreConfig"` (+ trailer).

---

### Tarefa 2: `ModManager` no core

**Arquivos:**
- Mover: `desktop/src/main/java/com/minelauncher/mods/ModManager.java` → `core/src/main/java/com/minelauncher/mods/ModManager.java`
- Criar: `core/src/test/java/com/minelauncher/mods/ModManagerConfigTest.java`
- Modificar: `ModManager.java` (linhas 23–31, construtor ~44, threads ~536, erro ~602), `LauncherModule.java`

**Interfaces:**
- Consome: `CoreConfig` da Tarefa 1; a variável `coreConfig` do `LauncherModule`.
- Produz: `new ModManager(File baseDir, CoreConfig config)`; `new ModManager(File)` usa `CoreConfig.padrao()`.

- [ ] **Passo 1: Teste que falha.** O teste sobe um servidor HTTP local e aponta o Modrinth para ele, provando que a URL vem do `CoreConfig`:

```java
package com.minelauncher.mods;

import com.minelauncher.core.CoreConfig;
import com.minelauncher.models.ModInfo;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModManagerConfigTest {

    @TempDir
    File tempDir;

    @Test
    void buscaNoModrinthUsaAUrlDoCoreConfig() throws Exception {
        String hits = "{\"hits\":[{\"project_id\":\"abc\",\"title\":\"Sodium\","
                + "\"description\":\"desempenho\",\"icon_url\":\"http://x/i.png\"}]}";
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/v2/search", troca -> {
            byte[] corpo = hits.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            try (OutputStream os = troca.getResponseBody()) { os.write(corpo); }
        });
        servidor.start();
        try {
            String base = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/v2";
            CoreConfig config = new CoreConfig() {
                @Override public int downloadThreads() { return 2; }
                @Override public String modrinthApiUrl() { return base; }
                @Override public String curseForgeProxyUrl() { return "http://127.0.0.1:1"; }
                @Override public void reportarErro(Throwable erro, String contexto) { }
            };

            List<ModInfo> mods = new ModManager(tempDir, config).searchModrinth("sodium", null, 5, null);

            assertEquals(1, mods.size());
            assertEquals("Sodium", mods.get(0).getName());
        } finally {
            servidor.stop(0);
        }
    }
}
```

- [ ] **Passo 2: Ver falhar.** `mvn -B -q -pl core test -Dtest=ModManagerConfigTest` → erro de compilação (`ModManager` não está no core).

- [ ] **Passo 3: Mover e ajustar.** `git mv` do `ModManager`. Depois:

```java
    private String getModrinthApiUrl() {
        return config.modrinthApiUrl();
    }
    // O launcher fala com CurseForge através deste proxy. A chave real fica
    // server-side na Vercel (env var CURSEFORGE_API_KEY) e NUNCA é embarcada
    // no JAR.
    private String getCurseForgeProxyUrl() {
        return config.curseForgeProxyUrl();
    }
```

```java
    private final DownloadManager downloader;
    private final OkHttpClient client;
    private final CoreConfig config;

    public ModManager(File baseDir) {
        this(baseDir, CoreConfig.padrao());
    }

    public ModManager(File baseDir, CoreConfig config) {
        this.downloader = new DownloadManager();
        this.client = com.minelauncher.launcher.HttpClient.getInstance();
        this.config = config;
    }
```

Em `downloadCurseForgeModsFromManifest`, as 4 linhas de `threadCount` viram `int threadCount = config.threadsDeDownload();` (manter o comentário FIX H-8 acima). No `catch` do download de cada mod:

```java
                    config.reportarErro(e, "ModManager: downloadCurseForgeMods");
```

Import `com.minelauncher.core.CoreConfig`. Conferir: `grep -n "SettingsManager\|ErrorReporter" core/src/main/java/com/minelauncher/mods/ModManager.java` → nada.

- [ ] **Passo 4: Desktop.** No `LauncherModule`, a linha do `ModManager` vira:

```java
        bind(ModManager.class).toInstance(new ModManager(SettingsManager.getInstance().getBaseDir(), coreConfig));
```

- [ ] **Passo 5: Verificar.** `mvn -B -q clean verify` passa; total = **161**.

- [ ] **Passo 6: Commit.** `git add -A && git commit -m "refactor(core): ModManager no core com CoreConfig"` (+ trailer).

---

### Tarefa 3: `MicrosoftAuth` com OkHttp, no core

**Arquivos:**
- Mover: `desktop/src/main/java/com/minelauncher/auth/MicrosoftAuth.java` → `core/src/main/java/com/minelauncher/auth/MicrosoftAuth.java`
- Criar: `core/src/test/java/com/minelauncher/auth/MicrosoftAuthTest.java`
- Modificar: `MicrosoftAuth.java` (imports, construtor, as 7 chamadas `httpClient.send`), `docs/superpowers/specs/2026-12-17-android-fase1-core-design.md` (linha 1b)

**Interfaces:**
- Consome: `com.minelauncher.launcher.HttpClient.getInstance()` (core, já existe).
- Produz: `public MicrosoftAuth()` (igual a hoje, usado pelo `AuthService`) e `MicrosoftAuth(OkHttpClient client)` de pacote, para teste. Métodos públicos e exceções não mudam.

- [ ] **Passo 1: Teste que falha.** Um interceptor responde no lugar da Microsoft e guarda o pedido:

```java
package com.minelauncher.auth;

import com.minelauncher.models.GameProfile;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MicrosoftAuthTest {

    private final List<Request> pedidos = new ArrayList<>();

    private OkHttpClient respondendo(int codigo, String json) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            pedidos.add(chain.request());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigo)
                    .message("teste")
                    .body(ResponseBody.create(json, MediaType.get("application/json")))
                    .build();
        }).build();
    }

    private static GameProfile perfilComRefresh() {
        GameProfile p = new GameProfile();
        p.setName("Steve");
        p.setRefreshToken("r1");
        return p;
    }

    private static String corpoDe(Request r) throws IOException {
        Buffer b = new Buffer();
        r.body().writeTo(b);
        return b.readUtf8();
    }

    @Test
    void refreshAtualizaOsTokensDoPerfil() throws Exception {
        MicrosoftAuth auth = new MicrosoftAuth(respondendo(200,
                "{\"access_token\":\"a2\",\"refresh_token\":\"r2\",\"expires_in\":3600}"));

        GameProfile p = auth.refreshTokens(perfilComRefresh());

        assertEquals("a2", p.getAccessToken());
        assertEquals("r2", p.getRefreshToken());
        Request pedido = pedidos.get(0);
        assertEquals("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", pedido.url().toString());
        assertEquals("POST", pedido.method());
        assertTrue(pedido.body().contentType().toString().startsWith("application/x-www-form-urlencoded"));
        assertTrue(corpoDe(pedido).contains("grant_type=refresh_token"));
        assertTrue(corpoDe(pedido).contains("refresh_token=r1"));
    }

    @Test
    void refreshRecusadoMostraOErroDaMicrosoft() {
        MicrosoftAuth auth = new MicrosoftAuth(respondendo(400,
                "{\"error\":\"invalid_grant\",\"error_description\":\"token revogado\"}"));

        IOException e = assertThrows(IOException.class, () -> auth.refreshTokens(perfilComRefresh()));

        assertTrue(e.getMessage().contains("HTTP 400"));
        assertTrue(e.getMessage().contains("invalid_grant"));
    }
}
```

- [ ] **Passo 2: Ver falhar.** `mvn -B -q -pl core test -Dtest=MicrosoftAuthTest` → erro de compilação (`MicrosoftAuth` não está no core).

- [ ] **Passo 3: Mover e trocar o cliente HTTP.** `git mv` do `MicrosoftAuth`. Imports: tirar `java.net.URI`, `java.net.http.*`; pôr `okhttp3.MediaType`, `okhttp3.OkHttpClient`, `okhttp3.Request`, `okhttp3.RequestBody`, `okhttp3.Response`, `okhttp3.ResponseBody`. Campo, construtores e auxiliares:

```java
    private static final MediaType FORM = MediaType.get("application/x-www-form-urlencoded");
    private static final MediaType JSON = MediaType.get("application/json");

    private final OkHttpClient httpClient;

    public MicrosoftAuth() {
        this(com.minelauncher.launcher.HttpClient.getInstance());
    }

    MicrosoftAuth(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** Status e corpo já lidos; a conexão é fechada antes de devolver. */
    private record Resposta(int status, String corpo) {}

    private Resposta enviar(Request request) throws IOException {
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            return new Resposta(response.code(), body == null ? "" : body.string());
        }
    }

    private static Request postForm(String url, String corpo) {
        return new Request.Builder().url(url).post(RequestBody.create(corpo, FORM)).build();
    }

    private static Request postJson(String url, String corpo) {
        return new Request.Builder().url(url)
                .header("Accept", "application/json")
                .post(RequestBody.create(corpo, JSON))
                .build();
    }
```

O `HttpClient` compartilhado já segue redirecionamentos, como o `Redirect.ALWAYS` de antes.

Nas 7 chamadas, trocar o bloco `HttpRequest request = ...build(); HttpResponse<String> response = httpClient.send(...);` por uma linha. Depois, no mesmo método, `response.statusCode()` vira `response.status()` e `response.body()` vira `response.corpo()`:

| Método | Linha nova |
|---|---|
| `refreshTokens` | `Resposta response = enviar(postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", body));` |
| `requestDeviceCode` | `Resposta response = enviar(postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode", body));` |
| `pollForMicrosoftToken` (dentro do `while`) | `Resposta response = enviar(postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", body));` |
| `authenticateXBL` | `Resposta response = enviar(postJson("https://user.auth.xboxlive.com/user/authenticate", body.toString()));` |
| `authenticateXSTS` | `Resposta response = enviar(postJson("https://xsts.auth.xboxlive.com/xsts/authorize", body.toString()));` |
| `getMinecraftToken` | `Resposta response = enviar(postJson("https://api.minecraftservices.com/authentication/login_with_xbox", body.toString()));` |
| `getMinecraftProfile` | `Resposta response = enviar(new Request.Builder().url("https://api.minecraftservices.com/minecraft/profile").header("Authorization", "Bearer " + mcAccessToken).get().build());` |

Depois, `grep -n "httpClient.send" core/src/main/java/com/minelauncher/auth/MicrosoftAuth.java` → nada. As assinaturas mantêm `throws IOException, InterruptedException`, porque o `pollForMicrosoftToken` usa `Thread.sleep` e os chamadores já tratam as duas.

Diferenças aceitas, a registrar no PR:
- O `Content-Type` passa a sair com `; charset=utf-8`, que o OkHttp acrescenta.
- O `User-Agent` passa a ser `MineLauncher/<versão>`, vindo do interceptor do `HttpClient`.
- Agora há timeout de 30 s para conectar e 60 s para ler; antes não havia nenhum.

- [ ] **Passo 4: Ver passar.** `mvn -B -q -pl core test -Dtest=MicrosoftAuthTest` → 2 testes, 0 falhas. `grep -rn "java.net.http" core/src/main` → nada.

- [ ] **Passo 5: Atualizar o design.** Na tabela de PRs do spec, a linha **1b** passa a citar também `GameLauncher`, `LibraryVerifier` e `NativesExtractor` e a interface `CoreConfig`.

- [ ] **Passo 6: Verificação final.**
  - `mvn -B -q clean verify` na raiz → passa, total = **163**.
  - `unzip -l desktop/target/minecraft-launcher.jar | grep -c 'com/minelauncher/\(auth/MicrosoftAuth\|mods/ModManager\|launcher/VersionManager\|core/CoreConfig\)\.class'` → 4.
  - `grep -rln "SettingsManager\|ErrorReporter\|java\.net\.http" core/src/main` → nada.
  - **Manual (pedir ao usuário):** abrir o launcher de PC (`./launcher.sh`), fazer login Microsoft ou entrar com uma conta Microsoft já salva (passa pelo refresh), buscar um mod no Modrinth e abrir uma versão. Registrar o resultado no PR.

- [ ] **Passo 7: Commit.** `git add -A && git commit -m "refactor(core): MicrosoftAuth com OkHttp no core"` (+ trailer).
