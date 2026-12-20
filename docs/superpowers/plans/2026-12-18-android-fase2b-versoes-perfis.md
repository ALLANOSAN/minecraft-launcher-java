# Fase 2b — Início, Versões, Configurações e perfis — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development ou superpowers:executing-plans. Passos com checkbox (`- [ ]`).

**Objetivo:** o app deixa de ter a 1.21.1 fixa. O usuário instala versões vanilla pela tela Versões, cria perfis vazios (nome + versão), escolhe o perfil ativo na barra de jogar, ajusta a memória em Configurações e joga o perfil escolhido. Tudo isso pelo `core`, com o mesmo arquivo de perfis do PC.

**Arquitetura:** `Nucleo` (singleton do app) guarda `ProfileManager` e `VersionManager` do `core`, com `baseDir` = `Tools.DIR_GAME_NEW` (a `.minecraft` do motor) e um `CoreConfig` do Android. A lógica pura (nome de perfil, limites de memória, filtro de versões, caminho para o motor) fica em classes sem Android, testadas com JUnit 4. O `LancadorDoJogo` passa a receber um `LaunchProfile` e traduz para o perfil do motor. Um patch (0007) faz o `-Xms` vir de uma preferência, em vez de igual ao `-Xmx`.

**Tecnologias:** as da 2a; RecyclerView (já no Amethyst) para a lista de versões.

**Spec:** `docs/superpowers/specs/2026-12-18-android-fase2-app-design.md` (linha 2b) e pesquisa `docs/research/2026-12-18-desempenho-minecraft-android.md` (seção "Fase 2").

## Restrições globais

- Português do Brasil em comentários, commits e textos de tela; textos iguais aos do PC quando existirem (`main.fxml`). Commits com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Nosso código: `android/app/src/main/java/com/minelauncher/android/**`, sintaxe Java 8 (sem `var`, `record`, switch novo), recursos com prefixo `ml_`, `import net.kdt.pojavlaunch.R;`.
- Lógica pura em classes sem `android.*`, testadas em `android/app/src/test/java` (JUnit 4). Comando: `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :app_pojavlauncher:testDebugUnitTest --tests 'com.minelauncher.android.*')`.
- Rede e disco sempre fora da thread de UI. Resultado de volta com `runOnUiThread` / `requireActivity().runOnUiThread`.
- Só vanilla: o Forge e os outros loaders ficam na fase 4. Perfis criados com `modLoader = "vanilla"`.
- Pacote no celular: `com.minelauncher.android.poc`, `adb -s SOJFJJZXQ859DAP7 install -r`.
- Mudanças no vendor viram patch com `android/scripts/novo-patch.sh <nome>`.
- `mvn -B -q clean verify` continua com 168 testes (o `core` não muda nesta fase).
- Teste manual é do usuário; bugs fora do escopo viram pendência na issue #2.

---

### Tarefa 1: lógica pura (nome de perfil, memória, versões, caminho)

**Arquivos (em `android/app/src/`):**
- `main/java/com/minelauncher/android/perfis/NomeDePerfil.java`
- `main/java/com/minelauncher/android/perfis/Memoria.java`
- `main/java/com/minelauncher/android/versoes/FiltroDeVersoes.java`
- `main/java/com/minelauncher/android/motor/CaminhoDoMotor.java`
- `test/java/com/minelauncher/android/perfis/NomeDePerfilTest.java`, `MemoriaTest.java`
- `test/java/com/minelauncher/android/versoes/FiltroDeVersoesTest.java`
- `test/java/com/minelauncher/android/motor/CaminhoDoMotorTest.java`

