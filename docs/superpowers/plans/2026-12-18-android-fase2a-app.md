# Fase 2a — Esqueleto do app Android — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development ou superpowers:executing-plans. Passos com checkbox (`- [ ]`).

**Objetivo:** um app com ícone único "MineLauncher" que abre a nossa tela (barra do topo, barra lateral com os 8 itens do PC, área central, barra de jogar), com o tema do PC. O JOGAR abre a 1.21.1 pelo motor do Amethyst. O `core` entra no APK compatível com o Android 8.

**Arquitetura:** `android/app/src/main/{java,res}` e `android/app/src/test/java` entram como pastas extras do `app_pojavlauncher` do Amethyst. `android/core-gradle` compila `core/src/main/java` como `java-library`. As mudanças no Amethyst viram patches numerados em `android/patches/`, gerados com `android/scripts/novo-patch.sh`.

**Tecnologias:** Gradle 9.6.1 / AGP 9.3.1 (do Amethyst), Java 17, AndroidX AppCompat e Fragment (já presentes no Amethyst), JUnit 4 para os testes do app, Maven + JUnit 5 para o `core`.

**Spec:** `docs/superpowers/specs/2026-12-18-android-fase2-app-design.md`

## Restrições globais

- Tudo em português do Brasil (comentários, commits, textos de tela). Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Pacote do app: sempre `com.minelauncher.android.poc`. Instalar com `adb -s SOJFJJZXQ859DAP7 install -r`. Nunca instalar outro pacote.
- Nosso código Java: pacote `com.minelauncher.android`. Android mínimo: API 26. Sintaxe Java 8 (o app do Amethyst compila em 1.8; o core vem em Java 17 já compilado).
- `core`: sem dependência nova; continua passando em `mvn -B -q clean verify` (164 testes no início deste plano).
- O vendor (`android/vendor/amethyst`) não é versionado. Toda mudança nele vira patch com `android/scripts/novo-patch.sh <nome>` (o script numera, grava em `android/patches/` e commita no git do vendor). Os jars e arquivos `version` em `app_pojavlauncher/src/main/assets/components` são regravados pelo build e nunca entram em patch (o script já os exclui).
- Build do APK: `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :app_pojavlauncher:assembleDebug)`. APK: `android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/app_pojavlauncher-debug.apk`.
- Cores e textos vêm do PC: `desktop/src/main/resources/css/dark-theme.css` e `desktop/src/main/resources/fxml/main.fxml`.
- O teste manual no celular é do usuário. Ao fim do plano, passar a lista para ele. Bugs fora do escopo viram pendência na issue #2.

---

### Tarefa 1: `core` compatível com Android 8

**Arquivos:**
- Modificar: `core/src/main/java/com/minelauncher/utils/FileUtils.java` (3 métodos novos)
- Modificar: `core/src/main/java/com/minelauncher/{launcher/VersionManager,launcher/LibraryVerifier,launcher/NativesExtractor,mods/ModManager,mods/ModpackMetadata,profiles/ProfileManager,utils/ModpackNameResolver}.java`
- Criar: `core/src/test/java/com/minelauncher/core/ApisAndroid8Test.java`, `core/src/test/java/com/minelauncher/utils/FileUtilsTextoTest.java`

**Interfaces:**
- Produz: `FileUtils.readString(Path) : String`, `FileUtils.writeString(Path, CharSequence) : void`, `FileUtils.copy(InputStream, OutputStream) : long`, todos com `throws IOException` e UTF-8, como os originais do Java 11.

- [ ] **Passo 1: Testes que falham.** `ApisAndroid8Test`:

```java
package com.minelauncher.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O app Android aceita a partir do Android 8 (API 26). Estas chamadas do
 * Java 9+ não existem lá e o compilador do Android não as adapta; usar os
 * equivalentes do FileUtils.
 */
class ApisAndroid8Test {

    private static final List<String> PROIBIDAS = List.of(
            "Files.readString(", "Files.writeString(", ".transferTo(");

    @Test
    void coreNaoUsaApisAusentesNoAndroid8() throws IOException {
        List<String> violacoes;
        try (Stream<Path> arquivos = Files.walk(Path.of("src/main/java"))) {
            violacoes = arquivos
                    .filter(p -> p.toString().endsWith(".java"))
                    .flatMap(p -> {
                        try {
                            return Files.readAllLines(p).stream()
                                    .filter(l -> PROIBIDAS.stream().anyMatch(l::contains))
                                    .map(l -> p + ": " + l.trim());
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .collect(Collectors.toList());
        }
        assertTrue(violacoes.isEmpty(), "APIs ausentes no Android 8:\n" + String.join("\n", violacoes));
    }
}
```

