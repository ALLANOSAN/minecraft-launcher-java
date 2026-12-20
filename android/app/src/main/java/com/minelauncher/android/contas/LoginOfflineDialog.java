package com.minelauncher.android.contas;

import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.auth.OfflineAuth;

import net.kdt.pojavlaunch.R;

/** "Entrar offline" do PC: pede o nome do jogador e cria a conta local. */
public final class LoginOfflineDialog {

    private LoginOfflineDialog() {}

    /** @param depois roda depois de entrar (ex.: o JOGAR que pediu a conta); pode ser null */
    public static void mostrar(MainActivity activity, Runnable depois) {
        EditText nome = new EditText(activity);
        nome.setSingleLine(true);
        nome.setText("Jogador");
        nome.setSelectAllOnFocus(true);
        android.widget.FrameLayout moldura = new android.widget.FrameLayout(activity);
        int m = (int) (24 * activity.getResources().getDisplayMetrics().density);
        moldura.setPadding(m, 0, m, 0);
        moldura.addView(nome);

        AlertDialog dialogo = new AlertDialog.Builder(activity)
                .setTitle(R.string.ml_entrar_offline)
                .setMessage(R.string.ml_nome_jogador)
                .setView(moldura)
                .setPositiveButton(R.string.ml_entrar, null) // tratado abaixo para não fechar com erro
                .setNegativeButton(R.string.ml_cancelar, null)
                .create();
        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            String erro = NomeDeJogador.validar(nome.getText().toString());
            if (erro != null) {
                nome.setError(erro);
                return;
            }
            try {
                Nucleo.get().contas().adicionar(OfflineAuth.createOfflineProfile(nome.getText().toString().trim()));
            } catch (java.io.IOException e) {
                Toast.makeText(activity, activity.getString(R.string.ml_falha_login, e.getMessage()), Toast.LENGTH_LONG).show();
                return;
            }
            activity.atualizarConta();
            dialogo.dismiss();
            if (depois != null) depois.run();
        }));
        dialogo.show();
    }
}
