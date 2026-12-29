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
