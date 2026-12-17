# Fase 0b — Prova de conceito Android — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development (recomendado) ou superpowers:executing-plans para executar este plano tarefa a tarefa. Os passos usam checkbox (`- [ ]`).

**Objetivo:** compilar pelo terminal, a partir do nosso repositório, um app baseado no Amethyst que abre o Minecraft 1.21.1 com MobileGlues (e Zink, opcional) no POCO X7 Pro, entrando por uma `PocActivity` nossa.

**Arquitetura:** o Amethyst (LGPL-3) é clonado num commit fixo em `android/vendor/` (fora do git) e recebe nossos patches de `android/patches/`. Os arquivos do jogo saem do `~/.minecraft` do PC via `adb push`. A `PocActivity` prepara conta offline e perfil e entrega para o fluxo de lançamento do próprio Amethyst.

**Tecnologias:** Gradle Wrapper 9.6.1 (do Amethyst), AGP 9.3.1, NDK 27.3.13750724, Java 21 (Temurin), Android SDK em `/home/allanosan/android-sdk`, `adb`, bash, python3.

**Spec:** `docs/superpowers/specs/2026-12-17-android-fase0-prova-de-conceito-design.md`

## Restrições globais

- Tudo em português do Brasil: comentários, mensagens de log nossas, README, commits.
- Base fixa: Amethyst-Android commit `9423d6054115767b56de7ed0b83ed18fc1eba3c2` (LGPL-3.0).
- Código do Amethyst **não entra no nosso git**; só `android/AMETHYST_COMMIT`, `android/patches/*.patch`, `android/scripts/*`, `android/README.md`, `android/.gitignore`.
- Pacote do app: `com.minelauncher.android.poc`; nome visível: `MineLauncher PoC`.
- Versão do jogo da prova: `1.21.1` (asset index `17`), conta offline `Dev`.
- Renderizadores: `opengles_mobileglues` (padrão) e `vulkan_zink` (S4).
- Aparelho: POCO X7 Pro, serial `SOJFJJZXQ859DAP7`, Android 16 (API 36), arm64-v8a, Mali-G720.
- Sem Android Studio: tudo por terminal.
- Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Mapa de arquivos

| Arquivo | Responsabilidade |
|---|---|
| `android/AMETHYST_COMMIT` | commit fixo do Amethyst |
| `android/.gitignore` | ignora `vendor/` e saídas de build |
| `android/scripts/preparar.sh` | clona o Amethyst no commit fixo (com submódulos), aplica os patches em ordem, grava `local.properties` |
| `android/scripts/novo-patch.sh` | gera um patch novo a partir das mudanças em `vendor/amethyst` |
| `android/scripts/enviar-versao.sh` + `listar_arquivos.py` | lista e copia o 1.21.1 do PC para o aparelho |
| `android/patches/0001-identidade-minelauncher-poc.patch` | troca `applicationId`/nomes do build debug |
| `android/patches/0002-poc-activity.patch` | adiciona `PocActivity` e o ícone no manifest |
| `android/README.md` | passo a passo para repetir a prova |
| `docs/superpowers/specs/2026-12-17-android-fase0-resultado.md` | relatório com os resultados |

---

### Tarefa 0a (manual, do usuário): medir com o Amethyst pronto

Não depende de código. Pode rodar em paralelo às tarefas 1–3.

