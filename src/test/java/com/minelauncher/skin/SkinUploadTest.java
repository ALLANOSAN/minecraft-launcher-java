package com.minelauncher.skin;

import com.minelauncher.models.GameProfile;
import okhttp3.Request;
import okio.Buffer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seam: a troca de skin na conta da Mojang.
 *
 * <p>O que sobe para a Mojang tem que estar exato — endpoint, token e o
 * multipart com {@code variant} e {@code file}. Aqui a requisição é montada
 * e inspecionada sem tocar na rede; o que não dá para testar assim (a
 * resposta do servidor) vira mapeamento de código HTTP para mensagem, que
 * também é testado.
 */
class SkinUploadTest {

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G'};

    private static GameProfile microsoftAccount() {
        GameProfile account = new GameProfile("Steve", UUID.randomUUID(), true);
        account.setAccessToken("token-de-teste");
        account.setTokenExpiry(System.currentTimeMillis() + 3_600_000);
        return account;
    }

    private static String bodyOf(Request request) throws IOException {
        Buffer buffer = new Buffer();
        assertNotNull(request.body(), "requisição sem corpo");
        request.body().writeTo(buffer);
        return buffer.readUtf8();
    }

    // ===== Requisição =====

    @Test
    void requestGoesToTheMojangSkinEndpointWithBearerToken() throws IOException {
        Request request = SkinUpload.buildRequest("token-de-teste", PNG_MAGIC, false);

        assertEquals("https://api.minecraftservices.com/minecraft/profile/skins",
                request.url().toString());
        assertEquals("POST", request.method());
        assertEquals("Bearer token-de-teste", request.header("Authorization"));
    }

    @Test
    void bodyIsMultipartWithVariantAndFile() throws IOException {
        Request request = SkinUpload.buildRequest("t", PNG_MAGIC, false);

        assertNotNull(request.body().contentType());
        assertEquals("multipart", request.body().contentType().type());
        assertEquals("form-data", request.body().contentType().subtype());

        String body = bodyOf(request);
        assertTrue(body.contains("name=\"variant\""), "falta a parte variant: " + body);
        assertTrue(body.contains("name=\"file\""), "falta a parte file: " + body);
        assertTrue(body.contains("filename="), "a parte file precisa de filename");
        assertTrue(body.contains("image/png"), "o arquivo tem que ir como image/png");
    }

    @Test
    void variantFollowsTheArmWidth() throws IOException {
        assertTrue(bodyOf(SkinUpload.buildRequest("t", PNG_MAGIC, false)).contains("classic"));
        assertTrue(bodyOf(SkinUpload.buildRequest("t", PNG_MAGIC, true)).contains("slim"));
    }

    @Test
    void pngBytesAreSentUntouched() throws IOException {
        // Comparacao em bytes: ler o multipart como texto corrompe o binario.
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 42};
        Buffer buffer = new Buffer();
        SkinUpload.buildRequest("t", png, false).body().writeTo(buffer);

        assertTrue(buffer.readByteString().indexOf(okio.ByteString.of(png)) >= 0,
                "os bytes do PNG nao chegaram inteiros no corpo");
    }

    // ===== Pré-condições =====

    @Test
    void offlineAccountCannotChangeSkin() {
        GameProfile offline = new GameProfile("Convidado", UUID.randomUUID(), false);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SkinUpload.requireUploadable(offline));
        assertTrue(error.getMessage().toLowerCase().contains("microsoft"),
                "a mensagem tem que dizer que precisa de conta Microsoft: " + error.getMessage());
    }

    @Test
    void accountWithoutTokenCannotChangeSkin() {
        GameProfile account = microsoftAccount();
        account.setAccessToken("");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SkinUpload.requireUploadable(account));
        assertTrue(error.getMessage().toLowerCase().contains("login"), error.getMessage());
    }

    @Test
    void expiredTokenIsRejectedBeforeHittingTheNetwork() {
        GameProfile account = microsoftAccount();
        account.setTokenExpiry(System.currentTimeMillis() - 1000);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SkinUpload.requireUploadable(account));
        assertTrue(error.getMessage().toLowerCase().contains("expir"), error.getMessage());
    }

    @Test
    void validMicrosoftAccountPasses() {
        assertDoesNotThrow(() -> SkinUpload.requireUploadable(microsoftAccount()));
    }

    @Test
    void nullAccountIsRejected() {
        assertThrows(IllegalStateException.class, () -> SkinUpload.requireUploadable(null));
    }

    // ===== Formato da imagem =====

    @Test
    void acceptsTheTwoSkinFormats() {
        assertDoesNotThrow(() -> SkinUpload.requireValidSize(64, 64));
        assertDoesNotThrow(() -> SkinUpload.requireValidSize(64, 32));
    }

    @Test
    void rejectsAnythingThatIsNotASkin() {
        // A Mojang recusa com 400 e mensagem inútil; melhor barrar antes.
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> SkinUpload.requireValidSize(128, 128));
        assertTrue(error.getMessage().contains("64"), error.getMessage());

        assertThrows(IllegalArgumentException.class, () -> SkinUpload.requireValidSize(64, 63));
        assertThrows(IllegalArgumentException.class, () -> SkinUpload.requireValidSize(0, 0));
    }

    // ===== Erros do servidor =====

    @Test
    void httpErrorsBecomeMessagesTheUserCanActOn() {
        assertTrue(SkinUpload.describeFailure(401).toLowerCase().contains("login"));
        assertTrue(SkinUpload.describeFailure(403).toLowerCase().contains("permiss"));
        assertTrue(SkinUpload.describeFailure(429).toLowerCase().contains("aguarde"));
        assertTrue(SkinUpload.describeFailure(400).toLowerCase().contains("inválid"));
        assertTrue(SkinUpload.describeFailure(503).contains("503"),
                "código desconhecido deve aparecer na mensagem para dar o que investigar");
    }
}
