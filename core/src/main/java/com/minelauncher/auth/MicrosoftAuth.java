package com.minelauncher.auth;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minelauncher.models.GameProfile;
import com.minelauncher.utils.JsonUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Autenticação Microsoft via Device Code Flow.
 * Compatível com Windows, Linux e macOS sem necessidade de WebView.
 */
public class MicrosoftAuth {

    private static final Logger LOG = LoggerFactory.getLogger(MicrosoftAuth.class);
    private static final String CLIENT_ID = "00000000402b5328"; // App ID do Minecraft Launcher oficial
    // O ID acima é um app do login.live.com (conta Microsoft pessoal). No
    // login.microsoftonline.com ele não existe e a Microsoft responde
    // AADSTS700016. Escopo de título: o token vai para a Xbox Live como "t=".
    private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final String DEVICE_CODE_URL = "https://login.live.com/oauth20_connect.srf";
    private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";

    private static final MediaType FORM = MediaType.get("application/x-www-form-urlencoded");
    private static final MediaType JSON = MediaType.get("application/json");

    private final OkHttpClient httpClient;

    public MicrosoftAuth() {
        this(com.minelauncher.launcher.HttpClient.getInstance());
    }

    MicrosoftAuth(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** Status e corpo já lidos; a conexão é fechada antes de devolver. */
    private record Resposta(int status, String corpo) {}

    private Resposta enviar(Request request) throws IOException {
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            return new Resposta(response.code(), body == null ? "" : body.string());
        }
    }

    private static Request postForm(String url, String corpo) {
        return new Request.Builder().url(url).post(RequestBody.create(corpo, FORM)).build();
    }

    private static Request postJson(String url, String corpo) {
        return new Request.Builder().url(url)
                .header("Accept", "application/json")
                .post(RequestBody.create(corpo, JSON))
                .build();
    }

    /**
     * Lançada quando o refresh token foi revogado, expirou completamente
     * (>1 ano sem uso), ou a chamada de refresh retornou erro. Indica
     * que o usuário precisa refazer o login Microsoft. CRIT-3.
     */
    public static class RefreshTokenExpiredException extends RuntimeException {
        public RefreshTokenExpiredException(String message) { super(message); }
        public RefreshTokenExpiredException(String message, Throwable cause) { super(message, cause); }
    }

    public record DeviceCodeResponse(
            String user_code,
            String verification_uri,
            String device_code,
            int interval,
            int expires_in
    ) {}

    /**
     * Inicia o fluxo de login Microsoft.
     * @param onCodeReceived Callback chamado quando o código e a URL estão prontos para exibição.
     */
    public CompletableFuture<GameProfile> login(Consumer<DeviceCodeResponse> onCodeReceived) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. Solicitar Device Code
                DeviceCodeResponse dcr = requestDeviceCode();
                onCodeReceived.accept(dcr);

                // 2. Polling para obter o MS Token
                TokenResponse msTokens = pollForMicrosoftToken(dcr);

                // 3 a 5. Xbox Live (XBL), XSTS e token do Minecraft
                String mcAccessToken = tokenDoMinecraft(msTokens.accessToken);

