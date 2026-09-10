from pathlib import Path
import pypdfium2 as pdfium


ROOT = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador")
OUT = ROOT / "tmp" / "pdf_visual"
OUT.mkdir(parents=True, exist_ok=True)

jobs = [
    (ROOT / "Documentacion Taller" / "Documentacion_Oblig_MDCEsteticaPuedenAplicar.docx.pdf", range(4, 7), "estetica"),
    (ROOT / "Documentacion Taller" / "GallardoRubinoObligatorioISPuedenAplicar.pdf", range(3, 6), "simois"),
]

for path, human_pages, prefix in jobs:
    pdf = pdfium.PdfDocument(str(path))
    for human_page in human_pages:
        page = pdf[human_page - 1]
        bitmap = page.render(scale=1.5)
        image = bitmap.to_pil()
        output_path = OUT / f"{prefix}-page-{human_page}.png"
        image.save(output_path)
        print(output_path)