**Interfaces:**
- `NomeDePerfil.validar(String nome, Collection<String> existentes) : String` — `null` se ok, senão a mensagem de erro.
- `Memoria.limiteMaximoMb(long totalMb) : int`; `Memoria.ajustar(int min, int max, int limite) : int[]` (`{min, max}` corrigidos); constantes `MIN_PADRAO = 512`, `PASSO = 256`.
- `FiltroDeVersoes.filtrar(List<VersionInfo> todas, boolean snapshots) : List<VersionInfo>` — mantém a ordem do manifest (mais nova primeiro); só `release`, e `snapshot` se pedido.
- `CaminhoDoMotor.relativo(File home, File pastaDoJogo) : String` — caminho relativo a `DIR_GAME_HOME`, que é como o motor lê `MinecraftProfile.gameDir`.

- [ ] **Passo 1: Testes.**

```java
// NomeDePerfilTest
package com.minelauncher.android.perfis;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class NomeDePerfilTest {
    @Test public void aceitaNomeNovo() {
        assertNull(NomeDePerfil.validar("Meu Fabric 1.21.1", Arrays.asList("1.21.1")));
    }
    @Test public void recusaVazio() {
        assertEquals("Dê um nome ao perfil.", NomeDePerfil.validar("   ", Arrays.<String>asList()));
    }
    @Test public void recusaRepetidoSemDiferenciarMaiusculas() {
        assertEquals("Já existe um perfil com esse nome.", NomeDePerfil.validar("Survival", Arrays.asList("survival")));
    }
    @Test public void recusaCaracteresQueNaoViramPasta() {
        assertEquals("O nome não pode ter / \\ : * ? \" < > |", NomeDePerfil.validar("a/b", Arrays.<String>asList()));
    }
}
```

```java
// MemoriaTest
package com.minelauncher.android.perfis;

import org.junit.Test;
import static org.junit.Assert.*;

public class MemoriaTest {
    @Test public void limiteEMetadeDaRamArredondadaNoPasso() {
        assertEquals(5888, Memoria.limiteMaximoMb(11_800)); // POCO X7 Pro (~12 GB)
        assertEquals(1024, Memoria.limiteMaximoMb(1_500));  // nunca abaixo de 1 GB
    }
    @Test public void ajustarMantemMinimoAbaixoDoMaximoEDentroDoLimite() {
        assertArrayEquals(new int[]{512, 2048}, Memoria.ajustar(512, 2048, 5888));
        assertArrayEquals(new int[]{512, 5888}, Memoria.ajustar(512, 9000, 5888));
        assertArrayEquals(new int[]{2048, 2048}, Memoria.ajustar(4096, 2048, 5888));
        assertArrayEquals(new int[]{256, 1024}, Memoria.ajustar(100, 300, 5888));
    }
}
```

```java
// FiltroDeVersoesTest — VersionInfo do core tem só getters; o teste monta pelo Gson
package com.minelauncher.android.versoes;

import com.google.gson.Gson;
import com.minelauncher.models.VersionInfo;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class FiltroDeVersoesTest {
    private static VersionInfo v(String id, String tipo) {
        return new Gson().fromJson("{\"id\":\"" + id + "\",\"type\":\"" + tipo + "\"}", VersionInfo.class);
    }
    private final List<VersionInfo> todas = Arrays.asList(
            v("25w51a", "snapshot"), v("1.21.11", "release"), v("1.21.1", "release"), v("b1.7.3", "old_beta"));

    @Test public void soReleasesPorPadrao() {
        List<VersionInfo> r = FiltroDeVersoes.filtrar(todas, false);
        assertEquals(2, r.size());
        assertEquals("1.21.11", r.get(0).getId());
    }
    @Test public void snapshotsQuandoPedido() {
        List<VersionInfo> r = FiltroDeVersoes.filtrar(todas, true);
        assertEquals(3, r.size());
        assertEquals("25w51a", r.get(0).getId());
    }
}
```

```java
// CaminhoDoMotorTest
package com.minelauncher.android.motor;

import org.junit.Test;
import java.io.File;
import static org.junit.Assert.*;

public class CaminhoDoMotorTest {
    @Test public void relativoAPastaDoMotor() {
        File home = new File("/sdcard/Android/data/pkg/files");
        assertEquals(".minecraft/profiles/Survival",
                CaminhoDoMotor.relativo(home, new File(home, ".minecraft/profiles/Survival")));
        assertEquals(".minecraft", CaminhoDoMotor.relativo(home, new File(home, ".minecraft")));
    }
}
```

