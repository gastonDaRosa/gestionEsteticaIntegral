from pathlib import Path
from pypdf import PdfReader
from docx import Document


ROOT = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador")
DOCS = ROOT / "Documentacion Taller"
OUT = ROOT / "tmp" / "source_extracts"
OUT.mkdir(parents=True, exist_ok=True)


for pdf_path in sorted(DOCS.glob("*.pdf")):
    reader = PdfReader(str(pdf_path))
    pages = []
    for number, page in enumerate(reader.pages, start=1):
        text = page.extract_text() or ""
        pages.append(f"\n===== PAGINA {number} =====\n{text}")
    out_path = OUT / f"{pdf_path.stem}.txt"
    out_path.write_text("".join(pages), encoding="utf-8")
    print(f"PDF\t{pdf_path.name}\t{len(reader.pages)} paginas\t{sum(len(p) for p in pages)} caracteres\t{out_path}")


docx_path = DOCS / "20260819-AP-ATI-331850-285516-228001-Proyecto-Estetica.docx"
document = Document(str(docx_path))
lines = []
for index, paragraph in enumerate(document.paragraphs):
    text = paragraph.text.replace("\t", " ").strip()
    lines.append(f"P{index:04d}\t[{paragraph.style.name}]\t{text}")

for table_index, table in enumerate(document.tables):
    lines.append(f"\nTABLE {table_index}")
    for row_index, row in enumerate(table.rows):
        cells = [cell.text.replace("\n", " | ").strip() for cell in row.cells]
        lines.append(f"R{row_index:03d}\t" + "\t".join(cells))

docx_out = OUT / f"{docx_path.stem}.txt"
docx_out.write_text("\n".join(lines), encoding="utf-8")
print(f"DOCX\t{docx_path.name}\t{len(document.paragraphs)} parrafos\t{len(document.tables)} tablas\t{docx_out}")
