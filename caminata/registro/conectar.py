"""Completa el panel y las reglas con los datos de firebase.properties, en una carpeta fuera del repositorio."""
import pathlib, sys

aca = pathlib.Path(__file__).parent
datos = dict(l.split("=", 1) for l in (aca / "firebase.properties").read_text().split())
destino = pathlib.Path(sys.argv[1])
for archivo, cambios in {
    "panel.html": {'PROYECTO = "", CLAVE = ""': f'PROYECTO = "{datos["proyecto"]}", CLAVE = "{datos["clave"]}"'},
    "firestore.rules": {"UID_DEL_ADMINISTRADOR": datos["administrador"]},
}.items():
    texto = (aca / archivo).read_text(encoding="utf-8")
    for viejo, nuevo in cambios.items():
        assert texto.count(viejo) == 1, archivo
        texto = texto.replace(viejo, nuevo)
    (destino / archivo).write_text(texto, encoding="utf-8")

# La política de privacidad como página, con el contacto. Sale del mismo texto que muestra la app.
lineas = (aca.parent / "app/src/main/assets/privacidad.txt").read_text(encoding="utf-8").replace("{CONTACTO}", datos["contacto"]).splitlines()
cuerpo = "\n".join(f"<h{1 if i == 0 else 2}>{l[2:]}</h{1 if i == 0 else 2}>" if l.startswith("# ") else f"<p>{l}</p>" for i, l in enumerate(lineas) if l)
(destino / "privacidad.html").write_text(f"""<!doctype html><html lang="es-AR"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{lineas[0][2:]}</title><style>body{{font:19px/1.6 system-ui,sans-serif;max-width:42rem;margin:2rem auto;padding:0 1rem;color:#16211a;background:#fbfaf7}}h1{{line-height:1.2}}h2{{margin-top:2rem;font-size:1.25rem}}</style>
{cuerpo}
</html>""", encoding="utf-8")
