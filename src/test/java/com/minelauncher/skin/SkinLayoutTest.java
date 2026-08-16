package com.minelauncher.skin;

import com.minelauncher.skin.SkinLayout.Face;
import com.minelauncher.skin.SkinLayout.Part;
import com.minelauncher.skin.SkinLayout.Rect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: onde cada face de cada parte do corpo vive dentro do PNG da skin.
 *
 * <p>Os valores vêm do layout do formato de skin do Minecraft, não de
 * recalcular o que o código faz — é o retângulo que o jogo lê para cada
 * face. Errar um deles põe a textura da nuca no rosto, e isso não aparece
 * em nenhum outro teste.
 */
class SkinLayoutTest {

    // ===== Formato moderno 64x64 =====

    @Test
    void head_facesFollowTheStandardCross() {
        assertEquals(new Rect(8, 0, 8, 8), SkinLayout.uv(Part.HEAD, Face.UP, false, false, false));
        assertEquals(new Rect(16, 0, 8, 8), SkinLayout.uv(Part.HEAD, Face.DOWN, false, false, false));
        assertEquals(new Rect(0, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.RIGHT, false, false, false));
        assertEquals(new Rect(8, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.FRONT, false, false, false));
        assertEquals(new Rect(16, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.LEFT, false, false, false));
        assertEquals(new Rect(24, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.BACK, false, false, false));
    }

    @Test
    void head_overlayIsTheHatLayer32PixelsToTheRight() {
        assertEquals(new Rect(40, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.FRONT, true, false, false));
        assertEquals(new Rect(56, 8, 8, 8), SkinLayout.uv(Part.HEAD, Face.BACK, true, false, false));
    }

    @Test
    void body_isEightWideTwelveTallFourDeep() {
        assertEquals(new Rect(20, 16, 8, 4), SkinLayout.uv(Part.BODY, Face.UP, false, false, false));
        assertEquals(new Rect(16, 20, 4, 12), SkinLayout.uv(Part.BODY, Face.RIGHT, false, false, false));
        assertEquals(new Rect(20, 20, 8, 12), SkinLayout.uv(Part.BODY, Face.FRONT, false, false, false));
        assertEquals(new Rect(32, 20, 8, 12), SkinLayout.uv(Part.BODY, Face.BACK, false, false, false));
    }

    @Test
    void body_overlayIsSixteenPixelsBelow() {
        assertEquals(new Rect(20, 36, 8, 12), SkinLayout.uv(Part.BODY, Face.FRONT, true, false, false));
    }

    @Test
    void rightArmAndRightLeg_haveTheirOwnRegions() {
        assertEquals(new Rect(44, 20, 4, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.FRONT, false, false, false));
        assertEquals(new Rect(44, 36, 4, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.FRONT, true, false, false));
        assertEquals(new Rect(4, 20, 4, 12), SkinLayout.uv(Part.RIGHT_LEG, Face.FRONT, false, false, false));
        assertEquals(new Rect(4, 36, 4, 12), SkinLayout.uv(Part.RIGHT_LEG, Face.FRONT, true, false, false));
    }

    @Test
    void leftLimbs_liveInTheBottomHalfAddedIn18() {
        assertEquals(new Rect(36, 52, 4, 12), SkinLayout.uv(Part.LEFT_ARM, Face.FRONT, false, false, false));
        assertEquals(new Rect(52, 52, 4, 12), SkinLayout.uv(Part.LEFT_ARM, Face.FRONT, true, false, false));
        assertEquals(new Rect(20, 52, 4, 12), SkinLayout.uv(Part.LEFT_LEG, Face.FRONT, false, false, false));
        assertEquals(new Rect(4, 52, 4, 12), SkinLayout.uv(Part.LEFT_LEG, Face.FRONT, true, false, false));
    }

    // ===== Braço fino (Alex) =====

    @Test
    void slimArms_areThreePixelsWideButKeepFourPixelsOfDepth() {
        assertEquals(new Rect(44, 20, 3, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.FRONT, false, false, true));
        assertEquals(new Rect(51, 20, 3, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.BACK, false, false, true));
        // As faces laterais mostram a profundidade, que não muda no slim.
        assertEquals(new Rect(40, 20, 4, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.RIGHT, false, false, true));
        assertEquals(new Rect(47, 20, 4, 12), SkinLayout.uv(Part.RIGHT_ARM, Face.LEFT, false, false, true));
        assertEquals(new Rect(44, 16, 3, 4), SkinLayout.uv(Part.RIGHT_ARM, Face.UP, false, false, true));
    }

