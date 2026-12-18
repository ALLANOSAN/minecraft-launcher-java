package com.minelauncher.ui;

import com.minelauncher.ui.controllers.MainController;
import javafx.fxml.FXML;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: o contrato entre o FXML e o controller.
 *
 * <p>Um {@code fx:id} que some do FXML não dá erro ao carregar — o campo
 * do controller simplesmente fica {@code null} e a tela quebra depois, no
 * primeiro clique. Um {@code onAction} apontando para método inexistente
 * derruba a janela inteira na abertura. Os dois casos são invisíveis para
 * o compilador, então ficam presos aqui.
 *
 * <p>Verificação estática: lê o XML e usa reflexão. Não precisa de toolkit
 * gráfico, então roda em qualquer máquina e em CI.
 */
class FxmlContractTest {

    private static final File FXML = new File("src/main/resources/fxml/main.fxml");

    private Document parseFxml() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(FXML);
    }

    private void walk(Node node, java.util.function.Consumer<Element> visitor) {
        if (node.getNodeType() == Node.ELEMENT_NODE) visitor.accept((Element) node);
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) walk(children.item(i), visitor);
    }

    private Set<String> fxmlIds() throws Exception {
        Set<String> ids = new HashSet<>();
        walk(parseFxml().getDocumentElement(), el -> {
            String id = el.getAttributeNS("http://javafx.com/fxml", "id");
            if (id == null || id.isEmpty()) id = el.getAttribute("fx:id");
            if (id != null && !id.isEmpty()) ids.add(id);
        });
        return ids;
    }

    private Set<String> fxmlHandlers() throws Exception {
        Set<String> handlers = new HashSet<>();
        walk(parseFxml().getDocumentElement(), el -> {
            NamedNodeMap attrs = el.getAttributes();
            for (int i = 0; i < attrs.getLength(); i++) {
                Node attr = attrs.item(i);
                String value = attr.getNodeValue();
                if (attr.getNodeName().startsWith("on") && value != null && value.startsWith("#")) {
                    handlers.add(value.substring(1));
                }
            }
        });
        return handlers;
    }

    @Test
    void fxmlIsWellFormed() throws Exception {
        assertNotNull(parseFxml().getDocumentElement());
    }

    @Test
    void everyInjectedFieldExistsInFxml() throws Exception {
        Set<String> ids = fxmlIds();

        List<String> missing = new ArrayList<>();
        for (Field field : MainController.class.getDeclaredFields()) {
            if (!field.isAnnotationPresent(FXML.class)) continue;
            if (!ids.contains(field.getName())) missing.add(field.getName());
        }

        assertTrue(missing.isEmpty(),
                "campos @FXML sem fx:id correspondente (ficariam null em runtime): " + missing);
    }

    @Test
    void everyHandlerExistsInController() throws Exception {
        Set<String> methods = new HashSet<>();
        for (Method m : MainController.class.getDeclaredMethods()) methods.add(m.getName());

        List<String> missing = new ArrayList<>();
        for (String handler : fxmlHandlers()) {
            if (!methods.contains(handler)) missing.add(handler);
        }

        assertTrue(missing.isEmpty(),
                "onAction apontando para método inexistente (quebra ao abrir a janela): " + missing);
    }

    @Test
    void launchButtonLivesOutsideTheScrollableContent() throws Exception {
        // A ação principal não pode depender de rolagem para aparecer.
        // Antes o botão JOGAR ficava dentro do ScrollPane da navegação.
        List<String> scrollPaneIds = new ArrayList<>();
        walk(parseFxml().getDocumentElement(), el -> {
            if (!"ScrollPane".equals(el.getLocalName())) return;
            walk(el, inner -> {
                String id = inner.getAttribute("fx:id");
                if (id != null && !id.isEmpty()) scrollPaneIds.add(id);
            });
        });

        assertFalse(scrollPaneIds.contains("playButton"),
                "playButton está dentro de um ScrollPane — pode sair da tela");
    }

    @Test
    void iconColorsComeFromTheStylesheet() throws Exception {
        // Cor de ícone escrita no FXML escapa do tema e não reage a estado.
        List<String> hardcoded = new ArrayList<>();
        walk(parseFxml().getDocumentElement(), el -> {
            if (!"SVGPath".equals(el.getLocalName())) return;
            for (String attr : new String[]{"fill", "stroke"}) {
                String value = el.getAttribute(attr);
                if (value != null && value.startsWith("#")) {
                    hardcoded.add(attr + "=" + value);
                }
            }
        });

        assertTrue(hardcoded.isEmpty(),
                "ícone com cor fixa no FXML, fora do tema: " + hardcoded);
    }
}
