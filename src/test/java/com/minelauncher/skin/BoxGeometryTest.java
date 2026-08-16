package com.minelauncher.skin;

import com.minelauncher.skin.SkinLayout.Face;
import com.minelauncher.skin.SkinLayout.Rect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: a caixa texturizada, em números — 8 vértices, 24 coordenadas de
 * textura e 12 triângulos.
 *
 * <p>Aqui não há JavaFX: a malha sai como arrays, que é o que a
 * {@code TriangleMesh} consome. Assim dá para conferir orientação de face e
 * mapeamento de UV sem abrir janela.
 */
class BoxGeometryTest {

    private static final float EPS = 1e-5f;

    /** Uma face por retângulo distinto, para saber qual foi para onde. */
    private static Rect uvOf(Face face) {
        return switch (face) {
            case UP    -> new Rect(0, 0, 8, 8);
            case DOWN  -> new Rect(8, 0, 8, 8);
            case RIGHT -> new Rect(16, 0, 8, 8);
            case FRONT -> new Rect(24, 0, 8, 8);
            case LEFT  -> new Rect(32, 0, 8, 8);
            case BACK  -> new Rect(40, 0, 8, 8);
        };
    }

    private BoxGeometry.Mesh cube() {
        return BoxGeometry.box(2, 2, 2, BoxGeometryTest::uvOf, 64, 64);
    }

    @Test
    void meshHasEightPointsTwentyFourTexCoordsAndTwelveTriangles() {
        BoxGeometry.Mesh mesh = cube();
        assertEquals(8 * 3, mesh.points().length);
        assertEquals(6 * 4 * 2, mesh.texCoords().length);
        assertEquals(12 * 6, mesh.faces().length);
    }

    @Test
    void boxIsCenteredOnTheOrigin() {
        BoxGeometry.Mesh mesh = BoxGeometry.box(4, 6, 8, BoxGeometryTest::uvOf, 64, 64);

        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < mesh.points().length; i += 3) {
            minX = Math.min(minX, mesh.points()[i]);     maxX = Math.max(maxX, mesh.points()[i]);
            minY = Math.min(minY, mesh.points()[i + 1]); maxY = Math.max(maxY, mesh.points()[i + 1]);
            minZ = Math.min(minZ, mesh.points()[i + 2]); maxZ = Math.max(maxZ, mesh.points()[i + 2]);
        }
        assertEquals(-2, minX, EPS); assertEquals(2, maxX, EPS);
        assertEquals(-3, minY, EPS); assertEquals(3, maxY, EPS);
        assertEquals(-4, minZ, EPS); assertEquals(4, maxZ, EPS);
    }

    @Test
    void texCoordsAreNormalizedByTextureSize() {
        BoxGeometry.Mesh mesh = cube();
        for (float uvValue : mesh.texCoords()) {
            assertTrue(uvValue >= 0f && uvValue <= 1f, "UV fora de [0,1]: " + uvValue);
        }
        // FRONT é a quarta face na ordem do enum: índice 3 → texCoords 12..19
        int base = Face.FRONT.ordinal() * 4 * 2;
        assertEquals(24f / 64f, mesh.texCoords()[base], EPS, "canto superior esquerdo (u)");
        assertEquals(0f, mesh.texCoords()[base + 1], EPS, "canto superior esquerdo (v)");
        assertEquals(32f / 64f, mesh.texCoords()[base + 2], EPS, "canto superior direito (u)");
        assertEquals(8f / 64f, mesh.texCoords()[base + 7], EPS, "canto inferior direito (v)");
    }

    @Test
    void frontFaceIsTheOneNearestTheViewer() {
        // No JavaFX +Z aponta para longe de quem olha: a frente do modelo
        // fica em -Z. Se isso inverter, a skin aparece de costas.
        BoxGeometry.Mesh mesh = cube();
        for (int vertex : verticesOf(mesh, Face.FRONT)) {
            assertEquals(-1f, mesh.points()[vertex * 3 + 2], EPS, "vértice da frente fora de -Z");
        }
        for (int vertex : verticesOf(mesh, Face.BACK)) {
            assertEquals(1f, mesh.points()[vertex * 3 + 2], EPS, "vértice das costas fora de +Z");
        }
    }

    @Test
    void playerRightSideIsOnNegativeXBecauseTheModelFacesTheViewer() {
        // A tira da textura dá a volta no corpo: direita, frente, esquerda,
        // costas. Com o boneco de frente, a direita DELE é a esquerda de quem olha.
        BoxGeometry.Mesh mesh = cube();
        for (int vertex : verticesOf(mesh, Face.RIGHT)) {
            assertEquals(-1f, mesh.points()[vertex * 3], EPS, "face direita fora de -X");
        }
        for (int vertex : verticesOf(mesh, Face.LEFT)) {
            assertEquals(1f, mesh.points()[vertex * 3], EPS, "face esquerda fora de +X");
        }
    }

    @Test
    void upFaceIsOnNegativeYBecauseJavaFxPointsYDown() {
        BoxGeometry.Mesh mesh = cube();
        for (int vertex : verticesOf(mesh, Face.UP)) {
            assertEquals(-1f, mesh.points()[vertex * 3 + 1], EPS, "topo fora de -Y");
        }
        for (int vertex : verticesOf(mesh, Face.DOWN)) {
            assertEquals(1f, mesh.points()[vertex * 3 + 1], EPS, "base fora de +Y");
        }
    }

    @Test
    void eachFaceUsesItsOwnFourTexCoords() {
        // Se dois triângulos da mesma face apontarem para UVs de faces
        // diferentes, a textura embaralha.
        BoxGeometry.Mesh mesh = cube();
        for (Face face : Face.values()) {
            int firstTexCoord = face.ordinal() * 4;
            for (int t = 0; t < 2; t++) {
                int triangle = (face.ordinal() * 2 + t) * 6;
                for (int corner = 1; corner < 6; corner += 2) {
                    int texIndex = mesh.faces()[triangle + corner];
                    assertTrue(texIndex >= firstTexCoord && texIndex < firstTexCoord + 4,
                            face + " usa UV de outra face: " + texIndex);
                }
            }
        }
    }

    @Test
    void everyVertexIndexIsInRange() {
        BoxGeometry.Mesh mesh = cube();
        for (int i = 0; i < mesh.faces().length; i += 2) {
            assertTrue(mesh.faces()[i] >= 0 && mesh.faces()[i] < 8, "índice de vértice inválido");
        }
    }

    /** Vértices usados pelos dois triângulos de uma face. */
    private static int[] verticesOf(BoxGeometry.Mesh mesh, Face face) {
        int[] vertices = new int[6];
        int out = 0;
        for (int t = 0; t < 2; t++) {
            int triangle = (face.ordinal() * 2 + t) * 6;
            for (int corner = 0; corner < 6; corner += 2) {
                vertices[out++] = mesh.faces()[triangle + corner];
            }
        }
        return vertices;
    }
}
