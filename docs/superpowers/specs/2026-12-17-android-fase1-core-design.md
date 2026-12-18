# Fase 1 — Separar o `core` do launcher de PC

**Data:** 2026-12-17
**Status:** aprovado (o usuário autorizou seguir sem nova confirmação; decisões registradas aqui)
**Roteiro:** issue #2

## Objetivo

Isolar num módulo `core` a lógica que o app Android vai reaproveitar:
versões, loaders, mods, modpacks, contas e montagem de argumentos. O
launcher de PC continua funcionando igual, com o mesmo jar
`minecraft-launcher.jar` (o auto-update depende desse nome).

## Decisão: Maven multi-módulo, não Gradle

O plano geral falava em migrar tudo para Gradle. Revendo o build do PC,
isso exigiria refazer o fat jar (shade), as variantes do JavaFX por sistema,
o CI e o jpackage, sem ganho para o usuário do PC. Por isso:

- O PC continua em **Maven**, agora com um pom pai e dois módulos:
  `core` e `desktop`.
- O Android (Gradle) vai compilar o mesmo `core/src/main/java` por uma
  configuração Gradle pequena que aponta para essa pasta. Isso entra na
  fase 2, junto com o app.
- Custo: as versões das dependências do `core` (OkHttp, Gson, SLF4J)
  aparecem em dois lugares (pom do `core` e build Gradle do Android). É
  pouco e fica documentado.

## Regras do `core`

- Compilado com `--release 17` (o Android desaçucara Java 17; Java 21
  não é garantido).
- Proibido importar: `javafx.*`, `java.awt.*`, `javax.swing.*`,
  `javax.imageio.*`, `java.net.http.*`, e qualquer
  `com.minelauncher.ui.*` ou `com.minelauncher.settings.*`. Um teste no
  próprio `core` varre os fontes e falha se alguma dessas aparecer.
- Dependências permitidas: OkHttp, Gson, SLF4J (API). Nada de Guice,
  Logback, JNA.
- Os pacotes Java **não mudam** (`com.minelauncher.launcher`,
  `.models` etc.): o arquivo só muda de módulo. Isso evita mexer em
  imports no `desktop`.

## Divisão em PRs

| PR | Conteúdo |
|---|---|
| **1a** | pom pai + módulos `core` e `desktop`; move para o `core` as classes que já são puras e seus testes; regra de imports; scripts e CI apontando para `desktop/target/` |
| **1b** | desacoplar e mover `VersionManager` e `ModManager` (leem threads/URLs e mandam erros por uma interface `CoreConfig`, em vez do `SettingsManager` e do `ErrorReporter`; no PC, `DesktopCoreConfig`), `MicrosoftAuth` (troca `java.net.http` por OkHttp) e as que dependiam do `VersionManager`: `GameLauncher`, `LibraryVerifier`, `NativesExtractor` |

### Classes que vão para o `core` na 1a

`auth/OfflineAuth`, `launcher/{DownloadManager, GameLauncher, HttpClient,
JavaDetector, JavaRequirement, LibraryVerifier, NativesExtractor,
ProcessSpawner}`, `models/*`, `mods/ModpackMetadata`,
`profiles/ProfileManager`, `skin/{BoxGeometry, SkinLayout, OfflineSkinPack,
SkinUpload}`, `utils/{AppConstants, FileUtils, JsonUtils, ModpackNameResolver,
PlatformUtil, ProfilePaths}`.

Se alguma delas não compilar no `core` (dependência escondida ou recurso
de Java 21), ela fica no `desktop` e vai para a lista da 1b.

## Critérios de pronto (1a)

- `mvn -B verify` na raiz passa, com o mesmo número de testes que antes
  da mudança (nenhum teste perdido na mudança de pasta).
- `desktop/target/minecraft-launcher.jar` gerado, com `Main-Class:
  com.minelauncher.Main` e as classes do `core` dentro.
- `build.sh`, `launcher.sh`, `launcher.bat` e o CI apontam para o novo
  caminho do jar.
- O teste de imports proibidos existe e passa.
