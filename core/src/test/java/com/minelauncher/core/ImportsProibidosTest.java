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