- [ ] **Passo 2: Ver falhar** (não compilam: classes não existem).

- [ ] **Passo 3: Implementar.**

```java
package com.minelauncher.android.perfis;

import java.util.Collection;
import java.util.Locale;

/** Regras do nome de perfil: vira o nome da pasta profiles/<nome>, como no PC. */
public final class NomeDePerfil {
    private static final String PROIBIDOS = "/\\:*?\"<>|";

    private NomeDePerfil() {}

    public static String validar(String nome, Collection<String> existentes) {
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty()) return "Dê um nome ao perfil.";
        for (char c : n.toCharArray()) {
            if (PROIBIDOS.indexOf(c) >= 0) return "O nome não pode ter / \\ : * ? \" < > |";
        }
        String chave = n.toLowerCase(Locale.ROOT);
        for (String e : existentes) {
            if (e != null && e.trim().toLowerCase(Locale.ROOT).equals(chave)) return "Já existe um perfil com esse nome.";
        }
        return null;
    }
}
```

```java
package com.minelauncher.android.perfis;

/** Limites de memória do Java no celular. */
public final class Memoria {
    public static final int MIN_PADRAO = 512;
    public static final int PASSO = 256;
    private static final int PISO_MINIMO = 256;
    private static final int PISO_MAXIMO = 1024;

    private Memoria() {}

    /** Metade da RAM do aparelho, no passo de 256 MB, nunca abaixo de 1 GB. */
    public static int limiteMaximoMb(long totalMb) {
        int metade = (int) ((totalMb / 2) / PASSO * PASSO);
        return Math.max(PISO_MAXIMO, metade);
    }

    /** Corrige mínimo e máximo: dentro dos pisos e do limite, mínimo nunca acima do máximo. */
    public static int[] ajustar(int min, int max, int limite) {
        int mx = Math.max(PISO_MAXIMO, Math.min(max, limite));
        int mn = Math.max(PISO_MINIMO, Math.min(min, mx));
        return new int[]{mn, mx};
    }
}
```

(Conferir com os testes: `ajustar(4096, 2048, 5888)` → `mx=2048`, `mn=2048` ✓; `ajustar(100, 300, 5888)` → `mx=1024`, `mn=256` ✓.)

```java
package com.minelauncher.android.versoes;

import com.minelauncher.models.VersionInfo;
import java.util.ArrayList;
import java.util.List;

/** Versões que a tela mostra: releases e, se pedido, snapshots (como a opção do PC). */
public final class FiltroDeVersoes {
    private FiltroDeVersoes() {}

    public static List<VersionInfo> filtrar(List<VersionInfo> todas, boolean snapshots) {
        List<VersionInfo> r = new ArrayList<>();
        for (VersionInfo v : todas) {
            if ("release".equals(v.getType()) || (snapshots && "snapshot".equals(v.getType()))) r.add(v);
        }
        return r;
    }
}
```

```java
package com.minelauncher.android.motor;

import java.io.File;

/**
 * O motor lê MinecraftProfile.gameDir relativo a Tools.DIR_GAME_HOME; o core
 * resolve a pasta do perfil relativa à .minecraft. Aqui fica a tradução.
 */
public final class CaminhoDoMotor {
    private CaminhoDoMotor() {}

    public static String relativo(File home, File pastaDoJogo) {
        return home.getAbsoluteFile().toPath().relativize(pastaDoJogo.getAbsoluteFile().toPath()).toString();
    }
}
```

- [ ] **Passo 4: Ver passar** (9 testes novos + `TelaTest`).
- [ ] **Passo 5: Commit** `feat(android): regras de perfil, memória e lista de versões` (+ trailer).

---

### Tarefa 2: `Nucleo`, perfil ativo na barra de jogar e lançamento pelo perfil (+ patch 0007)