`FileUtilsTextoTest`:

```java
package com.minelauncher.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FileUtilsTextoTest {

    @TempDir
    Path dir;

    @Test
    void gravaELeTextoEmUtf8() throws Exception {
        Path f = dir.resolve("a.json");
        FileUtils.writeString(f, "{\"nome\":\"ação ✓\"}");
        assertArrayEquals("{\"nome\":\"ação ✓\"}".getBytes(StandardCharsets.UTF_8), Files.readAllBytes(f));
        assertEquals("{\"nome\":\"ação ✓\"}", FileUtils.readString(f));
    }

    @Test
    void gravarSubstituiOConteudo() throws Exception {
        Path f = dir.resolve("b.txt");
        FileUtils.writeString(f, "longo demais");
        FileUtils.writeString(f, "curto");
        assertEquals("curto", FileUtils.readString(f));
    }

    @Test
    void copiaTodoOFluxo() throws Exception {
        byte[] dados = new byte[100_000];
        for (int i = 0; i < dados.length; i++) dados[i] = (byte) i;
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        long n = FileUtils.copy(new ByteArrayInputStream(dados), saida);
        assertEquals(dados.length, n);
        assertArrayEquals(dados, saida.toByteArray());
    }
}
```

- [ ] **Passo 2: Ver falhar.** `mvn -B -q -pl core test -Dtest='ApisAndroid8Test,FileUtilsTextoTest'` → `FileUtilsTextoTest` não compila (métodos não existem). Para ver o `ApisAndroid8Test` falhar sozinho, apagar temporariamente o `FileUtilsTextoTest`, rodar (a falha lista as ~27 linhas) e restaurar o arquivo.

- [ ] **Passo 3: Implementar no `FileUtils`** (imports `java.io.InputStream`, `java.io.OutputStream`, `java.nio.charset.StandardCharsets`):

```java
    /** Equivale a Files.readString (Java 11), que não existe no Android 8. */
    public static String readString(Path arquivo) throws IOException {
        return new String(Files.readAllBytes(arquivo), StandardCharsets.UTF_8);
    }

    /** Equivale a Files.writeString (Java 11): cria ou substitui, em UTF-8. */
    public static void writeString(Path arquivo, CharSequence texto) throws IOException {
        Files.write(arquivo, texto.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Equivale a InputStream.transferTo (Java 9), que não existe no Android 8. */
    public static long copy(InputStream entrada, OutputStream saida) throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;
        int lidos;
        while ((lidos = entrada.read(buffer)) != -1) {
            saida.write(buffer, 0, lidos);
            total += lidos;
        }
        return total;
    }
```

- [ ] **Passo 4: Trocar as chamadas.** Em cada arquivo listado: `Files.readString(` → `FileUtils.readString(`; `Files.writeString(` → `FileUtils.writeString(`; `is.transferTo(fos);` → `FileUtils.copy(is, fos);` (ModManager, 2 vezes). Acrescentar `import com.minelauncher.utils.FileUtils;` onde faltar (no pacote `utils` não precisa). Se `Files` ficar sem uso num arquivo, remover o import.

- [ ] **Passo 5: Verificar.** `mvn -B -q clean verify` passa; total de testes = **168** (164 + 1 + 3). `grep -rn "Files.readString\|Files.writeString\|transferTo(" core/src/main/java` → só os comentários do `FileUtils`.

  Atenção: o `ApisAndroid8Test` procura o texto `Files.readString(` também em comentários, e os javadocs do `FileUtils` citam `Files.readString` **sem** parêntese. Manter assim.

- [ ] **Passo 6: Commit.** `git add -A && git commit -m "refactor(core): sem APIs do Java 9+ ausentes no Android 8"` (+ trailer).

---

### Tarefa 2: `core` dentro do build do Amethyst

**Arquivos:**
- Criar: `android/core-gradle/build.gradle`
- Vendor (vira `android/patches/0004-build-core-e-app.patch`): `settings.gradle`, `build.gradle` (raiz), `app_pojavlauncher/build.gradle`, remover `app_pojavlauncher/libs/gson-2.8.6.jar`
- Criar: `android/app/src/main/java/com/minelauncher/android/.gitkeep`, `android/app/src/main/res/values/.gitkeep`, `android/app/src/test/java/com/minelauncher/android/.gitkeep`

**Interfaces:**
- Produz: projeto Gradle `:core-gradle`; o `app_pojavlauncher` compila `android/app/src/main/java` e `res` e roda testes de `android/app/src/test/java` com JUnit 4.

