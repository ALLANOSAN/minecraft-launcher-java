# Fase 2 — App Android próprio (esqueleto)

**Data:** 2026-12-18
**Status:** aprovado em conversa (partes 1 e 2); este documento registra as decisões
**Roteiro:** issue #2 — "Fase 2: esqueleto do app próprio: telas, conta Microsoft, download do Java 8/17/21"

## Objetivo

Trocar a interface do Amethyst por um app nosso, com **todas as telas do
launcher de PC**, usando o Amethyst só como motor (JVM no Android,
renderizadores, controles de toque). A lógica por trás das telas vem do
`core`, a mesma do PC.

## Decisões

| Tema | Decisão | Motivo |
|---|---|---|
| Base | Amethyst no commit fixo (`android/AMETHYST_COMMIT`), só como motor | O motor é a parte difícil e já roda a 121 fps no POCO X7 Pro (fase 0) |
| Telas | As mesmas do PC: Início, Versões, Mods e modpacks, Resource packs, Mundos, Screenshots, Aparência (skin), Configurações, mais conta e o código do login Microsoft | Pedido do usuário |
| Tecnologia das telas | Java + layouts XML | Uma linguagem só no projeto (core, PC e Amethyst são Java) |
| Android mínimo | 8.0 (API 26) | Cobre quase todos os aparelhos; exige trocar no `core` as poucas chamadas Java 11+ que o Android 8 não tem |
| Orientação | Paisagem, como o jogo | O layout do PC (barra lateral + área + barra de jogar) cabe deitado |
| Pacote | `com.minelauncher.android.poc` até a versão final | Nunca ter dois apps instalados no celular |
| Desempenho | Requisito de todas as fases; ver `docs/research/2026-12-18-desempenho-minecraft-android.md` | Pedido do usuário: "o mais otimizado possível" |

## Spike do build (feito em 2026-12-18)

O Amethyst usa Gradle 9.6.1, plugin Android 9.3.1 e compileSdk 37. O JDK 8
só é exigido pelo módulo `MioLibPatcher`. Num teste descartável, o `core`
foi compilado como módulo `java-library` (Java 17) dentro do build do
Amethyst, entrou no APK e rodou no POCO X7 Pro:

| Teste | Resultado |
|---|---|
| Manifest da Mojang (OkHttp, Gson) | 936 versões |
| `getVersionDetail("1.21.1")` (`Files.readString/writeString`) | 97 bibliotecas |
| `ModManager.searchModrinth("sodium")` | 3 resultados, o primeiro é o Sodium |

Ajustes encontrados:

1. O `build.gradle` raiz do Amethyst manda o jar de **todo** subprojeto para
   `assets/components/` (são componentes que o motor extrai). O módulo do
   `core` precisa sair dessa regra.
2. O app traz `libs/gson-2.8.6.jar`, que conflita com o Gson 2.10.1 do
   `core`. O jar local sai e o app passa a usar o 2.10.1 (compatível com o 2.8).
3. Funções como `Files.readString` só existem em Androids recentes. Com
   mínimo no Android 8, essas chamadas são trocadas no `core` por
   equivalentes, sem mudar o comportamento no PC.

## Arquitetura

```text
Mine2/
├── core/                      # lógica (Maven no PC); o Android compila os mesmos fontes
├── desktop/                   # launcher de PC (JavaFX)
└── android/
    ├── app/src/main/          # NOSSO código: java/, res/ (telas, tema, ícones)
    ├── core-gradle/build.gradle   # java-library que compila ../../core/src/main/java
    ├── patches/0004..0006     # ligam app/ e core-gradle/ ao build do Amethyst
    └── vendor/amethyst/       # motor (não versionado; preparar.sh clona e aplica patches)
```

**Por que o nosso código não é um módulo próprio:** as telas precisam chamar o
motor (`Tools`, `MinecraftDownloader`, `LauncherProfiles`, `NewJREUtil`), que
mora no módulo de aplicativo do Amethyst, e um módulo não pode depender de um
aplicativo. Então `android/app/src/main/java` e `res` entram como pastas
extras de código do `app_pojavlauncher` (`sourceSets`). O código continua
inteiro no nosso repositório, e o patch no Amethyst fica pequeno.

**Os patches 0004 a 0006 fazem:**

