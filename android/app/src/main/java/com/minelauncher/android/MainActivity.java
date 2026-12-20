package com.minelauncher.android;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.minelauncher.android.contas.LoginMicrosoftDialog;
import com.minelauncher.android.contas.LoginOfflineDialog;
import com.minelauncher.android.motor.LancadorDoJogo;
import com.minelauncher.models.GameProfile;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.profiles.ProfileManager;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressListener;

import com.kdt.mcgui.ProgressLayout;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Tela principal: mesma estrutura do launcher de PC (topo, barra lateral, conteúdo, barra de jogar). */
public class MainActivity extends AppCompatActivity {

    private static final String ESTADO_TELA = "tela";

    private final Map<Tela, ImageButton> botoes = new EnumMap<>(Tela.class);
    private Tela atual;
    private Spinner seletorDePerfil;
    private Button jogar;
    /** Evita que preencher o seletor dispare a troca de perfil ativo. */
    private boolean preenchendoPerfis;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ml_activity_main);
        telaCheia();
        montarBarraLateral();
        montarSeletorDePerfil();
        montarConta();
        jogar = findViewById(R.id.ml_jogar);
        jogar.setOnClickListener(v -> jogar());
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
        atualizarPerfis();
        // Progresso do motor: download do Java e conferência dos arquivos do jogo
        ProgressKeeper.addListener(ProgressLayout.UNPACK_RUNTIME, progressoDoMotor);
        ProgressKeeper.addListener(ProgressLayout.DOWNLOAD_MINECRAFT, progressoDoMotor);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ContextExecutor.clearActivity();
        ProgressKeeper.removeListener(ProgressLayout.UNPACK_RUNTIME, progressoDoMotor);
        ProgressKeeper.removeListener(ProgressLayout.DOWNLOAD_MINECRAFT, progressoDoMotor);
    }

    /** Mostra na barra de jogar o que o motor está fazendo (texto e porcentagem). */
    private final ProgressListener progressoDoMotor = new ProgressListener() {
        @Override
        public void onProgressStarted() {
            runOnUiThread(() -> findViewById(R.id.ml_progresso).setVisibility(android.view.View.VISIBLE));
        }

        @Override
        public void onProgressUpdated(int progresso, int resid, Object... va) {
            String texto;
            if (resid > 0) texto = getString(resid, va);
            else texto = va != null && va.length > 0 && va[0] != null ? String.valueOf(va[0]) : null;
            runOnUiThread(() -> {
                android.widget.ProgressBar barra = findViewById(R.id.ml_progresso);
                barra.setVisibility(android.view.View.VISIBLE);
                barra.setIndeterminate(progresso < 0);
                if (progresso >= 0) barra.setProgress(progresso);
                if (texto != null) status(texto, false);
            });
        }

        @Override
        public void onProgressEnded() {
            runOnUiThread(() -> findViewById(R.id.ml_progresso).setVisibility(android.view.View.INVISIBLE));
        }
    };

    /** Texto de status na barra de jogar; erro em magma. */
    private void status(String texto, boolean erro) {
        android.widget.TextView t = findViewById(R.id.ml_status);
        t.setText(texto);
        t.setTextColor(androidx.core.content.ContextCompat.getColor(this, erro ? R.color.ml_magma : R.color.ml_clay));
    }

    /** Mensagens do lançamento; em caso de falha, libera o JOGAR de novo. */
    private void avisar(String texto) {
        Log.i("MineLauncher", texto);
        runOnUiThread(() -> {
            boolean andamento = texto.startsWith("Iniciando") || texto.startsWith("Preparando");
            status(texto, !andamento);
            if (!andamento) {
                jogar.setEnabled(podeJogar());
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

    private void jogar() {
        LaunchProfile perfil = Nucleo.get().perfis().getActiveProfile();
        if (perfil == null || perfil.getGameVersion() == null) return;
        GameProfile conta = Nucleo.get().contas().ativa();
        if (conta == null) {
            // Sem conta: como o PC, pede o nome offline e joga em seguida
            LoginOfflineDialog.mostrar(this, this::jogar);
            return;
        }
        // Evita lançar duas vezes com toque duplo
        jogar.setEnabled(false);
        LancadorDoJogo.lancar(this, perfil, conta, LancadorDoJogo.RENDERER_PADRAO, this::avisar);
    }

    /** Chip de conta (tocar = trocar conta) e menu ⋮ (entrar offline, Microsoft, remover), como no PC. */
    private void montarConta() {
        findViewById(R.id.ml_conta_chip).setOnClickListener(v -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(this, v);
            List<GameProfile> contas = Nucleo.get().contas().contas();
            if (contas.isEmpty()) {
                menu.getMenu().add(R.string.ml_nenhuma_conta).setEnabled(false);
            }
            for (int i = 0; i < contas.size(); i++) {
                GameProfile c = contas.get(i);
                menu.getMenu().add(0, i, i, c.getName() + (c.isMicrosoft() ? "  · Microsoft" : "  · offline"));
            }
            menu.setOnMenuItemClickListener(item -> {
                try {
                    Nucleo.get().contas().ativar(contas.get(item.getItemId()).getUuid());
                } catch (java.io.IOException e) {
                    avisar(getString(R.string.ml_falha_login, e.getMessage()));
                }
                atualizarConta();
                return true;
            });
            menu.show();
        });
        findViewById(R.id.ml_conta).setOnClickListener(v -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(this, v);
            menu.getMenu().add(0, 1, 1, R.string.ml_entrar_offline);
            menu.getMenu().add(0, 2, 2, R.string.ml_entrar_microsoft);
            menu.getMenu().add(0, 3, 3, R.string.ml_remover_conta)
                    .setEnabled(Nucleo.get().contas().ativa() != null);
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) LoginOfflineDialog.mostrar(this, null);
                else if (item.getItemId() == 2) LoginMicrosoftDialog.mostrar(this);
                else removerConta();
                return true;
            });
            menu.show();
        });
        atualizarConta();
    }

    private void removerConta() {
        GameProfile ativa = Nucleo.get().contas().ativa();
        if (ativa == null) return;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setMessage(getString(R.string.ml_remover_conta_pergunta, ativa.getName()))
                .setPositiveButton(R.string.ml_remover, (d, w) -> {
                    try {
                        Nucleo.get().contas().remover(ativa.getUuid());
                    } catch (java.io.IOException e) {
                        avisar(getString(R.string.ml_falha_login, e.getMessage()));
                    }
                    atualizarConta();
                })
                .setNegativeButton(R.string.ml_cancelar, null)
                .show();
    }

    /** Atualiza o chip de conta (inicial, nome, estado), como o account-chip do PC. */
    public void atualizarConta() {
        GameProfile c = Nucleo.get().contas().ativa();
        String nome = c == null ? getString(R.string.ml_convidado) : c.getName();
        ((android.widget.TextView) findViewById(R.id.ml_conta_inicial))
                .setText(nome.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
        ((android.widget.TextView) findViewById(R.id.ml_conta_nome)).setText(nome);
        ((android.widget.TextView) findViewById(R.id.ml_conta_estado)).setText(
                c != null && c.isMicrosoft() ? R.string.ml_estado_microsoft : R.string.ml_estado_offline);
        // Cada conta tem os seus perfis: trocar de conta troca a lista
        if (jogar != null) atualizarPerfis();
    }

    private void montarSeletorDePerfil() {
        seletorDePerfil = findViewById(R.id.ml_perfil);
        seletorDePerfil.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> pai, View v, int posicao, long id) {
                if (preenchendoPerfis) return;
                ProfileManager perfis = Nucleo.get().perfis();
                if (posicao < perfis.getProfiles().size()) {
                    perfis.setActiveProfile(perfis.getProfiles().get(posicao).getName());
                    jogar.setEnabled(podeJogar());
                    avisarTelaAtual();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> pai) { }
        });
    }

    /** Recarrega o seletor de perfil (depois de instalar versão, criar perfil ou voltar do jogo). */
    public void atualizarPerfis() {
        ProfileManager perfis = Nucleo.get().perfis();
        List<String> nomes = new ArrayList<>();
        for (LaunchProfile p : perfis.getProfiles()) nomes.add(p.getName());
        boolean vazio = nomes.isEmpty();
        if (vazio) nomes.add(getString(R.string.ml_nenhum_perfil));
        ArrayAdapter<String> adaptador = new ArrayAdapter<>(this, R.layout.ml_item_perfil, nomes);
        adaptador.setDropDownViewResource(R.layout.ml_item_perfil_lista);
        preenchendoPerfis = true;
        seletorDePerfil.setAdapter(adaptador);
        LaunchProfile ativo = perfis.getActiveProfile();
        if (ativo != null) seletorDePerfil.setSelection(Math.max(0, nomes.indexOf(ativo.getName())), false);
        seletorDePerfil.post(() -> preenchendoPerfis = false);
        seletorDePerfil.setEnabled(!vazio);
        jogar.setEnabled(podeJogar());
        avisarTelaAtual();
    }

    /** Só joga perfil que já tem versão instalada (o perfil nasce vazio). */
    private static boolean podeJogar() {
        LaunchProfile ativo = Nucleo.get().perfis().getActiveProfile();
        return ativo != null && ativo.getGameVersion() != null;
    }

    /** As telas que mostram o perfil ativo se atualizam por aqui. */
    private void avisarTelaAtual() {
        androidx.fragment.app.Fragment f = getSupportFragmentManager().findFragmentById(R.id.ml_conteudo);
        if (f instanceof PerfilAtivoMudou) ((PerfilAtivoMudou) f).perfilAtivoMudou();
    }

    /** Implementada pelas telas que dependem do perfil ativo (Início, Configurações). */
    public interface PerfilAtivoMudou {
        void perfilAtivoMudou();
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
                    .replace(R.id.ml_conteudo, fragmentDe(tela))
                    .commit();
        }
    }

    /** Abre uma tela pela barra lateral (usado também pelos diálogos). */
    public void irPara(Tela tela) {
        mostrar(tela, true);
    }

    private static androidx.fragment.app.Fragment fragmentDe(Tela tela) {
        switch (tela) {
            case INICIO: return new com.minelauncher.android.inicio.InicioFragment();
            case VERSOES: return new com.minelauncher.android.versoes.VersoesFragment();
            case CONFIGURACOES: return new com.minelauncher.android.configuracoes.ConfiguracoesFragment();
            case MUNDOS:
            case SCREENSHOTS:
            case RESOURCE_PACKS: return com.minelauncher.android.conteudo.ConteudoFragment.de(tela);
            default: return PaginaFragment.de(tela);
        }
    }
}