- [ ] **Passo 1: Vendor limpo.** `android/scripts/preparar.sh` (volta ao `poc-base` e reaplica 0001–0003).

- [ ] **Passo 2: `android/core-gradle/build.gradle`:**

```groovy
// Compila o core do launcher (o mesmo código do PC) para o app Android.
// Versões iguais às do core/pom.xml.
plugins { id 'java-library' }

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

tasks.withType(JavaCompile).configureEach {
    options.release = 17
    options.encoding = 'UTF-8'
}

sourceSets {
    main { java { srcDirs = ['../../core/src/main/java'] } }
}

dependencies {
    api 'com.squareup.okhttp3:okhttp:4.12.0'
    api 'com.google.code.gson:gson:2.10.1'
    api 'org.slf4j:slf4j-api:2.0.11'
}
```

- [ ] **Passo 3: Vendor — `settings.gradle`**, no fim:

```groovy
// MineLauncher: core do launcher (fontes em ../../core)
include ':core-gradle'
project(':core-gradle').projectDir = file('../core-gradle')
```

- [ ] **Passo 4: Vendor — `build.gradle` raiz.** Na regra `subprojects`, trocar `if (subproject.name.contains("lwjgl")) return` por:

```groovy
    // MineLauncher: o core é biblioteca do app, não componente do motor
    if (subproject.name.contains("lwjgl") || subproject.name == "core-gradle") return
```

- [ ] **Passo 5: Vendor — `app_pojavlauncher/build.gradle`.**
  - `minSdkVersion 21` → `minSdkVersion 26`.
  - `compileOptions` **continua em Java 8** (comentário explicando): o motor declara classes em `dalvik.annotation.*`, que não compilam com fonte Java 9+. O core chega em Java 17 pelo `:core-gradle`; nosso código usa sintaxe Java 8 (lambdas sim; `var`, `record` e switch novo não).
  - Dentro de `android { ... }`, logo após `compileOptions`:

```groovy
    // MineLauncher: nosso código (telas e integração com o motor) mora em android/app
    sourceSets {
        main {
            java.srcDirs += '../../../app/src/main/java'
            res.srcDirs += '../../../app/src/main/res'
        }
        test {
            java.srcDirs += '../../../app/src/test/java'
        }
    }
```

  - No `lint { }`: acrescentar `checkDependencies true`.
  - Em `dependencies`: `implementation project(':core-gradle')` e `testImplementation 'junit:junit:4.13.2'`.
  - `git -C android/vendor/amethyst rm -q app_pojavlauncher/libs/gson-2.8.6.jar` (o app passa a usar o Gson 2.10.1 do core).

- [ ] **Passo 6: Pastas do nosso app.** Criar os três `.gitkeep` listados (o Gradle aceita pasta vazia, mas o git não guarda).

- [ ] **Passo 7: Build.** `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :app_pojavlauncher:assembleDebug)` → sucesso. `unzip -l <apk> | grep -c classes` ≥ 1 e `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :core-gradle:jar) && ls android/core-gradle/build/libs/` mostra o jar **fora** de `assets/components`.

- [ ] **Passo 8: Lint como barreira.** `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :app_pojavlauncher:lintDebug)`; depois `grep -c 'id="NewApi"' app_pojavlauncher/build/reports/lint-results-debug.xml` e `grep 'id="NewApi"' -A6 ... | grep -c 'core/src/main/java'`. Resultado na execução (2026-12-18): o lint **não analisa** o `java-library` (nenhuma ocorrência de `core/src/main/java` no relatório), então o `ApisAndroid8Test` é a barreira. NewApi em código do **Amethyst** não é problema nosso; só anotar quantos.

- [ ] **Passo 9: Patch.** `android/scripts/novo-patch.sh build-core-e-app` → grava `android/patches/0004-build-core-e-app.patch`. Conferir que o patch remove o `gson-2.8.6.jar` e não contém nada de `assets/components`.

- [ ] **Passo 10: Commit** (no nosso repo): `git add android/core-gradle android/app android/patches/0004-build-core-e-app.patch && git commit -m "build(android): core e pasta do app no build do Amethyst"` (+ trailer).

---

### Tarefa 3: tela principal com o tema e a navegação do PC

