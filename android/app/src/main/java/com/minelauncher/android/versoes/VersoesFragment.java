package com.minelauncher.android.versoes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.launcher.VersionManager;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.models.VersionInfo;
import com.minelauncher.profiles.ProfileManager;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tela Versões: lista oficial da Mojang. A versão escolhida vai para o perfil
 * ativo (o perfil é uma "caixa" com nome; versão e mods entram nele).
 */
public class VersoesFragment extends Fragment implements MainActivity.PerfilAtivoMudou {

    /** Mesma opção do PC: "Mostrar snapshots na lista de versões". */
    public static final String PREF_SNAPSHOTS = "ml_snapshots";

    private TextView status;
    private Button tentar;
    private ProgressBar progresso;
    private VersoesAdapter adaptador;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_versoes, container, false);
        status = v.findViewById(R.id.ml_versoes_status);
        tentar = v.findViewById(R.id.ml_versoes_tentar);
        progresso = v.findViewById(R.id.ml_versoes_progresso);
        RecyclerView lista = v.findViewById(R.id.ml_versoes_lista);
        lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        adaptador = new VersoesAdapter(this::escolher);
        lista.setAdapter(adaptador);
        tentar.setOnClickListener(b -> carregar());
        carregar();
        return v;
    }

    private void carregar() {
        status.setText(R.string.ml_carregando);
        status.setTextColor(ContextCompat.getColor(requireContext(), R.color.ml_gravel));
        tentar.setVisibility(View.GONE);
        boolean snapshots = LauncherPreferences.DEFAULT_PREF.getBoolean(PREF_SNAPSHOTS, false);
        Nucleo.get().executar(() -> {
            try {
                VersionManager vm = Nucleo.get().versoes();
                List<VersionInfo> lista = FiltroDeVersoes.filtrar(vm.getVersionManifest().getVersions(), snapshots);
                Set<String> instaladas = new HashSet<>();
                for (String id : vm.getInstalledVersions()) {
                    if (vm.isVersionComplete(id)) instaladas.add(id);
                }
                naTela(() -> {
                    adaptador.mostrar(lista, instaladas);
                    adaptador.versaoDoPerfil(versaoDoPerfilAtivo());
                    status.setText(lista.isEmpty() ? getString(R.string.ml_nenhuma_versao) : "");
                });
            } catch (Exception e) {
                naTela(() -> {
                    erro(getString(R.string.ml_erro_lista, e.getMessage()));
                    tentar.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    @Override
    public void perfilAtivoMudou() {
        if (adaptador != null) adaptador.versaoDoPerfil(versaoDoPerfilAtivo());
    }

    private static String versaoDoPerfilAtivo() {
        LaunchProfile ativo = Nucleo.get().perfis().getActiveProfile();
        return ativo == null ? null : ativo.getGameVersion();
    }

    /** Se o perfil ativo já tem outra versão, confirma a troca antes. */
    private void escolher(String id, AcaoDaVersao acao) {
        LaunchProfile ativo = Nucleo.get().perfis().getActiveProfile();
        Runnable seguir = () -> {
            if (acao == AcaoDaVersao.INSTALAR) instalar(id);
            else usar(id);
        };
        if (ativo != null && ativo.getGameVersion() != null && !ativo.getGameVersion().equals(id)) {
            new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle(R.string.ml_trocar_versao_titulo)
                    .setMessage(getString(R.string.ml_trocar_versao, ativo.getName(), ativo.getGameVersion(), id))
                    .setPositiveButton(R.string.ml_trocar, (d, w) -> seguir.run())
                    .setNegativeButton(R.string.ml_cancelar, null)
                    .show();
        } else {
            seguir.run();
        }
    }

    /** Versão já baixada: só passa a ser a do perfil ativo. */
    private void usar(String id) {
        String perfil = colocarNoPerfilAtivo(id);
        adaptador.versaoDoPerfil(id);
        status.setTextColor(ContextCompat.getColor(requireContext(), R.color.ml_clay));
        status.setText(getString(R.string.ml_usando, id, perfil));
        ((MainActivity) requireActivity()).atualizarPerfis();
    }

    private void instalar(String id) {
        adaptador.instalando(id);
        progresso.setProgress(0);
        progresso.setVisibility(View.VISIBLE);
        status.setTextColor(ContextCompat.getColor(requireContext(), R.color.ml_clay));
        Nucleo.get().executar(() -> {
            try {
                Nucleo.get().versoes().downloadVersion(id, (msg, pct) -> naTela(() -> {
                    progresso.setProgress((int) Math.round(pct * 100));
                    status.setText(getString(R.string.ml_instalando, id, msg));
                }));
                String perfil = colocarNoPerfilAtivo(id);
                naTela(() -> {
                    adaptador.terminou(id, true);
                    adaptador.versaoDoPerfil(id);
                    progresso.setVisibility(View.INVISIBLE);
                    status.setText(getString(R.string.ml_instalou, id, perfil));
                    ((MainActivity) requireActivity()).atualizarPerfis();
                });
            } catch (Exception e) {
                naTela(() -> {
                    adaptador.terminou(id, false);
                    progresso.setVisibility(View.INVISIBLE);
                    erro(getString(R.string.ml_erro_instalar, id, e.getMessage()));
                });
            }
        });
    }

    /**
     * A versão vai para o perfil ativo. Sem nenhum perfil, cria um com o nome
     * da versão (como o PC), para não travar quem ainda não criou perfil.
     * Devolve o nome do perfil que recebeu a versão.
     */
    private static String colocarNoPerfilAtivo(String id) {
        ProfileManager perfis = Nucleo.get().perfis();
        LaunchProfile ativo = perfis.getActiveProfile();
        if (ativo == null) {
            perfis.addProfile(new LaunchProfile(id, id));
            perfis.setActiveProfile(id);
            return id;
        }
        ativo.setGameVersion(id);
        perfis.save();
        return ativo.getName();
    }

    private void erro(String texto) {
        status.setText(texto);
        status.setTextColor(ContextCompat.getColor(requireContext(), R.color.ml_magma));
    }

    /** Só mexe na tela se o fragment ainda estiver nela (o usuário pode ter trocado de tela). */
    private void naTela(Runnable r) {
        if (getActivity() == null) return;
        getActivity().runOnUiThread(() -> {
            if (isAdded()) r.run();
        });
    }
}
