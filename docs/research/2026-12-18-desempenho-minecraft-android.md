# Desempenho e estabilidade do Minecraft Java num launcher Android (base Amethyst)

Pesquisa de 2026-12-18. Aparelho alvo: POCO X7 Pro (Dimensity 8400, Mali-G720 MC7, driver Vulkan fechado,
Android 16 / API 36, 12 GB, arm64-v8a). Base: Amethyst-Android no commit
`9423d6054115767b56de7ed0b83ed18fc1eba3c2` (o que está em `android/AMETHYST_COMMIT`).

## Resumo

- **JVM:** nenhum dos cinco launchers (Amethyst, PojavLauncher, FCL, Zalith 1 e 2, Mojo) passa flag de GC. Todos
  ficam no padrão do HotSpot, que é o **G1**. O único `-XX` que todos acrescentam é `-XX:ActiveProcessorCount`, e
  todos removem `UseLargePages`/`UseTransparentHugePages`. Não há base nas fontes para trocar o G1 por Shenandoah ou
  ZGC no Android. Para o ZGC, o próprio build do JRE do Amethyst precisa de um patch que só existe num branch
  separado.
- **Heap:** Amethyst e Zalith usam `-Xms = -Xmx = 2048 MB` em aparelhos com 6 GB ou mais. O FCL usa de propósito
  um `-Xms` pequeno (512 MB) para o G1 crescer sob demanda e não segurar RAM à toa. No aparelho com 12 GB, o
  sensato é usar 2 a 4 GB de `-Xmx` com `-Xms` baixo.
- **Renderizador:** no Mali-G720, o MobileGlues (GL 4.0 sobre GLES 3.2) é o mais rápido medido (121 fps contra
  74 fps do Zink) e é o padrão do Amethyst. Para o 26.2+ existe backend Vulkan nativo (opção
  `preferredGraphicsBackend` do `options.txt`). FCL e Zalith2 já checam extensões e features Vulkan por versão
  antes de lançar.
- **APIs Android:** todos usam `setSustainedPerformanceMode` e declaram `isGame`/`appCategory=game`. Amethyst e FCL
  declaram `game_mode_config`, mas nenhum lê o modo de jogo nem usa ADPF (PerformanceHint) ou a Thermal API. Fica
  aí uma brecha para nos diferenciarmos.
- **Processo:** Amethyst, Pojav, Mojo e Zalith rodam o jogo num processo `:game` separado. O Amethyst ainda mata o
  processo do launcher ao abrir o jogo. O FCL roda o jogo no mesmo processo da UI.
- **Mods:** o Amethyst oficialmente não suporta o Sodium. Ele avisa e oferece apagar o mod e, quando o usuário
  força, desliga duas mixins do Sodium. O FCL recomenda o MobileGlues para usar Sodium/Embeddium e bloqueia só a
  combinação com GL4ES no 1.17+.

---

## 1. Flags da JVM para ARM64 no Android

### 1.1 O que os launchers passam de fato

**Amethyst** (`JREUtils.launchJavaVM`):

