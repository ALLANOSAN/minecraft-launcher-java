"""Lista os arquivos de uma versão vanilla que o aparelho precisa.

Saída: um caminho por linha, relativo à pasta .minecraft.
Bibliotecas que não existem no PC (ex.: nativos de outro sistema) são
puladas com aviso em stderr: no Android o Amethyst usa o próprio LWJGL.
O JSON salvo pelo launcher de PC pode não ter "path" nos artifacts das
bibliotecas; nesse caso o caminho é derivado da URL (parte depois do host).
"""
import json
import os
import sys


def falhar(msg):
    print(f"erro: {msg}", file=sys.stderr)
    sys.exit(1)


def caminho_da_biblioteca(art):
    """Retorna o caminho relativo da biblioteca, ou None se não der para saber."""
    if art.get("path"):
        return art["path"]
    url = art.get("url")
    if url and url.count("/") >= 3:
        return url.split("/", 3)[3]
    return None


def main():
    if len(sys.argv) != 3:
        falhar("uso: listar_arquivos.py <dir .minecraft> <versão>")
    mc, versao = sys.argv[1], sys.argv[2]

    json_rel = f"versions/{versao}/{versao}.json"
    jar_rel = f"versions/{versao}/{versao}.jar"
    for rel in (json_rel, jar_rel):
        if not os.path.isfile(os.path.join(mc, rel)):
            falhar(f"faltando no PC: {rel} (abra a versão uma vez no launcher de PC)")

    with open(os.path.join(mc, json_rel), encoding="utf-8") as f:
        dados = json.load(f)

    saida = [json_rel, jar_rel]

    for lib in dados.get("libraries", []):
        art = lib.get("downloads", {}).get("artifact")
        if not art:
            continue
        caminho = caminho_da_biblioteca(art)
        if not caminho:
            continue
        rel = "libraries/" + caminho
        if os.path.isfile(os.path.join(mc, rel)):
            saida.append(rel)
        else:
            print(f"aviso: biblioteca ausente no PC, pulando: {rel}", file=sys.stderr)

    indice_id = dados["assetIndex"]["id"]
    indice_rel = f"assets/indexes/{indice_id}.json"
    if not os.path.isfile(os.path.join(mc, indice_rel)):
        falhar(f"faltando no PC: {indice_rel}")
    saida.append(indice_rel)

    with open(os.path.join(mc, indice_rel), encoding="utf-8") as f:
        objetos = json.load(f)["objects"]
    faltando = 0
    for obj in objetos.values():
        h = obj["hash"]
        rel = f"assets/objects/{h[:2]}/{h}"
        if os.path.isfile(os.path.join(mc, rel)):
            saida.append(rel)
        else:
            faltando += 1
    if faltando:
        print(f"aviso: {faltando} assets ausentes no PC", file=sys.stderr)

    log_cfg = dados.get("logging", {}).get("client", {}).get("file", {}).get("id")
    if log_cfg and os.path.isfile(os.path.join(mc, "assets/log_configs", log_cfg)):
        saida.append(f"assets/log_configs/{log_cfg}")

    print("\n".join(dict.fromkeys(saida)))


if __name__ == "__main__":
    main()
