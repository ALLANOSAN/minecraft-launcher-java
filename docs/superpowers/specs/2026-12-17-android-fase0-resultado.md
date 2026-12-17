# Fase 0 — Resultado da prova de conceito

**Data:** 2026-12-17
**Aparelho:** POCO X7 Pro, Android 16 (API 36), Mali-G720 MC7 (driver r49p1), 12 GB, arm64-v8a
**Jogo:** Minecraft Java 1.21.1, conta offline `Dev`
**Base:** Amethyst-Android no commit `9423d6054115767b56de7ed0b83ed18fc1eba3c2`, com 3 patches nossos

## Resultado

Os quatro critérios passaram. O caminho "Amethyst como base" funciona no aparelho com desempenho bom.

| # | Critério | Resultado | Evidência |
|---|---|---|---|
| S1 | JVM 21 sobe no app | Passou | Runtime External-21 baixado pelo Amethyst para `/data/user/0/com.minelauncher.android.poc/runtimes/External-21`; RAM alocada 2048 MB. No log do jogo (`latestlog-mobileglues.txt`): `JAVA_HOME=/data/user/0/com.minelauncher.android.poc/runtimes/External-21` e pilhas de exceção com frames `java.base/...` (código da JVM rodando) |
| S2 | Tela de título do 1.21.1 | Passou | Renderizada com MobileGlues: "Graphics device: ARM Mali-G720 MC7 (OpenGL ES 3)" |
| S3 | Mundo novo carrega e renderiza | Passou | Mundo `snowy_plains` criado pelo toque; F3: **121 fps**, gráficos fast, fancy clouds, servidor integrado 4,3 ms/tick |
| S4 | Mesmo com Zink (opcional) | Passou | Renderer interno `opengles3_desktopgl_zink_kopper`, "zink (Mali-G720 MC7)", OpenGL 4.6 Compatibility Profile, Mesa 23.0.4: **74 fps**, GPU 51% |

Evidências (não versionadas, em `android/resultados/`): `latestlog-mobileglues.txt`, `latestlog-zink.txt`, `mundo-mobileglues.png`, `mundo-zink.png`.

## Tarefa 0a (Amethyst oficial)

Não foi executada como planejada. O Amethyst oficial 1.1.7 foi instalado e recebeu o 1.21.1, mas só permite criar conta local se já existir uma conta Microsoft com o jogo ("No Minecraft Account Found"), e o login Microsoft exige o usuário. Por isso S2 a S4 foram medidos direto no nosso app (0b). A trava existe só na interface (`LocalLoginFragment`, `MainMenuFragment`); a `PocActivity` não passa por ela. Não há números da 0a para comparar.

## Observações

- **Triângulos:** logo depois de entrar no mundo, alguns blocos de neve perto do jogador aparecem como triângulos (metade da face faltando), com os dois renderizadores. Numa cena seguinte com MobileGlues o terreno estava normal. A causa não foi investigada.
- **Aviso do Zink:** no log, a Mali-G720 não suporta `fillModeNonSolid` e `shaderClipDistance` (requisitos base do Zink); o log diz que "pode haver renderização incorreta". O Zink rodou a 74 fps, contra 121 fps do MobileGlues.
- **Entrada:** `adb shell input keyevent KEYCODE_F3` funcionou, então eventos de tecla chegam ao jogo.
- O erro "Couldn't connect to realms" no log é esperado com conta offline.

## Problemas encontrados

- A primeira tentativa de lançamento falhou com "Failed to autopick runtime!": com conta local, o `MinecraftDownloader` do Amethyst não instala o JRE. Corrigido no patch 0003 (a `PocActivity` chama `NewJREUtil.installNewJreIfNeeded` antes).
- O build exige JDK 8 completo para o módulo MioLibPatcher (toolchain do Gradle). Solução: Temurin 8 em `~/.jdks` e `org.gradle.java.installations.paths` em `~/.gradle/gradle.properties`.
- O NDK exigido é o `27.3.13750724`.
- O build regrava jars e arquivos `version` rastreados em `app_pojavlauncher/src/main/assets/components`; o `novo-patch.sh` exclui essa pasta do `git add`.
- O JSON do 1.21.1 salvo pelo launcher de PC não tem `path` nas bibliotecas; o `listar_arquivos.py` deriva do URL.
- O `preparar.sh` aborta se `vendor/.git` existir sem a tag `poc-base`; apagar `android/vendor` resolve.
- Girar a tela na `PocActivity` a recria e dispara o lançamento de novo.

## Recomendação para a fase 1

Seguir para a fase 1 (separar o core do launcher de PC em módulo Gradle). A prova de conceito está validada.

Pendências a levar:

1. Investigar os triângulos nos blocos de neve.
2. Testar com mods (Forge 1.20.1) antes de investir no Vulkan nativo.
3. Decidir se a `PocActivity` vira a base da nossa Activity de lançamento ou se começamos a podar o Amethyst.
