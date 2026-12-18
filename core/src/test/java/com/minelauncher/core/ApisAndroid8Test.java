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
 * O app Android aceita a partir do Android 8 (API 26). Estas chamadas do
 * Java 9+ não existem lá e o compilador do Android não as adapta; usar os
 * equivalentes do FileUtils.
 */
class ApisAndroid8Test {

    private static final List<String> PROIBIDAS = List.of(
            "Files.readString(", "Files.writeString(", ".transferTo(");

    @Test
    void coreNaoUsaApisAusentesNoAndroid8() throws IOException {
        List<String> violacoes;
        try (Stream<Path> arquivos = Files.walk(Path.of("src/main/java"))) {
            violacoes = arquivos
                    .filter(p -> p.toString().endsWith(".java"))
                    .flatMap(p -> {
                        try {
                            return Files.readAllLines(p).stream()
                                    .filter(l -> PROIBIDAS.stream().anyMatch(l::contains))
                                    .map(l -> p + ": " + l.trim());
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .collect(Collectors.toList());
        }
        assertTrue(violacoes.isEmpty(), "APIs ausentes no Android 8:\n" + String.join("\n", violacoes));
    }
}
