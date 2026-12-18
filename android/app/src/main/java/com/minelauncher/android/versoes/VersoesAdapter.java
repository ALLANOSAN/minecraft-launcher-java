package com.minelauncher.android.versoes;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.minelauncher.models.VersionInfo;

import net.kdt.pojavlaunch.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Lista de versões: "Instalar" ou "Instalada"; uma instalação por vez. */
class VersoesAdapter extends RecyclerView.Adapter<VersoesAdapter.Linha> {

    interface AoInstalar {
        void instalar(String id);
    }

    private final AoInstalar aoInstalar;
    private List<VersionInfo> versoes = new ArrayList<>();
    private Set<String> instaladas = new HashSet<>();
    private String instalando;

    VersoesAdapter(AoInstalar aoInstalar) {
        this.aoInstalar = aoInstalar;
    }

    void mostrar(List<VersionInfo> versoes, Set<String> instaladas) {
        this.versoes = versoes;
        this.instaladas = instaladas;
        notifyDataSetChanged();
    }

    void instalando(String id) {
        this.instalando = id;
        notifyDataSetChanged();
    }

    void terminou(String id, boolean ok) {
        if (ok) instaladas.add(id);
        instalando = null;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Linha onCreateViewHolder(@NonNull ViewGroup pai, int tipo) {
        return new Linha(LayoutInflater.from(pai.getContext()).inflate(R.layout.ml_item_versao, pai, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Linha l, int posicao) {
        VersionInfo v = versoes.get(posicao);
        l.id.setText(v.getId());
        String data = v.getReleaseTime() != null && v.getReleaseTime().length() >= 10
                ? v.getReleaseTime().substring(0, 10) : "";
        l.info.setText(v.getType() + "  " + data);
        boolean instalada = instaladas.contains(v.getId());
        l.acao.setText(instalada ? R.string.ml_instalada : R.string.ml_instalar);
        l.acao.setEnabled(!instalada && instalando == null);
        l.acao.setAlpha(l.acao.isEnabled() ? 1f : 0.45f);
        l.acao.setOnClickListener(b -> aoInstalar.instalar(v.getId()));
    }

    @Override
    public int getItemCount() {
        return versoes.size();
    }

    static class Linha extends RecyclerView.ViewHolder {
        final TextView id;
        final TextView info;
        final Button acao;

        Linha(View v) {
            super(v);
            id = v.findViewById(R.id.ml_versao_id);
            info = v.findViewById(R.id.ml_versao_info);
            acao = v.findViewById(R.id.ml_versao_acao);
        }
    }
}