**Arquivos (todos em `android/app/src/`):**
- `main/java/com/minelauncher/android/Tela.java`: os 8 itens, na ordem do PC
- `main/java/com/minelauncher/android/MainActivity.java`: barra do topo, barra lateral, área central, barra de jogar
- `main/java/com/minelauncher/android/PaginaFragment.java`: título + subtítulo de uma `Tela`
- `main/res/values/ml_colors.xml`, `ml_strings.xml`, `ml_dimens.xml`, `ml_styles.xml`
- `main/res/drawable/ml_ic_{inicio,versoes,mods,resource_packs,mundos,screenshots,aparencia,configuracoes}.xml`
- `main/res/drawable/ml_rail_item_bg.xml`, `ml_play_bg.xml`
- `main/res/color/ml_rail_icon.xml`
- `main/res/layout/ml_activity_main.xml`, `ml_fragment_pagina.xml`
- `test/java/com/minelauncher/android/TelaTest.java`
- Vendor (vira `0005-entrada-minelauncher.patch`): `AndroidManifest.xml`, `TestStorageActivity.java`, `ExitActivity.java`

Prefixo `ml_` em todo recurso: os recursos do Amethyst e os nossos ficam no mesmo app, e o prefixo evita colisão de nomes.

**Interfaces:**
- Produz: `enum Tela { INICIO, VERSOES, MODS, RESOURCE_PACKS, MUNDOS, SCREENSHOTS, APARENCIA, CONFIGURACOES; int titulo(); int subtitulo(); int icone(); static Tela restaurar(String nome) }`; `MainActivity` (entrada do app), com o botão `R.id.ml_jogar` (a Tarefa 4 liga o clique).

- [ ] **Passo 1: Teste que falha** — `TelaTest` (JUnit 4, roda na JVM, sem aparelho):

```java
package com.minelauncher.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TelaTest {

    @Test
    public void ordemIgualABarraLateralDoPc() {
        assertEquals(8, Tela.values().length);
        assertEquals(Tela.INICIO, Tela.values()[0]);
        assertEquals(Tela.CONFIGURACOES, Tela.values()[7]);
    }

    @Test
    public void restaurarVoltaParaInicioQuandoNaoReconhece() {
        assertEquals(Tela.MUNDOS, Tela.restaurar("MUNDOS"));
        assertEquals(Tela.INICIO, Tela.restaurar(null));
        assertEquals(Tela.INICIO, Tela.restaurar("NAO_EXISTE"));
    }
}
```

- [ ] **Passo 2: Ver falhar.** `(cd android/vendor/amethyst && ./gradlew --no-daemon -q :app_pojavlauncher:testDebugUnitTest --tests 'com.minelauncher.android.TelaTest')` → não compila (`Tela` não existe).

- [ ] **Passo 3: `Tela.java`:**

```java
package com.minelauncher.android;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

/** Itens da barra lateral, na mesma ordem do launcher de PC (main.fxml). */
public enum Tela {
    INICIO(R.string.ml_tela_inicio, R.string.ml_sub_inicio, R.drawable.ml_ic_inicio),
    VERSOES(R.string.ml_tela_versoes, R.string.ml_sub_versoes, R.drawable.ml_ic_versoes),
    MODS(R.string.ml_tela_mods, R.string.ml_sub_mods, R.drawable.ml_ic_mods),
    RESOURCE_PACKS(R.string.ml_tela_resource_packs, R.string.ml_sub_resource_packs, R.drawable.ml_ic_resource_packs),
    MUNDOS(R.string.ml_tela_mundos, R.string.ml_sub_mundos, R.drawable.ml_ic_mundos),
    SCREENSHOTS(R.string.ml_tela_screenshots, R.string.ml_sub_screenshots, R.drawable.ml_ic_screenshots),
    APARENCIA(R.string.ml_tela_aparencia, R.string.ml_sub_aparencia, R.drawable.ml_ic_aparencia),
    CONFIGURACOES(R.string.ml_tela_configuracoes, R.string.ml_sub_configuracoes, R.drawable.ml_ic_configuracoes);

    private final int titulo;
    private final int subtitulo;
    private final int icone;

    Tela(@StringRes int titulo, @StringRes int subtitulo, @DrawableRes int icone) {
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        this.icone = icone;
    }

    public int titulo() { return titulo; }
    public int subtitulo() { return subtitulo; }
    public int icone() { return icone; }

    /** Tela salva no estado da Activity; desconhecida ou ausente volta ao Início. */
    public static Tela restaurar(String nome) {
        if (nome == null) return INICIO;
        for (Tela t : values()) {
            if (t.name().equals(nome)) return t;
        }
        return INICIO;
    }
}
```

O `R` é `net.kdt.pojavlaunch.R` (namespace do app): acrescentar `import net.kdt.pojavlaunch.R;` em toda classe nossa que usa recursos.

- [ ] **Passo 4: Recursos.**