**Arquivos:**
- Criar: `android/app/src/main/java/com/minelauncher/android/Nucleo.java`, `.../AndroidCoreConfig.java`
- Modificar: `.../motor/LancadorDoJogo.java`, `.../MainActivity.java`, `res/layout/ml_activity_main.xml`, `res/values/ml_strings.xml`
- Vendor (`0007-memoria-minima.patch`): `utils/JREUtils.java` linhas 374–375; `PocActivity.java` (nova assinatura do lançador)

**Interfaces:**
- `Nucleo.get(Context) : Nucleo` (singleton do processo); `perfis() : ProfileManager`; `versoes() : VersionManager`; `pastaDoJogo() : File` (= `new File(Tools.DIR_GAME_NEW)`); `executar(Runnable)` (um `ExecutorService` de 2 threads para rede e disco).
- `AndroidCoreConfig implements CoreConfig`: `downloadThreads()` = 8; URLs padrão do `CoreConfig`; `reportarErro` → `Log.e("MineLauncher", contexto, erro)`.
- `LancadorDoJogo.lancar(Activity, LaunchProfile perfil, String conta, String renderer, Status)`. Também `static final String PREF_RAM_MINIMA = "ml_ram_minima"` (chave lida pelo motor no processo `:game`).
- `MainActivity.atualizarPerfis()`, chamado também pelas telas da Tarefa 3, recarrega o seletor.

- [ ] **Passo 1: `AndroidCoreConfig` e `Nucleo`.**

```java
package com.minelauncher.android;

import android.util.Log;
import com.minelauncher.core.CoreConfig;

/** Configuração do core no Android: servidores oficiais, 8 threads, erros no logcat. */
final class AndroidCoreConfig implements CoreConfig {
    @Override public int downloadThreads() { return THREADS_PADRAO; }
    @Override public String modrinthApiUrl() { return MODRINTH_API_PADRAO; }
    @Override public String curseForgeProxyUrl() { return CURSEFORGE_PROXY_PADRAO; }
    @Override public void reportarErro(Throwable erro, String contexto) { Log.e("MineLauncher", contexto, erro); }
}
```

```java
package com.minelauncher.android;

import android.content.Context;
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
    private final ExecutorService trabalho = Executors.newFixedThreadPool(2);

    private Nucleo() {
        // O PojavApplication já inicializou as pastas do motor neste processo
        pastaDoJogo = new File(Tools.DIR_GAME_NEW);
        pastaDoJogo.mkdirs();
        perfis = new ProfileManager(pastaDoJogo);
        perfis.load();
        versoes = new VersionManager(pastaDoJogo, new AndroidCoreConfig());
    }

    public static synchronized Nucleo get(Context ignorado) {
        if (instancia == null) instancia = new Nucleo();
        return instancia;
    }

    public File pastaDoJogo() { return pastaDoJogo; }
    public ProfileManager perfis() { return perfis; }
    public VersionManager versoes() { return versoes; }
    public void executar(Runnable tarefa) { trabalho.execute(tarefa); }
}
```

(Conferir se o `ProfileManager` tem `load()` público e se o construtor já carrega; se o construtor já carrega, não chamar `load()` de novo.)

- [ ] **Passo 2: `LancadorDoJogo` pelo perfil.** Assinatura nova: `lancar(Activity activity, LaunchProfile perfil, String conta, String renderer, Status status)`. A `versao` passa a ser `perfil.getGameVersion()`. Antes de `prepararConta`:

```java
        // O jogo roda no processo ":game", que lê a memória das preferências
        // do motor; commit() síncrono para valer já neste lançamento.
        LauncherPreferences.DEFAULT_PREF.edit()
                .putInt("allocation", perfil.getMaxRam())
                .putInt(PREF_RAM_MINIMA, perfil.getMinRam())
                .commit();
        LauncherPreferences.PREF_RAM_ALLOCATION = perfil.getMaxRam();
```

`prepararPerfil(perfil, renderer)` acrescenta:

