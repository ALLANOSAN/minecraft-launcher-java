# Fase 0 — Prova de conceito do MineLauncher Android

**Data:** 2026-12-17
**Status:** design aguardando revisão
**Plano geral:** monorepo `core` + `desktop` + `android`, fases 0 a 7 (ver conversa de 2026-12-17)

## Objetivo

Provar que dá para, dentro de um app Android nosso, subir uma JVM 21 e
renderizar o Minecraft Java vanilla **1.21.1** usando o **MobileGlues**, no
aparelho de teste.

Tudo nas fases seguintes depende disso. Se a fase 0 falhar, o plano muda
antes de qualquer refatoração do launcher de PC.

## Aparelho de teste

- Poco X7 Pro — Dimensity 8400-Ultra, GPU Mali-G720 MC7, arm64
- Acesso via `adb` (depuração USB ligada)

## Critérios de sucesso

| # | Critério | Como verificar |
|---|---|---|
| S1 | A JVM 21 sobe dentro do app | Log do app mostra a versão do Java e roda um `main` de teste |
| S2 | A tela de título do 1.21.1 aparece renderizada | Visual no aparelho + log sem erro de GL |
| S3 | Um mundo novo carrega e renderiza | Criar mundo pelo toque, ver o mundo, abrir o F3 e anotar o FPS |
| S4 | (opcional) O mesmo com Zink | Repetir S2–S3 trocando o renderizador, anotar o FPS |

A fase termina com um relatório curto em
`docs/superpowers/specs/2026-12-17-android-fase0-resultado.md`: o que
funcionou, FPS medido e problemas encontrados.

## Fora do escopo

- Download de versões, assets e bibliotecas dentro do app (fase 3)
- Contas: a prova usa nome fixo `Dev` em modo offline, só local
- Loaders, mods e modpacks (fases 4 e 5)
- Interface em Compose, editor de controles (fases 2 e 7)
- Vulkan nativo do 26.4+ (fase 6)
- Mudanças no build Maven do launcher de PC além do dump de argumentos
  (a conversão para Gradle é a fase 1)

## Onde fica no repositório

```
android/                      projeto Gradle independente nesta fase
├── app/                      app Kotlin (uma Activity de início + GameActivity)
│   └── src/main/cpp/         ponte JNI compilada com o NDK (CMake)
├── scripts/fetch-deps.sh     baixa JRE, LWJGL Android e MobileGlues
└── README.md                 como montar e rodar a prova
```

Binários grandes (JRE, `.so`, jars do LWJGL) **não vão para o git**. O
`fetch-deps.sh` baixa cada um de uma URL fixa com versão definida e confere
o SHA-256; as pastas de destino ficam no `.gitignore`.

## Componentes

### 1. Runtime Java (JRE 21 para Android)

- Origem: build arm64 do projeto `android-openjdk-build-multiarch`
  (o mesmo que o ecossistema Pojav usa)
- Vai como asset do APK e é extraído para `filesDir/runtimes/jre21` na
  primeira execução. Um arquivo marcador evita extrair de novo.
- Fica no armazenamento **interno** do app de propósito: o externo
  (`/sdcard/Android/data/...`) é montado sem permissão de execução, e o
  `dlopen` das bibliotecas da JVM falharia.

### 2. Ponte nativa (JNI)

Responsável por:

1. receber o `ANativeWindow` da `SurfaceView`
2. carregar o renderizador (MobileGlues ou Zink) antes da JVM
3. fazer `dlopen` da `libjli.so` do JRE e chamar `JLI_Launch` com os
   argumentos, **dentro do processo** (sem `exec`, que o Android bloqueia
   para binários em dados do app)
4. redirecionar stdout/stderr da JVM para `latestlog.txt`
5. implementar a GLFW "de mentira" que o LWJGL chama: janela = a surface,
   eventos de entrada vindos do Kotlin

Decisão: **reaproveitar o código C dos forks do Pojav** (LGPL-3), copiado
para `android/app/src/main/cpp/` com o aviso de licença, em vez de escrever
do zero. Os nomes das funções JNI dependem do pacote Java
(`Java_net_kdt_pojavlaunch_...`). Na fase 0 a cola Java mantém o pacote
original para não precisar mexer no C; renomear fica para depois.