- `settings.gradle`: inclui `:core-gradle` apontando para `android/core-gradle`.
- `build.gradle` raiz: tira `core-gradle` da regra que copia jars para os assets.
- `app_pojavlauncher/build.gradle`: `minSdkVersion 26`; `compileOptions`
  continua em Java 8 (o motor tem classes em `dalvik.annotation.*`, que não
  compilam com fonte Java 9+; o core já chega compilado em Java 17); `sourceSets` com `android/app/src/main/java` e `res`;
  `implementation project(':core-gradle')`; remove o `gson-2.8.6.jar` local.
- `AndroidManifest.xml`: declara a nossa `MainActivity`, deitada; tira a
  `PocActivity` do menu de apps (continua acessível pelo `adb`, para testes).
- `TestStorageActivity.exit()`: abre a nossa `MainActivity` em vez da
  `LauncherActivity` do Amethyst. Ela continua sendo a entrada do app: pede a
  permissão de armazenamento e extrai os componentes do motor antes de chegar
  às nossas telas. O ícone do celular passa a se chamar "MineLauncher".
- `ExitActivity`: ao fechar a mensagem de erro do jogo, abre a nossa
  `MainActivity` em vez de deixar o app vazio.

O `core-gradle` compila com `release 17` e depende de OkHttp 4.12.0,
Gson 2.10.1 e slf4j-api 2.0.11, as mesmas versões do `core/pom.xml`.

## Interface (2a)

```text
┌──────────────────────────────────────────────────────────┐
│ MINELAUNCHER                               [conta ⋮]     │  barra do topo
├────┬─────────────────────────────────────────────────────┤
│ ⌂  │                                                     │
│ ⬡  │                                                     │
│ 🔧 │          área da tela escolhida                     │
│ ≋  │                                                     │
│ 💾 │                                                     │
│ 📷 │                                                     │
│ 👤 │                                                     │
│ ⚙  │                                                     │
├────┴─────────────────────────────────────────────────────┤
│ PERFIL ATIVO [1.21.1           ▾]              [ JOGAR ] │  barra de jogar
└──────────────────────────────────────────────────────────┘
```

- **Barra lateral:** 72 dp, os mesmos 8 itens e ícones do PC, na mesma ordem;
  Configurações embaixo. Os ícones do PC (`SVGPath` em `main.fxml`) viram
  vector drawables com o mesmo `pathData`.