`ml_colors.xml` (tokens do `dark-theme.css`, linhas 18–40):

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- Mesmos tokens do launcher de PC (desktop/.../css/dark-theme.css) -->
    <color name="ml_obsidian">#0B0F10</color>
    <color name="ml_deepslate">#121819</color>
    <color name="ml_basalt">#17201F</color>
    <color name="ml_basalt_lit">#1C2726</color>
    <color name="ml_sunk">#070B0B</color>
    <color name="ml_seam">#1A2424</color>
    <color name="ml_seam_lit">#25332F</color>
    <color name="ml_quartz">#DCE6E4</color>
    <color name="ml_clay">#9AB0AC</color>
    <color name="ml_gravel">#6A7E7B</color>
    <color name="ml_ash">#44514F</color>
    <color name="ml_sculk">#1DE0C9</color>
    <color name="ml_sculk_dim">#14A896</color>
    <color name="ml_torch">#F0A868</color>
    <color name="ml_magma">#E06C5A</color>
</resources>
```

`ml_strings.xml`: `ml_app_nome` = "MineLauncher"; `ml_marca` = "MINELAUNCHER"; títulos = os tooltips do PC ("Início", "Versões", "Mods e modpacks", "Resource packs", "Mundos", "Screenshots", "Aparência", "Configurações"); subtítulos = os `page-subtitle` do PC:

| Tela | Subtítulo |
|---|---|
| Início | Bem-vindo de volta. |
| Versões | Instale versões do Minecraft para usar nos seus perfis. |
| Mods | Busque no Modrinth e no CurseForge, ou importe um pack do disco. |
| Resource packs | Pacotes de recursos do perfil ativo. |
| Mundos | Saves do perfil ativo. O backup copia só a pasta saves. |
| Screenshots | Capturas do perfil ativo. |
| Aparência | Veja e troque a skin do personagem. |
| Configurações | Memória, Java e preferências do launcher. |

Mais `ml_perfil_ativo` = "PERFIL ATIVO", `ml_jogar` = "JOGAR" e `ml_conta` = "Conta".

`ml_dimens.xml`: `ml_rail_largura` 72dp, `ml_rail_item` 44dp, `ml_launchbar_altura` 78dp, `ml_titulo` 20sp, `ml_subtitulo` 13sp, `ml_hero` 28sp.

Ícones: um vector por item, com o `pathData` **copiado do `content` do `SVGPath`** do botão correspondente em `main.fxml` (linhas 95–129; o `homeBtn` é `M3 9.5L12 3l9 6.5V20a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z`). Modelo (`ml_ic_inicio.xml`):

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="22dp" android:height="22dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Mesmo traço do PC: .ico { stroke-width 1.6; cap/join round; sem preenchimento } -->
    <path
        android:pathData="M3 9.5L12 3l9 6.5V20a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"
        android:fillColor="#00000000"
        android:strokeColor="#FFFFFFFF"
        android:strokeWidth="1.6"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
</vector>
```

A cor vem do `ImageView` por `app:tint="@color/ml_rail_icon"`. `res/color/ml_rail_icon.xml`: `state_selected` → `ml_sculk`; padrão → `ml_clay`.

`ml_rail_item_bg.xml`: selector; `state_selected` → layer-list com fundo `ml_basalt` + faixa de 2dp `ml_sculk` à esquerda (`.rail-btn.active`); `state_pressed` → `ml_basalt_lit`; padrão → transparente. Cantos de 10dp no estado pressionado.

`ml_play_bg.xml`: selector; `state_enabled=false` → `ml_basalt`; `state_pressed` → `ml_sculk_dim`; padrão → `ml_sculk`. Raio de 9dp.

`ml_styles.xml`:

```xml
<resources>
    <style name="ML.Tema" parent="Theme.AppCompat.NoActionBar">
        <item name="android:windowBackground">@color/ml_obsidian</item>
        <item name="android:statusBarColor">@color/ml_obsidian</item>
        <item name="android:navigationBarColor">@color/ml_deepslate</item>
        <item name="colorPrimary">@color/ml_deepslate</item>
        <item name="colorAccent">@color/ml_sculk</item>
        <item name="android:textColorPrimary">@color/ml_quartz</item>
        <item name="android:textColorSecondary">@color/ml_clay</item>
    </style>
</resources>
```

- [ ] **Passo 5: Layouts.**