- [ ] Baixar e instalar: `adb install -r ~/Downloads/Amethyst.apk` (APK de https://github.com/AngelAuraMC/Amethyst-Android/releases/tag/1.1.7, arquivo `Amethyst.apk`).
- [ ] No app, entrar com a conta Microsoft, criar perfil 1.21.1 com renderizador MobileGlues, jogar, abrir F3 e anotar FPS parado e andando.
- [ ] Repetir com o renderizador Zink.
- [ ] Passar os números para quem estiver executando o plano (vão para o relatório da Tarefa 6).

---

### Tarefa 1: Base do Amethyst no repositório e build de referência

**Arquivos:**
- Criar: `android/AMETHYST_COMMIT`, `android/.gitignore`, `android/scripts/preparar.sh`, `android/scripts/novo-patch.sh`, `android/patches/.gitkeep`

**Interfaces:**
- Produz: `android/scripts/preparar.sh` (sem argumentos) → deixa `android/vendor/amethyst` pronto para `./gradlew`; `android/scripts/novo-patch.sh <nome>` → grava `android/patches/NNNN-<nome>.patch` com o diff atual do vendor e commita o vendor localmente (no git do vendor) para o próximo patch partir dali.

- [ ] **Passo 1: Criar `android/AMETHYST_COMMIT`**

```
9423d6054115767b56de7ed0b83ed18fc1eba3c2
```

- [ ] **Passo 2: Criar `android/.gitignore`**

```
# Amethyst clonado pelo scripts/preparar.sh (não versionado)
vendor/
# Saídas temporárias dos scripts
*.log
```

- [ ] **Passo 3: Criar `android/scripts/preparar.sh`**

```bash
#!/usr/bin/env bash
# Prepara o Amethyst no commit fixo e aplica nossos patches em ordem.
# Uso: android/scripts/preparar.sh   (pode rodar de qualquer pasta)
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR="$RAIZ/vendor/amethyst"
COMMIT="$(tr -d '[:space:]' < "$RAIZ/AMETHYST_COMMIT")"
SDK="${ANDROID_HOME:-$HOME/android-sdk}"

if [ -d "$VENDOR/.git" ]; then
  echo "== vendor já existe, voltando ao commit base"
  git -C "$VENDOR" reset -q --hard poc-base
  git -C "$VENDOR" clean -qfdx -e local.properties
else
  echo "== clonando Amethyst ($COMMIT)"
  mkdir -p "$RAIZ/vendor"
  git clone -q https://github.com/AngelAuraMC/Amethyst-Android.git "$VENDOR"
  git -C "$VENDOR" checkout -q "$COMMIT"
  git -C "$VENDOR" submodule update -q --init --recursive
  git -C "$VENDOR" tag -f poc-base >/dev/null
fi

echo "sdk.dir=$SDK" > "$VENDOR/local.properties"

shopt -s nullglob
for p in "$RAIZ"/patches/*.patch; do
  echo "== aplicando $(basename "$p")"
  git -C "$VENDOR" apply --whitespace=nowarn "$p"
  git -C "$VENDOR" add -A
  git -C "$VENDOR" -c user.name=poc -c user.email=poc@local commit -qm "$(basename "$p")"
done

echo "== pronto: $VENDOR"
```

- [ ] **Passo 4: Criar `android/scripts/novo-patch.sh`**

```bash
#!/usr/bin/env bash
# Transforma as mudanças atuais em vendor/amethyst num patch numerado.
# Uso: android/scripts/novo-patch.sh identidade-minelauncher-poc
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR="$RAIZ/vendor/amethyst"
NOME="${1:?informe o nome do patch}"

git -C "$VENDOR" add -A
if git -C "$VENDOR" diff --cached --quiet; then
  echo "nada mudou em $VENDOR" >&2
  exit 1
fi

NUM=$(printf '%04d' $(( $(ls "$RAIZ"/patches/*.patch 2>/dev/null | wc -l) + 1 )))
SAIDA="$RAIZ/patches/$NUM-$NOME.patch"
git -C "$VENDOR" diff --cached --binary > "$SAIDA"
git -C "$VENDOR" -c user.name=poc -c user.email=poc@local commit -qm "$NUM-$NOME.patch"
echo "gravado: $SAIDA"
```

- [ ] **Passo 5: Dar permissão e preparar**

Run: `chmod +x android/scripts/*.sh && touch android/patches/.gitkeep && android/scripts/preparar.sh`
Expected: termina com `== pronto: .../android/vendor/amethyst`; `ls android/vendor/amethyst/androidnsbypass` não vazio.

- [ ] **Passo 6: Instalar o NDK que o Amethyst pede**

Run: `sdkmanager --install "ndk;27.3.13750724"`
Expected: `ls ~/android-sdk/ndk` mostra `27.3.13750724`.

- [ ] **Passo 7: Build de referência, sem mudança nenhuma**

Run: `cd android/vendor/amethyst && ./gradlew --no-daemon :app_pojavlauncher:assembleDebug 2>&1 | tail -30`
Expected: `BUILD SUCCESSFUL` e o APK em `app_pojavlauncher/build/outputs/apk/debug/`. Se falhar, registrar o erro exato em `android/README.md` (seção "Problemas conhecidos") e corrigir só o ambiente (versões de SDK/NDK/JDK), nunca o código do Amethyst nesta tarefa.

- [ ] **Passo 8: Instalar e abrir no aparelho**

Run: `adb -s SOJFJJZXQ859DAP7 install -r android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/*.apk && adb -s SOJFJJZXQ859DAP7 shell monkey -p org.angelauramc.amethyst.debug -c android.intent.category.LAUNCHER 1`
Expected: o app "Amethyst (Debug)" abre no celular (confirmar com o usuário ou com `adb shell dumpsys activity activities | grep -m1 mResumedActivity`).

- [ ] **Passo 9: Commit**

```bash
git add android/
git commit -m "feat(android): base do Amethyst fixada por commit e scripts de preparo

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Tarefa 2: Identidade própria do app (patch 0001)

**Arquivos:**
- Modificar (no vendor): `android/vendor/amethyst/app_pojavlauncher/build.gradle`, bloco `buildTypes { debug { ... } }`
- Criar: `android/patches/0001-identidade-minelauncher-poc.patch` (gerado)

**Interfaces:**
- Consome: `preparar.sh`, `novo-patch.sh` (Tarefa 1).
- Produz: APK debug com pacote `com.minelauncher.android.poc`; pasta do jogo no aparelho `/sdcard/Android/data/com.minelauncher.android.poc/files/.minecraft`.

- [ ] **Passo 1: Trocar o bloco `debug` no `build.gradle` do vendor**

Substituir exatamente:

```groovy
        debug {
            applicationIdSuffix '.debug'
```

por:

```groovy
        debug {
            // MineLauncher PoC: pacote próprio para conviver com o Amethyst instalado
            applicationIdSuffix ''
```

e, dentro do mesmo bloco `debug`, substituir as cinco linhas `resValue` por:

```groovy
            resValue "string", "app_name", "MineLauncher PoC"
            resValue "string", "app_short_name", "MineLauncher PoC"
            resValue 'string', 'application_package', 'com.minelauncher.android.poc'
            resValue 'string', 'storageProviderAuthorities', 'com.minelauncher.android.poc.scoped.gamefolder'
            resValue 'string', 'shareProviderAuthority', 'com.minelauncher.android.poc.scoped.controlfolder'
```

E em `defaultConfig`, trocar `applicationId "org.angelauramc.amethyst"` por `applicationId "com.minelauncher.android.poc"`.

- [ ] **Passo 2: Compilar**

Run: `cd android/vendor/amethyst && ./gradlew --no-daemon :app_pojavlauncher:assembleDebug 2>&1 | tail -5`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Passo 3: Conferir o pacote do APK**

Run: `~/android-sdk/build-tools/37.0.0/aapt2 dump packagename android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/*.apk`
Expected: `com.minelauncher.android.poc`

- [ ] **Passo 4: Instalar, abrir uma vez pelo fluxo normal e conceder armazenamento**

Run: `adb -s SOJFJJZXQ859DAP7 install -r android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/*.apk && adb -s SOJFJJZXQ859DAP7 shell monkey -p com.minelauncher.android.poc -c android.intent.category.LAUNCHER 1`
Expected: app "MineLauncher PoC" abre e chega na tela principal do Amethyst (isso extrai os componentes: LWJGL, MioLibPatcher etc.). Depois: `adb shell ls /sdcard/Android/data/com.minelauncher.android.poc/files/` lista a pasta criada.

- [ ] **Passo 5: Gerar o patch e commitar**

```bash
android/scripts/novo-patch.sh identidade-minelauncher-poc
git add android/patches/
git commit -m "feat(android): identidade própria do app de prova (MineLauncher PoC)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Tarefa 3: Enviar o 1.21.1 do PC para o aparelho

**Arquivos:**
- Criar: `android/scripts/listar_arquivos.py`, `android/scripts/enviar-versao.sh`

**Interfaces:**
- Produz: `python3 -I android/scripts/listar_arquivos.py <dir .minecraft> <versão>` → imprime um caminho relativo por linha (relativo ao `.minecraft`), sai com código 1 e mensagem em stderr se faltar JSON, jar ou índice; `android/scripts/enviar-versao.sh [--listar] [versão] [pacote]` (padrões `1.21.1`, `com.minelauncher.android.poc`).

- [ ] **Passo 1: Criar `android/scripts/listar_arquivos.py`**

```python
"""Lista os arquivos de uma versão vanilla que o aparelho precisa.

Saída: um caminho por linha, relativo à pasta .minecraft.
Bibliotecas que não existem no PC (ex.: nativos de outro sistema) são
puladas com aviso em stderr: no Android o Amethyst usa o próprio LWJGL.
"""
import json
import os
import sys


def falhar(msg):
    print(f"erro: {msg}", file=sys.stderr)
    sys.exit(1)


def main():
    if len(sys.argv) != 3:
        falhar("uso: listar_arquivos.py <dir .minecraft> <versão>")
    mc, versao = sys.argv[1], sys.argv[2]

    json_rel = f"versions/{versao}/{versao}.json"
    jar_rel = f"versions/{versao}/{versao}.jar"
    for rel in (json_rel, jar_rel):
        if not os.path.isfile(os.path.join(mc, rel)):
            falhar(f"faltando no PC: {rel} (abra a versão uma vez no launcher de PC)")

    with open(os.path.join(mc, json_rel), encoding="utf-8") as f:
        dados = json.load(f)

    saida = [json_rel, jar_rel]

    for lib in dados.get("libraries", []):
        art = lib.get("downloads", {}).get("artifact")
        if not art or "path" not in art:
            continue
        rel = "libraries/" + art["path"]
        if os.path.isfile(os.path.join(mc, rel)):
            saida.append(rel)
        else:
            print(f"aviso: biblioteca ausente no PC, pulando: {rel}", file=sys.stderr)

    indice_id = dados["assetIndex"]["id"]
    indice_rel = f"assets/indexes/{indice_id}.json"
    if not os.path.isfile(os.path.join(mc, indice_rel)):
        falhar(f"faltando no PC: {indice_rel}")
    saida.append(indice_rel)

    with open(os.path.join(mc, indice_rel), encoding="utf-8") as f:
        objetos = json.load(f)["objects"]
    faltando = 0
    for obj in objetos.values():
        h = obj["hash"]
        rel = f"assets/objects/{h[:2]}/{h}"
        if os.path.isfile(os.path.join(mc, rel)):
            saida.append(rel)
        else:
            faltando += 1
    if faltando:
        print(f"aviso: {faltando} assets ausentes no PC", file=sys.stderr)

    log_cfg = dados.get("logging", {}).get("client", {}).get("file", {}).get("id")
    if log_cfg and os.path.isfile(os.path.join(mc, "assets/log_configs", log_cfg)):
        saida.append(f"assets/log_configs/{log_cfg}")

    print("\n".join(dict.fromkeys(saida)))


if __name__ == "__main__":
    main()
```

- [ ] **Passo 2: Conferir a listagem contra o JSON**

Run: `python3 -I android/scripts/listar_arquivos.py ~/.minecraft 1.21.1 > /tmp/lista.txt; head -3 /tmp/lista.txt; grep -c '^libraries/' /tmp/lista.txt; grep -c '^assets/objects/' /tmp/lista.txt; python3 -I -c "import json;d=json.load(open('$HOME/.minecraft/assets/indexes/17.json'));print(len({o['hash'] for o in d['objects'].values()}))"`
Expected: primeira linha `versions/1.21.1/1.21.1.json`; bibliotecas > 0 e ≤ 97; a contagem de `assets/objects` igual ao número de hashes únicos do índice (menos os avisados como ausentes).

- [ ] **Passo 3: Criar `android/scripts/enviar-versao.sh`**

```bash
#!/usr/bin/env bash
# Copia uma versão vanilla do ~/.minecraft do PC para a pasta do app no aparelho.
# Uso: android/scripts/enviar-versao.sh [--listar] [versão] [pacote]
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
LISTAR=0
if [ "${1:-}" = "--listar" ]; then LISTAR=1; shift; fi
VERSAO="${1:-1.21.1}"
PACOTE="${2:-com.minelauncher.android.poc}"
MC="${MINECRAFT_DIR:-$HOME/.minecraft}"
DESTINO="/sdcard/Android/data/$PACOTE/files/.minecraft"

LISTA="$(mktemp)"
trap 'rm -f "$LISTA"' EXIT
python3 -I "$DIR/listar_arquivos.py" "$MC" "$VERSAO" > "$LISTA"

if [ "$LISTAR" = 1 ]; then cat "$LISTA"; exit 0; fi

if ! adb get-state >/dev/null 2>&1; then
  echo "erro: nenhum aparelho no adb" >&2; exit 1
fi

# Empacota no PC e extrai no aparelho: um push só é muito mais rápido que milhares.
PACOTE_TAR="$(mktemp --suffix=.tar)"
trap 'rm -f "$LISTA" "$PACOTE_TAR"' EXIT
tar -C "$MC" -cf "$PACOTE_TAR" -T "$LISTA"
echo "== enviando $(du -h "$PACOTE_TAR" | cut -f1) para $DESTINO"
adb shell mkdir -p "$DESTINO"
adb push "$PACOTE_TAR" /data/local/tmp/minelauncher-versao.tar >/dev/null
adb shell "cd '$DESTINO' && tar -xf /data/local/tmp/minelauncher-versao.tar && rm /data/local/tmp/minelauncher-versao.tar"

# O arquivo de log do jogo também é procurado na raiz do .minecraft.
LOGCFG="$(grep '^assets/log_configs/' "$LISTA" || true)"
if [ -n "$LOGCFG" ]; then
  adb shell cp "$DESTINO/$LOGCFG" "$DESTINO/$(basename "$LOGCFG")"
fi

echo "== conferindo"
adb shell ls "$DESTINO/versions/$VERSAO"
echo "== pronto"
```

- [ ] **Passo 4: Testar o modo listar e enviar de verdade**

Run: `chmod +x android/scripts/enviar-versao.sh && android/scripts/enviar-versao.sh --listar | wc -l && android/scripts/enviar-versao.sh`
Expected: contagem igual à do Passo 2; o envio termina com `1.21.1.jar` e `1.21.1.json` listados e `== pronto`.

- [ ] **Passo 5: Commit**

```bash
git add android/scripts/
git commit -m "feat(android): script que envia uma versão do PC para o aparelho via adb

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Tarefa 4: `PocActivity` (patch 0002)

**Arquivos:**
- Criar (no vendor): `android/vendor/amethyst/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/PocActivity.java`
- Modificar (no vendor): `android/vendor/amethyst/app_pojavlauncher/src/main/AndroidManifest.xml` (nova `<activity>` logo antes de `<activity android:name=".LauncherActivity"`)
- Criar: `android/patches/0002-poc-activity.patch` (gerado)

**Interfaces:**
- Consome (do Amethyst): `Tools.DIR_HOME_VERSION`, `Tools.DIR_ACCOUNT_NEW`, `MinecraftAccount` (`username`, `profileId`, `accessToken`, `save()`), `PojavProfile.setCurrentProfile(Context, Object)`, `LauncherProfiles.load()/write()/mainProfileJson.profiles`, `MinecraftProfile` (`name`, `lastVersionId`, `pojavRendererName`), `LauncherPreferences.DEFAULT_PREF`, `LauncherPreferences.PREF_KEY_CURRENT_PROFILE`, `ContextExecutor.setActivity/clearActivity`, `MinecraftDownloader.start(Activity, Version, String, DoneListener)`, `ContextAwareDoneListener(Context, String)`.
- Produz: activity `net.kdt.pojavlaunch.PocActivity`, aceita extra `renderer` (`opengles_mobileglues` padrão, ou `vulkan_zink`).

- [ ] **Passo 1: Criar `PocActivity.java`**

```java
package net.kdt.pojavlaunch;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

import net.kdt.pojavlaunch.lifecycle.ContextAwareDoneListener;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.tasks.MinecraftDownloader;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Entrada da prova de conceito do MineLauncher: prepara conta offline e
 * perfil fixos e entrega para o fluxo normal de lançamento do Amethyst.
 *
 * <p>Pré-condições: o app já foi aberto uma vez pelo ícone normal (extrai
 * os componentes) e o 1.21.1 foi enviado com {@code enviar-versao.sh}.
 */
public class PocActivity extends Activity {

    private static final String VERSAO = "1.21.1";
    private static final String CONTA = "Dev";
    /** Chave fixa em formato UUID: o Amethyst troca chaves que não são UUID ao carregar. */
    private static final String CHAVE_PERFIL = "6d696e65-6c61-756e-6368-6572706f6301";
    private static final String EXTRA_RENDERER = "renderer";
    private static final String RENDERER_PADRAO = "opengles_mobileglues";

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        status = new TextView(this);
        status.setPadding(48, 48, 48, 48);
        setContentView(status);

        String renderer = getIntent().getStringExtra(EXTRA_RENDERER);
        if (renderer == null || renderer.isEmpty()) renderer = RENDERER_PADRAO;

        File json = new File(Tools.DIR_HOME_VERSION + "/" + VERSAO + "/" + VERSAO + ".json");
        if (!json.isFile()) {
            mostrar("Minecraft " + VERSAO + " não está no aparelho.\n"
                    + "Rode no PC: android/scripts/enviar-versao.sh");
            return;
        }

        try {
            prepararConta();
            prepararPerfil(renderer);
        } catch (Exception e) {
            mostrar("Falha ao preparar conta/perfil: " + e);
            return;
        }

        mostrar("Iniciando Minecraft " + VERSAO + " com " + renderer + "...");
        new MinecraftDownloader().start(this, null, VERSAO,
                new ContextAwareDoneListener(this, VERSAO));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // O listener de fim de download abre o jogo pela activity registrada aqui.
        ContextExecutor.setActivity(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ContextExecutor.clearActivity();
    }

    private void prepararConta() throws Exception {
        new File(Tools.DIR_ACCOUNT_NEW).mkdirs();
        MinecraftAccount conta = new MinecraftAccount();
        conta.username = CONTA;
        conta.accessToken = "0"; // "0" = conta local para o Amethyst
        conta.profileId = UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + CONTA).getBytes(StandardCharsets.UTF_8)).toString();
        conta.selectedVersion = VERSAO;
        conta.save();
        PojavProfile.setCurrentProfile(this, CONTA);
    }

    private void prepararPerfil(String renderer) {
        LauncherProfiles.load();
        MinecraftProfile perfil = new MinecraftProfile();
        perfil.name = "MineLauncher PoC " + VERSAO;
        perfil.lastVersionId = VERSAO;
        perfil.pojavRendererName = renderer;
        LauncherProfiles.mainProfileJson.profiles.put(CHAVE_PERFIL, perfil);
        LauncherProfiles.write();
        LauncherPreferences.DEFAULT_PREF.edit()
                .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, CHAVE_PERFIL)
                .apply();
    }

    private void mostrar(String texto) {
        android.util.Log.i("MineLauncherPoC", texto);
        runOnUiThread(() -> status.setText(texto));
    }
}
```

- [ ] **Passo 2: Registrar no manifest**

Inserir antes de `<activity android:name=".LauncherActivity"`:

```xml
        <!-- MineLauncher PoC: segundo ícone que abre direto o 1.21.1 -->
        <activity
            android:name=".PocActivity"
            android:label="MineLauncher PoC"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
