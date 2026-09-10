from pathlib import Path
import pypdfium2 as pdfium


root = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador")
source = root / "Documentos ORT" / "Primer clase taller" / "Anteproyecto - Stock Teleton.pdf"
output = root / "tmp" / "pdf_visual" / "teleton-abstract-page-4.png"
output.parent.mkdir(parents=True, exist_ok=True)
pdf = pdfium.PdfDocument(str(source))
image = pdf[3].render(scale=1.7).to_pil()
image.save(output)
print(output)
