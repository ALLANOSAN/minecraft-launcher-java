package com.minelauncher.android.perfis;

import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;

import androidx.appcompat.app.AlertDialog;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.android.Tela;
import com.minelauncher.launcher.VersionManager;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.profiles.ProfileManager;

import net.kdt.pojavlaunch.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Cria um perfil vazio (nome + versão instalada) para pôr mods depois.
 * No PC só modpack cria perfil; aqui dá para criar à mão.
 */
public final class NovoPerfilDialog {

    private NovoPerfilDialog() {}

    public static void mostrar(MainActivity activity) {
        // Lista de versões lê o disco: fora da thread de UI
        Nucleo.get().executar(() -> {
            VersionManager vm = Nucleo.get().versoes();
            List<String> versoes = new ArrayList<>();
            for (String id : vm.getInstalledVersions()) {
                if (vm.isVersionComplete(id)) versoes.add(id);
            }
            java.util.Collections.sort(versoes, java.util.Collections.reverseOrder());
            activity.runOnUiThread(() -> abrir(activity, versoes));
        });
    }

    private static void abrir(MainActivity activity, List<String> versoes) {
        if (versoes.isEmpty()) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.ml_novo_perfil)
                    .setMessage(R.string.ml_instale_primeiro)
                    .setPositiveButton(R.string.ml_ir_para_versoes, (d, w) -> activity.irPara(Tela.VERSOES))
                    .setNegativeButton(R.string.ml_cancelar, null)
                    .show();
            return;
        }
        android.view.View corpo = activity.getLayoutInflater().inflate(R.layout.ml_dialog_novo_perfil, null);
        EditText nome = corpo.findViewById(R.id.ml_novo_nome);
        Spinner versao = corpo.findViewById(R.id.ml_novo_versao);
        versao.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, versoes));

        AlertDialog dialogo = new AlertDialog.Builder(activity)
                .setTitle(R.string.ml_novo_perfil)
                .setView(corpo)
                .setPositiveButton(R.string.ml_criar, null) // tratado abaixo para não fechar com erro
                .setNegativeButton(R.string.ml_cancelar, null)
                .create();
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            ProfileManager perfis = Nucleo.get().perfis();
            List<String> existentes = new ArrayList<>();
            for (LaunchProfile p : perfis.getProfiles()) existentes.add(p.getName());
            String erro = NomeDePerfil.validar(nome.getText().toString(), existentes);
            if (erro != null) {
                nome.setError(erro);
                return;
            }
            String n = nome.getText().toString().trim();
            perfis.addProfile(new LaunchProfile(n, (String) versao.getSelectedItem()));
            perfis.setActiveProfile(n);
            activity.atualizarPerfis();
            dialogo.dismiss();
        }));
        dialogo.show();
    }
}
