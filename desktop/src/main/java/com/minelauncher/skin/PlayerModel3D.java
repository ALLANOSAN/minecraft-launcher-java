package com.minelauncher.skin;

import com.minelauncher.skin.SkinLayout.Part;
import javafx.scene.Group;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

/**
 * O boneco do Minecraft montado em 3D a partir do PNG da skin.
 *
 * <p>Seis caixas com a segunda camada por cima, texturizadas pelos
 * retângulos de {@link SkinLayout}. Unidade de medida = pixel de skin, então
 * o modelo tem 32 de altura, igual ao jogo.
 *
 * <p>Duas decisões que fazem diferença no resultado:
 * <ul>
 *   <li>a textura é <b>ampliada por vizinho mais próximo</b> antes de virar
 *       material — o JavaFX filtra material linearmente, e em 64×64 isso
 *       borra a skin inteira e mistura faces vizinhas;</li>
 *   <li>a iluminação é ambiente pura e o material não tem brilho especular:
 *       skin de Minecraft já vem "iluminada", qualquer sombreado a suja.</li>
 * </ul>
 */
public final class PlayerModel3D {

    /** Fator de ampliação da textura (64×64 → 512×512). */
    private static final int TEXTURE_SCALE = 8;

    /** Segunda camada do capacete: 0,5 px de folga por lado. */
    private static final float HEAD_OVERLAY_INFLATE = 0.5f;

    /** Segunda camada do resto: 0,25 px por lado. */
    private static final float BODY_OVERLAY_INFLATE = 0.25f;

    private PlayerModel3D() {}

    /** Monta o boneco. A origem fica no centro do tronco. */
    public static Group build(Image skin) {
        int texW = (int) skin.getWidth();
        int texH = (int) skin.getHeight();

        boolean legacy = SkinLayout.isLegacy(texW, texH);
        boolean slim = !legacy && SkinLayout.isSlim(opacityOf(skin));

        PhongMaterial material = new PhongMaterial();
        material.setDiffuseMap(upscale(skin));
        material.setSpecularColor(Color.TRANSPARENT);

        Group model = new Group();
        for (Part part : Part.values()) {
            model.getChildren().add(buildPart(part, material, legacy, slim, false, texW, texH));
            if (SkinLayout.hasOverlay(part, legacy)) {
                model.getChildren().add(buildPart(part, material, legacy, slim, true, texW, texH));
            }
        }
        return model;
    }

    private static MeshView buildPart(Part part, PhongMaterial material, boolean legacy,
                                      boolean slim, boolean overlay, int texW, int texH) {
        int[] size = SkinLayout.size(part, slim);
        float inflate = overlay
                ? (part == Part.HEAD ? HEAD_OVERLAY_INFLATE : BODY_OVERLAY_INFLATE)
                : 0f;

        BoxGeometry.Mesh geometry = BoxGeometry.box(
                size[0] + inflate * 2, size[1] + inflate * 2, size[2] + inflate * 2,
                face -> SkinLayout.uv(part, face, overlay, legacy, slim),
                texW, texH);

        TriangleMesh mesh = new TriangleMesh();
        mesh.getPoints().setAll(geometry.points());
        mesh.getTexCoords().setAll(geometry.texCoords());
        mesh.getFaces().setAll(geometry.faces());

        MeshView view = new MeshView(mesh);
        view.setMaterial(material);
        // Sem culling: a segunda camada é vista por dentro quando se gira o
        // modelo, e o espelhamento das skins antigas inverte a orientação.
        view.setCullFace(CullFace.NONE);
        view.getTransforms().add(positionOf(part, slim));

        if (legacy && isLeft(part)) {
            // Skin 64×32 não tem membros esquerdos: usa-se o direito espelhado.
            view.getTransforms().add(new Scale(-1, 1, 1));
        }
        return view;
    }

    private static boolean isLeft(Part part) {
        return part == Part.LEFT_ARM || part == Part.LEFT_LEG;
    }

    /**
     * Onde cada peça fica, em pixels de skin, com o tronco no centro.
     * Tronco 8×12×4 ocupa Y −6..+6; a cabeça senta em cima, as pernas embaixo.
     */
    private static Translate positionOf(Part part, boolean slim) {
        float armOffset = 4f + (slim ? 1.5f : 2f);
        return switch (part) {
            case HEAD      -> new Translate(0, -10, 0);
            case BODY      -> new Translate(0, 0, 0);
            case RIGHT_ARM -> new Translate(-armOffset, 0, 0);
            case LEFT_ARM  -> new Translate(armOffset, 0, 0);
            case RIGHT_LEG -> new Translate(-2, 12, 0);
            case LEFT_LEG  -> new Translate(2, 12, 0);
        };
    }

    /** Altura do modelo em pixels de skin (cabeça ao pé). */
    public static double modelHeight() {
        return 32;
    }

    private static SkinLayout.Opacity opacityOf(Image skin) {
        PixelReader reader = skin.getPixelReader();
        if (reader == null) return (x, y) -> true;
        return (x, y) -> {
            if (x < 0 || y < 0 || x >= skin.getWidth() || y >= skin.getHeight()) return false;
            return reader.getColor(x, y).getOpacity() > 0.05;
        };
    }

    /**
     * Amplia por vizinho mais próximo. O material do JavaFX interpola
     * linearmente; numa textura de 64 px isso borra tudo e ainda puxa cor da
     * face vizinha na borda de cada ilha de UV.
     */
    private static Image upscale(Image source) {
        int w = (int) source.getWidth();
        int h = (int) source.getHeight();
        PixelReader reader = source.getPixelReader();
        if (reader == null) return source;

        WritableImage scaled = new WritableImage(w * TEXTURE_SCALE, h * TEXTURE_SCALE);
        PixelWriter writer = scaled.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                Color color = reader.getColor(x, y);
                for (int dy = 0; dy < TEXTURE_SCALE; dy++) {
                    for (int dx = 0; dx < TEXTURE_SCALE; dx++) {
                        writer.setColor(x * TEXTURE_SCALE + dx, y * TEXTURE_SCALE + dy, color);
                    }
                }
            }
        }
        return scaled;
    }
}
