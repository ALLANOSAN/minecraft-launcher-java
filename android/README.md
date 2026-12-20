# MineLauncher Android

App Android do MineLauncher: as telas são nossas (`android/app`) e o motor
(JVM no Android, renderizadores, controles de toque) é o do Amethyst-Android.
A lógica de versões, mods e contas é o `core`, o mesmo do launcher de PC
(`android/core-gradle` o compila para o Android).

## Onde fica cada coisa

- `android/app/src/main`: nosso código (`com.minelauncher.android`) e recursos
  (`res/`, todos com prefixo `ml_`). Entra no build como pasta extra do módulo
  `app_pojavlauncher` do Amethyst, porque as telas chamam o motor.
- `android/app/src/test`: testes JUnit 4 do nosso código (rodam sem aparelho).
- `android/core-gradle`: compila `core/src/main/java` (Java 17) para o app.
  O `Nucleo` do app usa o `ProfileManager` e o `VersionManager` do core na
  `.minecraft` do motor, com o mesmo arquivo de perfis do PC
  (`mine_launcher_profiles.json`).
- `android/patches`: as mudanças no Amethyst (lista abaixo).
- `android/vendor/amethyst`: o Amethyst no commit fixo, com os patches (não versionado).

As contas (offline e Microsoft, com os tokens) ficam em
`ml_contas.json` na pasta privada do app (`Tools.DIR_DATA`), fora da
`.minecraft` que outros apps conseguem ler.

O app aceita a partir do Android 8. Nosso código usa sintaxe Java 8, porque o
módulo do Amethyst compila com fonte 1.8. O `core` já chega compilado em Java 17.

---

Abaixo, o histórico da prova de conceito (fase 0b), que continua valendo para
montar e instalar o app.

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

4. Abra o app pelo ícone "MineLauncher" (o único). A primeira tela pede a
   permissão de armazenamento, extrai o motor, cria a pasta de dados em
   `/sdcard/Android/data/com.minelauncher.android.poc` e abre a nossa tela.
5. Instale uma versão pela tela **Versões** do app (lista oficial da Mojang;
   instalar cria o perfil e o deixa ativo). Também dá para criar um perfil vazio
   em **Início → Novo perfil**. Opcional, para testes: enviar o 1.21.1 do PC:

```bash
android/scripts/enviar-versao.sh --listar   # só mostra o que seria copiado
android/scripts/enviar-versao.sh            # copia (padrão: 1.21.1)
```

Se o `adb` enxergar o aparelho duas vezes (cabo e Wi-Fi), indique qual:
`ANDROID_SERIAL=<serial> android/scripts/enviar-versao.sh`.

6. Toque em **JOGAR**. Ao sair do jogo pelo menu, o app volta para a nossa tela.
   A `PocActivity` da prova continua acessível pelo adb, para testes:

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
- `0004-build-core-e-app.patch`: minSdk 26, módulo `:core-gradle`, pastas de
  `android/app` no build, JUnit 4, sem o `gson-2.8.6.jar` local (o core usa o 2.10.1)
- `0005-entrada-minelauncher.patch`: o ícone "MineLauncher" abre a nossa
  `MainActivity`; a `PocActivity` sai do menu de apps; a mensagem de erro do
  jogo volta para o launcher
- `0006-jogar-e-volta-ao-launcher.patch`: a `PocActivity` usa o
  `LancadorDoJogo`; a saída normal do jogo (código 0) também passa pela
  `ExitActivity`, que reabre o launcher (o motor encerra o processo do
  launcher quando o jogo abre)
- `0007-memoria-minima.patch`: `-Xms` vem da preferência `ml_ram_minima`
  (memória mínima do perfil), não mais igual ao `-Xmx`, para o G1 devolver
  memória ao sistema; a `PocActivity` lança por um `LaunchProfile`
- `0008-minecraft-26-vulkan.patch`: Minecraft 26.3+ no motor — janela SDL
  única (o MC pede janelas extras invisíveis e o Android só aceita uma),
  substitutos das funções `spv*` que a LWJGL 3.4.3 exige do `libshaderc`, e a
  ponte Vulkan (`native_hooks/vulkan_ponte.c`) que entrega
  `VK_EXT_vertex_attribute_divisor` usando a `VK_KHR_` do driver
- `0011-java-exato.patch`: `NewJREUtil.tryDownloadRuntime` público, para o
  launcher baixar o Java exato que a versão pede (o motor sozinho aceitaria
  qualquer Java mais novo já instalado)
- `0010-poc-conta-offline.patch`: a `PocActivity` lança com uma conta
  offline (`GameProfile` do core)
- `0009-minecraft-26-tela.patch`: SDL só em paisagem e swapchain Vulkan sem
  pré-rotação (o compositor do Android gira a imagem)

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
