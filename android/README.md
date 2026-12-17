# MineLauncher Android — prova de conceito (fase 0b)

Prova de que o Minecraft Java 1.21.1 roda num app Android nosso, com JVM 21 e
MobileGlues (ou Zink). A base é o Amethyst-Android; o código dele não entra
neste repositório: só o commit fixo (`AMETHYST_COMMIT`) e as nossas mudanças
(`patches/`).

Resultado da prova: `docs/superpowers/specs/2026-12-17-android-fase0-resultado.md`.

## Pré-requisitos

- Android SDK em `~/android-sdk` (ou `ANDROID_HOME`)
- NDK `27.3.13750724`: `sdkmanager --install "ndk;27.3.13750724"`
- Java 21 para rodar o Gradle
- JDK 8 completo (o módulo MioLibPatcher usa toolchain Java 8): Temurin 8 em
  `~/.jdks` e, em `~/.gradle/gradle.properties`, a linha
  `org.gradle.java.installations.paths=/home/<usuário>/.jdks/jdk8u514-b01`
  (o caminho depende de onde você extraiu o JDK 8; o usado na prova foi o
  Temurin 8u514). Download pela API da Adoptium:
  `https://api.adoptium.net/v3/binary/latest/8/ga/linux/x64/jdk/hotspot/normal/eclipse`
- `adb` e depuração USB ligada no aparelho
- A versão 1.21.1 instalada no `~/.minecraft` do PC (pelo launcher de PC)

Aparelho testado: POCO X7 Pro (Android 16, Mali-G720, arm64-v8a).

## Passo a passo

Todos os comandos desta seção partem da raiz do repositório. O build roda em
subshell (`( ... )`), então o terminal não muda de diretório.

```bash
# 1. Clona o Amethyst no commit fixo e aplica os patches (em android/vendor)
android/scripts/preparar.sh

# 2. Compila o APK de debug
(cd android/vendor/amethyst && ./gradlew --no-daemon :app_pojavlauncher:assembleDebug)

# 3. Instala
adb install -r android/vendor/amethyst/app_pojavlauncher/build/outputs/apk/debug/app_pojavlauncher-debug.apk
```

4. Abra o app uma vez pelo ícone do launcher do Amethyst. Isso cria as pastas
   do app e a pasta de dados em `/sdcard/Android/data/com.minelauncher.android.poc`.
   Atenção: no build debug os dois ícones (o do launcher do Amethyst e o da
   prova) têm o mesmo nome, "MineLauncher PoC".
5. Envie o 1.21.1 do PC para o aparelho:

```bash
android/scripts/enviar-versao.sh --listar   # só mostra o que seria copiado
android/scripts/enviar-versao.sh            # copia (padrão: 1.21.1)
```

6. Abra a prova (ícone da prova, ou direto pelo adb, que é a forma garantida):

```bash
adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.PocActivity
```

Na primeira vez o Amethyst baixa o JRE 21 (cerca de 28 MB), então precisa de
internet. A conta é offline, com o nome `Dev`.

### Trocar para Zink

O padrão é `opengles_mobileglues`. Para o Zink:

```bash
adb shell am start -n com.minelauncher.android.poc/net.kdt.pojavlaunch.PocActivity --es renderer vulkan_zink
```

### Log e evidências

O log do jogo fica em
`/sdcard/Android/data/com.minelauncher.android.poc/files/latestlog.txt`:

```bash
adb shell cat /sdcard/Android/data/com.minelauncher.android.poc/files/latestlog.txt
mkdir -p android/resultados
adb pull /sdcard/Android/data/com.minelauncher.android.poc/files/latestlog.txt android/resultados/
```

`android/resultados/` está no `.gitignore`.

### Mexer nos patches

Depois de editar algo em `android/vendor/amethyst`, gere um novo patch com
`android/scripts/novo-patch.sh <nome>`. Para recomeçar do zero, rode
`preparar.sh` de novo.

## Patches

- `0001-identidade-minelauncher-poc.patch`: pacote e nome do app
- `0002-poc-activity.patch`: `PocActivity` (conta offline, perfil 1.21.1, renderizador)
- `0003-poc-instala-jre.patch`: a `PocActivity` instala o JRE antes de lançar

## Licença

O Amethyst-Android é LGPL-3.0. A base é o commit em `AMETHYST_COMMIT`
(`9423d6054115767b56de7ed0b83ed18fc1eba3c2`, de
https://github.com/AngelAuraMC/Amethyst-Android) e todas as nossas mudanças
estão em `patches/`, que são o código de origem das alterações.

## Problemas conhecidos

- O build exige um JDK 8 completo (ver pré-requisitos).
- O build regrava jars e arquivos `version` rastreados em
  `app_pojavlauncher/src/main/assets/components`. O `novo-patch.sh` ignora
  essa pasta; mudança nossa nela nunca entraria num patch.
- O JSON do 1.21.1 salvo pelo launcher de PC não tem `path` nas bibliotecas;
  o `listar_arquivos.py` deriva o caminho da URL.
- O `preparar.sh` aborta se `vendor/.git` existir sem a tag `poc-base` (clone
  interrompido). Apague `android/vendor` e rode de novo.
- Com conta local o Amethyst não instala o JRE sozinho ("Failed to autopick
  runtime!"); o patch 0003 resolve.
- O Amethyst oficial só deixa criar conta local se já houver conta Microsoft
  com o jogo. A `PocActivity` não passa por essa trava (ela está só na interface).
- Girar a tela na `PocActivity` a recria e dispara o lançamento de novo.
- Blocos de neve aparecem como triângulos logo ao entrar no mundo (ver relatório).
- No log aparece "Couldn't connect to realms": esperado com conta offline.
