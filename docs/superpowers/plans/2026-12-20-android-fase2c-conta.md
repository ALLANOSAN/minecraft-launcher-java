# Fase 2c — Conta (offline e Microsoft) — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development ou superpowers:executing-plans. Passos com checkbox (`- [ ]`).

**Objetivo:** contas no app como no PC (chip de conta no topo, "Trocar conta", menu ⋮ com "Entrar offline", "Entrar com Microsoft" e "Remover conta", painel "LOGIN MICROSOFT"). O JOGAR usa a conta ativa: a offline com o nome escolhido, e a Microsoft com o token do Minecraft renovado quando expira.

**Arquitetura:** o `MicrosoftAuth` do `core` ganha a renovação completa (MS → XBL → XSTS → Minecraft); hoje ele grava o token da Microsoft como se fosse o do Minecraft, um bug que também afeta o PC. No app, um `ContasStore` guarda as contas (`GameProfile` do core) em JSON na pasta privada do app (`getFilesDir()`, fora da `.minecraft` acessível). O `LancadorDoJogo` traduz a conta ativa para a `MinecraftAccount` do motor.

**Spec:** `docs/superpowers/specs/2026-12-18-android-fase2-app-design.md` (linha 2c).

## Restrições globais

As da 2b, mais:
- Tokens nunca vão para log nem para a `.minecraft` pública. O arquivo de contas fica em `getFilesDir()`, que só o app lê.
- Textos iguais aos do PC: "Convidado", "● OFFLINE", "Trocar conta", "Entrar offline", "Entrar com Microsoft", "Remover conta", "LOGIN MICROSOFT", "Acesse a URL abaixo e digite o código:", "Copiar Código", "Copiado!", "Cancelar", "Digite seu nome de jogador:".
- Conta Microsoft sem Minecraft Java (perfil 404): mensagem clara, em vez do erro HTTP cru (resolve no app a pendência da #2).

---

### Tarefa 1: `core` — renovação completa da sessão Microsoft

**Arquivos:** `core/src/main/java/com/minelauncher/auth/MicrosoftAuth.java`, `core/src/test/java/com/minelauncher/auth/MicrosoftAuthTest.java`.

- [ ] **Teste (falha primeiro):** `refreshAtualizaOsTokensDoPerfil` passa a responder pelas URLs (como `loginUsaOLoginLiveEOTicketDeTitulo`) e espera:
  - `accessToken` = o token do **Minecraft** ("mc2"), e não o da Microsoft;
  - `refreshToken` = o novo da Microsoft ("r2");
  - pedidos feitos a XBL (com `t=` + o novo token MS), XSTS e `login_with_xbox`.
- [ ] Novo teste `perfilSemJavaDaMensagemClara`: `/minecraft/profile` com 404 → `IOException` com "não tem o Minecraft: Java Edition".
- [ ] **Implementação:** extrair a cadeia do `login()` para `private String tokenDoMinecraft(String msAccessToken)` (XBL → uhs → XSTS → `login_with_xbox`), usada pelo `login()` e pelo `refreshTokens()`. No `refreshTokens`: `profile.setAccessToken(tokenDoMinecraft(newAccess))`. No `getMinecraftProfile`: HTTP 404 → `IOException("Esta conta Microsoft não tem o Minecraft: Java Edition (ou ainda não criou o nome de jogador).")`.
- [ ] `mvn -B -q clean verify` → 169 testes. Commit `fix(auth): renovação gera token do Minecraft; 404 do perfil com mensagem clara`.

### Tarefa 2: `ContasStore` e regra de nome offline (lógica pura, JUnit no app)

**Arquivos:** `android/app/src/main/java/com/minelauncher/android/contas/{ContasStore,NomeDeJogador}.java` e testes.

- `ContasStore(File arquivo)`: `List<GameProfile> contas()`, `GameProfile ativa()`, `void adicionar(GameProfile)` (mesma UUID substitui, e a nova vira ativa), `void remover(UUID)` (se era a ativa, a primeira restante vira ativa), `void ativar(UUID)`, `void salvar()`. JSON pelo Gson (`{contas:[...], ativa:"uuid"}`), lido no construtor e gravado a cada mudança.
- `NomeDeJogador.validar(String) : String` (null se ok): de 3 a 16 caracteres, só `A-Z a-z 0-9 _` (regra do Minecraft). Mensagens: "Use de 3 a 16 caracteres." e "Use só letras, números e _."
- Testes: adicionar e ativar; substituir pela mesma UUID; remover a ativa; persistir e reler; nome válido, curto, com espaço.

### Tarefa 3: chip de conta, menu e diálogos

**Arquivos:** `contas/ContaChip.java` (preenche o chip), `contas/LoginOfflineDialog.java`, `contas/LoginMicrosoftDialog.java`, layout `ml_dialog_microsoft.xml`, `ml_activity_main.xml` (o chip no topo, no lugar do botão ⋮ sozinho), strings e `MainActivity`.

- **Chip (como o PC):**
  - um quadrado `ml_sculk` com a inicial do nome;
  - o nome (ou "Convidado"), e embaixo o estado em `ml_gravel`: "● OFFLINE" ou "● MICROSOFT";
  - tocar no chip abre o `PopupMenu` "Trocar conta", com as contas;
  - o ⋮ abre "Entrar offline", "Entrar com Microsoft" e "Remover conta".
- **Offline:** `AlertDialog` com `EditText` ("Digite seu nome de jogador:", sugestão "Jogador"), validado pelo `NomeDeJogador`; cria a conta com `OfflineAuth.createOfflineProfile(nome)`.
- **Microsoft:** a `MicrosoftAuth().login(...)` roda no `Nucleo.executar`. No `onCodeReceived`, abre o painel:
  - título "LOGIN MICROSOFT" e "Acesse a URL abaixo e digite o código:";
  - o código grande, monoespaçado, em `ml_quartz`;
  - o link `microsoft.com/link`, que abre o navegador (`Intent.ACTION_VIEW`);
  - "Copiar Código" (`ClipboardManager`; o texto vira "Copiado!") e "Cancelar" (`future.cancel(true)`).
  - Sucesso: `ContasStore.adicionar` e um aviso "Conta conectada: <nome>". Erro: a mensagem do core, que inclui o caso sem Minecraft Java.
- **Remover conta:** confirma ("Remover a conta <nome>?") e remove a ativa.

### Tarefa 4: JOGAR com a conta ativa

**Arquivos:** `motor/LancadorDoJogo.java`, `MainActivity.java`.

- `lancar(Activity, LaunchProfile, GameProfile conta, String renderer, Status)`:
  - **Offline:** `accessToken "0"`, o nome e a UUID do `GameProfile`.
  - **Microsoft:** antes de lançar, fora da thread de UI, se `isTokenExpired()`, chama `MicrosoftAuth.refreshTokens` e salva no `ContasStore`. Depois preenche a `MinecraftAccount` com `isMicrosoft = true`, `accessToken` (do Minecraft), `profileId` (UUID com hífens), `username`, `msaRefreshToken` e `expiresAt`.
  - Falha na renovação: aviso "Sessão Microsoft expirou. Entre de novo pela conta (menu ⋮)." e não lança.
- **Sem conta:** o JOGAR abre o diálogo "Entrar offline" e lança depois de confirmar.

### Tarefa 5: fechamento

- `preparar.sh` do zero, `assembleDebug`, `testDebugUnitTest`, `mvn clean verify`.
- No README do Android, uma linha sobre onde ficam as contas.
- Instalar e passar ao usuário a lista de teste:
  1. o chip mostra "Convidado / ● OFFLINE";
  2. entrar offline com um nome; o nome aparece no chip e no jogo;
  3. entrar com Microsoft (abre o navegador, digita o código), para quem tiver conta com Java;
  4. trocar de conta pelo chip;
  5. remover conta;
  6. JOGAR com cada conta.
- PR para `android`, issue #2 (marcar 2c; marcar a pendência do 404 como resolvida no app) e memória.
