package com.minelauncher.android.inicio;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.android.perfis.NovoPerfilDialog;
import com.minelauncher.launcher.JavaRequirement;
import com.minelauncher.models.LaunchProfile;

import net.kdt.pojavlaunch.R;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Tela Início: perfil ativo em destaque e a ficha de fatos, como o homePane do PC. */
public class InicioFragment extends Fragment implements MainActivity.PerfilAtivoMudou {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private TextView nome;
    private TextView sub;
    private TextView versao;
    private TextView memoria;
    private TextView java;
    private TextView ultimaSessao;
    private TextView maisNova;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_inicio, container, false);
        nome = v.findViewById(R.id.ml_inicio_nome);
        sub = v.findViewById(R.id.ml_inicio_sub);
        LinearLayout fatos = v.findViewById(R.id.ml_inicio_fatos);
        versao = fato(inflater, fatos, R.string.ml_rotulo_versao);
        memoria = fato(inflater, fatos, R.string.ml_rotulo_memoria);
        java = fato(inflater, fatos, R.string.ml_rotulo_java);
        ultimaSessao = fato(inflater, fatos, R.string.ml_rotulo_ultima_sessao);
        View blocoMaisNova = v.findViewById(R.id.ml_inicio_mais_nova);
        ((TextView) blocoMaisNova.findViewById(R.id.ml_fato_rotulo)).setText(R.string.ml_rotulo_versao_mais_nova);
        maisNova = blocoMaisNova.findViewById(R.id.ml_fato_valor);
        maisNova.setText(R.string.ml_traco);
        v.findViewById(R.id.ml_inicio_novo_perfil)
                .setOnClickListener(b -> NovoPerfilDialog.mostrar((MainActivity) requireActivity()));
        carregarVersaoMaisNova();
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        perfilAtivoMudou();
    }

    @Override
    public void perfilAtivoMudou() {
        if (nome == null) return;
        LaunchProfile p = Nucleo.get().perfis().getActiveProfile();
        if (p == null) {
            nome.setText(R.string.ml_nenhum_perfil);
            sub.setText(R.string.ml_sem_perfil_dica);
            versao.setText(R.string.ml_traco);
            memoria.setText(R.string.ml_traco);
            java.setText(R.string.ml_traco);
            ultimaSessao.setText(R.string.ml_traco);
            return;
        }
        nome.setText(p.getName());
        boolean semVersao = p.getGameVersion() == null;
        sub.setText(semVersao ? R.string.ml_instale_no_perfil : R.string.ml_sub_inicio);
        versao.setText(semVersao ? getString(R.string.ml_perfil_sem_versao) : p.getGameVersion());
        memoria.setText(getString(R.string.ml_memoria_faixa, p.getMinRam(), p.getMaxRam()));
        java.setText(semVersao ? getString(R.string.ml_traco)
                : getString(R.string.ml_java_n, JavaRequirement.forMinecraftVersion(p.getGameVersion())));
        ultimaSessao.setText(formatar(p.getLastUsed()));
    }

    private TextView fato(LayoutInflater inflater, LinearLayout pai, int rotulo) {
        View f = inflater.inflate(R.layout.ml_fato, pai, false);
        ((TextView) f.findViewById(R.id.ml_fato_rotulo)).setText(rotulo);
        pai.addView(f);
        return f.findViewById(R.id.ml_fato_valor);
    }

    private String formatar(String instante) {
        if (instante == null || instante.isEmpty()) return getString(R.string.ml_traco);
        try {
            return DATA.format(Instant.parse(instante).atZone(ZoneId.systemDefault()));
        } catch (Exception e) {
            return instante; // formato antigo do PC: mostra como está
        }
    }

    private void carregarVersaoMaisNova() {
        Nucleo.get().executar(() -> {
            try {
                String release = Nucleo.get().versoes().getVersionManifest().getLatest().getRelease();
                if (getActivity() != null) getActivity().runOnUiThread(() -> {
                    if (isAdded()) maisNova.setText(release);
                });
            } catch (Exception ignorado) {
                // Sem rede: fica o traço
            }
        });
    }
}