```java
        File pasta = ProfilePaths.gameDir(new File(Tools.DIR_GAME_NEW), perfil);
        pasta.mkdirs();
        mp.gameDir = CaminhoDoMotor.relativo(new File(Tools.DIR_GAME_HOME), pasta);
        mp.name = "MineLauncher " + perfil.getName();
```

E, depois de lançar, marca o uso: `perfil.setLastUsed(java.time.Instant.now().toString())` e `Nucleo.get(activity).perfis().save()`, como o PC faz. (`java.time` existe no Android 8.)

- [ ] **Passo 3: Vendor — `-Xms` pela preferência.** Em `JREUtils.java`, trocar a linha `userArgs.add("-Xms" + LauncherPreferences.PREF_RAM_ALLOCATION + "M");` por:

```java
        // MineLauncher: -Xms separado do -Xmx (pesquisa de desempenho, JEP 346):
        // o G1 cresce sob demanda e devolve memória ao sistema.
        int ramMinima = Math.min(LauncherPreferences.PREF_RAM_ALLOCATION,
                LauncherPreferences.DEFAULT_PREF.getInt("ml_ram_minima", 512));
        userArgs.add("-Xms" + ramMinima + "M");
```

Na `PocActivity`, a chamada passa a montar um perfil: `LaunchProfile p = new LaunchProfile("PoC " + VERSAO, VERSAO); p.setGameDir("profiles/PoC");` e `LancadorDoJogo.lancar(this, p, CONTA, renderer, this::mostrar)`.

- [ ] **Passo 4: Barra de jogar com seletor.** No layout, o `TextView` `ml_perfil_nome` vira um `Spinner` `@+id/ml_perfil` (fundo `ml_basalt`, texto `ml_quartz`). A `MainActivity`:
  - em `atualizarPerfis()`, lê `Nucleo.perfis().getProfiles()` e preenche o spinner com `ArrayAdapter` dos nomes, selecionando `getActiveProfile()`. Sem perfis: um item "Nenhum perfil" e JOGAR desabilitado;
  - ao escolher um item, chama `perfis().setActiveProfile(nome)`;
  - JOGAR: `LancadorDoJogo.lancar(this, perfis().getActiveProfile(), CONTA, RENDERER_PADRAO, this::avisar)`;
  - apaga as constantes `VERSAO`;
  - `atualizarPerfis()` roda no `onResume` (depois de criar perfil ou voltar do jogo).

- [ ] **Passo 5: Build e checagem.** `assembleDebug`, instalar e abrir pelo ícone. Como ainda não há perfil, o spinner mostra "Nenhum perfil" e o JOGAR fica desabilitado (a Tarefa 3 permite criar). Testes da Tarefa 1 continuam passando.
- [ ] **Passo 6: Patch e commit.** `novo-patch.sh memoria-minima` → `0007-memoria-minima.patch`; commit `feat(android): perfil ativo do core na barra de jogar e -Xms separado` (+ trailer).

---

### Tarefa 3: tela Versões (instalar vanilla) e criar perfil

**Arquivos:**
- Criar: `.../versoes/VersoesFragment.java`, `.../versoes/VersoesAdapter.java`, `.../perfis/NovoPerfilDialog.java`
- Criar: `res/layout/ml_fragment_versoes.xml`, `ml_item_versao.xml`, `ml_dialog_novo_perfil.xml`
- Modificar: `.../MainActivity.java` (`Tela.VERSOES` → `VersoesFragment`), `res/values/ml_strings.xml`

