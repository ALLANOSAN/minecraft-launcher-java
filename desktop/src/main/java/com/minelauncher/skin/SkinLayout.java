package com.minelauncher.skin;

/**
 * O mapa da textura de skin do Minecraft: para cada parte do corpo e cada
 * face, qual retângulo do PNG desenha aquela face.
 *
 * <p>Uma skin é o desenho planificado de seis caixas. A ordem horizontal de
 * cada tira é sempre a mesma — direita, frente, esquerda, costas — porque é
 * a volta que se dá em torno da peça. Em cima da tira ficam topo e base.
 *
 * <p>Três variações precisam ser tratadas:
 * <ul>
 *   <li><b>64×64</b> (moderno): tem membros esquerdos próprios e segunda
 *       camada em tudo;</li>
 *   <li><b>64×32</b> (legado): só a metade de cima existe. Os membros
 *       esquerdos reaproveitam a textura dos direitos e a única segunda
 *       camada é o chapéu;</li>
 *   <li><b>slim</b> (Alex): braços de 3 px de largura em vez de 4 — muda a
 *       largura das faces frente/costas, mas não a profundidade.</li>
 * </ul>
 *
 * <p>Tudo aqui é aritmética pura, sem JavaFX: dá para testar face a face.
 */
public final class SkinLayout {

    /** Retângulo em pixels dentro da textura. */
    public record Rect(int x, int y, int w, int h) {}

    /** As seis faces de uma caixa, na perspectiva de quem veste a skin. */
    public enum Face { UP, DOWN, RIGHT, FRONT, LEFT, BACK }

    public enum Part { HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG }

    /** Onde o pixel fica vazio quando o braço é fino. */
    private static final int SLIM_PROBE_X = 54;
    private static final int SLIM_PROBE_Y = 20;

    private SkinLayout() {}

    /** Consulta de opacidade da textura, para não depender de Image aqui. */
    @FunctionalInterface
    public interface Opacity {
        boolean isOpaque(int x, int y);
    }

    /** Uma textura 64×32 é do formato antigo. */
    public static boolean isLegacy(int width, int height) {
        return height * 2 == width;
    }

    /**
     * Braço fino (Alex) ou clássico (Steve)?
     *
     * <p>O braço fino é 1 px mais estreito, então a coluna que a face de
     * trás do braço clássico ocuparia fica transparente. É a mesma
     * heurística que os visualizadores usam quando o perfil não diz o modelo.
     */
    public static boolean isSlim(Opacity texture) {
        return !texture.isOpaque(SLIM_PROBE_X, SLIM_PROBE_Y);
    }

    /** Dimensões da peça em pixels: {largura, altura, profundidade}. */
    public static int[] size(Part part, boolean slim) {
        return switch (part) {
            case HEAD -> new int[]{8, 8, 8};
            case BODY -> new int[]{8, 12, 4};
            case RIGHT_ARM, LEFT_ARM -> new int[]{slim ? 3 : 4, 12, 4};
            case RIGHT_LEG, LEFT_LEG -> new int[]{4, 12, 4};
        };
    }

    /** A peça tem segunda camada nesta textura? */
    public static boolean hasOverlay(Part part, boolean legacy) {
        return !legacy || part == Part.HEAD;
    }

    /**
     * Retângulo da textura para uma face.
     *
     * @param overlay segunda camada (chapéu, jaqueta, manga)
     * @param legacy  textura 64×32
     * @param slim    braços de 3 px
     */
    public static Rect uv(Part part, Face face, boolean overlay, boolean legacy, boolean slim) {
        Part source = legacy ? mirrorToRight(part) : part;
        int[] origin = origin(source, overlay, legacy);
        int[] dims = size(source, slim);
        return faceRect(origin[0], origin[1], dims[0], dims[1], dims[2], face);
    }

    /** No formato antigo os membros esquerdos usam a textura dos direitos. */
    private static Part mirrorToRight(Part part) {
        return switch (part) {
            case LEFT_ARM -> Part.RIGHT_ARM;
            case LEFT_LEG -> Part.RIGHT_LEG;
            default -> part;
        };
    }

    /** Canto superior esquerdo do bloco de 4 tiras da peça. */
    private static int[] origin(Part part, boolean overlay, boolean legacy) {
        if (overlay && legacy) {
            // Só o chapéu existe no formato antigo.
            return new int[]{32, 0};
        }
        return switch (part) {
            case HEAD      -> overlay ? new int[]{32, 0}  : new int[]{0, 0};
            case BODY      -> overlay ? new int[]{16, 32} : new int[]{16, 16};
            case RIGHT_ARM -> overlay ? new int[]{40, 32} : new int[]{40, 16};
            case RIGHT_LEG -> overlay ? new int[]{0, 32}  : new int[]{0, 16};
            case LEFT_ARM  -> overlay ? new int[]{48, 48} : new int[]{32, 48};
            case LEFT_LEG  -> overlay ? new int[]{0, 48}  : new int[]{16, 48};
        };
    }

    /**
     * Recorta a face dentro do bloco da peça.
     *
     * <p>Layout do bloco, com w = largura, h = altura, d = profundidade:
     * <pre>
     *        +---+---+
     *        |UP |DWN|          (altura d)
     *  +---+---+---+---+
     *  | R | F | L | B |        (altura h)
     *  +---+---+---+---+
     *    d   w   d   w
     * </pre>
     */
    private static Rect faceRect(int ox, int oy, int w, int h, int d, Face face) {
        return switch (face) {
            case UP    -> new Rect(ox + d, oy, w, d);
            case DOWN  -> new Rect(ox + d + w, oy, w, d);
            case RIGHT -> new Rect(ox, oy + d, d, h);
            case FRONT -> new Rect(ox + d, oy + d, w, h);
            case LEFT  -> new Rect(ox + d + w, oy + d, d, h);
            case BACK  -> new Rect(ox + d + w + d, oy + d, w, h);
        };
    }
}
