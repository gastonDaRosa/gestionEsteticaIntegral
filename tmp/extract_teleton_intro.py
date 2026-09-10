from pathlib import Path
import sys
from pypdf import PdfReader


pdf_path = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador\Documentos ORT\Primer clase taller\Anteproyecto - Stock Teleton.pdf")
sys.stdout.reconfigure(encoding="utf-8")
reader = PdfReader(str(pdf_path))
print(f"Páginas: {len(reader.pages)}")
for page_number, page in enumerate(reader.pages, start=1):
    text = page.extract_text() or ""
    if "introduc" in text.lower() or page_number <= 8:
        print(f"\n===== PÁGINA {page_number} =====\n{text}")