```

- [ ] **Passo 3: Compilar**

Run: `cd android/vendor/amethyst && ./gradlew --no-daemon :app_pojavlauncher:assembleDebug 2>&1 | tail -5`
Expected: `BUILD SUCCESSFUL`. Se o compilador apontar um campo/método inexistente, conferir a assinatura real no arquivo do Amethyst citado em "Interfaces" e ajustar só a `PocActivity`.

- [ ] **Passo 4: Instalar e testar a pré-condição de erro**

Run: `adb install -r android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/*.apk && adb shell mv /sdcard/Android/data/com.minelauncher.android.poc/files/.minecraft/versions/1.21.1 /sdcard/Android/data/com.minelauncher.android.poc/files/.minecraft/versions/_1.21.1 && adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.PocActivity && sleep 3 && adb logcat -d -s MineLauncherPoC | tail -2; adb shell mv /sdcard/Android/data/com.minelauncher.android.poc/files/.minecraft/versions/_1.21.1 /sdcard/Android/data/com.minelauncher.android.poc/files/.minecraft/versions/1.21.1`
Expected: log `Minecraft 1.21.1 não está no aparelho.`

- [ ] **Passo 5: Gerar o patch e commitar**

```bash
android/scripts/novo-patch.sh poc-activity
git add android/patches/
git commit -m "feat(android): PocActivity que abre direto o 1.21.1 com conta offline

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Tarefa 5: Rodar S1–S3 (e S4) no aparelho

Exige o usuário segurando o celular. O executor dispara e lê os logs; o usuário confirma o que vê na tela.

- [ ] **Passo 1: Limpar log e abrir com MobileGlues**

Run: `adb logcat -c && adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.PocActivity`

- [ ] **Passo 2: S1 — a JVM subiu?**

Run (depois de ~20 s): `adb shell cat /sdcard/Android/data/com.minelauncher.android.poc/files/latestlog.txt | head -40`
Expected: linhas da JVM/Minecraft (ex.: `Setting user: Dev`, `Backend library: LWJGL`). Se o arquivo não existir, procurar: `adb shell find /sdcard/Android/data/com.minelauncher.android.poc/files -name 'latestlog*'`.

- [ ] **Passo 3: S2 — tela de título** (usuário confirma) e conferir `grep -i "GL_RENDERER\|OpenGL" latestlog.txt`.

- [ ] **Passo 4: S3 — criar mundo pelo toque, abrir F3, anotar FPS parado e andando** (usuário informa).

- [ ] **Passo 5 (opcional): S4 com Zink**

Run: `adb shell am force-stop com.minelauncher.android.poc && adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.PocActivity --es renderer vulkan_zink` e repetir Passos 2–4.

- [ ] **Passo 6: Guardar os logs**

Run: `mkdir -p android/resultados && adb pull /sdcard/Android/data/com.minelauncher.android.poc/files/latestlog.txt android/resultados/latestlog-mobileglues.txt` (e `-zink` se houve S4). Estes arquivos **não** são commitados (adicionar `resultados/` ao `android/.gitignore`).

---

### Tarefa 6: README e relatório

**Arquivos:**
- Criar: `android/README.md`
- Criar: `docs/superpowers/specs/2026-12-17-android-fase0-resultado.md`
- Modificar: `android/.gitignore` (adicionar `resultados/`)

- [ ] **Passo 1: Escrever `android/README.md`** com: pré-requisitos (SDK em `~/android-sdk`, NDK `27.3.13750724`, Java 21, `adb`, depuração USB), comandos na ordem (`preparar.sh`, `./gradlew :app_pojavlauncher:assembleDebug`, `adb install`, abrir uma vez pelo ícone normal, `enviar-versao.sh`, abrir "MineLauncher PoC"), como trocar para Zink (`am start ... --es renderer vulkan_zink`), onde fica o log, aviso de licença (Amethyst LGPL-3, commit em `AMETHYST_COMMIT`, nossas mudanças em `patches/`), e a seção "Problemas conhecidos" com o que apareceu nas Tarefas 1–5.

- [ ] **Passo 2: Escrever o relatório** com uma tabela S1–S4 (passou/falhou + evidência: trecho de log ou FPS), os números da Tarefa 0a lado a lado, problemas encontrados e a recomendação para a fase 1.

- [ ] **Passo 3: Commit**

```bash
git add android/README.md android/.gitignore docs/superpowers/specs/2026-12-17-android-fase0-resultado.md
git commit -m "docs(android): README da prova de conceito e relatório da fase 0

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```
