#!/usr/bin/env python3
"""Restaura los archivos binarios guardados como .b64 (iconos, fuentes, .jar, .a, .aar).

El conector de GitHub usado para la subida inicial solo acepta texto UTF-8,
por eso los binarios viajan codificados en base64. Ejecuta este script una
vez tras clonar; el workflow de GitHub Actions lo ejecuta automaticamente.
"""
import base64, pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
count = 0
for b64 in sorted(root.rglob("*.b64")):
    if ".git" in b64.parts:
        continue
    target = b64.with_suffix("") if b64.suffix == ".b64" else b64
    # with_suffix quita solo .b64 y conserva la extension original (ej. .png)
    target = pathlib.Path(str(b64)[:-4])
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(base64.b64decode(b64.read_text()))
    # Borrar el .b64: dentro de res/ Android (AAPT) rechaza extensiones
    # desconocidas y la compilacion falla en packageDebugResources.
    b64.unlink()
    count += 1
print(f"Binarios restaurados: {count}")
