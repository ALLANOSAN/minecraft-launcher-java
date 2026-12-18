package com.minelauncher.android;

import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.minelauncher.android.motor.LancadorDoJogo;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;

import java.util.EnumMap;
import java.util.Map;

/** Tela principal: mesma estrutura do launcher de PC (topo, barra lateral, conteúdo, barra de jogar). */
public class MainActivity extends AppCompatActivity {

    private static final String ESTADO_TELA = "tela";
    // Até a 2b ligar os perfis do core, o JOGAR abre a versão da prova de conceito.
    private static final String VERSAO = "1.21.1";
    private static final String CONTA = "Dev";

    private final Map<Tela, ImageButton> botoes = new EnumMap<>(Tela.class);
    private Tela atual;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ml_activity_main);
        telaCheia();
        montarBarraLateral();
        Button jogar = findViewById(R.id.ml_jogar);
        jogar.setOnClickListener(v -> {
            // Evita lançar duas vezes com toque duplo
            jogar.setEnabled(false);
            LancadorDoJogo.lancar(this, VERSAO, CONTA, LancadorDoJogo.RENDERER_PADRAO, this::avisar);
        });
        // O FragmentManager recria o fragment sozinho depois de girar a tela;
        // aqui só restauramos qual item fica marcado.
        Tela inicial = Tela.restaurar(savedInstanceState == null ? null
                : savedInstanceState.getString(ESTADO_TELA));
        mostrar(inicial, savedInstanceState == null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // O listener de fim de download do motor abre o jogo por esta Activity
        ContextExecutor.setActivity(this);
        findViewById(R.id.ml_jogar).setEnabled(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ContextExecutor.clearActivity();
    }

    /** Mensagens do lançamento; em caso de falha, libera o JOGAR de novo. */
    private void avisar(String texto) {
        Log.i("MineLauncher", texto);
        runOnUiThread(() -> {
            Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
            if (!texto.startsWith("Iniciando")) {
                findViewById(R.id.ml_jogar).setEnabled(true);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(ESTADO_TELA, atual.name());
    }

    /**
     * Esconde as barras do sistema, como o jogo faz: com o celular deitado
     * a altura é curta. Um deslize na borda mostra as barras por um momento.
     */
    private void telaCheia() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat barras =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        barras.hide(WindowInsetsCompat.Type.systemBars());
        barras.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    private void montarBarraLateral() {
        LinearLayout rail = findViewById(R.id.ml_rail);
        int tamanho = getResources().getDimensionPixelSize(R.dimen.ml_rail_item);
        int espaco = (int) (4 * getResources().getDisplayMetrics().density);
        for (Tela tela : Tela.values()) {
            if (tela == Tela.CONFIGURACOES) {
                // Configurações fica embaixo, como no PC
                rail.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1f));
            }
            ImageButton b = new ImageButton(this);
            b.setImageResource(tela.icone());
            b.setBackgroundResource(R.drawable.ml_rail_item_bg);
            b.setImageTintList(getColorStateList(R.color.ml_rail_icon));
            b.setContentDescription(getString(tela.titulo()));
            b.setOnClickListener(v -> mostrar(tela, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tamanho, tamanho);
            lp.bottomMargin = espaco;
            rail.addView(b, lp);
            botoes.put(tela, b);
        }
    }

    private void mostrar(Tela tela, boolean trocarFragment) {
        atual = tela;
        for (Map.Entry<Tela, ImageButton> e : botoes.entrySet()) {
            e.getValue().setSelected(e.getKey() == tela);
        }
        if (trocarFragment) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.ml_conteudo, PaginaFragment.de(tela))
                    .commit();
        }
    }
}
