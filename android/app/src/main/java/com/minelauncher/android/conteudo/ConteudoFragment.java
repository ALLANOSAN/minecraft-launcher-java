package com.minelauncher.android.conteudo;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.minelauncher.android.MainActivity;
import com.minelauncher.android.Nucleo;
import com.minelauncher.android.Tela;
import com.minelauncher.models.LaunchProfile;
import com.minelauncher.profiles.BackupService;
import com.minelauncher.utils.FileUtils;
import com.minelauncher.utils.ProfilePaths;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Telas Mundos, Screenshots e Resource packs (savesPane, screenshotsPane e
 * resourcePacksPane do PC): o conteúdo do perfil ativo, com Filtrar, Abrir
 * pasta e Atualizar. Mundos têm Backup (gameDir/backups, como no PC),
 * screenshots abrem na galeria e resource packs podem ser removidos.
 */
public class ConteudoFragment extends Fragment implements MainActivity.PerfilAtivoMudou {

    private static final String ARG_TELA = "tela";

    private Tela tela;
    private EditText filtro;
    private TextView vazio;
    private ItensAdapter adapter;
    private final List<Item> todos = new ArrayList<>();
    private File pastaDoPerfil;

    public static ConteudoFragment de(Tela tela) {
        ConteudoFragment f = new ConteudoFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TELA, tela.name());
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.ml_fragment_conteudo, container, false);
        tela = Tela.restaurar(requireArguments().getString(ARG_TELA));
        ((TextView) v.findViewById(R.id.ml_titulo)).setText(tela.titulo());
        ((TextView) v.findViewById(R.id.ml_subtitulo)).setText(tela.subtitulo());
        filtro = v.findViewById(R.id.ml_filtro);
        vazio = v.findViewById(R.id.ml_vazio);
        adapter = new ItensAdapter();
        RecyclerView lista = v.findViewById(R.id.ml_lista);
        lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        lista.setAdapter(adapter);
        v.findViewById(R.id.ml_abrir_pasta).setOnClickListener(b -> abrirPasta());
        v.findViewById(R.id.ml_atualizar).setOnClickListener(b -> carregar());
        filtro.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { filtrar(); }
        });
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        carregar();
    }

    @Override
    public void perfilAtivoMudou() {
        if (adapter != null) carregar();
    }

    /** Lê a pasta do perfil fora da thread de UI (saves grandes demoram no cartão). */
    private void carregar() {
        LaunchProfile perfil = Nucleo.get().perfis().getActiveProfile();
        if (perfil == null) {
            pastaDoPerfil = null;
            todos.clear();
            filtrar();
            return;
        }
        File pasta = ProfilePaths.gameDir(Nucleo.get().pastaDoJogo(), perfil);
        Tela t = tela;
        Nucleo.get().executar(() -> {
            List<Item> itens = listar(t, pasta);
            Tools.runOnUiThread(() -> {
                if (!isAdded()) return;
                pastaDoPerfil = pasta;
                todos.clear();
                todos.addAll(itens);
                filtrar();
            });
        });
    }

    private static List<Item> listar(Tela tela, File pasta) {
        List<Item> itens = new ArrayList<>();
        SimpleDateFormat data = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT);
        switch (tela) {
            case MUNDOS:
                for (String n : ConteudoDoPerfil.mundos(pasta)) {
                    File mundo = new File(pasta, "saves/" + n);
                    long quando = new File(mundo, "level.dat").lastModified();
                    itens.add(new Item(n, data.format(new Date(quando)), mundo));
                }
                break;
            case SCREENSHOTS:
                for (File f : ConteudoDoPerfil.screenshots(pasta)) {
                    itens.add(new Item(f.getName(), data.format(new Date(f.lastModified())), f));
                }
                break;
            default:
                for (String n : ConteudoDoPerfil.resourcePacks(pasta)) {
                    File f = new File(pasta, "resourcepacks/" + n);
                    itens.add(new Item(n, null, f));
                }
        }
        return itens;
    }

    private void filtrar() {
        List<String> nomes = new ArrayList<>();
        for (Item i : todos) nomes.add(i.nome);
        List<String> visiveis = ConteudoDoPerfil.filtrar(nomes, filtro.getText().toString());
        List<Item> mostrar = new ArrayList<>();
        for (Item i : todos) {
            if (visiveis.contains(i.nome)) mostrar.add(i);
        }
        adapter.mostrar(mostrar);

        if (pastaDoPerfil == null) {
            vazio.setText(R.string.ml_nenhum_perfil_ativo);
        } else if (todos.isEmpty()) {
            vazio.setText(tela == Tela.MUNDOS ? R.string.ml_vazio_mundos
                    : tela == Tela.SCREENSHOTS ? R.string.ml_vazio_screenshots
                    : R.string.ml_vazio_resource_packs);
        } else {
            vazio.setText(R.string.ml_nada_com_filtro);
        }
        vazio.setVisibility(mostrar.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String subpasta() {
        return tela == Tela.MUNDOS ? "saves" : tela == Tela.SCREENSHOTS ? "screenshots" : "resourcepacks";
    }

    private void abrirPasta() {
        if (pastaDoPerfil == null) {
            avisar(getString(R.string.ml_nenhum_perfil_ativo));
            return;
        }
        File pasta = new File(pastaDoPerfil, subpasta());
        pasta.mkdirs();
        abrir(pasta);
    }

    private void abrir(File alvo) {
        try {
            Tools.openPath(requireContext(), alvo, false);
        } catch (RuntimeException e) {
            avisar(getString(R.string.ml_erro_abrir, alvo.getName()));
        }
    }

    private void acao(Item item) {
        if (tela == Tela.MUNDOS) {
            backup(item);
        } else if (tela == Tela.SCREENSHOTS) {
            abrir(item.arquivo);
        } else {
            remover(item);
        }
    }

    private void backup(Item item) {
        File gameDir = pastaDoPerfil;
        avisar(getString(R.string.ml_fazendo_backup, item.nome));
        Nucleo.get().executar(() -> {
            String msg;
            try {
                new BackupService().createSnapshot(item.nome, gameDir, new File(gameDir, "backups"));
                msg = getString(R.string.ml_backup_criado, item.nome);
            } catch (Exception e) {
                msg = getString(R.string.ml_erro_backup, e.getMessage());
            }
            String m = msg;
            Tools.runOnUiThread(() -> avisar(m));
        });
    }

    private void remover(Item item) {
        new AlertDialog.Builder(requireContext())
                .setMessage(getString(R.string.ml_remover_pergunta, item.nome))
                .setNegativeButton(R.string.ml_cancelar, null)
                .setPositiveButton(R.string.ml_remover, (d, w) -> {
                    boolean ok = item.arquivo.isDirectory()
                            ? FileUtils.deleteDirectory(item.arquivo) : item.arquivo.delete();
                    if (ok) avisar(getString(R.string.ml_removido, item.nome));
                    carregar();
                })
                .show();
    }

    private void avisar(String texto) {
        if (getContext() != null) Toast.makeText(getContext(), texto, Toast.LENGTH_SHORT).show();
    }

    /** Uma linha da lista: o nome, o detalhe (data ou tamanho) e o arquivo no disco. */
    private static final class Item {
        final String nome;
        final String info;
        final File arquivo;

        Item(String nome, String info, File arquivo) {
            this.nome = nome;
            this.info = info;
            this.arquivo = arquivo;
        }
    }

    private class ItensAdapter extends RecyclerView.Adapter<ItensAdapter.Linha> {

        private List<Item> itens = new ArrayList<>();

        void mostrar(List<Item> itens) {
            this.itens = itens;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Linha onCreateViewHolder(@NonNull ViewGroup pai, int tipo) {
            return new Linha(LayoutInflater.from(pai.getContext()).inflate(R.layout.ml_item_conteudo, pai, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Linha l, int posicao) {
            Item item = itens.get(posicao);
            l.nome.setText(item.nome);
            l.info.setText(item.info != null ? item.info
                    : Formatter.formatShortFileSize(l.itemView.getContext(), item.arquivo.length()));
            l.acao.setText(tela == Tela.MUNDOS ? R.string.ml_backup
                    : tela == Tela.SCREENSHOTS ? R.string.ml_abrir : R.string.ml_remover);
            l.acao.setTextColor(l.itemView.getContext().getColor(
                    tela == Tela.RESOURCE_PACKS ? R.color.ml_magma : R.color.ml_sculk));
            l.acao.setOnClickListener(b -> acao(item));
            if (tela == Tela.SCREENSHOTS) {
                l.itemView.setOnClickListener(v -> abrir(item.arquivo));
            } else {
                l.itemView.setOnClickListener(null);
                l.itemView.setClickable(false);
            }
        }

        @Override
        public int getItemCount() {
            return itens.size();
        }

        class Linha extends RecyclerView.ViewHolder {
            final TextView nome;
            final TextView info;
            final TextView acao;

            Linha(View v) {
                super(v);
                nome = v.findViewById(R.id.ml_item_nome);
                info = v.findViewById(R.id.ml_item_info);
                acao = v.findViewById(R.id.ml_item_acao);
            }
        }
    }
}
