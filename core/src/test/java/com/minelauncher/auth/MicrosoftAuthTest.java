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
        MicrosoftAuth auth = new MicrosoftAuth(respondendo(200,
                "{\"access_token\":\"a2\",\"refresh_token\":\"r2\",\"expires_in\":3600}"));

        GameProfile p = auth.refreshTokens(perfilComRefresh());

        assertEquals("a2", p.getAccessToken());
        assertEquals("r2", p.getRefreshToken());
        Request pedido = pedidos.get(0);
        assertEquals("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", pedido.url().toString());
        assertEquals("POST", pedido.method());
        assertTrue(pedido.body().contentType().toString().startsWith("application/x-www-form-urlencoded"));
        assertTrue(corpoDe(pedido).contains("grant_type=refresh_token"));
        assertTrue(corpoDe(pedido).contains("refresh_token=r1"));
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
