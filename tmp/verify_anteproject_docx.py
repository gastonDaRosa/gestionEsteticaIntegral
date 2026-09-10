from pathlib import Path
from zipfile import ZipFile
from docx import Document


ROOT = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador")
SOURCE = ROOT / "Documentacion Taller" / "20260819-AP-ATI-331850-285516-228001-Proyecto-Estetica.docx"
OUTPUT = ROOT / "Documentacion Taller" / "20260820-AP-ATI-331850-285516-228001-Proyecto-Estetica.docx"


def validate_zip(path):
    with ZipFile(path) as archive:
        bad = archive.testzip()
        if bad:
            raise AssertionError(f"Archivo ZIP interno dañado: {bad}")


validate_zip(SOURCE)
validate_zip(OUTPUT)
source = Document(str(SOURCE))
output = Document(str(OUTPUT))

all_text = "\n".join(p.text for p in output.paragraphs)
required = [
    "Presentación del cliente",
    "Presentación del problema",
    "El problema principal se encuentra en el proceso de agenda y cobro.",
    "Proceso actual de agenda y cobro.",
    "Definiciones pendientes de validación.",
    "Oportunidades complementarias.",
]
for phrase in required:
    if phrase not in all_text:
        raise AssertionError(f"Falta contenido requerido: {phrase}")

for placeholder in [
    "¿Quién es el cliente?",
    "¿Cuál es su realidad actual?",
    "¿Cuáles de sus procesos actuales plantean problemas?",
    "¿Cuál es la oportunidad de mejora?",
]:
    if placeholder in all_text:
        raise AssertionError(f"Quedó un placeholder en 2.1/2.2: {placeholder}")

if "codex-file-citation" in all_text or "turn0" in all_text:
    raise AssertionError("Se detectó un token interno en el documento")

indices = {p.text.strip(): i for i, p in enumerate(output.paragraphs) if p.text.strip() in {
    "Presentación del cliente",
    "Presentación del problema",
    "Alternativas y solución propuesta",
}}
if not (indices["Presentación del cliente"] < indices["Presentación del problema"] < indices["Alternativas y solución propuesta"]):
    raise AssertionError("Las secciones no están en el orden esperado")

if len(source.tables) != len(output.tables):
    raise AssertionError("Cambió la cantidad de tablas")
if len(source.inline_shapes) != len(output.inline_shapes):
    raise AssertionError("Cambió la cantidad de imágenes incrustadas")
if len(source.sections) != len(output.sections):
    raise AssertionError("Cambió la cantidad de secciones")

start = indices["Presentación del cliente"]
end = indices["Alternativas y solución propuesta"]
print(f"OK: integridad OOXML verificada")
print(f"Salida: {OUTPUT}")
print(f"Tamaño: {OUTPUT.stat().st_size} bytes")
print(f"Párrafos: {len(source.paragraphs)} -> {len(output.paragraphs)}")
print(f"Tablas: {len(output.tables)} | Imágenes: {len(output.inline_shapes)} | Secciones: {len(output.sections)}")
print("\n===== CONTENIDO 2.1 Y 2.2 =====")
for paragraph in output.paragraphs[start:end]:
    text = paragraph.text.strip()
    if text:
        print(f"[{paragraph.style.name}] {text}")