`ml_activity_main.xml` (raiz `LinearLayout` vertical, fundo `ml_obsidian`):
1. Barra do topo, 48dp de altura, fundo `ml_deepslate`, borda inferior `ml_seam`: quadrado `ml_sculk` de 26dp com raio 7 (`.brand-mark`) + texto `ml_marca` (`ml_quartz`, negrito, 13sp, espaçamento entre letras 0.12) + espaço + `ImageButton` `@+id/ml_conta` (ícone de três pontos verticais `M12 5v.01 M12 12v.01 M12 19v.01`, tint `ml_clay`, `contentDescription` `ml_conta`).
2. `LinearLayout` horizontal com peso 1:
   - barra lateral `@+id/ml_rail` (`LinearLayout` vertical, largura `ml_rail_largura`, fundo `ml_deepslate`, borda direita `ml_seam`, padding vertical 12dp, itens centralizados);
   - `FrameLayout` `@+id/ml_conteudo` com peso 1 (área dos fragments).
3. Barra de jogar `@+id/ml_launchbar`, altura `ml_launchbar_altura`, fundo `ml_deepslate`, padding 20dp/12dp:
   - à esquerda, coluna com `ml_perfil_ativo` (`ml_gravel`, 11sp, monoespaçada) e o `TextView` `@+id/ml_perfil_nome` ("1.21.1", `ml_quartz`, 15sp);
   - à direita, `Button` `@+id/ml_jogar`: fundo `ml_play_bg`, texto `ml_jogar` em `ml_obsidian`, negrito 15sp, largura mínima 160dp.

Os itens da barra lateral **não** ficam no XML: a `MainActivity` cria um `ImageButton` por `Tela` (44dp, fundo `ml_rail_item_bg`, tint `ml_rail_icon`, `contentDescription` = título). Configurações fica embaixo, com um `Space` de peso 1 antes, como o `Region VBox.vgrow="ALWAYS"` do PC.

`ml_fragment_pagina.xml`: `LinearLayout` vertical, padding 28dp, `TextView` `@+id/ml_titulo` (`ml_titulo`, `ml_quartz`, negrito) e `TextView` `@+id/ml_subtitulo` (`ml_subtitulo`, `ml_clay`, margem superior 4dp).

- [ ] **Passo 6: `PaginaFragment.java`:**

```java
package com.minelauncher.android;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;

/** Página de uma tela da barra lateral. Na 2a mostra só título e subtítulo do PC. */
public class PaginaFragment extends Fragment {

    private static final String ARG_TELA = "tela";

    public static PaginaFragment de(Tela tela) {
        PaginaFragment f = new PaginaFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TELA, tela.name());
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_pagina, container, false);
        Tela tela = Tela.restaurar(requireArguments().getString(ARG_TELA));
        ((TextView) v.findViewById(R.id.ml_titulo)).setText(tela.titulo());
        ((TextView) v.findViewById(R.id.ml_subtitulo)).setText(tela.subtitulo());
        return v;
    }
}
```

- [ ] **Passo 7: `MainActivity.java`:**

```java
package com.minelauncher.android;

import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Space;

import androidx.appcompat.app.AppCompatActivity;

import net.kdt.pojavlaunch.R;

import java.util.EnumMap;
import java.util.Map;

/** Tela principal: mesma estrutura do launcher de PC (topo, barra lateral, conteúdo, barra de jogar). */
public class MainActivity extends AppCompatActivity {

    private static final String ESTADO_TELA = "tela";

    private final Map<Tela, ImageButton> botoes = new EnumMap<>(Tela.class);
    private Tela atual;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ml_activity_main);
        montarBarraLateral();
        // O FragmentManager recria o fragment sozinho depois de girar a tela;
        // aqui só restauramos qual item fica marcado.
        Tela inicial = Tela.restaurar(savedInstanceState == null ? null
                : savedInstanceState.getString(ESTADO_TELA));
        mostrar(inicial, savedInstanceState == null);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(ESTADO_TELA, atual.name());
    }

    private void montarBarraLateral() {
        LinearLayout rail = findViewById(R.id.ml_rail);
        int tamanho = getResources().getDimensionPixelSize(R.dimen.ml_rail_item);
        for (Tela tela : Tela.values()) {
            if (tela == Tela.CONFIGURACOES) {
                // Configurações fica embaixo, como no PC
                rail.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1f));
            }
            ImageButton b = new ImageButton(this);
            b.setImageResource(tela.icone());
            b.setBackgroundResource(R.drawable.ml_rail_item_bg);
            b.setImageTintList(getColorStateList(R.color.ml_rail_icon));
            b.setContentDescription(getString(tela.titulo()));
            b.setOnClickListener(v -> mostrar(tela, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tamanho, tamanho);
            lp.bottomMargin = (int) (4 * getResources().getDisplayMetrics().density);
            rail.addView(b, lp);
            botoes.put(tela, b);
        }
    }

    private void mostrar(Tela tela, boolean trocarFragment) {
        atual = tela;
        for (Map.Entry<Tela, ImageButton> e : botoes.entrySet()) {
            e.getValue().setSelected(e.getKey() == tela);
        }
        if (trocarFragment) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.ml_conteudo, PaginaFragment.de(tela))
                    .commit();
        }
    }
}
```