    @Test
    void slimDoesNotChangeBodyOrLegs() {
        assertEquals(SkinLayout.uv(Part.BODY, Face.FRONT, false, false, false),
                SkinLayout.uv(Part.BODY, Face.FRONT, false, false, true));
        assertEquals(SkinLayout.uv(Part.RIGHT_LEG, Face.FRONT, false, false, false),
                SkinLayout.uv(Part.RIGHT_LEG, Face.FRONT, false, false, true));
    }

    @Test
    void partSize_reflectsSlimArms() {
        assertArrayEquals(new int[]{4, 12, 4}, SkinLayout.size(Part.RIGHT_ARM, false));
        assertArrayEquals(new int[]{3, 12, 4}, SkinLayout.size(Part.RIGHT_ARM, true));
        assertArrayEquals(new int[]{8, 8, 8}, SkinLayout.size(Part.HEAD, false));
        assertArrayEquals(new int[]{8, 12, 4}, SkinLayout.size(Part.BODY, false));
        assertArrayEquals(new int[]{4, 12, 4}, SkinLayout.size(Part.LEFT_LEG, true));
    }

    // ===== Formato legado 64x32 =====

    @Test
    void legacySkins_mirrorTheRightLimbsBecauseTheLeftOnesDoNotExist() {
        // Numa skin 64x32 a metade de baixo não existe: braço e perna
        // esquerdos usam a textura dos direitos, espelhada pelo modelo.
        assertEquals(SkinLayout.uv(Part.RIGHT_ARM, Face.FRONT, false, true, false),
                SkinLayout.uv(Part.LEFT_ARM, Face.FRONT, false, true, false));
        assertEquals(SkinLayout.uv(Part.RIGHT_LEG, Face.BACK, false, true, false),
                SkinLayout.uv(Part.LEFT_LEG, Face.BACK, false, true, false));
    }

    @Test
    void legacySkins_onlyTheHatOverlayExists() {
        assertTrue(SkinLayout.hasOverlay(Part.HEAD, true));
        assertFalse(SkinLayout.hasOverlay(Part.BODY, true));
        assertFalse(SkinLayout.hasOverlay(Part.LEFT_ARM, true));

        assertTrue(SkinLayout.hasOverlay(Part.BODY, false), "no formato moderno tudo tem segunda camada");
    }

    @Test
    void legacyDetection_isByTextureHeight() {
        assertTrue(SkinLayout.isLegacy(64, 32));
        assertFalse(SkinLayout.isLegacy(64, 64));
    }

    // ===== Detecção de braço fino =====

    @Test
    void slimDetection_usesTheGapLeftByTheNarrowerArm() {
        // Numa skin clássica o pixel (54,20) faz parte da face de trás do
        // braço; no slim esse braço é 1px mais estreito e o pixel fica vazio.
        assertTrue(SkinLayout.isSlim((x, y) -> false), "textura toda transparente ali → slim");
        assertFalse(SkinLayout.isSlim((x, y) -> x == 54 && y == 20), "pixel opaco em (54,20) → clássico");
    }

    // ===== Sanidade geral =====

    @Test
    void everyRectStaysInsideTheTexture() {
        for (Part part : Part.values()) {
            for (Face face : Face.values()) {
                for (boolean overlay : new boolean[]{false, true}) {
                    for (boolean slim : new boolean[]{false, true}) {
                        if (overlay && !SkinLayout.hasOverlay(part, false)) continue;
                        Rect r = SkinLayout.uv(part, face, overlay, false, slim);
                        assertTrue(r.x() >= 0 && r.y() >= 0, part + "/" + face + " negativo: " + r);
                        assertTrue(r.x() + r.w() <= 64, part + "/" + face + " estoura em x: " + r);
                        assertTrue(r.y() + r.h() <= 64, part + "/" + face + " estoura em y: " + r);
                    }
                }
            }
        }
    }

    @Test
    void legacyRectsStayInsideTheTopHalf() {
        for (Part part : Part.values()) {
            for (Face face : Face.values()) {
                Rect r = SkinLayout.uv(part, face, false, true, false);
                assertTrue(r.y() + r.h() <= 32,
                        part + "/" + face + " sai da metade de cima numa skin 64x32: " + r);
            }
        }
    }
}
