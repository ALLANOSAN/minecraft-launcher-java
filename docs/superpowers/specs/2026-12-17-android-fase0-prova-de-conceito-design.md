# Fase 0 — Prova de conceito do MineLauncher Android

**Data:** 2026-12-17
**Status:** aprovado; revisado em 2026-12-17 (divisão 0a/0b)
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
- Qualquer mudança no launcher de PC (a conversão para Gradle é a fase 1)

## Divisão da fase (revisão de 2026-12-17)

Ao ler o código do Amethyst (fork ativo do Pojav, LGPL-3) ficou claro que a
ponte nativa (`libpojavexec`) depende de umas 20 classes Java com nomes
fixos e de uma sequência longa antes de subir a JVM (hooks com bytehook,
`LD_LIBRARY_PATH`, agente `MioLibPatcher`, variáveis por renderizador,
GLFW própria). Uma "cola mínima" escrita do zero seria chute. Por isso:

- **0a — teste com o Amethyst pronto.** Instalar o APK do Amethyst 1.1.7 no
  aparelho, rodar o 1.21.1 com MobileGlues e com Zink, anotar o FPS. Responde
  S2–S4 sem escrever código.
- **0b — nossa prova partindo do Amethyst.** O Amethyst é trazido para
  `android/` numa versão fixa, compilado pelo terminal e modificado aos
  poucos por patches nossos. Cada passo é testado no aparelho.

## Onde fica no repositório (0b)

```
android/
├── AMETHYST_COMMIT           commit fixo do Amethyst usado como base
├── patches/                  nossas mudanças, em ordem (0001-..., 0002-...)
├── scripts/preparar.sh       clona o Amethyst no commit fixo e aplica os patches
├── scripts/enviar-versao.sh  copia o 1.21.1 do PC para o aparelho via adb
├── vendor/                   (fora do git) Amethyst clonado + patches aplicados
└── README.md                 como montar, instalar e testar
```

O código do Amethyst não entra no nosso git: entra só o commit fixo e os
nossos patches. Isso deixa claro o que é nosso, mantém o repositório leve e
respeita a LGPL (o código de origem é público e as mudanças estão nos
patches).

## Componentes (0b)

- **Runtime Java:** o próprio Amethyst baixa o JRE 21 arm64
  (`angelauramc-openjdk-build`, 28 MB) na primeira vez que o jogo precisa.
- **Ponte nativa, LWJGL, GLFW, MobileGlues, Zink:** vêm do Amethyst, sem
  alteração nesta fase.
- **Montagem dos argumentos:** a do próprio Amethyst (`Tools.launchMinecraft`).
  O dump de argumentos do launcher de PC sai desta fase: trocar a montagem
  pela do nosso `core` é trabalho da fase 3, quando o `core` já existir.
- **Arquivos do jogo:** com conta offline o Amethyst não baixa nada, só usa o
  que já está no aparelho. O `enviar-versao.sh` copia de `~/.minecraft` do PC
  para `/sdcard/Android/data/<pacote>/files/.minecraft` o JSON e o jar do
  1.21.1, as bibliotecas listadas no JSON, o índice de assets e só os objetos
  que esse índice usa.
- **Entrada nossa:** uma `PocActivity` (patch) que cria a conta offline `Dev`,
  cria e seleciona um perfil 1.21.1 com o renderizador escolhido e dispara o
  fluxo normal de lançamento do Amethyst. Ela aparece como segundo ícone
  ("MineLauncher PoC").
- **Identidade:** pacote `com.minelauncher.android.poc`, para não conflitar
  com o Amethyst instalado na 0a.
- **Entrada de toque e processo do jogo:** os do Amethyst, sem alteração.

## Fluxo (0b)

```
PocActivity                         fluxo do Amethyst
  │ conta offline "Dev"               │
  │ perfil 1.21.1 + renderizador      │
  │ MinecraftDownloader.start ──────▶ │ confere arquivos, baixa o JRE 21 se faltar
                                      │ MainActivity → Tools.launchMinecraft
                                      │ JREUtils.launchJavaVM (JLI_Launch)
                                      │ log → latestlog.txt
```

## Tratamento de erro

- Na 0b o tratamento é o do Amethyst (diálogos de erro, `latestlog.txt`,
  tela de saída com código da JVM). A `PocActivity` só acrescenta:
  - JSON do 1.21.1 ausente no aparelho: mensagem pedindo para rodar o
    `enviar-versao.sh`, sem iniciar nada
  - qualquer exceção ao criar conta ou perfil: mensagem na tela com o motivo
- O `enviar-versao.sh` para com erro se o 1.21.1 não estiver completo no PC
  (JSON, jar ou índice de assets faltando) ou se não houver aparelho no `adb`

## Testes

- O `enviar-versao.sh` tem um modo `--listar` que só imprime o que seria
  copiado; é conferido contra o JSON do 1.21.1 antes do envio real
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
