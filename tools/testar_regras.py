#!/usr/bin/env python3
"""Testa as regras do Firestore (firestore.rules) contra o emulador local do Firebase.

Antes, em outro terminal, na raiz do projeto:
    firebase emulators:start --only auth,firestore --project demo-meutreino

Uso:  python3 tools/testar_regras.py
Usa só contas de teste que existem dentro do emulador. Nada toca o projeto real.
"""
import json
import sys
import urllib.error
import urllib.request

PROJECT = "demo-meutreino"
AUTH = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1"
STORE = "http://127.0.0.1:8080/v1/projects/%s/databases/(default)/documents" % PROJECT
failures = []
total = [0]


def call(method, url, body=None, token=None):
    request = urllib.request.Request(url, method=method, data=None if body is None else json.dumps(body).encode())
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            text = response.read()
            try:
                return response.status, json.loads(text or b"{}")
            except ValueError:
                return response.status, {}
    except urllib.error.HTTPError as error:
        return error.code, {}
    except urllib.error.URLError:
        return 0, {}


def account(email, verified):
    """Cria uma conta de teste no emulador e devolve (uid, token)."""
    _, made = call("POST", AUTH + "/accounts:signUp?key=fake", {"email": email, "password": "senha-de-teste", "returnSecureToken": True})
    if verified:
        call("POST", AUTH + "/projects/%s/accounts:update" % PROJECT, {"localId": made["localId"], "emailVerified": True}, "owner")
    _, signed = call("POST", AUTH + "/accounts:signInWithPassword?key=fake",
                     {"email": email, "password": "senha-de-teste", "returnSecureToken": True})
    return signed["localId"], signed["idToken"]


def value(item):
    if isinstance(item, bool):
        return {"booleanValue": item}
    if isinstance(item, int):
        return {"integerValue": str(item)}
    if isinstance(item, float):
        return {"doubleValue": item}
    if isinstance(item, dict):
        return {"mapValue": {"fields": {k: value(v) for k, v in item.items()}}}
    return {"stringValue": item}


def write(path, data, token, stamp=None):
    """Grava um documento inteiro. [stamp] é o campo que recebe a hora do servidor, como o app faz."""
    change = {"update": {"name": "projects/%s/databases/(default)/documents/%s" % (PROJECT, path),
                         "fields": {k: value(v) for k, v in data.items()}}}
    if stamp:
        change["updateTransforms"] = [{"fieldPath": stamp, "setToServerValue": "REQUEST_TIME"}]
    return call("POST", STORE + ":commit", {"writes": [change]}, token)[0]


def read(path, token):
    return call("GET", STORE + "/" + path, None, token)[0]


def delete(path, token):
    return call("DELETE", STORE + "/" + path, None, token)[0]


def check(label, status, allowed):
    total[0] += 1
    ok = (status == 200) == allowed
    print("%s %s (HTTP %s)" % ("ok  " if ok else "ERRO", label, status))
    if not ok:
        failures.append(label)


