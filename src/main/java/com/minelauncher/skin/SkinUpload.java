package com.minelauncher.skin;

import com.minelauncher.models.GameProfile;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Troca a skin da conta na Mojang — a que o jogo usa de verdade, não só a
 * prévia do launcher.
 *
 * <p>Endpoint oficial: {@code POST /minecraft/profile/skins} da
 * {@code api.minecraftservices.com}, autenticado com o mesmo access token
 * usado para entrar no jogo, e com o arquivo indo como multipart junto do
 * campo {@code variant} (braço clássico ou fino).
 *
 * <p>Aqui só se monta a requisição e se traduzem os erros: o envio em si
 * fica no {@link SkinManager}. Assim a parte que precisa estar exata —
 * endpoint, cabeçalho, formato do corpo — é verificável sem rede.
 */
public final class SkinUpload {

    public static final String ENDPOINT =
            "https://api.minecraftservices.com/minecraft/profile/skins";

    private static final MediaType PNG = MediaType.get("image/png");

    private SkinUpload() {}

    /** Monta a requisição de troca de skin. */
    public static Request buildRequest(String accessToken, byte[] png, boolean slim) {
        MultipartBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("variant", slim ? "slim" : "classic")
                .addFormDataPart("file", "skin.png", RequestBody.create(png, PNG))
                .build();

        return new Request.Builder()
                .url(ENDPOINT)
                .header("Authorization", "Bearer " + accessToken)
                .post(body)
                .build();
    }

    /**
     * A conta pode trocar de skin?
     *
     * <p>Conta offline não existe na Mojang, e token vencido devolve 401 com
     * mensagem vazia — melhor barrar antes com um texto que diga o que fazer.
     *
     * @throws IllegalStateException com mensagem pronta para a interface
     */
    public static void requireUploadable(GameProfile account) {
        if (account == null) {
            throw new IllegalStateException("Nenhuma conta selecionada.");
        }
        if (!account.isMicrosoft()) {
            throw new IllegalStateException(
                    "Trocar a skin do jogo exige conta Microsoft — a conta offline não existe na Mojang.");
        }
        String token = account.getAccessToken();
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Sessão sem token; faça login novamente.");
        }
        if (account.isTokenExpired()) {
            throw new IllegalStateException("Sessão expirada; entre de novo com a conta Microsoft.");
        }
    }

    /**
     * O PNG tem tamanho de skin?
     *
     * <p>A Mojang recusa outros tamanhos com um 400 sem explicação; barrar
     * aqui deixa claro para o usuário o que está errado.
     */
    public static void requireValidSize(int width, int height) {
        boolean modern = width == 64 && height == 64;
        boolean legacy = width == 64 && height == 32;
        if (!modern && !legacy) {
            throw new IllegalArgumentException(
                    "Skin precisa ser PNG de 64x64 (ou 64x32 no formato antigo); veio "
                            + width + "x" + height + ".");
        }
    }

    /** Traduz o código HTTP em algo acionável. */
    public static String describeFailure(int httpCode) {
        return switch (httpCode) {
            case 401 -> "Sessão expirada. Faça login de novo com a conta Microsoft.";
            case 403 -> "Sem permissão para trocar a skin desta conta.";
            case 400 -> "A Mojang recusou o arquivo: skin inválida.";
            case 429 -> "Muitas trocas de skin seguidas. Aguarde alguns minutos.";
            default -> "A Mojang respondeu HTTP " + httpCode + " ao trocar a skin.";
        };
    }
}
