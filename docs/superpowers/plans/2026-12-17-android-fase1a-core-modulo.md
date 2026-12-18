# Fase 1a — Módulos `core` e `desktop` — Plano de implementação

> **Para agentes:** SUB-SKILL OBRIGATÓRIA: usar superpowers:subagent-driven-development ou superpowers:executing-plans. Passos com checkbox (`- [ ]`).

**Objetivo:** transformar o projeto Maven em pom pai + módulos `core` (Java 17, sem UI) e `desktop` (JavaFX, gera o mesmo `minecraft-launcher.jar`), movendo para o `core` as classes já puras.

**Arquitetura:** os pacotes Java não mudam; só os arquivos mudam de módulo (`git mv`). O `desktop` depende do `core`.

**Tecnologias:** Maven 3.10, Java 21 (desktop) / release 17 (core), JUnit 5.

**Spec:** `docs/superpowers/specs/2026-12-17-android-fase1-core-design.md`

## Restrições globais

- Tudo em português do Brasil (comentários, commits). Commits terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- groupId `com.minelauncher`, versão `1.1.5` (igual à atual).
- Jar final: `desktop/target/minecraft-launcher.jar`, `Main-Class: com.minelauncher.Main`.
- `core`: `maven.compiler.release` 17; dependências só OkHttp 4.12.0, Gson 2.10.1, slf4j-api 2.0.11 (+ JUnit 5.10.2 e Mockito 5.11.0 em teste).
- Pacotes Java não mudam.
- Sem mudança de comportamento no launcher de PC.

---

### Tarefa 1: pom pai e módulo `desktop` (sem mover nada para o core ainda)

**Arquivos:**
- Criar: `pom.xml` (pai, substitui o atual), `desktop/pom.xml` (conteúdo do pom atual, ajustado)
- Mover: `src/` → `desktop/src/` (com `git mv`)
- Modificar: `build.sh`, `launcher.sh`, `launcher.bat`, `.github/workflows/ci.yml`, `.gitignore` (se citar `target/`)

**Interfaces:**
- Produz: build de dois níveis (`mvn -B verify` na raiz) com um módulo `desktop` que gera `desktop/target/minecraft-launcher.jar`. A Tarefa 2 acrescenta o módulo `core` ao pom pai.

- [ ] **Passo 1: Linha de base.** Antes de mudar qualquer coisa: `mvn -B -q verify 2>&1 | tail -5; find target/surefire-reports -name 'TEST-*.xml' | xargs grep -h -o 'tests="[0-9]*"' | awk -F'"' '{s+=$2} END {print s}'`. Anotar o total de testes (N) no relatório.

- [ ] **Passo 2: Mover o código.** `git mv src desktop/src` e `git mv pom.xml desktop/pom.xml`.

- [ ] **Passo 3: Ajustar `desktop/pom.xml`.** Trocar o cabeçalho por um com `<parent>`:

```xml
    <parent>
        <groupId>com.minelauncher</groupId>
        <artifactId>minelauncher-parent</artifactId>
        <version>1.1.5</version>
    </parent>

    <artifactId>minecraft-launcher</artifactId>
    <packaging>jar</packaging>
    <name>MineLauncher (desktop)</name>
```

(remover `<groupId>` e `<version>` próprios, que vêm do pai). Manter dependências, plugins, `finalName` e profiles como estão.

- [ ] **Passo 4: Criar o `pom.xml` pai na raiz.**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>com.minelauncher</groupId>
    <artifactId>minelauncher-parent</artifactId>
    <version>1.1.5</version>
    <packaging>pom</packaging>
    <name>MineLauncher</name>

    <!-- core: lógica compartilhada com o Android; desktop: launcher JavaFX -->
    <modules>
        <module>desktop</module>
    </modules>

    <properties>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    </properties>
