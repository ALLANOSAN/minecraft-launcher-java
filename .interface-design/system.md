# MineLauncher · Deep Dark

Direção fechada em 15/08/2026. Antes de mexer na UI, leia isto: as decisões
abaixo já foram tomadas e são verificadas por testes.

## Direção

Bioma deep dark: superfícies de caverna úmida, um único acento sculk, e todo
dado técnico em monoespaçada como a tela F3 do jogo. O launcher é um
instrumento, não uma vitrine — nada pisca, nada brilha.

Quem usa: jogador de modpack, à noite, que quer entrar no jogo em um clique e,
quando quebra, ler o log. Por isso a saída do jogo é elemento fixo da tela, não
uma aba escondida.

## Tokens

Declarados em `.root` do `dark-theme.css`. **Nunca escreva hex fora dali** —
`ThemeTokensTest` falha.

| Papel | Token | Valor |
|---|---|---|
| fundo do app | `-obsidian` | `#0B0F10` |
| painéis (rail, launchbar, cards) | `-deepslate` | `#121819` |
| elevado (hover, popup, seleção) | `-basalt` | `#17201F` |
| pressionado | `-basalt-lit` | `#1C2726` |
| afundado (input, console) | `-sunk` | `#070B0B` |
| divisor quieto | `-seam` | `#1A2424` |
| borda de controle | `-seam-lit` | `#25332F` |
| anel de foco | `-seam-focus` | `#35514C` |
| texto primário | `-quartz` | `#DCE6E4` |
| texto secundário | `-clay` | `#9AB0AC` |
| metadado | `-gravel` | `#6A7E7B` |
| desabilitado | `-ash` | `#44514F` |
| **acento** | `-sculk` | `#1DE0C9` |
| acento pressionado | `-sculk-dim` | `#14A896` |
| atenção | `-torch` | `#F0A868` |
| informação | `-lapis` | `#7DD3FC` |
| destrutivo | `-magma` | `#E06C5A` |

## Regras que não se negociam

1. **Um preenchimento sólido de sculk por tela: o botão JOGAR.** Ação primária
   de página usa `.btn-accent` (sculk só em texto e borda). Se dois elementos
   estiverem preenchidos de acento, a hierarquia já quebrou.
2. **JOGAR nunca rola.** Vive na `.launchbar`, fixa acima da statusbar, visível
   em todas as abas. `FxmlContractTest` falha se ele voltar para dentro de um
   `ScrollPane`.
3. **Profundidade é borda + degrau tonal.** Sombra não lê em fundo escuro; a
   única do tema é a da janela flutuante.
4. **Dado técnico é monoespaçada.** Versão, java, memória, relógio, console,
   eyebrow. Texto de leitura é Inter/Fira Sans.
5. **Quatro níveis de texto, sempre.** Dois níveis é hierarquia achatada.
6. **Cor de ícone vem do CSS**, nunca do FXML — só assim ela reage a hover e a
   estado ativo. `FxmlContractTest` rejeita `fill`/`stroke` fixo no FXML.
7. **Sem número inventado na interface.** A home mostra fatos reais
   (última sessão, versão mais nova) ou não mostra nada.

## Armadilha do JavaFX que já custou caro

`styleClass` no FXML é lista **separada por vírgula**:

```xml
<Button styleClass="rail-btn, active"/>   <!-- certo -->
<Button styleClass="rail-btn active"/>    <!-- vira UMA classe chamada "rail-btn active" -->
```

Com espaço, nenhuma regra casa e o nó cai no tema padrão do JavaFX — borda
clara e canto reto no meio do tema escuro. Foi o que deixava o botão ativo do
menu e o "Remover" com cara de outro programa.

## Medidas

| Elemento | Valor |
|---|---|
| base de espaçamento | 4 |
| titlebar | 52 |
| rail | 72 de largura, botão 44×44, raio 10 |
| launchbar | 78 mín., padding 12×20 |
| statusbar | 32 |
| console | cabeçalho 30 + área 104 |
| JOGAR | 212×56, raio 9 |
| botão comum | padding 8×14, raio 7 |
| campo | padding 8×12, raio 7, fundo `-sunk` |
| painel | padding 18×20, raio 8 |
| escala de tipo | 10 · 11 · 13 · 16 · 20 · 28 |

## Como conferir

`mvn test -Dtest=UiSmokeTest` monta a janela real e grava um PNG por aba em
`target/ui-<aba>.png`. É assim que se olha a tela sem abrir o launcher — e é
onde erro de layout aparece antes do usuário.
