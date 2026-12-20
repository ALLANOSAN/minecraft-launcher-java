package com.minelauncher.android.configuracoes;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.android.perfis.Memoria;
import com.minelauncher.android.versoes.VersoesFragment;
import com.minelauncher.launcher.JavaRequirement;
import com.minelauncher.models.LaunchProfile;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Tela Configurações: memória do perfil ativo, Java e preferências, como o settingsPane do PC. */
public class ConfiguracoesFragment extends Fragment implements MainActivity.PerfilAtivoMudou {

    private View memoria;
    private EditText min;
    private EditText max;
    private TextView memoriaInfo;
    private TextView java;
    private int limite;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_configuracoes, container, false);
        memoria = v.findViewById(R.id.ml_cfg_memoria);
        min = v.findViewById(R.id.ml_cfg_min);
        max = v.findViewById(R.id.ml_cfg_max);
        memoriaInfo = v.findViewById(R.id.ml_cfg_memoria_info);
        java = v.findViewById(R.id.ml_cfg_java);
        limite = Memoria.limiteMaximoMb(ramDoAparelhoMb());
        v.findViewById(R.id.ml_cfg_salvar).setOnClickListener(b -> salvarMemoria());

        SwitchCompat snapshots = v.findViewById(R.id.ml_cfg_snapshots);
        snapshots.setChecked(LauncherPreferences.DEFAULT_PREF.getBoolean(VersoesFragment.PREF_SNAPSHOTS, false));
        snapshots.setOnCheckedChangeListener((b, ligado) -> LauncherPreferences.DEFAULT_PREF.edit()
                .putBoolean(VersoesFragment.PREF_SNAPSHOTS, ligado).apply());
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        perfilAtivoMudou();
    }

    @Override
    public void perfilAtivoMudou() {
        if (min == null) return;
        LaunchProfile p = Nucleo.get().perfis().getActiveProfile();
        boolean temPerfil = p != null;
        min.setEnabled(temPerfil);
        max.setEnabled(temPerfil);
        memoria.setAlpha(temPerfil ? 1f : 0.45f);
        if (!temPerfil) {
            min.setText("");
            max.setText("");
            memoriaInfo.setText(R.string.ml_crie_perfil_memoria);
            java.setText(R.string.ml_traco);
            return;
        }
        min.setText(String.valueOf(p.getMinRam()));
        max.setText(String.valueOf(p.getMaxRam()));
        memoriaInfo.setText(getString(R.string.ml_limite_aparelho, limite));
        String exigido;
        if (p.getGameVersion() == null) {
            exigido = getString(R.string.ml_instale_no_perfil);
        } else {
            int n = JavaRequirement.forMinecraftVersion(p.getGameVersion());
            // O motor baixa o Java na primeira vez que o perfil é jogado
            exigido = getString(R.string.ml_java_auto, n, p.getGameVersion())
                    + getString(javaInstalado(n) ? R.string.ml_java_ja_instalado : R.string.ml_java_sera_baixado);
        }
        java.setText(exigido + "\n\n" + javasInstalados());
    }

    private static boolean javaInstalado(int versao) {
        for (Runtime r : MultiRTUtils.getInstalledRuntimes()) {
            if (r.javaVersion == versao) return true;
        }
        return false;
    }

    /** Javas que o motor já baixou (External-21, External-25...). */
    private String javasInstalados() {
        // O campo "java" (TextView) esconde o pacote java.*: daí os imports
        List<Runtime> lista = new ArrayList<>(MultiRTUtils.getInstalledRuntimes());
        Collections.sort(lista, (a, b) -> Integer.compare(a.javaVersion, b.javaVersion));
        if (lista.isEmpty()) return getString(R.string.ml_nenhum_java);
        StringBuilder sb = new StringBuilder(getString(R.string.ml_javas_instalados));
        for (Runtime r : lista) {
            sb.append("\n").append(getString(R.string.ml_java_linha, r.javaVersion,
                    r.versionString != null ? r.versionString : r.name));
        }
        return sb.toString();
    }

    private void salvarMemoria() {
        LaunchProfile p = Nucleo.get().perfis().getActiveProfile();
        if (p == null) return;
        int[] ajustado = Memoria.ajustar(numero(min, p.getMinRam()), numero(max, p.getMaxRam()), limite);
        p.setMinRam(ajustado[0]);
        p.setMaxRam(ajustado[1]);
        Nucleo.get().perfis().save();
        min.setText(String.valueOf(ajustado[0]));
        max.setText(String.valueOf(ajustado[1]));
        memoriaInfo.setText(getString(R.string.ml_salvo, ajustado[0], ajustado[1]) + " · "
                + getString(R.string.ml_limite_aparelho, limite));
    }

    private static int numero(EditText campo, int padrao) {
        try {
            return Integer.parseInt(campo.getText().toString().trim());
        } catch (NumberFormatException e) {
            return padrao;
        }
    }

    private long ramDoAparelhoMb() {
        ActivityManager am = (ActivityManager) requireContext().getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return info.totalMem / 1_048_576L;
    }
}