- Remove do usuário `-Xms`, `-Xmx`, `-d32`, `-d64`, `-Xint`, `-XX:+UseTransparentHugePages`,
  `-XX:+UseLargePagesInMetaspace`, `-XX:+UseLargePages` e `-XX:ActiveProcessorCount`
  ([JREUtils.java#L358-L371](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L358-L371)).
- Acrescenta `-Xms<N>M -Xmx<N>M` com o mesmo valor
  ([#L374-L375](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L374-L375)).
- Acrescenta `-Dorg.lwjgl.system.allocator=system`, porque não há jemalloc
  ([#L385](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L385)).
- Acrescenta `-XX:ActiveProcessorCount=<availableProcessors()>`, com o comentário "Some phones are not using the
  right number of cores"
  ([#L387-L388](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L387-L388)).
- Também passa `-Djdk.lang.Process.launchMechanism=FORK`, porque o `jspawnhelper` não funciona no Android
  ([#L470](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L469)).
- **Nenhuma flag de GC.** Uma busca por `UseG1GC|UseShenandoahGC|UseZGC` no repositório inteiro não encontra nada.

A JVM é carregada no próprio processo do app via `JLI_Launch`
([jre_launcher.c#L150-L155](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/jni/jre_launcher.c#L150-L155)).
O log medido no projeto confirma `libjvm.so` do `runtimes/External-21` e "Allocated RAM: 2048MB" no POCO X7 Pro
(`android/resultados/latestlog-mobileglues.txt`, linhas 5-6 e 83).

**PojavLauncher** (upstream, commit `b12ad048`): faz a mesma purga e o mesmo `ActiveProcessorCount`
([JREUtils.java#L296-L315](https://github.com/PojavLauncherTeam/PojavLauncher/blob/b12ad048157b3aa255d078c235dd4571e1900309/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L296-L315)).

**ZalithLauncher2** (commit `51ad6fb6`):

- Copia a lógica: purga, `-Xms=-Xmx` e `ActiveProcessorCount`
  ([Launcher.kt#L324-L363](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/Launcher.kt#L324-L363)).
- Só acrescenta `-XX:-UseBASE64Intrinsics` em runtimes x86_64 afetados por um bug. ARM/aarch64 fica de fora,
  explicitamente
  ([LaunchArgs.kt#L244-L247](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/LaunchArgs.kt#L244-L247),
  [#L447-L450](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/LaunchArgs.kt#L447-L450)).
  Não interessa ao POCO.
- O ZalithLauncher 1 é igual ao Pojav
  ([JREUtils.java#L377-L398](https://github.com/ZalithLauncher/ZalithLauncher/blob/ed8a5c873b25f19d08aef5bdfc1084fd9aff836c/ZalithLauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L377-L398)).

**MojoLauncher** (commit `39baabb8`): faz a mesma purga e o mesmo `ActiveProcessorCount`
([JavaRunner.java#L234-L249](https://github.com/MojoLauncher/MojoLauncher/blob/39baabb80d1c57ef0a45caec62a09c1292e0da16/app_mojo/src/main/java/git/artdeell/mojo/utils/jre/JavaRunner.java#L234-L249),
[#L288](https://github.com/MojoLauncher/MojoLauncher/blob/39baabb80d1c57ef0a45caec62a09c1292e0da16/app_mojo/src/main/java/git/artdeell/mojo/utils/jre/JavaRunner.java#L288)).

**FoldCraftLauncher** (commit `7cea99f7`):

- Tem o bloco de G1 do HMCL (`UseG1GC`, `G1NewSizePercent=20`, `G1ReservePercent=20`, `MaxGCPauseMillis=50`,
  `G1HeapRegionSize=32m`), além de `UseAdaptiveSizePolicy`, `OmitStackTraceInFastThrow` e
  `DontCompileHugeMethods`. **Todo esse bloco está comentado**
  ([DefaultLauncher.java#L144-L157](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fclcore/launch/DefaultLauncher.java#L144-L157)).
- Ficam ativos só `-Xss1m` em 32 bits e `-XX:ActiveProcessorCount`
  ([#L159-L165](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fclcore/launch/DefaultLauncher.java#L159-L165)).

Conclusão: os cinco launchers chegaram ao mesmo conjunto mínimo. Nenhum adota as "flags de PC" (Aikar etc.) no
Android. Não encontrei justificativa escrita para o FCL ter comentado o bloco G1 (não verificado).

### 1.2 GC: G1 vs Shenandoah vs ZGC

- **G1 é o padrão** em "server-class machines", que o JDK 25 define assim: "two or more processors and physical
  memory larger than or equal to 1792 MB". Nos outros casos o padrão é o Serial. Sem `-Xmx`, o heap máximo padrão é
  1/4 da memória física e o inicial é 1/64
  ([Java 25 GC Tuning, Ergonomics](https://docs.oracle.com/en/java/javase/25/gctuning/ergonomics.html);
  [JEP 248](https://openjdk.org/jeps/248)). O Dimensity 8400 tem 8 núcleos e 12 GB, então cai no G1.
- **O G1 devolve memória ao SO** quando está ocioso (JEP 346, JDK 12), via `G1PeriodicGCInterval`. Mas o tamanho
  novo do heap respeita "minimum and maximum heap size configuration"
  ([JEP 346](https://openjdk.org/jeps/346)). Com `-Xms = -Xmx`, portanto, nada volta ao sistema. Isso é dedução
  minha a partir do texto do JEP.
- **Shenandoah** é feature de produto desde o JDK 15, sem `UnlockExperimentalVMOptions`
  ([JEP 379](https://openjdk.org/jeps/379)). O build do JRE do Amethyst (branch `buildjre17-21`) só desliga
  `-dtrace,-zero,-vm-structs,-epsilongc`
  ([6_buildjdk.sh#L120](https://github.com/AngelAuraMC/angelauramc-openjdk-build/blob/4527b5a73dcf3f890b45eab4c6a91651ea28a5ea/6_buildjdk.sh#L120)).
  Então o Shenandoah provavelmente vem compilado. Não verificado no binário, e nenhum launcher o testa ou usa.
- **ZGC:** o modo geracional chegou no JDK 21 com `-XX:+UseZGC -XX:+ZGenerational`
  ([JEP 439](https://openjdk.org/jeps/439)) e virou o padrão do ZGC no JDK 23
  ([JEP 474](https://openjdk.org/jeps/474)). No Android, o mantenedor do JRE do Amethyst escreveu o patch "Enable
  ZGC and Generational ZGC usage on Android", que força `NUMA` desligado. Esse patch existe **só** no branch
  `judge/zgc-xgc`
  ([commit 4958324](https://github.com/AngelAuraMC/angelauramc-openjdk-build/commit/495832478fa3a804c24dd7e18c0390aca96eb453))
  e não aparece em `patches/jre_21/android` do branch `buildjre17-21`. Ou seja, o ZGC no JRE 21 publicado
  **não é suportado**. Não verificado se ele quebra ou só ignora NUMA.
- **Compact Object Headers:** é produto no JDK 25 ([JEP 519](https://openjdk.org/jeps/519); o JEP mede 22% menos
  heap no SPECjbb2015) e padrão no JDK 27 ([JEP 534](https://openjdk.org/jeps/534)). Interessa ao MC 26.x, que usa
  Java 25. Nenhum launcher usa a flag (não verificado no Android).

**Veredito:** manter o G1. Shenandoah e ZGC não têm evidência no Android. O guia da Oracle manda primeiro "adjust
the heap and generation sizes" antes de trocar de coletor
([Available Collectors](https://docs.oracle.com/en/java/javase/25/gctuning/available-collectors.html)).

### 1.3 Tamanho do heap em relação à RAM do aparelho

| Launcher | Padrão | Máximo do controle | `-Xms` |
|---|---|---|---|
| Amethyst | 2048 MB se RAM ≥ 6 GB ([LauncherPreferences.java#L155-L167](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/prefs/LauncherPreferences.java#L155-L167)) | RAM − 1024 MB ([LauncherPreferenceJavaFragment.java#L48-L51](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/prefs/screens/LauncherPreferenceJavaFragment.java#L48-L51)) | igual ao `-Xmx` |
| Zalith2 | a mesma tabela ([SettingsInitializer.kt#L64-L76](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/setting/SettingsInitializer.kt#L64-L76)) | RAM − 1024 MB ([MemoryUtils.kt#L67-L76](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/utils/platform/MemoryUtils.kt#L67-L76)) | igual ao `-Xmx` |
| FCL | 2048 MB para RAM ≤ 12 GB e 4096 acima ([MemoryUtils.java#L31-L42](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fclcore/util/platform/MemoryUtils.java#L31-L42)); modo automático = 80% da RAM **livre** menos 384 MB ([FCLGameRepository.java#L516-L531](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/game/FCLGameRepository.java#L516-L531)) | — | `min(512, Xmx)` ([#L444-L445](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/game/FCLGameRepository.java#L444-L445)) |

O comentário do FCL na linha 444, traduzido do chinês: "Xms=Xmx faz o G1 comprometer a memória física pelo pico e
não encolher o heap; ocupa memória à toa, o que facilmente dispara a morte do processo pelo sistema e o controle
térmico. Por isso o Xms fica pequeno, para o heap crescer sob demanda."

Outros pontos sobre memória:

- O Amethyst avisa antes de lançar se a RAM alocada passar da RAM **livre**
  ([Tools.java#L408-L425](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L408-L425)).
- No Android, CPU e GPU dividem a mesma RAM. Sob pressão de memória, o LMK mata processos por `oom_adj_score`, os
  de segundo plano primeiro, e "Device manufacturers can change the behavior of LMK"
  ([Memory allocation among processes](https://developer.android.com/topic/performance/memory-management)).
  Portanto, um heap grande demais tira memória da GPU e dos buffers nativos, como os do LWJGL e do driver.

## 2. Renderizadores

Lista do Amethyst, em ordem de prioridade
([headings_array.xml#L39-L45](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/res/values/headings_array.xml#L39-L45)),
com os rótulos do próprio app
([strings.xml#L68-L73](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/res/values/strings.xml#L68-L73)):

| ID | Biblioteca | Rótulo no Amethyst | Observações das fontes |
|---|---|---|---|
| `opengles2` (Krypton Wrapper / NG-GL4ES) | `libng_gl4es.so` | "all versions, fast" | Força `LIBGL_ES=2` ("crashes with 1") e permite ANGLE ([JREUtils.java#L240-L249](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L240-L249)). No Zalith2 o limite é MC 26.3-snapshot-3 ([NGGL4ESRenderer.kt#L30-L32](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/renderer/renderers/NGGL4ESRenderer.kt#L30-L32)) |
| `opengles_mobileglues` | `libmobileglues.so` | "all versions, fast"; **padrão** quando nada foi escolhido ([MainActivity.java#L459-L460](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/MainActivity.java#L459-L460)) e fallback se outro renderizador falhar no `dlopen` ([JREUtils.java#L580-L584](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L580-L584)) | Ver 2.1 |
| `opengles3_desktopgl_zink_kopper` | `libglxshim.so` + Mesa EGL | "Kopper Zink (Vulkan) - mid" | No Zalith2 o limite é 26.3-snapshot-3 ([KopperZinkRenderer.kt#L34-L36](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/renderer/renderers/KopperZinkRenderer.kt#L34-L36)) |
| `vulkan_zink` | `libOSMesa.so` (Mesa 23.0.4) | "Zink (Vulkan) - slow" | Força `MESA_GL_VERSION_OVERRIDE=4.6COMPAT` ([JREUtils.java#L262-L268](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L262-L268)). Só aparece se o aparelho tem Vulkan e o binário está presente ([Tools.java#L1753-L1779](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L1753-L1779)) |
| `opengles3_ltw` | `libltw.so` (ANGLE EGL) | "1.17+ only" | Dependência proprietária e opcional, exige GLES 3 ([Tools.java#L1762-L1769](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L1762-L1771)). Tem um problema de distância de renderização em Adreno acima de 7 chunks sem Sodium ([Tools.java#L387-L404](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L387-L404)). Isso não afeta Mali |
| gl4es clássico | — | "Holy GL4ES - 1.21.4< only" | No Zalith2, máximo 1.21.4 ([GL4ESRenderer.kt#L30](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/renderer/renderers/GL4ESRenderer.kt#L30)) |

### 2.1 MobileGlues

- É uma implementação de GL "running on top of host OpenGL ES 3.x (best on 3.2, minimum 3.0)". Converte GLSL
  desktop para GLSL ES
  ([README](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/README.md)).
- A versão de GL anunciada por padrão é a 4.0. Por configuração, pode ir a no máximo 4.6
  ([settings.h#L23](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/config/settings.h#L23),
  [settings.cpp#L96-L104](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/config/settings.cpp#L96-L104)).
  O log do POCO mostra `customGLVersion = 4.0.0`, "OpenGL ES 3.2" e "Not Detected GL_EXT_multi_draw_indirect".
- **ANGLE:** só é permitido quando a GPU não é Adreno 730/740 e há Vulkan 1.2
  ([gpu_utils.cpp#L162-L164](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/config/gpu_utils.cpp#L162-L164)).
  O padrão é "DisableIfPossible". Num Mali com Vulkan 1.2, ANGLE fica opcional.
- **Detecção de launcher:** sem `MG_DIR_PATH`, `FCL_VERSION_CODE`, `ZALITH_VERSION_CODE` ou `MG_PLUGIN_STATUS`, o
  MobileGlues registra "Unsupported launcher detected, force using default config" e ignora a configuração
  ([settings.cpp#L116-L138](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/config/settings.cpp#L116-L138),
  [config.cpp#L41-L45](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/config/config.cpp#L41-L45)).
  O Amethyst define `MG_DIR_PATH`
  ([JREUtils.java#L229-L233](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L229-L233)).
  **O nosso launcher precisa manter isso.**
- **Mali:** o código traz correções medidas em Mali-G77 (limites de unidades de textura, formatos de
  profundidade), por exemplo em
  [texture.cpp#L508-L560](https://github.com/MobileGL-Dev/MobileGlues/blob/e341beb88fea57e9e4153d36efa0ba1333f77dc0/MobileGlues-cpp/gl/texture.cpp#L508-L560).
  O Amethyst tem uma opção do MobileGlues chamada "Disable GPU Utilization in F3 menu", descrita como "Fixes
  random crashes when F3 is open on some Mali devices"
  ([strings.xml#L448-L449](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/res/values/strings.xml#L448-L449)).
- **Medido no projeto (Mali-G720, 1.21.1, JVM 21): MobileGlues 121 fps, Zink 74 fps.** Os rótulos "fast" e
  "slow" do Amethyst batem com essa medição.

### 2.2 Vulkan nativo do Minecraft 26.x

- O Zalith2 registra "首个提供 Vulkan 后端的 Minecraft 版本" (primeira versão com backend Vulkan) =
  **26.2**. Ele mantém uma tabela das extensões e features exigidas por versão
  ([VulkanDependency.kt#L211-L250](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/utils/device/VulkanDependency.kt#L211-L250)).
  - Obrigatórias desde o 26.2: `VK_KHR_synchronization2`, `VK_EXT_vertex_attribute_divisor`,
    `VK_KHR_swapchain`, `multiDrawIndirect`, `samplerAnisotropy`, `shaderDrawParameters`, `timelineSemaphore`,
    `hostQueryReset` e `vertexAttributeInstanceRateDivisor`.
  - `VK_KHR_dynamic_rendering` e `VK_KHR_push_descriptor` são exigidas só entre 26.2 e 26.3.
  - `drawIndirectFirstInstance` é exigida a partir do 26.3.
- A escolha do backend é a opção **`preferredGraphicsBackend`** do `options.txt`, com os valores `"default"`,
  `"opengl"` e `"vulkan"`
  ([VersionConfig.kt#L393-L409](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/version/installed/VersionConfig.kt#L393-L409),
  [GameHandler.kt#L119-L128](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/handler/GameHandler.kt#L119-L128);
  FCL: [LauncherHelper.kt#L379](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/game/LauncherHelper.kt#L379)).
  O padrão do Zalith2 é `DEFAULT_OPENGL`, que grava OpenGL só no primeiro lançamento
  ([RendererSettings.kt#L48](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/setting/RendererSettings.kt#L48)).
- **Limitações conhecidas** (todas segundo o FCL):
  - A tela de carregamento inicial da FML (NeoForge) trava ou crasha com Vulkan. No 26.2, o crash acontece em
    `vkCreateAndroidSurfaceKHR`. No 26.3+, há travamento por disputa no lock do gralloc. A correção é gravar
    `earlyWindowControl=false` no `fml.toml`
    ([FCLGameLauncher.java#L80-L88](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/game/FCLGameLauncher.java#L80-L88);
    o Zalith2 faz o mesmo em
    [GameLauncher.kt#L274-L281](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/GameLauncher.kt#L274-L281)).
  - Desde o 26.4-pre-3, a Mojang usa um JNA próprio (`5.19.1-mojang`). O launcher precisa tirar o sufixo para
    achar os natives
    ([CHANGELOG do FCL, linha 97](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/CHANGELOG.md)).
  - Segundo um comentário do Zalith2, o MC 26.3+ cria a janela por SDL, e não mais só por GLFW
    ([SdlBridge.kt#L250](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/sdl/SdlBridge.kt#L250)).
    O Amethyst já configura `SDL_OPENGL_LIBRARY` e `SDL_EGL_LIBRARY`
    ([JREUtils.java#L343-L353](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L343-L353)).
- **Antes de lançar com Vulkan**, FCL e Zalith2 testam as extensões e features do aparelho e, se faltar algo,
  sugerem voltar para OpenGL + MobileGlues
  ([FCL MainActivity.kt#L972-L1010](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/activity/MainActivity.kt#L972-L1010)).
- **Não verificado:**
  - que o Vulkan virou padrão no **26.4**. É informação do projeto; as fontes lidas só falam em "26.2+".
  - se o driver fechado do Mali-G720 tem todas as features acima.
  - se o Vulkan nativo rende mais que o MobileGlues no Mali. Não achei medição primária.
  - O Amethyst deste commit não grava `preferredGraphicsBackend` em lugar nenhum (busca sem resultado).

## 3. APIs do Android para desempenho sustentado

| API | O que a doc diz | Quem usa |
|---|---|---|
| `Window.setSustainedPerformanceMode(boolean)` (API 24) | "Sets the Sustained Performance requirement for the calling window" ([Window](https://developer.android.com/reference/android/view/Window#setSustainedPerformanceMode(boolean))). A implementação deve ser checada com `PowerManager.isSustainedPerformanceModeSupported()`, "intended to provide a consistent level of performance for prolonged amount of time" ([PowerManager](https://developer.android.com/reference/android/os/PowerManager#isSustainedPerformanceModeSupported())) | Amethyst: ligado por padrão em aparelhos "potentes" ([MainActivity.java#L155-L157](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/MainActivity.java#L155-L157), [LauncherPreferences.java#L96](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/prefs/LauncherPreferences.java#L96), [#L186-L195](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/prefs/LauncherPreferences.java#L186-L195)). Pojav e Mojo idem. Zalith2: opção, desligada por padrão ([VMActivity.kt#L505-L509](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/activities/VMActivity.kt#L505-L509)). FCL: opção no menu do jogo ([GameMenu.java#L911](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/control/GameMenu.java#L911)). **Ninguém** chama `isSustainedPerformanceModeSupported()` |
| Game Mode API (`appCategory="game"`, `game_mode_config`, `GameManager.getGameMode()`) | Declarar suporte faz "the platform resets any previously applied Game Mode interventions by OEMs", e o jogo "must implement its own optimization". O app "must always query the getGameMode() method when resuming" ([Game Mode API](https://developer.android.com/games/optimize/adpf/gamemode/gamemode-api)) | Amethyst declara `appCategory`, `isGame` e `game_mode_config` com downscaling e override de FPS desligados ([AndroidManifest.xml#L27-L37](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/AndroidManifest.xml#L27-L37), [game_mode_config.xml](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/res/xml-v33/game_mode_config.xml)). FCL faz igual ([AndroidManifest.xml#L169-L170](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/AndroidManifest.xml#L169-L170)). **Nenhum dos dois chama `getGameMode()`.** Eles desligam as intervenções do OEM e não implementam nada no lugar |
| Game State API (`GameManager.setGameState`, API 33) | Informa ao sistema o que o jogo está fazendo (loading, gameplay) "to optimize resources and power accordingly" ([Game State API](https://developer.android.com/games/optimize/adpf/gamemode/gamestate-api)) | Nenhum |
| Performance Hint / ADPF (API 31; `setThreads` API 34) | Sessão com os TIDs nativos (`Process.myTid()`, "Thread.currentThread().getId() will not work"). `reportActualWorkDuration` a cada quadro. A doc diz "Your app shouldn't try to set the CPU core affinity" ([Performance Hint API](https://developer.android.com/games/optimize/adpf/performance-hint-api)) | Nenhum |
| Thermal API (`getThermalHeadroom` API 30, `addThermalStatusListener`, `addThermalHeadroomListener` **API 36**) | Não chamar `getThermalHeadroom` mais de uma vez a cada 10 s. NaN ou 0 na primeira chamada significa que não há suporte. `THERMAL_STATUS_NONE` pode ser falso em alguns aparelhos ([Thermal API](https://developer.android.com/games/optimize/adpf/thermal); [PowerManager](https://developer.android.com/reference/android/os/PowerManager#addThermalHeadroomListener(android.os.PowerManager.OnThermalHeadroomChangedListener))) | Nenhum |
| `Surface.setFrameRate` | — | Amethyst: pede a taxa de atualização máxima com `CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS` ([MinecraftGLSurface.java#L483-L489](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/MinecraftGLSurface.java#L483-L489)). FCL: `preferredDisplayModeId` + `CHANGE_FRAME_RATE_ALWAYS`, como opção ([JVMActivity.java#L228-L280](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/activity/JVMActivity.java#L228-L280)) |
| Afinidade de núcleo grande (`sched_setaffinity`) | A doc do ADPF desaconselha (linha acima) | Amethyst tem a opção experimental "Force the renderer to run on the big core" e o código C ([bigcoreaffinity.c#L20-L55](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/jni/bigcoreaffinity.c#L20-L55)). Porém só exporta `POJAV_BIG_CORE_AFFINITY=1` ([JREUtils.java#L274](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L274)), e não achei quem chame `bigcore_set_affinity()` no código-fonte. Não verificado se uma biblioteca pré-compilada lê a variável |

**Bateria e HyperOS:** só os módulos Terracotta (rede P2P) de FCL e Zalith2 pedem
`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. A doc oficial permite abrir `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`
e diz que o Play proíbe pedir isenção direta "unless the core function of the app is adversely affected"
([Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby#support_for_other_use_cases)).
Fica **não verificado** se o HyperOS mata o processo `:game` com serviço em primeiro plano. As fontes oficiais não
falam do HyperOS. Só há o comentário do Zalith2 sobre ANR específico do HyperOS
([FileManagerViewModel.kt#L78](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/filemanager/viewmodel/FileManagerViewModel.kt#L78)).

## 4. Mods de desempenho

- **Sodium / Embeddium / Rubidium / Xenon no Amethyst:** o projeto não suporta Sodium. O botão Jogar mostra
  "Sodium detected! ... this is unsupported and may lead to graphical issues or crashes" com a opção de apagar o mod
  ([MainMenuFragment.java#L74-L85](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/fragments/MainMenuFragment.java#L74-L85),
  [strings.xml#L489-L490](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/res/values/strings.xml#L489-L490)).
  Se o usuário força, o Amethyst:
  - grava `mixin.features.buffer_builder.intrinsics=false` e `mixin.features.chunk_rendering=false` no
    `config/<mod>-mixins.properties`;
  - passa `-Dsodium.checks.issue2561=false`
    ([Tools.java#L511-L541](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L511-L541)).

  O check 2561 do Sodium aborta quando a ABI do LWJGL não bate ("LWJGL does not provide API stability
  guarantees...")
  ([BugChecks.java#L41-L50](https://github.com/CaffeineMC/sodium/blob/aa9d23a023b9d501198eae4eca17d676ad8d8e94/common/src/boot/java/net/caffeinemc/mods/sodium/client/compatibility/checks/BugChecks.java#L41-L50)).
  FCL e Zalith2 passam o mesmo `-D`
  ([Zalith2 Launcher.kt#L257](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/launch/Launcher.kt#L257)).
  Desligar `chunk_rendering` provavelmente tira boa parte do ganho do Sodium (não verificado).
- **FCL:** só bloqueia Sodium/Embeddium com GL4ES no 1.17+, com a mensagem "It is recommended to download and use
  the MobileGlues renderer instead"
  ([ModChecker.kt#L122-L133](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/mio/minecraft/ModChecker.kt#L122-L133),
  [strings.xml#L1589](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/res/values/strings.xml#L1589)).
  O Mojo troca o renderizador quando há Sodium + GL4ES no 1.17+
  ([GameRunner.java#L207-L209](https://github.com/MojoLauncher/MojoLauncher/blob/39baabb80d1c57ef0a45caec62a09c1292e0da16/app_mojo/src/main/java/git/artdeell/mojo/utils/jre/GameRunner.java#L207-L209)).
  No Pojav, o Sodium contorna o limite de distância do LTW em Adreno
  ([Tools.java#L208-L258](https://github.com/PojavLauncherTeam/PojavLauncher/blob/b12ad048157b3aa255d078c235dd4571e1900309/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L208-L258)).
- **Mods que o FCL diz que não funcionam no Android:** IMBlocker/InGameIME, BorderlessWindow ("It must make the
  game crash"), Flashback e Ixeris. ReplayMod precisa do plugin FFmpeg e Axiom precisa do imgui arm64
  ([ModChecker.kt](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/mio/minecraft/ModChecker.kt)).
- **Lithium** (lógica, "client and server") e **FerriteCore** (memória, "save ... RAM") não mexem em renderização,
  segundo os READMEs ([Lithium](https://github.com/CaffeineMC/lithium), [FerriteCore](https://github.com/malte0811/FerriteCore)).
  Portanto, em tese, não dependem do renderizador.
  - **ModernFix:** "improves launch times, world load times, memory usage"
    ([README](https://github.com/embeddedt/ModernFix)).
  - **ImmediatelyFast** agrupa draw calls de modo imediato ([README](https://github.com/RaphiMC/ImmediatelyFast)).
    Ele mexe no GL e por isso pode interagir com o renderizador.
  - **Não verificado:** nenhum launcher testa ou cita esses quatro mods. Não há medição primária deles no Android.
    O ganho de memória do FerriteCore e do ModernFix combina bem com um heap de 2 a 3 GB.

## 5. Peso do launcher durante o jogo

- **Amethyst / Pojav / Mojo / Zalith 1:** o app inteiro roda em `android:process=":launcher"`. A `MainActivity`
  do jogo e o `GameService` (serviço em primeiro plano, `specialUse`) rodam em `:game`
  ([AndroidManifest.xml#L39](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/AndroidManifest.xml#L39),
  [#L113-L116](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/AndroidManifest.xml#L113-L116),
  [#L133](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/AndroidManifest.xml#L133);
  Pojav [#L33, L111](https://github.com/PojavLauncherTeam/PojavLauncher/blob/b12ad048157b3aa255d078c235dd4571e1900309/app_pojavlauncher/src/main/AndroidManifest.xml#L111);
  Mojo [#L37, L118](https://github.com/MojoLauncher/MojoLauncher/blob/39baabb80d1c57ef0a45caec62a09c1292e0da16/app_mojo/src/main/AndroidManifest.xml#L118)).
  Depois do download, o Amethyst abre a `MainActivity`, chama `finish()` e
  `android.os.Process.killProcess(myPid())` ("You should kill yourself, NOW!"), **matando o processo do launcher**
  ([ContextAwareDoneListener.java#L45-L51](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/lifecycle/ContextAwareDoneListener.java#L45-L51)).
  Durante o jogo sobra só o `:game`. Quando a JVM sai, `Tools.fullyExit()` mata o `:game`
  ([JREUtils.java#L428](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/utils/JREUtils.java#L428),
  [Tools.java#L1416-L1417](https://github.com/AngelAuraMC/Amethyst-Android/blob/9423d6054115767b56de7ed0b83ed18fc1eba3c2/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/Tools.java#L1416-L1417)),
  porque a JVM não pode ser reiniciada no mesmo processo.
- **Zalith2:** a UI roda no processo principal, a `VMActivity` e o `GameService` em `:game`, e o servidor de
  download/JVM em `:jvm`
  ([AndroidManifest.xml#L134-L138, L179, L189](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/AndroidManifest.xml#L134-L138)).
  `runGame` só inicia o serviço e a Activity
  ([VMActivity.kt#L1296-L1307](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/activities/VMActivity.kt#L1296-L1307)).
  Não achei código que finalize a UI.
- **FCL:** a `JVMActivity` **não** declara `android:process`, então roda no mesmo processo da UI. Só o crash vai
  para `:crash` e o download para `:jvm`
  ([AndroidManifest.xml#L117-L142](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/AndroidManifest.xml#L117-L142)).
  Fechar a Activity principal depende da opção `autoExitLauncher`, desligada por padrão. O FCL também para o vídeo
  de fundo ao lançar
  ([LauncherHelper.kt#L404-L412](https://github.com/FCL-Team/FoldCraftLauncher/blob/7cea99f7562eb2cb5feba3bdcd52e0d0c85acbab/FCL/src/main/java/com/tungsten/fcl/game/LauncherHelper.kt#L404-L412)).

Pela doc de memória, o LMK mata primeiro os processos de segundo plano
([Memory management](https://developer.android.com/topic/performance/memory-management)). Um `:launcher` vivo e em
segundo plano é o primeiro candidato. Matá-lo de propósito, como faz o Amethyst, libera RAM e evita que dois
processos disputem a memória da GPU.

---

## Recomendações priorizadas

### Fase 2 (esqueleto do app e lançamento)

1. **Manter a arquitetura de dois processos do Amethyst:** UI em `:launcher`, jogo e `GameService` em `:game`, e
   o `:launcher` morto ao abrir o jogo. Desligar Compose e outros recursos da UI antes de lançar. Não copiar o
   modelo de processo único do FCL.
2. **Montar os argumentos da JVM como o Amethyst:** purgar `UseLargePages`/`THP`/`-Xint`, passar
   `-XX:ActiveProcessorCount`, `-Dorg.lwjgl.system.allocator=system` e
   `-Djdk.lang.Process.launchMechanism=FORK`. Não passar flag de GC (fica o G1).
3. **Desacoplar `-Xms` de `-Xmx`** desde já (por exemplo `-Xms512M`), seguindo o FCL e o JEP 346, para que a
   fase 7 só precise ajustar `-Xmx`.
4. **Exportar sempre `MG_DIR_PATH`.** Sem ele, o MobileGlues ignora a configuração ("Unsupported launcher").
5. **Manter `isGame`, `appCategory=game` e `setSustainedPerformanceMode`**, este último só se
   `isSustainedPerformanceModeSupported()` for verdadeiro. Logar o resultado.

### Fase 6 (renderizadores: escolha automática; Vulkan nativo no 26.4+)

1. **Mali/GLES 3.2 até o 26.1 → MobileGlues** (medido 121 contra 74 fps do Zink). Usar Zink e Kopper Zink só como
   fallback. LTW e Krypton entram como opções manuais. Respeitar os limites de versão do Zalith2: Krypton e Kopper
   Zink até 26.3-snapshot-3, GL4ES até 1.21.4.
2. **26.2+:** gravar `preferredGraphicsBackend` no `options.txt`, mantendo a escolha do usuário se já existir,
   como o Zalith2. Antes de usar `vulkan`, rodar um verificador de extensões e features com a tabela de
   [VulkanDependency.kt](https://github.com/ZalithLauncher/ZalithLauncher2/blob/51ad6fb6981445d9af6f782fcb96cae70f48bc89/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/utils/device/VulkanDependency.kt#L211-L250)
   e guardar o resultado em cache por aparelho e versão. Se faltar algo, voltar para OpenGL + MobileGlues.
3. **Vulkan como padrão no 26.4+** só depois de medir no POCO X7 Pro contra o MobileGlues, com FPS, 1% low e
   temperatura após 15 min. Não há medição primária no Mali.
4. Com NeoForge no 26.2+ e backend diferente de `opengl`, gravar `earlyWindowControl=false` no `fml.toml`.
5. Tratar o JNA `-mojang` do 26.4 e o SDL do 26.3+. Revisar o stub GLFW/SDL do Amethyst para
   `vkCreateAndroidSurfaceKHR`.
6. Para Mali, expor a opção do MobileGlues que desliga a timer query, contra o crash com F3.

### Fase 7 (ajuste automático da JVM, aviso de bateria, mods sugeridos)

1. **Heap automático:**
   - `-Xmx` = 2048 MB no vanilla e no Fabric leve; 3072 a 4096 MB em modpacks.
   - Nunca passar de cerca de 25 a 35% da RAM total. 12 GB pede no máximo uns 4 GB, já que GPU e nativos usam a
     mesma RAM (doc de memória).
   - Limitar também pela RAM **livre** no momento do lançamento (aviso do Amethyst, fórmula do FCL).
   - `-Xms` em 512 MB.
2. **Não oferecer Shenandoah nem ZGC** no JRE 21 atual. Reavaliar só quando houver JRE com o patch
   `zgc_xgc_android` e uma medição. No JRE 25 (MC 26.x), testar `-XX:+UseCompactObjectHeaders` (JEP 519) como
   experimento medido.
3. **Térmica (diferencial nosso, ninguém faz):**
   - No `:game`, a cada ≥ 10 s, ler `getThermalHeadroom`. No API 36 usar `addThermalHeadroomListener`.
   - Com headroom acima de 0,85 a 0,95, mostrar um aviso e sugerir reduzir distância de renderização ou limitar
     FPS.
   - Ler `GameManager.getGameMode()` no `onResume`. Hoje declaramos suporte e desligamos as intervenções do OEM sem
     implementar nada (no modo BATTERY, limitar FPS e escala).
   - ADPF PerformanceHint na thread de render é opcional e mais difícil: exige o TID nativo da thread do
     LWJGL/GL. Avaliar depois e não usar afinidade manual.
4. **Aviso de bateria do HyperOS:** detectar Xiaomi/HyperOS e, se `isIgnoringBatteryOptimizations()` for falso,
   abrir `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` com uma explicação. Não usar o pedido direto, por causa da
   política do Play. O efeito no HyperOS é **não verificado**: testar com o jogo em segundo plano.
5. **Mods sugeridos:**
   - **FerriteCore, ModernFix e Lithium**: não mexem em renderização. Sugerir, mas marcar como "não testado no
     Android" até medir.
   - **ImmediatelyFast**: testar com o MobileGlues antes de recomendar.
   - **Sodium**: só com MobileGlues e com aviso. Se adotarmos o contorno do Amethyst (desligar
     `chunk_rendering`), medir se ainda compensa.
   - Bloquear IMBlocker, BorderlessWindow, Flashback e Ixeris, como o FCL.

## Lacunas e itens não verificados

- Que o Vulkan virou padrão no 26.4 (as fontes lidas só falam do backend a partir do 26.2).
- Suporte do driver Vulkan do Mali-G720 às features do 26.x; desempenho do Vulkan nativo contra o MobileGlues no
  Mali.
- Se o Shenandoah está de fato no `libjvm.so` publicado do JRE 21 e como ele se comporta no Android.
- Quem lê `POJAV_BIG_CORE_AFFINITY` (não achei chamador no código-fonte).
- Comportamento do HyperOS com o serviço em primeiro plano `:game`.
- Ganho real de Lithium, FerriteCore, ModernFix e ImmediatelyFast no Android.
