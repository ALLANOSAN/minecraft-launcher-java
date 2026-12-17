package com.minelauncher.ui;

import javafx.css.CssParser;
import javafx.css.Declaration;
import javafx.css.Rule;
import javafx.css.Stylesheet;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: o tema como sistema, não como coleção de cores soltas.
 *
 * <p>A paleta antes existia só como comentário no topo do arquivo.
 * Comentário não é sistema: cor nova entrava como hex cru e a deriva não
 * aparecia (36 valores diferentes contra 15 documentados). Agora a paleta
 * é declarada como token em {@code .root} e este teste falha se alguém
 * voltar a escrever cor solta no meio das regras.
 *
 * <p>Roda sem abrir janela: o parser de CSS do JavaFX não precisa de toolkit.
 */
class ThemeTokensTest {

    private static final Path CSS_PATH = Path.of("src/main/resources/css/dark-theme.css");

    /** A paleta. Lendo só os nomes já dá para saber que produto é este. */
    private static final Set<String> REQUIRED_TOKENS = Set.of(
            "-obsidian", "-deepslate", "-basalt", "-basalt-lit", "-sunk",
            "-seam", "-seam-lit", "-seam-focus",
            "-quartz", "-clay", "-gravel", "-ash",
            "-sculk", "-sculk-dim", "-torch", "-lapis", "-magma");

    /** Hex cru só é aceito onde os tokens são definidos. */
    private static final Set<String> HEX_ALLOWED_SELECTORS = Set.of(".root");

    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{3,8}\\b");

    @Test
    void stylesheetParsesWithoutErrors() throws IOException {
        Stylesheet stylesheet = new CssParser().parse(CSS_PATH.toUri().toURL());

        assertNotNull(stylesheet, "stylesheet não pôde ser parseado");
        assertTrue(stylesheet.getRules().size() > 80,
                "regras de menos — provável erro de sintaxe engolido: " + stylesheet.getRules().size());
    }

    @Test
    void paletteIsDeclaredAsTokensInRoot() throws IOException {
        Stylesheet stylesheet = new CssParser().parse(CSS_PATH.toUri().toURL());

        List<String> declared = new ArrayList<>();
        for (Rule rule : stylesheet.getRules()) {
            if (!rule.getSelectors().toString().contains(".root")) continue;
            for (Declaration d : rule.getDeclarations()) {
                declared.add(d.getProperty());
            }
        }

        for (String token : REQUIRED_TOKENS) {
            assertTrue(declared.contains(token),
                    "token da paleta não declarado em .root: " + token);
        }
    }

    @Test
    void componentRulesUseTokensInsteadOfRawHex() throws IOException {
        String withoutComments = Files.readString(CSS_PATH).replaceAll("(?s)/\\*.*?\\*/", "");

        List<String> offenders = new ArrayList<>();
        Matcher block = Pattern.compile("(?s)([^{}]+)\\{([^}]*)\\}").matcher(withoutComments);
        while (block.find()) {
            String selector = block.group(1).trim();
            if (HEX_ALLOWED_SELECTORS.contains(selector)) continue;

            Matcher hex = HEX.matcher(block.group(2));
            while (hex.find()) {
                offenders.add(selector + " → " + hex.group());
            }
        }

        assertTrue(offenders.isEmpty(),
                "cor solta fora dos tokens (" + offenders.size() + "): "
                        + offenders.subList(0, Math.min(12, offenders.size())));
    }

    @Test
    void interactiveElementsDeclareTheirStates() throws IOException {
        String css = Files.readString(CSS_PATH);

        // Estado faltando é o jeito mais rápido de uma interface parecer quebrada.
        for (String selector : List.of(".play", ".rail-btn", ".btn-accent", ".btn-quiet", ".window-btn")) {
            assertTrue(css.contains(selector + ":hover"), "falta estado hover: " + selector);
            assertTrue(css.contains(selector + ":pressed") || css.contains(selector + ":disabled"),
                    "falta estado pressionado/desabilitado: " + selector);
        }

        // JOGAR é o foco da tela: precisa dos três estados, inclusive ocupado.
        assertTrue(css.contains(".play:disabled"), "JOGAR sem estado desabilitado");

        // Navegação por teclado precisa de anel de foco visível.
        assertTrue(css.contains(".text-field:focused"), "campo de texto sem anel de foco");
        assertTrue(css.contains(".check-box:focused"), "checkbox sem anel de foco");
    }

    @Test
    void accentIsUsedSparingly() throws IOException {
        String css = Files.readString(CSS_PATH).replaceAll("(?s)/\\*.*?\\*/", "");

        // O acento comunica ação e estado ativo. Se estiver em toda regra,
        // virou decoração e a hierarquia se perde.
        long accentUses = Pattern.compile("-sculk\\b").matcher(css).results().count();
        long totalColorUses = Pattern.compile("-(obsidian|deepslate|basalt|sunk|seam|quartz|clay|gravel|ash|sculk)\\b")
                .matcher(css).results().count();

        assertTrue(accentUses * 100 / totalColorUses < 20,
                "acento usado demais (" + accentUses + " de " + totalColorUses + " usos de cor)");
    }
}
