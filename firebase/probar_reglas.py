"""Prueba las reglas contra el simulador: quién puede leer, escribir y emparejarse."""
import base64, datetime, json, urllib.request, urllib.error, uuid
B = "http://127.0.0.1:8085/v1/projects/demo-turnos/databases/(default)/documents"
b64 = lambda o: base64.urlsafe_b64encode(json.dumps(o).encode()).decode().rstrip("=")
def tok(u): return f"{b64({'alg':'none'})}.{b64({'sub':u,'user_id':u,'aud':'demo-turnos','iss':'https://securetoken.google.com/demo-turnos','iat':0,'exp':9999999999,'firebase':{'sign_in_provider':'anonymous'}})}."
def call(m, url, u, body=None):
    r = urllib.request.Request(url, json.dumps(body).encode() if body is not None else None, {"Content-Type": "application/json", **({"Authorization": "Bearer " + tok(u)} if u else {})}, method=m)
    try: return urllib.request.urlopen(r).status
    except urllib.error.HTTPError as e: return e.code
def val(v): return {"timestampValue": v.strftime("%Y-%m-%dT%H:%M:%SZ")} if isinstance(v, datetime.datetime) else {"stringValue": v}
def write(u, path, stamp=True, **f):
    w = {"update": {"name": f"projects/demo-turnos/databases/(default)/documents/{path}", "fields": {k: val(v) for k, v in f.items()}}}
    if stamp: w["updateTransforms"] = [{"fieldPath": "at", "setToServerValue": "REQUEST_TIME"}]
    return call("POST", B + ":commit", u, {"writes": [w]})
get = lambda u, p: call("GET", f"{B}/{p}", u); rm = lambda u, p: call("DELETE", f"{B}/{p}", u)
now = datetime.datetime.now(datetime.timezone.utc); mins = lambda n: now + datetime.timedelta(minutes=n)
s = "spaces/" + uuid.uuid4().hex; c, old = "a" * 26, "b" * 26; bad = 0
def ok(t, r, want):
    global bad; good = (r == 200) == want; bad += not good; print("bien " if good else "MAL  ", r, t)
ok("sin cuenta no crea", write(None, s, owner="ella", data="x"), False)
ok("no crea a nombre de otro", write("malo", s, owner="ella", data="x"), False)
ok("ella crea", write("ella", s, owner="ella", data="x"), True)
ok("ella lee", get("ella", s), True)
ok("un extraño no lee", get("malo", s), False)
ok("un extraño no lista", get("malo", "spaces"), False)
ok("un extraño no escribe", write("malo", s, owner="malo", data="y"), False)
ok("un extraño no invita", write("malo", f"{s}/invites/{c}", False, expires=mins(30)), False)
ok("invitación demasiado larga", write("ella", f"{s}/invites/{c}", False, expires=mins(600)), False)
ok("código corto", write("ella", f"{s}/invites/abc", False, expires=mins(30)), False)
ok("ella invita", write("ella", f"{s}/invites/{c}", False, expires=mins(30)), True)
ok("nadie lee invitaciones", get("malo", f"{s}/invites/{c}"), False)
ok("nadie lista invitaciones", get("malo", f"{s}/invites"), False)
ok("código inventado", write("malo", f"{s}/members/malo", name="m", code="z" * 26), False)
ok("no apunta a otro", write("malo", f"{s}/members/el", name="m", code=c), False)
ok("él se empareja", write("el", f"{s}/members/el", name="Móvil", code=c), True)
ok("él lee", get("el", s), True)
ok("él no escribe", write("el", s, owner="el", data="y"), False)
ok("él no escribe haciéndose pasar", write("el", s, owner="ella", data="y"), False)
ok("él no ve la lista de móviles", get("el", f"{s}/members"), False)
ok("él no borra", rm("el", s), False)
ok("ella ve la lista", get("ella", f"{s}/members"), True)
ok("ella borra el código", rm("ella", f"{s}/invites/{c}"), True)
ok("código gastado", write("otro", f"{s}/members/otro", name="m", code=c), False)
ok("datos enormes", write("ella", s, owner="ella", data="x" * 700000), False)
ok("él no se desbloquea", write("el", s, owner="el", data="x", blocked="no"), False)
ok("ella le quita", rm("ella", f"{s}/members/el"), True)
ok("ya no lee", get("el", s), False)
ok("otra colección", write("ella", "otra/x", owner="ella", data="x"), False)
ok("ella borra todo", rm("ella", s), True)
print("FALLOS:", bad); raise SystemExit(bad)