**Interfaces:**
- `VersoesFragment`: título e subtítulo do PC; lista (`RecyclerView`) com uma linha por versão (id em `ml_quartz`; tipo e data em `ml_gravel`, monoespaçado); um botão por linha: "Instalar", ou "Instalada" desabilitado (conferido por `versoes().isVersionComplete(id)`); uma barra de progresso e um texto de status no topo da lista. Snapshots conforme a preferência `ml_snapshots` (Tarefa 5).
- Instalar: `Nucleo.executar(() -> versoes().downloadVersion(id, progresso))`. O progresso atualiza a barra (`(int) (pct * 100)`) e o texto pela `runOnUiThread`. No fim, se não existe perfil com nome = id, cria `new LaunchProfile(id, id)` com `addProfile`, `setActiveProfile(id)` e `((MainActivity) requireActivity()).atualizarPerfis()`, como o PC faz ao instalar. Em erro: texto em `ml_magma` com a mensagem e o botão volta a "Instalar". Uma instalação por vez (os outros botões ficam desabilitados enquanto baixa).
- `NovoPerfilDialog.mostrar(MainActivity)`: `AlertDialog` com um `EditText` (nome) e um `Spinner` das versões instaladas (`versoes().getInstalledVersions()`, só as completas); valida com `NomeDePerfil.validar` (mensagem no `setError` do campo). Ao confirmar: `new LaunchProfile(nome, versao)`, `addProfile` e `setActiveProfile`, depois `atualizarPerfis()`. Sem versão instalada: a mensagem "Instale uma versão em Versões primeiro." e um botão que abre a tela Versões.

- [ ] **Passo 1:** layouts e strings ("Instalar", "Instalada", "Novo perfil", "Nome do perfil", "Versão", "Criar", "Cancelar", "Instale uma versão em Versões primeiro.", "Baixando %1$s…", "Mostrar snapshots na lista de versões").
- [ ] **Passo 2:** `VersoesAdapter` (`RecyclerView.Adapter` com `List<VersionInfo>`, um `Set<String>` de instaladas, o id em instalação e um callback `instalar(String id)`).
- [ ] **Passo 3:** `VersoesFragment`: carrega o manifest em `Nucleo.executar` (`getVersionManifest()` → `FiltroDeVersoes.filtrar`), mostra "Carregando..." (texto do PC) e trata erro de rede com mensagem e botão "Tentar de novo".
- [ ] **Passo 4:** `NovoPerfilDialog`.
- [ ] **Passo 5:** na `MainActivity`, `mostrar(tela)` escolhe o fragment: `VERSOES` → `VersoesFragment`; os outros continuam no `PaginaFragment` até as próximas tarefas.
- [ ] **Passo 6: Checagem pelo adb.** Instalar a 1.20.1 pela tela; conferir `adb shell ls .../files/.minecraft/versions/1.20.1` e o perfil "1.20.1" ativo no spinner. Isso não substitui o teste do usuário.
- [ ] **Passo 7: Commit** `feat(android): tela Versões instala vanilla pelo core e cria perfil` (+ trailer).

---

### Tarefa 4: tela Início

**Arquivos:** `.../inicio/InicioFragment.java`, `res/layout/ml_fragment_inicio.xml`, strings; `MainActivity` (`Tela.INICIO` → `InicioFragment`).

**Conteúdo (como o `homePane` do PC):**
- Rótulo "PERFIL ATIVO" (`ml_gravel`, monoespaçado), nome do perfil em `ml_hero` (28sp), "Bem-vindo de volta." embaixo.
- Ficha de fatos (rótulo monoespaçado em `ml_gravel`, valor em `ml_quartz`): VERSÃO (`getGameVersion`), MEMÓRIA (`min–max MB`), JAVA (`JavaRequirement.forMinecraftVersion(versão)`, ex.: "Java 21"), ÚLTIMA SESSÃO (`getLastUsed`, formatada como dd/MM HH:mm, ou "—").
- "VERSÃO MAIS NOVA": `getVersionManifest().getLatest().getRelease()`, carregada em segundo plano; "—" sem rede.
- Botão "Novo perfil" (`btn-quiet` do PC: texto `ml_sculk`, fundo transparente) que abre o `NovoPerfilDialog`.
- Sem perfil ativo: o nome vira "Nenhum perfil" e aparece o texto "Instale uma versão em Versões ou crie um perfil."