</project>
```

- [ ] **Passo 5: Scripts e CI.** Trocar `target/minecraft-launcher.jar` por `desktop/target/minecraft-launcher.jar` em `build.sh` (mensagens), `launcher.sh` (`JAR_PATH`) e `launcher.bat` (`JAR_PATH`). No `ci.yml`, o `path:` do upload vira `desktop/target/minecraft-launcher.jar` (o padrão antigo `target/minecraft-launcher-*.jar` nem casava com o nome real). Conferir `.gitignore`: se tiver `target/` sem barra no início, já cobre os módulos; se tiver `/target`, trocar por `target/`.

- [ ] **Passo 6: Verificar.** `mvn -B -q verify` na raiz; somar os testes de `desktop/target/surefire-reports` como no Passo 1 — tem que dar N. `unzip -p desktop/target/minecraft-launcher.jar META-INF/MANIFEST.MF | grep Main-Class` → `com.minelauncher.Main`. `./build.sh` termina dizendo o caminho novo.

- [ ] **Passo 7: Commit.** `git add -A && git commit -m "build: projeto Maven com pom pai e módulo desktop"` (+ trailer).

---

### Tarefa 2: módulo `core` com as classes puras e a regra de imports

**Arquivos:**
- Criar: `core/pom.xml`, `core/src/test/java/com/minelauncher/core/ImportsProibidosTest.java`
- Mover (com `git mv`, de `desktop/src/main/java/com/minelauncher/` para `core/src/main/java/com/minelauncher/`): `auth/OfflineAuth.java`, `launcher/{DownloadManager,GameLauncher,HttpClient,JavaDetector,JavaRequirement,LibraryVerifier,NativesExtractor,ProcessSpawner}.java`, `models/*.java`, `mods/ModpackMetadata.java`, `profiles/ProfileManager.java`, `skin/{BoxGeometry,SkinLayout,OfflineSkinPack,SkinUpload}.java`, `utils/{AppConstants,FileUtils,JsonUtils,ModpackNameResolver,PlatformUtil,ProfilePaths}.java`
- Mover os testes dessas classes para `core/src/test/java/...` (mesmo pacote): no mínimo `models/VersionDetailTest`, `mods/ModpackMetadataTest`, `skin/{BoxGeometryTest,SkinLayoutTest,OfflineSkinPackTest,SkinUploadTest}`, `utils/ProfilePathsTest`, `launcher/JavaRequirementTest`, `launcher/GameLauncherTest`. Teste que depende de classe que ficou no `desktop` (ex.: `VersionManager`) fica no `desktop`.
- Modificar: `pom.xml` pai (`<module>core</module>` antes de `desktop`), `desktop/pom.xml` (dependência do core)

**Interfaces:**
- Consome: pom pai da Tarefa 1.
- Produz: artefato `com.minelauncher:minelauncher-core:1.1.5`, que a 1b e a fase 2 usam.

- [ ] **Passo 1: Criar `core/pom.xml`.**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>com.minelauncher</groupId>
        <artifactId>minelauncher-parent</artifactId>
        <version>1.1.5</version>
    </parent>

    <artifactId>minelauncher-core</artifactId>
    <packaging>jar</packaging>
    <name>MineLauncher (core)</name>
    <description>Lógica do launcher sem interface, compartilhada com o Android</description>

    <properties>
        <!-- Java 17: o Android desaçucara até 17; 21 não é garantido -->
        <maven.compiler.release>17</maven.compiler.release>
    </properties>

    <dependencies>
        <dependency>
            <groupId>com.squareup.okhttp3</groupId>
            <artifactId>okhttp</artifactId>
            <version>4.12.0</version>
        </dependency>
        <dependency>
            <groupId>com.google.code.gson</groupId>
            <artifactId>gson</artifactId>
            <version>2.10.1</version>
        </dependency>
        <dependency>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-api</artifactId>
            <version>2.0.11</version>
        </dependency>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter-api</artifactId>
            <version>5.10.2</version>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter-engine</artifactId>
            <version>5.10.2</version>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.mockito</groupId>
            <artifactId>mockito-core</artifactId>
            <version>5.11.0</version>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
                <configuration>
                    <release>17</release>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-surefire-plugin</artifactId>
                <version>3.2.5</version>
            </plugin>
        </plugins>
    </build>
</project>
```

(Conferir no `desktop/pom.xml` os groupIds exatos de OkHttp/Gson/SLF4J e usar os mesmos.)

- [ ] **Passo 2: Escrever o teste da regra de imports (falha primeiro).**

```java
package com.minelauncher.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O core roda também no Android: nada de interface, AWT ou java.net.http,
 * e nada que dependa das partes do launcher de PC.
 */