**Primeira tarefa da fase:** escolher a fonte (PojavLauncher upstream ou um
fork ativo como Amethyst/Zalith) olhando qual tem a ponte mais limpa e
compatível com Java 21 + MobileGlues. Registrar a escolha e o commit de
origem no README.

### 3. LWJGL para Android

- Jars e `.so` do LWJGL 3 compilados para Android, da mesma fonte da ponte
- No classpath, **substituem** os jars `lwjgl*` do desktop listados no JSON
  da versão 1.21.1

### 4. Renderizador

- **MobileGlues** (padrão): OpenGL de desktop traduzido para OpenGL ES 3.2.
  Versão fixa baixada pelo `fetch-deps.sh`; conferir a licença antes de
  empacotar.
- **Zink** (S4, opcional): build do Mesa para Android usada pelos forks
- A escolha é uma constante no código nesta fase

### 5. Arquivos do jogo

Não há download no app nesta fase. Os arquivos saem do launcher de PC:

1. No PC, o launcher atual já baixa o 1.21.1 em `~/.minecraft`
2. `adb push` de `versions/1.21.1`, `libraries/` e `assets/` para a pasta
   externa do app (`/sdcard/Android/data/<pacote>/files/minecraft`). Jars e
   assets não precisam de permissão de execução, então o externo serve.
3. Os argumentos de lançamento vêm de um dump (próximo item)

### 6. Dump dos argumentos (única mudança no launcher de PC)

Um modo de linha de comando no launcher de PC que monta os argumentos de
lançamento do 1.21.1 com a lógica já testada do `GameLauncher`, troca os
caminhos do PC pelos do Android, substitui os jars do LWJGL e grava
`launch-args.txt`, que vai por `adb push` junto com os arquivos.

Assim a fase 0 não reescreve a montagem de argumentos em Kotlin. A
reescrita de verdade acontece quando o `core` for separado (fase 1).

### 7. Entrada mínima

- Toque vira mouse: tocar = clique esquerdo, arrastar = mover o cursor
- Três botões fixos na tela: `Esc`, `F3` e `W`
- Sem teclado virtual nem editor de controles

## Fluxo

```
MainActivity                       GameActivity (processo ":game")
  │ extrai JRE (1ª vez)               │
  │ botão "Iniciar" ───────────────▶  │ SurfaceView criada
                                      │ ponte: carrega renderizador
                                      │ ponte: lê launch-args.txt
                                      │ ponte: JLI_Launch (thread própria)
                                      │ toque/botões → eventos GLFW
                                      │ log → latestlog.txt
```

O jogo roda no processo `:game`: se a JVM cair, a `MainActivity` continua
viva e mostra o fim do `latestlog.txt`.

## Tratamento de erro

- Falha ao extrair o JRE: mensagem na tela com o motivo; nada é iniciado
- Falha no `dlopen` do renderizador ou da `libjli`: o erro do `dlerror()`
  vai para o log e para a tela da `MainActivity`
- A JVM termina com código diferente de 0: a `MainActivity` mostra as
  últimas 50 linhas do log

## Testes

- Teste unitário (JUnit, no launcher de PC) do dump de argumentos: troca de
  caminhos e substituição dos jars do LWJGL
- O resto é manual no aparelho, seguindo S1 → S4 em ordem. Emulador não
  serve: não reproduz a GPU Mali nem o carregamento nativo real.
- O `README.md` do `android/` traz o passo a passo exato para repetir

## Riscos e o que fazer se acontecerem

| Risco | Plano B |
|---|---|
| Ponte do fork escolhido não funciona com Java 21 | Testar outro fork; em último caso, Java 17 + MC 1.20.1 só para validar o caminho |
| MobileGlues falha na Mali-G720 | Tentar Zink; depois gl4es |
| HyperOS mata o processo `:game` em segundo plano | Na fase 0 basta não sair do app; o aviso de bateria é fase 7 |
| JRE muito grande para o APK | Aceitável numa prova de conceito; na fase 2 o JRE passa a ser baixado |
