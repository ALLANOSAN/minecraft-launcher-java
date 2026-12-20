package com.minelauncher.auth;

import com.minelauncher.models.GameProfile;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MicrosoftAuthTest {

    private final List<Request> pedidos = new ArrayList<>();

    private OkHttpClient respondendo(int codigo, String json) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            pedidos.add(chain.request());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigo)
                    .message("teste")
                    .body(ResponseBody.create(json, MediaType.get("application/json")))
                    .build();
        }).build();
    }

    /** Responde pela URL completa do pedido, como se fossem os servidores reais. */
    private OkHttpClient respondendoPorUrl(Map<String, String> respostas) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            pedidos.add(chain.request());
            String url = chain.request().url().toString();
            String json = respostas.get(url);
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(json != null ? 200 : 404)
                    .message("teste")
                    .body(ResponseBody.create(json != null ? json : "{}", MediaType.get("application/json")))
                    .build();
        }).build();
    }

    private Request pedidoPara(String url) {
        return pedidos.stream().filter(r -> r.url().toString().equals(url)).findFirst()
                .orElseThrow(() -> new AssertionError("Nenhum pedido para " + url + "; houve: " + pedidos));
    }

    private static GameProfile perfilComRefresh() {
        GameProfile p = new GameProfile();
        p.setName("Steve");
        p.setRefreshToken("r1");
        return p;
    }

    private static String corpoDe(Request r) throws IOException {
        Buffer b = new Buffer();
        r.body().writeTo(b);
        return b.readUtf8();
    }

    @Test
    void refreshAtualizaOsTokensDoPerfil() throws Exception {
        // O jogo precisa do token do Minecraft: a renovação refaz MS → XBL → XSTS → Minecraft
        MicrosoftAuth auth = new MicrosoftAuth(respondendoPorUrl(Map.of(
                "https://login.live.com/oauth20_token.srf",
                "{\"access_token\":\"a2\",\"refresh_token\":\"r2\",\"expires_in\":3600}",
                "https://user.auth.xboxlive.com/user/authenticate",
                "{\"Token\":\"xbl2\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs2\"}]}}",
                "https://xsts.auth.xboxlive.com/xsts/authorize",
                "{\"Token\":\"xsts2\"}",
                "https://api.minecraftservices.com/authentication/login_with_xbox",
                "{\"access_token\":\"mc2\"}")));

        GameProfile p = auth.refreshTokens(perfilComRefresh());

        assertEquals("mc2", p.getAccessToken());
        assertEquals("r2", p.getRefreshToken());
        Request pedido = pedidoPara("https://login.live.com/oauth20_token.srf");
        assertEquals("POST", pedido.method());
        assertTrue(pedido.body().contentType().toString().startsWith("application/x-www-form-urlencoded"));
        assertTrue(corpoDe(pedido).contains("grant_type=refresh_token"));
        assertTrue(corpoDe(pedido).contains("refresh_token=r1"));
        assertTrue(corpoDe(pedido).contains("scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL"));
        assertTrue(corpoDe(pedidoPara("https://user.auth.xboxlive.com/user/authenticate")).contains("\"RpsTicket\":\"t=a2\""));
    }

    @Test
    void perfilSemJavaDaMensagemClara() throws Exception {
        // Sem o /minecraft/profile no mapa, o interceptor responde 404, como a Mojang
        MicrosoftAuth auth = new MicrosoftAuth(respondendoPorUrl(Map.of(
                "https://login.live.com/oauth20_connect.srf",
                "{\"user_code\":\"ABCD\",\"verification_uri\":\"https://www.microsoft.com/link\","
                        + "\"device_code\":\"dc1\",\"interval\":0,\"expires_in\":60}",
                "https://login.live.com/oauth20_token.srf",
                "{\"access_token\":\"ms1\",\"refresh_token\":\"r1\",\"expires_in\":3600}",
                "https://user.auth.xboxlive.com/user/authenticate",
                "{\"Token\":\"xbl1\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs1\"}]}}",
                "https://xsts.auth.xboxlive.com/xsts/authorize",
                "{\"Token\":\"xsts1\"}",
                "https://api.minecraftservices.com/authentication/login_with_xbox",
                "{\"access_token\":\"mc1\"}")));

        java.util.concurrent.ExecutionException e = assertThrows(java.util.concurrent.ExecutionException.class,
                () -> auth.login(codigo -> { }).get());

        assertTrue(e.getCause().getMessage().contains("não tem o Minecraft: Java Edition"), e.getCause().getMessage());
    }

    @Test
    void loginUsaOLoginLiveEOTicketDeTitulo() throws Exception {
        // O ID do launcher oficial é um app do login.live.com; no
        // login.microsoftonline.com ele dá AADSTS700016.
        MicrosoftAuth auth = new MicrosoftAuth(respondendoPorUrl(Map.of(
                "https://login.live.com/oauth20_connect.srf",
                "{\"user_code\":\"ABCD\",\"verification_uri\":\"https://www.microsoft.com/link\","
                        + "\"device_code\":\"dc1\",\"interval\":0,\"expires_in\":60}",
                "https://login.live.com/oauth20_token.srf",
                "{\"access_token\":\"ms1\",\"refresh_token\":\"r1\",\"expires_in\":3600}",
                "https://user.auth.xboxlive.com/user/authenticate",
                "{\"Token\":\"xbl1\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs1\"}]}}",
                "https://xsts.auth.xboxlive.com/xsts/authorize",
                "{\"Token\":\"xsts1\"}",
                "https://api.minecraftservices.com/authentication/login_with_xbox",
                "{\"access_token\":\"mc1\"}",
                "https://api.minecraftservices.com/minecraft/profile",
                "{\"name\":\"Steve\",\"id\":\"0123456789abcdef0123456789abcdef\"}")));

        GameProfile p = auth.login(codigo -> { }).get();

        assertEquals("Steve", p.getName());
        assertEquals("mc1", p.getAccessToken());
        String pedidoCodigo = corpoDe(pedidoPara("https://login.live.com/oauth20_connect.srf"));
        assertTrue(pedidoCodigo.contains("client_id=00000000402b5328"));
        assertTrue(pedidoCodigo.contains("response_type=device_code"));
        assertTrue(pedidoCodigo.contains("scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL"));
        String pedidoToken = corpoDe(pedidoPara("https://login.live.com/oauth20_token.srf"));
        assertTrue(pedidoToken.contains("grant_type=device_code"));
        assertTrue(pedidoToken.contains("device_code=dc1"));
        String pedidoXbl = corpoDe(pedidoPara("https://user.auth.xboxlive.com/user/authenticate"));
        assertTrue(pedidoXbl.contains("\"RpsTicket\":\"t=ms1\""));
        // Com "Authenticate" no lugar de "TokenType" a Xbox Live responde 400 sem corpo.
        assertTrue(pedidoXbl.contains("\"TokenType\":\"JWT\""), pedidoXbl);
        String pedidoXsts = corpoDe(pedidoPara("https://xsts.auth.xboxlive.com/xsts/authorize"));
        assertTrue(pedidoXsts.contains("\"TokenType\":\"JWT\""), pedidoXsts);
    }

    @Test
    void refreshRecusadoMostraOErroDaMicrosoft() {
        MicrosoftAuth auth = new MicrosoftAuth(respondendo(400,
                "{\"error\":\"invalid_grant\",\"error_description\":\"token revogado\"}"));

        IOException e = assertThrows(IOException.class, () -> auth.refreshTokens(perfilComRefresh()));

        assertTrue(e.getMessage().contains("HTTP 400"));
        assertTrue(e.getMessage().contains("invalid_grant"));
    }
}
