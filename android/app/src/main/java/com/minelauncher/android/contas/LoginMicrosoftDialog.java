package com.minelauncher.android.contas;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.auth.MicrosoftAuth;
import com.minelauncher.models.GameProfile;

import net.kdt.pojavlaunch.R;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * "Entrar com Microsoft" do PC: código de dispositivo. Mostra o código e o
 * link (microsoft.com/link), abre o navegador e espera a confirmação.
 */
public final class LoginMicrosoftDialog {

    private LoginMicrosoftDialog() {}

    public static void mostrar(MainActivity activity) {
        AtomicBoolean cancelado = new AtomicBoolean(false);
        AlertDialog[] aberto = new AlertDialog[1];
        new MicrosoftAuth().login(codigo -> activity.runOnUiThread(() -> {
            if (!cancelado.get()) aberto[0] = abrir(activity, codigo, cancelado);
        })).whenComplete((conta, erro) -> activity.runOnUiThread(() -> {
            if (aberto[0] != null) aberto[0].dismiss();
            // Cancelar não interrompe a espera do core; só ignora o resultado
            if (cancelado.get()) return;
            if (erro != null) {
                Throwable causa = erro.getCause() != null ? erro.getCause() : erro;
                Toast.makeText(activity, activity.getString(R.string.ml_falha_login, causa.getMessage()),
                        Toast.LENGTH_LONG).show();
                return;
            }
            salvar(activity, conta);
        }));
    }

    private static AlertDialog abrir(MainActivity activity, MicrosoftAuth.DeviceCodeResponse codigo,
                                     AtomicBoolean cancelado) {
        View corpo = activity.getLayoutInflater().inflate(R.layout.ml_dialog_microsoft, null);
        ((TextView) corpo.findViewById(R.id.ml_ms_codigo)).setText(codigo.user_code());
        TextView link = corpo.findViewById(R.id.ml_ms_link);
        link.setText(codigo.verification_uri());
        link.setOnClickListener(v -> abrirNavegador(activity, codigo.verification_uri()));

        AlertDialog dialogo = new AlertDialog.Builder(activity)
                .setView(corpo)
                .setCancelable(false)
                .setPositiveButton(R.string.ml_copiar_codigo, null) // tratado abaixo para não fechar
                .setNegativeButton(R.string.ml_cancelar, (d, w) -> cancelado.set(true))
                .create();
        dialogo.setOnShowListener(d -> {
            Button copiar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE);
            copiar.setOnClickListener(b -> {
                ClipboardManager area = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                area.setPrimaryClip(ClipData.newPlainText("código Microsoft", codigo.user_code()));
                copiar.setText(R.string.ml_copiado);
            });
        });
        dialogo.show();
        return dialogo;
    }

    private static void abrirNavegador(MainActivity activity, String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(activity, url, Toast.LENGTH_LONG).show();
        }
    }

    private static void salvar(MainActivity activity, GameProfile conta) {
        try {
            Nucleo.get().contas().adicionar(conta);
        } catch (java.io.IOException e) {
            Toast.makeText(activity, activity.getString(R.string.ml_falha_login, e.getMessage()), Toast.LENGTH_LONG).show();
            return;
        }
        activity.atualizarConta();
        Toast.makeText(activity, activity.getString(R.string.ml_conta_conectada, conta.getName()), Toast.LENGTH_LONG).show();
    }
}