- [ ] **Passo 8: Ver o teste passar.** Mesmo comando do Passo 2 → 2 testes, 0 falhas.

- [ ] **Passo 9: Vendor — entrada pelo nosso app.**
  - `AndroidManifest.xml`:
    - Declarar a nossa Activity antes da `TestStorageActivity`:

```xml
        <!-- MineLauncher: tela principal do nosso app (código em android/app) -->
        <activity
            android:name="com.minelauncher.android.MainActivity"
            android:exported="false"
            android:theme="@style/ML.Tema"
            android:screenOrientation="sensorLandscape"
            android:configChanges="keyboardHidden|keyboard|navigation" />
```

    - Na `TestStorageActivity`, `android:label="@string/app_short_name"` → `android:label="@string/ml_app_nome"`.
    - Na `PocActivity`, apagar o `<intent-filter>` (MAIN/LAUNCHER) e pôr `android:exported="true"` explícito, para o `adb am start` continuar funcionando. O comentário vira `<!-- MineLauncher PoC: só pelo adb (testes) -->`.

  - `TestStorageActivity.exit()`: `new Intent(this, LauncherActivity.class)` → `new Intent(this, com.minelauncher.android.MainActivity.class)`.
  - `ExitActivity`: `.setOnDismissListener(dialog -> ExitActivity.this.finish())` → abrir a nossa tela antes de fechar:

```java
                .setOnDismissListener(dialog -> {
                    // MineLauncher: depois do erro do jogo, volta para o launcher
                    startActivity(new Intent(this, com.minelauncher.android.MainActivity.class));
                    ExitActivity.this.finish();
                })
```

    (Import `android.content.Intent`, se faltar.)

- [ ] **Passo 10: Build, patch e commit.**
  - `assembleDebug` → sucesso.
  - `android/scripts/novo-patch.sh entrada-minelauncher` → `0005-entrada-minelauncher.patch`.
  - `git add android/app android/patches && git commit -m "feat(android): tela principal com o tema e a navegação do PC"` (+ trailer).

---

### Tarefa 4: JOGAR abre a 1.21.1 pelo motor

**Arquivos:**
- Criar: `android/app/src/main/java/com/minelauncher/android/motor/LancadorDoJogo.java`
- Modificar: `android/app/src/main/java/com/minelauncher/android/MainActivity.java`
- Vendor (vira `0006-poc-usa-lancador.patch`): `app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/PocActivity.java`

**Interfaces:**
- Produz: `final class LancadorDoJogo { interface Status { void mostrar(String texto); } static void lancar(Activity activity, String versao, String conta, String renderer, Status status) }`. A Activity que chama precisa registrar `ContextExecutor.setActivity(this)` no `onResume` e `ContextExecutor.clearActivity()` no `onPause` (o listener de fim de download abre o jogo por ela).
- Consome: `Tools`, `NewJREUtil`, `MinecraftDownloader`, `ContextAwareDoneListener`, `ContextExecutor`, `MinecraftAccount`, `PojavProfile`, `LauncherProfiles`, `MinecraftProfile`, `LauncherPreferences` (tudo do Amethyst, pacote `net.kdt.pojavlaunch`).

- [ ] **Passo 1: Criar `LancadorDoJogo`** movendo a lógica da `PocActivity` (`prepararConta`, `prepararPerfil`, a checagem do JSON da versão, a thread que instala o JRE e chama o `MinecraftDownloader`), parametrizada:

```java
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
 * perfil e entrega para o fluxo de lançamento dele (que abre o jogo no
 * processo ":game").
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
```

(Conferir os imports contra a `PocActivity` atual: se alguma classe estiver noutro pacote, usar o da `PocActivity`.)

- [ ] **Passo 2: Vendor — `PocActivity` usa o lançador.** O corpo do `onCreate`, depois de `setContentView(status)` e da leitura do `renderer`, vira `LancadorDoJogo.lancar(this, VERSAO, CONTA, renderer, this::mostrar);`. Apagar `prepararConta`, `prepararPerfil`, `CHAVE_PERFIL`, `RENDERER_PADRAO` (usar `LancadorDoJogo.RENDERER_PADRAO`) e os imports que sobrarem. `onResume`, `onPause` e `mostrar` ficam.

