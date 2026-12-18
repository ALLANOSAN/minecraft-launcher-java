package com.minelauncher.android.versoes;

import com.google.gson.Gson;
import com.minelauncher.models.VersionInfo;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class FiltroDeVersoesTest {

    // VersionInfo do core só tem getters; o teste monta pelo Gson, como o manifest real
    private static VersionInfo v(String id, String tipo) {
        return new Gson().fromJson("{\"id\":\"" + id + "\",\"type\":\"" + tipo + "\"}", VersionInfo.class);
    }

    private final List<VersionInfo> todas = Arrays.asList(
            v("25w51a", "snapshot"), v("1.21.11", "release"), v("1.21.1", "release"), v("b1.7.3", "old_beta"));

    @Test
    public void soReleasesPorPadrao() {
        List<VersionInfo> r = FiltroDeVersoes.filtrar(todas, false);
        assertEquals(2, r.size());
        assertEquals("1.21.11", r.get(0).getId());
    }

    @Test
    public void snapshotsQuandoPedido() {
        List<VersionInfo> r = FiltroDeVersoes.filtrar(todas, true);
        assertEquals(3, r.size());
        assertEquals("25w51a", r.get(0).getId());
    }
}