- **Cores:** os tokens de `desktop/src/main/resources/css/dark-theme.css`
  viram `res/values/colors.xml` com os mesmos nomes (`obsidian` #0B0F10,
  `deepslate` #121819, `basalt` #17201F, `seam` #1A2424, `quartz` #DCE6E4,
  `clay` #9AB0AC, `gravel` #6A7E7B, `sculk` #1DE0C9, `torch` #F0A868,
  `magma` #E06C5A etc.). O item ativo e o JOGAR usam `sculk`.
- **Textos:** os do PC, em `res/values/strings.xml`.
- **Navegação:** cada item troca um Fragment na área central; o estado (qual
  tela está aberta) sobrevive a girar a tela e a voltar do jogo.
- **Na 2a**, cada tela mostra o título e o subtítulo do PC. O JOGAR abre a
  1.21.1 pelo motor, com conta offline, como a `PocActivity` faz hoje.

## Desempenho do launcher

- O motor roda o jogo num **processo separado** (`MainActivity` do Amethyst em
  `android:process=":game"`; o app é `":launcher"`). Quando o jogo abre, o
  `ContextAwareDoneListener` **encerra o processo do launcher**
  (`killProcess`). Durante o jogo só existe o processo do jogo; isso fica como
  está, por ser o melhor para o desempenho.
- Por isso, ao sair do jogo, não há tela para onde voltar. O patch 0006 faz
  a armadilha de saída do motor (`stdio_is.c`) chamar a `ExitActivity`
  **também com código 0**. Com código 0, ela só reabre a nossa `MainActivity`;
  com código diferente de 0, mostra o erro e, ao fechar, reabre a
  `MainActivity`. O caminho em que a JVM termina sem `System.exit`
  (`JREUtils`) faz o mesmo.
- Nada de bibliotecas pesadas na interface: só AndroidX que o Amethyst já traz.
- Trabalho de rede e disco fora da thread de UI.
- O ajuste de JVM e renderizador vem da pesquisa de desempenho e entra nas
  fases 6 e 7; a 2a não muda os argumentos do motor.

## Divisão em PRs

| PR | Conteúdo |
|---|---|
| **2a** (#6, feito) | patches 0004 a 0006 + `core-gradle` + `core` compatível com Android 8 + `MainActivity` com barra do topo, barra lateral, telas vazias com título e subtítulo, tema do PC e JOGAR abrindo a 1.21.1 |
| **2b** | Início, Versões (só vanilla) e Configurações pelo `core`; perfil ativo na barra de jogar; **criar perfil vazio** (nome + versão) para pôr mods depois; `-Xms` de 512 MB |
| **2c** | Conta: offline e Microsoft (código de dispositivo do `MicrosoftAuth`, abrir `microsoft.com/link` por Intent) |
| **2d** | Download automático do Java 8, 17 ou 21 pela versão do jogo |
| **2e** | Mundos, Screenshots e Resource packs do perfil ativo (listar, abrir, apagar; backup dos mundos) |
| **2f** | Mods e modpacks: busca no Modrinth e no CurseForge e instalação pelo `core` |
| **2g** | Aparência: skin, com visualizador |

Decisão de 2026-12-20 (modelo de perfil): o **perfil é uma "caixa" com
nome**. Ele nasce sem versão; a tela Versões instala (ou "usa", se já
baixada) a versão **no perfil ativo**, pedindo confirmação se ele já tinha
outra; os mods (2f) e os loaders (fase 4) também entram no perfil ativo. O
JOGAR abre a versão do perfil com os mods dele e fica desabilitado em perfil
sem versão. Sem nenhum perfil, instalar uma versão cria um com o nome dela.
No PC continua o modelo antigo (instalar cria perfil com o nome da versão).

Decisão de 2026-12-20 (contas): **cada conta tem os seus perfis**. O arquivo
de perfis fica em `.minecraft/contas/<uuid>/` e cada perfil em
`contas/<uuid>/profiles/<nome>` (mundos, mods, configurações). Trocar de
conta troca a lista; conta nova começa vazia. Versões, bibliotecas e assets
continuam compartilhados na `.minecraft`. Os perfis anteriores foram
migrados para a conta que estava ativa.

Decisão de 2026-12-18: o usuário quer **todas as telas funcionando ainda na
fase 2** e a criação de perfil vazio (no PC, só modpack cria perfil). O
**Forge e os outros loaders** ficam na fase 4: instalar um loader no celular é
rodar o instalador dele dentro do motor (`JavaGUILauncherActivity`), não um
processo Java como no PC. Até lá, os perfis são vanilla.

## Compatibilidade do `core` com o Android 8

- **Barreira automática:** o teste `ApisAndroid8Test`, no próprio `core`, no
  estilo do `ImportsProibidosTest`, falha se aparecer `Files.readString`,
  `Files.writeString` ou `transferTo`. São as únicas APIs Java 9+ do `core`
  que o Android 8 não tem e que o compilador do Android não adapta
  (`isBlank`, `List.of` e afins ele adapta). Roda no `mvn verify`, então vale
  também para o PC.
- O lint do Android não analisa o `java-library` do core (verificado na 2a),
  então o teste é a única barreira.
- As trocas no `core` (ex.: `Files.readString` → leitura por
  `Files.readAllBytes` + `new String(..., UTF_8)`) não mudam o comportamento.
  Os 164 testes do Maven continuam passando.

## Testes

- `core`: `mvn -B clean verify` continua passando (164 testes ou mais).
- App: testes de unidade (JUnit, sem aparelho) na lógica que não depende de
  tela, como a escolha de tela e o estado da navegação.
- Build: `./gradlew :app_pojavlauncher:assembleDebug lintDebug` sem `NewApi`.
- Manual, feito pelo usuário no POCO X7 Pro: abrir pelo ícone, navegar pelos
  8 itens, girar ou voltar sem perder a tela, JOGAR abre a 1.21.1, sair do jogo
  volta ao launcher.

## Critérios de pronto (2a)

- Um ícone só no celular, "MineLauncher", que abre a nossa tela.
- As 8 telas navegáveis, com as cores e os ícones do PC.
- JOGAR abre a 1.21.1 com MobileGlues e conta offline; ao sair do jogo,
  o launcher volta.
- `preparar.sh` aplica os 4 patches num clone limpo e o build passa.
- `mvn -B clean verify` passa.