class ImportsProibidosTest {

    private static final List<String> PROIBIDOS = List.of(
            "import javafx.", "import java.awt.", "import javax.swing.",
            "import javax.imageio.", "import java.net.http.",
            "import com.minelauncher.ui.", "import com.minelauncher.settings.");

    @Test
    void coreNaoImportaNadaProibido() throws IOException {
        Path fontes = Path.of("src/main/java");
        List<String> violacoes;
        try (Stream<Path> arquivos = Files.walk(fontes)) {
            violacoes = arquivos
                    .filter(p -> p.toString().endsWith(".java"))
                    .flatMap(ImportsProibidosTest::violacoesDe)
                    .collect(Collectors.toList());
        }
        assertTrue(violacoes.isEmpty(), "Imports proibidos no core:\n" + String.join("\n", violacoes));
    }

    @Test
    void coreNaoUsaNomesQualificadosProibidos() throws IOException {
        // Pega usos sem import, como com.minelauncher.settings.SettingsManager.getInstance()
        Path fontes = Path.of("src/main/java");
        List<String> violacoes;
        try (Stream<Path> arquivos = Files.walk(fontes)) {
            violacoes = arquivos
                    .filter(p -> p.toString().endsWith(".java"))
                    .flatMap(p -> linhas(p).stream()
                            .filter(l -> !l.trim().startsWith("*") && !l.trim().startsWith("//"))
                            .filter(l -> l.contains("com.minelauncher.ui.")
                                    || l.contains("com.minelauncher.settings.")
                                    || l.contains("javafx."))
                            .map(l -> p + ": " + l.trim()))
                    .collect(Collectors.toList());
        }
        assertTrue(violacoes.isEmpty(), "Referências proibidas no core:\n" + String.join("\n", violacoes));
    }

    private static Stream<String> violacoesDe(Path arquivo) {
        return linhas(arquivo).stream()
                .filter(l -> PROIBIDOS.stream().anyMatch(l.trim()::startsWith))
                .map(l -> arquivo + ": " + l.trim());
    }

    private static List<String> linhas(Path arquivo) {
        try {
            return Files.readAllLines(arquivo);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível ler " + arquivo, e);
        }
    }
}
```

Para ver a falha primeiro: criar o `core` com o pom e o teste, e mover temporariamente `desktop/.../launcher/VersionManager.java` para o core (ele usa `com.minelauncher.settings.SettingsManager` qualificado); rodar `mvn -B -q -pl core test` e ver o teste falhar citando o VersionManager (a compilação pode falhar antes — nesse caso, use em vez disso um arquivo temporário `core/src/main/java/com/minelauncher/Temp.java` com `// x` e uma linha `String s = "com.minelauncher.settings.X";`, veja falhar, apague). Registrar a saída RED no relatório e desfazer.

- [ ] **Passo 3: Ligar os módulos.** No pom pai, `<module>core</module>` antes de `<module>desktop</module>`. No `desktop/pom.xml`, acrescentar:

```xml
        <dependency>
            <groupId>com.minelauncher</groupId>
            <artifactId>minelauncher-core</artifactId>
            <version>${project.version}</version>
        </dependency>
```

- [ ] **Passo 4: Mover as classes e os testes** listados (com `git mv`). Compilar: `mvn -B -q -pl core -am compile`. Se uma classe não compilar no core (dependência de algo que ficou no desktop, ou API do Java 21), devolva-a ao `desktop` e anote no relatório (vai para a 1b). Não altere o código das classes nesta tarefa, a não ser para trocar uma API do Java 21 por equivalente do 17 sem mudar comportamento (anotar cada troca).

- [ ] **Passo 5: Verificar.** `mvn -B -q verify` na raiz. Somar testes de `core/target/surefire-reports` + `desktop/target/surefire-reports` = N + 2 (os dois testes novos). `unzip -l desktop/target/minecraft-launcher.jar | grep -c 'com/minelauncher/launcher/GameLauncher.class'` → 1 (o core entra no fat jar).

- [ ] **Passo 6: Commit.** `git add -A && git commit -m "build: módulo core com a lógica sem interface (Java 17)"` (+ trailer).