- [ ] **Passo 1:** layout e strings.
- [ ] **Passo 2:** `InicioFragment` (`onResume` relê o perfil ativo do `Nucleo`).
- [ ] **Passo 3:** ligar na `MainActivity`; `atualizarPerfis()` também avisa o fragment visível, se for o Início.
- [ ] **Passo 4: Commit** `feat(android): tela Início com o perfil ativo` (+ trailer).

---

### Tarefa 5: tela Configurações

**Arquivos:** `.../configuracoes/ConfiguracoesFragment.java`, `res/layout/ml_fragment_configuracoes.xml`, strings; `MainActivity` (`Tela.CONFIGURACOES`).

**Conteúdo (como o `settingsPane` do PC):**
- Seção "MEMÓRIA": "Mínimo" e "Máximo" (campos numéricos, sufixo "MB", como os `TextField` do PC). Ao sair do campo ou tocar em "Salvar": `Memoria.ajustar(min, max, Memoria.limiteMaximoMb(totalMb))`, grava no perfil ativo (`setMinRam`/`setMaxRam` e `perfis().save()`) e mostra os valores corrigidos. `totalMb` vem de `ActivityManager.MemoryInfo.totalMem / 1_048_576`. Embaixo, em `ml_gravel`: "Limite deste aparelho: %1$d MB".
- Seção "JAVA": texto "Automático: Java %1$d para o Minecraft %2$s" (via `JavaRequirement`) e "Vazio = o launcher escolhe pela versão do jogo e pelos mods instalados." (texto do PC).
- Seção "PREFERÊNCIAS": `Switch` "Mostrar snapshots na lista de versões", gravado em `LauncherPreferences.DEFAULT_PREF` com a chave `ml_snapshots`, lido pela tela Versões.
- Sem perfil ativo: a seção MEMÓRIA fica desabilitada, com o texto "Crie um perfil para ajustar a memória."

- [ ] **Passo 1:** layout e strings.
- [ ] **Passo 2:** `ConfiguracoesFragment`.
- [ ] **Passo 3:** ligar na `MainActivity`.
- [ ] **Passo 4: Checagem pelo adb.** Mudar o máximo para 3072 e o mínimo para 512, JOGAR, e no log do jogo (`latestlog.txt`) ou no `logcat` conferir `-Xms512M` e `-Xmx3072M` nos argumentos.
- [ ] **Passo 5: Commit** `feat(android): Configurações com memória do perfil e snapshots` (+ trailer).

---

### Tarefa 6: fechamento

- [ ] **Passo 1:** `android/scripts/preparar.sh` (reaplica 0001–0007); `assembleDebug` e `testDebugUnitTest` passam; `mvn -B -q clean verify` → 168.
- [ ] **Passo 2:** README do Android: acrescentar o patch 0007 na lista e trocar o passo 5 ("envie o 1.21.1 do PC"): agora a versão se instala pela tela Versões, e o `enviar-versao.sh` vira opcional.
- [ ] **Passo 3:** instalar no celular e passar ao usuário a lista de teste:
  1. Versões: a lista carrega; com snapshots desligado, só releases.
  2. Instalar uma versão (ex.: 1.20.1) → barra de progresso → "Instalada"; o perfil "1.20.1" aparece ativo na barra de jogar.
  3. Início: mostra o perfil ativo com versão, memória, Java e "versão mais nova".
  4. Novo perfil: nome "Teste mods", versão 1.20.1 → vira o perfil ativo; nome repetido mostra erro.
  5. Configurações: máximo 3072 → salvar → reabrir mostra 3072; ligar snapshots → aparecem em Versões.
  6. JOGAR com "Teste mods" → o jogo abre; a pasta `profiles/Teste mods` é criada; sair volta ao launcher.
  7. Trocar o perfil no seletor e JOGAR de novo.
- [ ] **Passo 4:** commit `docs(android): README da 2b` (+ trailer), PR para `android`, merge depois do OK do usuário, issue #2 (marcar 2b) e memória.