                // 6. Buscar Perfil Minecraft
                JsonObject profile = getMinecraftProfile(mcAccessToken);
                String name = JsonUtils.getStringOrThrow(profile, "name", "MinecraftProfile");
                String id = JsonUtils.getStringOrThrow(profile, "id", "MinecraftProfile");
                UUID uuid = UUID.fromString(id.replaceFirst(
                        "(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));

                // BUG-1: isMicrosoft = true para contas autenticadas via Microsoft.
                GameProfile gameProfile = new GameProfile(name, uuid, true);
                gameProfile.setAccessToken(mcAccessToken);
                // CRIT-3 do code-review: persistir refresh token + expiry para
                // evitar re-login diário (Mojang access tokens expiram em ~24h).
                gameProfile.setRefreshToken(msTokens.refreshToken);
                gameProfile.setTokenExpiry(System.currentTimeMillis() + msTokens.expiresInMs);

                LOG.info("Login Microsoft concluído: {} (token expira em {}min)",
                        name, msTokens.expiresInMs / 60000);
                return gameProfile;

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Login Microsoft interrompido", e);
            } catch (Exception e) {
                LOG.error("Falha no login Microsoft", e);
                throw new RuntimeException(
                        e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), e);
            }
        });
    }

    /**
     * CRIT-3: renova o access token do Minecraft usando o refresh token salvo.
     * Chamado antes de lançar o jogo se {@link GameProfile#isTokenExpired()} for
     * true. Atualiza o profile in-place com os novos tokens.
     *
     * @param profile profile existente (precisa ter refresh token)
     * @return profile atualizado
     * @throws IOException se o refresh falhar (token revogado, expirado, etc.)
     */
    public GameProfile refreshTokens(GameProfile profile) throws IOException, InterruptedException {
        if (profile == null || profile.getRefreshToken() == null || profile.getRefreshToken().isEmpty()) {
            throw new IOException("Profile sem refresh token — re-login necessário");
        }

        String body = "grant_type=refresh_token" +
                "&client_id=" + CLIENT_ID +
                "&scope=" + URLEncoder.encode(SCOPE, StandardCharsets.UTF_8) +
                "&refresh_token=" + URLEncoder.encode(profile.getRefreshToken(), StandardCharsets.UTF_8);

        Resposta response = enviar(postForm(TOKEN_URL, body));
        JsonObject json;
        try {
            json = JsonParser.parseString(response.corpo()).getAsJsonObject();
        } catch (Exception parseErr) {
            throw new IOException("Resposta inválida do token endpoint no refresh: " + response.corpo(), parseErr);
        }

        if (response.status() != 200) {
            // Preserva error_description para diagnóstico
            String error = JsonUtils.getStringOrNull(json, "error");
            String desc = JsonUtils.getStringOrNull(json, "error_description");
            throw new IOException("Refresh token falhou (HTTP " + response.status() + "): "
                    + (error != null ? error : "?")
                    + (desc != null ? " — " + desc : ""));
        }

        String newAccess = JsonUtils.getStringOrThrow(json, "access_token", "RefreshToken");
        String newRefresh = JsonUtils.getStringOrNull(json, "refresh_token");
        long expiresIn = JsonUtils.getIntOrDefault(json, "expires_in", 86400);

        // O token renovado é da Microsoft; o jogo precisa do token do Minecraft,
        // então a renovação refaz XBL → XSTS → Minecraft (antes gravava o da MS).
        profile.setAccessToken(tokenDoMinecraft(newAccess));
        if (newRefresh != null) {
            // Microsoft rotaciona o refresh token; sempre usar o novo se vier
            profile.setRefreshToken(newRefresh);
        }
        profile.setTokenExpiry(System.currentTimeMillis() + expiresIn * 1000L);
        LOG.info("Access token renovado para {} (expira em {}s)", profile.getName(), expiresIn);
        return profile;
    }

    /**
     * Encapsula o trio access_token/refresh_token/expires_in do endpoint /token.
     * Só usado durante o fluxo inicial de login.
     */
    private record TokenResponse(String accessToken, String refreshToken, long expiresInMs) {}

    private DeviceCodeResponse requestDeviceCode() throws IOException, InterruptedException {
        String body = "client_id=" + CLIENT_ID +
                "&scope=" + URLEncoder.encode(SCOPE, StandardCharsets.UTF_8) +
                "&response_type=device_code";

        Resposta response = enviar(postForm(DEVICE_CODE_URL, body));
        if (response.status() != 200) {
            throw new IOException("Erro ao pedir device code (HTTP " + response.status() + "): " + response.corpo());
        }

        JsonObject json = JsonParser.parseString(response.corpo()).getAsJsonObject();
        return new DeviceCodeResponse(
                JsonUtils.getStringOrThrow(json, "user_code", "DeviceCode"),
                JsonUtils.getStringOrThrow(json, "verification_uri", "DeviceCode"),
                JsonUtils.getStringOrThrow(json, "device_code", "DeviceCode"),
                JsonUtils.getIntOrDefault(json, "interval", 5),
                JsonUtils.getIntOrDefault(json, "expires_in", 900)
        );
    }

    private TokenResponse pollForMicrosoftToken(DeviceCodeResponse dcr) throws IOException, InterruptedException {
        String body = "grant_type=device_code" +
                "&client_id=" + CLIENT_ID +
                "&device_code=" + URLEncoder.encode(dcr.device_code(), StandardCharsets.UTF_8);

        long start = System.currentTimeMillis();
        long expiry = start + (dcr.expires_in() * 1000L);
        int currentInterval = dcr.interval();

        while (System.currentTimeMillis() < expiry) {
            Resposta response = enviar(postForm(TOKEN_URL, body));
            JsonObject json;
            try {
                json = JsonParser.parseString(response.corpo()).getAsJsonObject();
            } catch (Exception parseErr) {
                throw new IOException("Resposta inválida do Microsoft token endpoint: " + response.corpo(), parseErr);
            }

            if (response.status() == 200) {
                String access = JsonUtils.getStringOrThrow(json, "access_token", "TokenResponse");
                String refresh = JsonUtils.getStringOrNull(json, "refresh_token");
                long expiresIn = JsonUtils.getIntOrDefault(json, "expires_in", 86400);
                return new TokenResponse(access, refresh, expiresIn * 1000L);
            }

            String error = JsonUtils.getStringOrNull(json, "error");
            // Preserva error_description para diagnóstico (antes era perdido)
            String errorDesc = JsonUtils.getStringOrNull(json, "error_description");

            switch (error != null ? error : "") {
                case "authorization_pending":
                    break;
                case "slow_down":
                    currentInterval += 5;
                    LOG.debug("Microsoft solicitou slow_down; novo interval={}s", currentInterval);
                    break;
                case "expired_token":
                    throw new IOException("Device code expirou. Reinicie o login.");
                case "access_denied":
                    throw new IOException("Usuário negou a autorização.");
                case "":
                    throw new IOException("Resposta sem campo 'error' (HTTP " + response.status() + "): " + response.corpo());
                default:
                    throw new IOException("Erro no polling Microsoft: " + error
                            + (errorDesc != null ? " — " + errorDesc : ""));
            }

            Thread.sleep(currentInterval * 1000L);
        }
        throw new IOException("Tempo de login expirado");
    }

    /** Cadeia Xbox Live → XSTS → Minecraft, a partir do token da Microsoft. */
    private String tokenDoMinecraft(String msAccessToken) throws IOException, InterruptedException {
        JsonObject xblResponse = authenticateXBL(msAccessToken);
        String xblToken = JsonUtils.getStringOrThrow(xblResponse, "Token", "XBL");
        String xblUserHash = extractUhsFromXbl(xblResponse);
        JsonObject xstsResponse = authenticateXSTS(xblToken);
        String xstsToken = JsonUtils.getStringOrThrow(xstsResponse, "Token", "XSTS");
        return getMinecraftToken(xblUserHash, xstsToken);
    }

    private JsonObject authenticateXBL(String msAccessToken) throws IOException, InterruptedException {
        JsonObject properties = new JsonObject();
        properties.addProperty("AuthMethod", "RPS");
        properties.addProperty("SiteName", "user.auth.xboxlive.com");
        properties.addProperty("RpsTicket", "t=" + msAccessToken);

        JsonObject body = new JsonObject();
        body.add("Properties", properties);
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");

        Resposta response = enviar(postJson("https://user.auth.xboxlive.com/user/authenticate", body.toString()));
        if (response.status() != 200) {
            throw new IOException("Erro XBL (HTTP " + response.status() + "): " + response.corpo());
        }
        return JsonParser.parseString(response.corpo()).getAsJsonObject();
    }

    private String extractUhsFromXbl(JsonObject xblResponse) {
        JsonObject displayClaims = xblResponse.getAsJsonObject("DisplayClaims");
        if (displayClaims == null) {
            throw new IllegalStateException("XBL response sem DisplayClaims");
        }
        JsonArray xui = displayClaims.getAsJsonArray("xui");
        if (xui == null || xui.isEmpty()) {
            throw new IllegalStateException("XBL response sem xui array");
        }
        JsonElement first = xui.get(0);
        if (first == null || first.isJsonNull()) {
            throw new IllegalStateException("XBL xui[0] ausente");
        }
        JsonObject firstObj = first.getAsJsonObject();
        JsonElement uhs = firstObj.get("uhs");
        if (uhs == null || uhs.isJsonNull()) {
            throw new IllegalStateException("XBL xui[0] sem campo uhs");
        }
        return uhs.getAsString();
    }

    private JsonObject authenticateXSTS(String xblToken) throws IOException, InterruptedException {
        JsonObject properties = new JsonObject();
        properties.addProperty("SandboxId", "RETAIL");
        JsonArray userTokens = new JsonArray();
        userTokens.add(xblToken);
        properties.add("UserTokens", userTokens);

        JsonObject body = new JsonObject();
        body.add("Properties", properties);
        body.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        body.addProperty("TokenType", "JWT");

        Resposta response = enviar(postJson("https://xsts.auth.xboxlive.com/xsts/authorize", body.toString()));
        if (response.status() != 200) {
            throw new IOException("Erro XSTS (HTTP " + response.status() + "): " + response.corpo());
        }
        return JsonParser.parseString(response.corpo()).getAsJsonObject();
    }

    private String getMinecraftToken(String uhs, String xstsToken) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);

        Resposta response = enviar(postJson("https://api.minecraftservices.com/authentication/login_with_xbox", body.toString()));
        if (response.status() != 200) {
            throw new IOException("Erro Minecraft Login (HTTP " + response.status() + "): " + response.corpo());
        }
        JsonObject json = JsonParser.parseString(response.corpo()).getAsJsonObject();
        return JsonUtils.getStringOrThrow(json, "access_token", "MinecraftToken");
    }

    private JsonObject getMinecraftProfile(String mcAccessToken) throws IOException, InterruptedException {
        Resposta response = enviar(new Request.Builder().url("https://api.minecraftservices.com/minecraft/profile")
                .header("Authorization", "Bearer " + mcAccessToken).get().build());
        if (response.status() == 404) {
            // A Mojang responde 404 quando a conta não tem o Java (ou não criou o nome)
            throw new IOException("Esta conta Microsoft não tem o Minecraft: Java Edition "
                    + "(ou ainda não criou o nome de jogador).");
        }
        if (response.status() != 200) {
            throw new IOException("Erro Perfil Minecraft (HTTP " + response.status() + "): " + response.corpo());
        }
        return JsonParser.parseString(response.corpo()).getAsJsonObject();
    }
}