def main():
    if call("GET", "http://127.0.0.1:8080/")[0] not in (200, 404):
        sys.exit("O emulador não está rodando. Veja o comando no topo deste arquivo.")
    call("DELETE", "http://127.0.0.1:8080/emulator/v1/projects/%s/databases/(default)/documents" % PROJECT)
    call("DELETE", "http://127.0.0.1:9099/emulator/v1/projects/%s/accounts" % PROJECT)

    ana, ana_token = account("ana@teste.local", True)
    bia, bia_token = account("bia@teste.local", True)
    caio, caio_token = account("caio@teste.local", False)
    profile = {"name": "Ana", "nameLower": "ana", "bio": "", "photo": "", "stats": {"workouts": 3}}

    print("\n# Dados privados")
    check("dona grava o resumo do backup", write("users/" + ana, {"chunks": 1, "mark": "abc", "version": "2.3"}, ana_token, "updatedAt"), True)
    check("dona grava uma parte do backup", write("users/%s/backup/0" % ana, {"data": "x" * 1000}, ana_token), True)
    check("dona lê o próprio backup", read("users/%s/backup/0" % ana, ana_token), True)
    check("conta sem e-mail confirmado também guarda o próprio backup", write("users/%s/backup/0" % caio, {"data": "y"}, caio_token), True)
    check("outra pessoa não lê o resumo", read("users/" + ana, bia_token), False)
    check("outra pessoa não lê o backup", read("users/%s/backup/0" % ana, bia_token), False)
    check("outra pessoa não grava no backup", write("users/%s/backup/0" % ana, {"data": "invasão"}, bia_token), False)
    check("outra pessoa não apaga o backup", delete("users/%s/backup/0" % ana, bia_token), False)
    check("sem login não lê o backup", read("users/%s/backup/0" % ana, None), False)
    check("ninguém lista os usuários", read("users", bia_token), False)
    check("parte grande demais é recusada", write("users/%s/backup/1" % ana, {"data": "x" * 800001}, ana_token), False)
    check("nome de parte inválido é recusado", write("users/%s/backup/segredo" % ana, {"data": "x"}, ana_token), False)
    check("campo extra na parte é recusado", write("users/%s/backup/1" % ana, {"data": "x", "outro": "y"}, ana_token), False)
    check("campo extra no resumo é recusado", write("users/" + ana, {"chunks": 1, "admin": True}, ana_token), False)
    check("número absurdo de partes é recusado", write("users/" + ana, {"chunks": 5000}, ana_token), False)
    check("conta confirmada grava até a parte 29", write("users/%s/backup/29" % ana, {"data": "x"}, ana_token), True)
    check("conta confirmada não passa de 30 partes", write("users/%s/backup/30" % ana, {"data": "x"}, ana_token), False)
    check("conta não confirmada grava até a parte 3", write("users/%s/backup/3" % caio, {"data": "x"}, caio_token), True)
    check("conta não confirmada não passa de 4 partes", write("users/%s/backup/4" % caio, {"data": "x"}, caio_token), False)

    print("\n# Perfil público")
    check("e-mail não confirmado não publica perfil", write("profiles/" + caio, dict(profile, name="Caio", nameLower="caio"), caio_token, "updatedAt"), False)
    check("e-mail confirmado publica perfil", write("profiles/" + ana, profile, ana_token, "updatedAt"), True)
    check("outra pessoa logada lê o perfil público", read("profiles/" + ana, bia_token), True)
    check("conta não confirmada também lê perfil público", read("profiles/" + ana, caio_token), True)
    check("sem login não lê perfil", read("profiles/" + ana, None), False)
    check("outra pessoa não altera o perfil", write("profiles/" + ana, dict(profile, name="Hackeada"), bia_token, "updatedAt"), False)
    check("outra pessoa não apaga o perfil", delete("profiles/" + ana, bia_token), False)
    check("campo extra no perfil é recusado", write("profiles/" + ana, dict(profile, admin=True), ana_token, "updatedAt"), False)
    check("perfil sem nome é recusado", write("profiles/" + ana, dict(profile, name=""), ana_token, "updatedAt"), False)
    check("foto grande demais é recusada", write("profiles/" + ana, dict(profile, photo="x" * 60001), ana_token, "updatedAt"), False)
    check("estatística desconhecida é recusada", write("profiles/" + ana, dict(profile, stats={"peso": 80}), ana_token, "updatedAt"), False)
    check("data forjada no perfil é recusada", write("profiles/" + ana, dict(profile, updatedAt="2030-01-01"), ana_token), False)

    print("\n# Seguir")
    check("seguir alguém com perfil público", write("profiles/%s/followers/%s" % (ana, bia), {}, bia_token, "at"), True)
    check("registrar na própria lista de quem segue", write("profiles/%s/following/%s" % (bia, ana), {}, bia_token, "at"), True)
    check("não dá para seguir em nome de outra pessoa", write("profiles/%s/followers/%s" % (ana, caio), {}, bia_token, "at"), False)
    check("não dá para seguir a si mesma", write("profiles/%s/followers/%s" % (ana, ana), {}, ana_token, "at"), False)
    check("conta não confirmada não segue", write("profiles/%s/followers/%s" % (ana, caio), {}, caio_token, "at"), False)
    check("não dá para seguir quem não tem perfil público", write("profiles/%s/followers/%s" % (caio, bia), {}, bia_token, "at"), False)
    check("não dá para mexer na lista de outra pessoa", write("profiles/%s/following/%s" % (ana, bia), {}, bia_token, "at"), False)
    check("campo extra ao seguir é recusado", write("profiles/%s/followers/%s" % (ana, bia), {"vip": True}, bia_token, "at"), False)
    check("logados leem os seguidores de perfil público", read("profiles/%s/followers" % ana, caio_token), True)
    check("sem login não lê seguidores", read("profiles/%s/followers" % ana, None), False)
    check("terceiro não remove um seguidor", delete("profiles/%s/followers/%s" % (ana, bia), caio_token), False)
    check("dona do perfil remove um seguidor", delete("profiles/%s/followers/%s" % (ana, bia), ana_token), True)
    check("seguidora volta a seguir", write("profiles/%s/followers/%s" % (ana, bia), {}, bia_token, "at"), True)
    check("seguidora deixa de seguir", delete("profiles/%s/followers/%s" % (ana, bia), bia_token), True)

    print("\n# Perfil privado")
    check("dona tira o perfil do ar", delete("profiles/" + ana, ana_token), True)
    check("lista de quem ela segue fica fechada para os outros", read("profiles/%s/following" % ana, bia_token), False)
    check("dona ainda lê a própria lista", read("profiles/%s/following" % ana, ana_token), True)

    print("\n# Ideias")
    idea = {"uid": bia, "text": "Mais exercícios de mobilidade", "version": "2.3"}
    check("conta confirmada envia ideia", write("feedback/ideia1", idea, bia_token, "at"), True)
    check("não dá para enviar em nome de outra pessoa", write("feedback/ideia2", dict(idea, uid=ana), bia_token, "at"), False)
    check("conta não confirmada não envia ideia", write("feedback/ideia3", dict(idea, uid=caio), caio_token, "at"), False)
    check("ideia vazia é recusada", write("feedback/ideia4", dict(idea, text=""), bia_token, "at"), False)
    check("ninguém lê as ideias pelo app", read("feedback/ideia1", bia_token), False)
    check("ninguém altera uma ideia enviada", write("feedback/ideia1", dict(idea, text="trocada"), bia_token, "at"), False)

    print("\n# Fora do previsto")
    check("coleção desconhecida é fechada", write("admin/config", {"x": 1}, ana_token), False)

    print("\n%d verificações, %d falhas" % (total[0], len(failures)))
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