- [ ] **Passo 3: `MainActivity` — JOGAR.** Em `onCreate`, depois de `montarBarraLateral()`:

```java
        Button jogar = findViewById(R.id.ml_jogar);
        jogar.setOnClickListener(v -> {
            // Evita lançar duas vezes com toque duplo
            jogar.setEnabled(false);
            LancadorDoJogo.lancar(this, VERSAO, CONTA, LancadorDoJogo.RENDERER_PADRAO, this::avisar);
        });
```

Constantes `VERSAO = "1.21.1"` e `CONTA = "Dev"` (a 2b troca pelos perfis do `core`). Mais:

```java
    @Override
    protected void onResume() {
        super.onResume();
        // O listener de fim de download do motor abre o jogo por esta Activity
        ContextExecutor.setActivity(this);
        findViewById(R.id.ml_jogar).setEnabled(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ContextExecutor.clearActivity();
    }

    private void avisar(String texto) {
        android.util.Log.i("MineLauncher", texto);
        runOnUiThread(() -> android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_LONG).show());
    }
```

Se o lançamento falhar antes de abrir o jogo (mensagem de erro em `avisar`), o botão volta no próximo `onResume`. Para não deixar travado: em `avisar`, se o texto começar com "Falha", "Não foi possível" ou "Minecraft ", reabilitar o botão. Imports: `android.widget.Button`, `com.minelauncher.android.motor.LancadorDoJogo`, `net.kdt.pojavlaunch.lifecycle.ContextExecutor`.

- [ ] **Passo 4: Build, patch e commit.**
  - `assembleDebug` e `testDebugUnitTest` → sucesso.
  - `android/scripts/novo-patch.sh poc-usa-lancador` → `0006-poc-usa-lancador.patch`.
  - `git add android/app android/patches && git commit -m "feat(android): JOGAR abre a 1.21.1 pelo motor"` (+ trailer).

---

### Tarefa 5: do clone limpo ao celular, e documentação

**Arquivos:**
- Modificar: `android/README.md`
- Modificar: `docs/superpowers/specs/2026-12-18-android-fase2-app-design.md` (só se algo mudou na execução)

- [ ] **Passo 1: Clone limpo.** `rm -rf android/vendor && android/scripts/preparar.sh` → aplica 0001–0006 sem erro. `assembleDebug`, `testDebugUnitTest` e `lintDebug` passam. Contar NewApi do lint em `core/src/main/java` (deve ser 0) e anotar.
- [ ] **Passo 2: `mvn -B -q clean verify`** na raiz → 168 testes, 0 falhas.
- [ ] **Passo 3: Instalar.** `adb -s SOJFJJZXQ859DAP7 install -r <apk>` → `Success`. `adb -s SOJFJJZXQ859DAP7 shell pm list packages | grep -i -E "minelauncher|amethyst|pojav"` → só `com.minelauncher.android.poc`.
- [ ] **Passo 4: Fumaça pelo adb** (não substitui o teste do usuário): `adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.TestStorageActivity`; depois de 3 s, `adb shell dumpsys activity activities | grep -m1 mResumedActivity` → `com.minelauncher.android.MainActivity`. `adb shell screencap -p /sdcard/ml.png && adb pull /sdcard/ml.png android/resultados/fase2a-main.png` para conferir o visual.
- [ ] **Passo 5: README.** Em `android/README.md`, trocar os passos 4 e 6:
  - Passo 4: abrir o app pelo ícone "MineLauncher" (único), que extrai o motor e mostra a nossa tela.
  - Passo 6: apertar JOGAR. A `PocActivity` continua acessível pelo `adb`, com `--es renderer`.

  Acrescentar uma seção "Onde fica cada coisa": `android/app` (nosso código), `android/core-gradle` (core no Gradle) e `android/patches` (0004–0006 e o que cada um faz).
- [ ] **Passo 6: Commit.** `git add -A && git commit -m "docs(android): app próprio no README"` (+ trailer).
- [ ] **Passo 7: Teste manual do usuário** (passar esta lista e esperar):
  1. Um ícone só, "MineLauncher", no celular.
  2. Abrir → tela escura com a barra lateral de 8 ícones (Início marcado em verde-água).
  3. Tocar em cada ícone → título e subtítulo mudam; o ícone ativo fica marcado.
  4. Abrir Configurações, mandar o app para o fundo e voltar → continua em Configurações.
  5. JOGAR → o jogo 1.21.1 abre; entrar num mundo.
  6. Sair do jogo pelo menu → volta para a tela do launcher.
