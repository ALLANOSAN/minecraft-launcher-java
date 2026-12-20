package com.minelauncher.android.perfis;

import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.profiles.ProfileManager;

import net.kdt.pojavlaunch.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Cria um perfil vazio, só com o nome. A versão do Minecraft e os mods vêm
 * depois, instalados com o perfil ativo (telas Versões e Mods).
 */
public final class NovoPerfilDialog {

    private NovoPerfilDialog() {}

    public static void mostrar(MainActivity activity) {
        android.view.View corpo = activity.getLayoutInflater().inflate(R.layout.ml_dialog_novo_perfil, null);
        EditText nome = corpo.findViewById(R.id.ml_novo_nome);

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
            perfis.addProfile(new LaunchProfile(n, null)); // sem versão até instalar uma
            perfis.setActiveProfile(n);
            activity.atualizarPerfis();
            dialogo.dismiss();
        }));
        dialogo.show();
    }
}
