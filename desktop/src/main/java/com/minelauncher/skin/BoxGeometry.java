package com.minelauncher.skin;

import com.minelauncher.skin.SkinLayout.Face;
import com.minelauncher.skin.SkinLayout.Rect;

import java.util.function.Function;

/**
 * Monta a malha de uma caixa texturizada: 8 vértices, 24 coordenadas de
 * textura (4 por face) e 12 triângulos.
 *
 * <p>Sai como arrays puros — é o formato que {@code TriangleMesh} consome, e
 * permite conferir orientação e UV sem abrir janela.
 *
 * <p>Convenção de eixos do JavaFX: <b>+X</b> para a direita de quem olha,
 * <b>+Y para baixo</b> e <b>+Z para longe</b> da câmera. Logo a frente do
 * modelo fica em −Z, e a mão direita do boneco fica em −X quando ele encara
 * quem olha — a mesma ordem em que a textura dá a volta no corpo (direita,
 * frente, esquerda, costas).
 */
public final class BoxGeometry {

    /** Arrays no formato de {@code TriangleMesh}. */
    public record Mesh(float[] points, float[] texCoords, int[] faces) {}

    private BoxGeometry() {}

    /**
     * @param width  tamanho em X
     * @param height tamanho em Y
     * @param depth  tamanho em Z
     * @param uvOf   retângulo da textura para cada face
     * @param texW   largura da textura em pixels
     * @param texH   altura da textura em pixels
     */
    public static Mesh box(float width, float height, float depth,
                           Function<Face, Rect> uvOf, int texW, int texH) {

        float x = width / 2f, y = height / 2f, z = depth / 2f;

        // 0..3 frente (−Z), 4..7 costas (+Z); em cada par, primeiro o topo.
        float[] points = {
                -x, -y, -z,   // 0 frente topo, lado +X? não: −X
                 x, -y, -z,   // 1
                -x,  y, -z,   // 2
                 x,  y, -z,   // 3
                -x, -y,  z,   // 4
                 x, -y,  z,   // 5
                -x,  y,  z,   // 6
                 x,  y,  z,   // 7
        };

        float[] texCoords = new float[6 * 4 * 2];
        int[] faces = new int[12 * 6];

        for (Face face : Face.values()) {
            int f = face.ordinal();
            Rect r = uvOf.apply(face);

            // Cantos da face na ordem em que a textura é lida:
            // superior esquerdo, superior direito, inferior esquerdo, inferior direito.
            int t = f * 4;
            putUv(texCoords, t,     r.x(),            r.y(),            texW, texH);
            putUv(texCoords, t + 1, r.x() + r.w(),    r.y(),            texW, texH);
            putUv(texCoords, t + 2, r.x(),            r.y() + r.h(),    texW, texH);
            putUv(texCoords, t + 3, r.x() + r.w(),    r.y() + r.h(),    texW, texH);

            int[] corner = cornersOf(face);
            int tri = f * 2 * 6;
            // (superior esquerdo, superior direito, inferior esquerdo)
            faces[tri]     = corner[0]; faces[tri + 1] = t;
            faces[tri + 2] = corner[1]; faces[tri + 3] = t + 1;
            faces[tri + 4] = corner[2]; faces[tri + 5] = t + 2;
            // (superior direito, inferior direito, inferior esquerdo)
            faces[tri + 6]  = corner[1]; faces[tri + 7]  = t + 1;
            faces[tri + 8]  = corner[3]; faces[tri + 9]  = t + 3;
            faces[tri + 10] = corner[2]; faces[tri + 11] = t + 2;
        }

        return new Mesh(points, texCoords, faces);
    }

    private static void putUv(float[] texCoords, int index, int px, int py, int texW, int texH) {
        texCoords[index * 2] = (float) px / texW;
        texCoords[index * 2 + 1] = (float) py / texH;
    }

    /**
     * Vértices de cada face, na ordem superior esquerdo, superior direito,
     * inferior esquerdo, inferior direito — "esquerda" e "direita" vistas de
     * fora da caixa, olhando para aquela face.
     */
    private static int[] cornersOf(Face face) {
        return switch (face) {
            case FRONT -> new int[]{0, 1, 2, 3};
            case BACK  -> new int[]{5, 4, 7, 6};
            case RIGHT -> new int[]{4, 0, 6, 2};
            case LEFT  -> new int[]{1, 5, 3, 7};
            case UP    -> new int[]{4, 5, 0, 1};
            case DOWN  -> new int[]{2, 3, 6, 7};
        };
    }
}
