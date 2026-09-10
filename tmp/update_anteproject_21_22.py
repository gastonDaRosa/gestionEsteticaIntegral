from pathlib import Path
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.shared import Cm, Pt


ROOT = Path(r"C:\Users\gasto\OneDrive\Documentos\ORT\SemestreACTUAL\Proyecto Integrador")
SOURCE = ROOT / "Documentacion Taller" / "20260819-AP-ATI-331850-285516-228001-Proyecto-Estetica.docx"
OUTPUT = ROOT / "Documentacion Taller" / "20260820-AP-ATI-331850-285516-228001-Proyecto-Estetica.docx"


def remove_paragraph(paragraph):
    element = paragraph._element
    element.getparent().remove(element)
    paragraph._p = paragraph._element = None


def insert_after(anchor, *, style="Normal", alignment=WD_ALIGN_PARAGRAPH.JUSTIFY,
                 left_indent=None, hanging_indent=None, runs=None):
    paragraph = anchor.insert_paragraph_before()
    anchor._element.addnext(paragraph._element)
    paragraph.style = style
    paragraph.alignment = alignment
    paragraph.paragraph_format.space_after = Pt(6)
    if left_indent is not None:
        paragraph.paragraph_format.left_indent = left_indent
    if hanging_indent is not None:
        paragraph.paragraph_format.first_line_indent = -hanging_indent
    for text, bold, italic in runs or []:
        run = paragraph.add_run(text)
        run.bold = bold
        run.italic = italic
    return paragraph


def find_paragraph(document, text):
    for paragraph in document.paragraphs:
        if paragraph.text.strip() == text:
            return paragraph
    raise RuntimeError(f"No se encontró el párrafo: {text}")


document = Document(str(SOURCE))

client_heading = find_paragraph(document, "Presentación del cliente")
problem_heading = find_paragraph(document, "Presentación del problema")

client_placeholders = {
    "¿Quién es el cliente? ¿A qué se dedica? ¿Como llegamos a él?",
    "¿Cuál es su realidad actual?",
    "¿Cuáles son sus procesos de negocio principales?",
}
problem_placeholders = {
    "¿Cuáles de sus procesos actuales plantean problemas?",
    "¿Cómo se define la problemática a solucionar?",
    "Comentar cual es el proceso de negocio[1] del cliente, que es lo que hace hoy en día y cuáles son los problemas que plantea.",
    "¿Están usando algún software actualmente?",
    "¿Cuál es el entorno tecnológico de los clientes y usuarios?",
    "¿Cuáles son los pros y contras de la situación actual?",
    "¿Cuál es la oportunidad de mejora?",
}

for paragraph in list(document.paragraphs):
    text = paragraph.text.strip()
    if text in client_placeholders or text in problem_placeholders:
        remove_paragraph(paragraph)

anchor = client_heading
client_paragraphs = [
    [("Estética y Salud Leniza Acuña es una empresa unipersonal ubicada en Montevideo, Uruguay, dedicada a la prestación de servicios de belleza, cosmética y cuidado personal. Su oferta incluye masajes, depilación, tratamientos faciales y corporales y servicios de kinesiología estética. El público principal está compuesto por mujeres jóvenes y adultas interesadas en su bienestar físico y su imagen personal.", False, False)],
    [("La organización es dirigida por su fundadora, Leniza Acuña, quien concentra la atención al cliente, la administración general y la coordinación de los servicios. Para este proyecto actúa como cliente y referente funcional; el equipo dispone de contacto directo con ella para relevar necesidades y validar las decisiones que afecten la operativa.", False, False)],
    [("Realidad actual. ", True, False), ("El negocio se apoya en una página web de reservas alojada en Koobing, Instagram como principal canal de comunicación y promoción, y WhatsApp para consultas y coordinaciones. La operación es esencialmente unipersonal, por lo que las tareas administrativas compiten con el tiempo que la propietaria puede destinar a prestar servicios y atender a sus clientes.", False, False)],
    [("Volumen y potencial del negocio. ", True, False), ("Aún no se dispone de una línea base cuantitativa de clientes, reservas mensuales, cancelaciones o inasistencias. Estos datos deberán relevarse para medir el impacto del proyecto. Como escenario de crecimiento se contempla la posible incorporación de más locales; por este motivo, la centralización de la información y la capacidad de escalar la gestión son relevantes desde el diseño inicial, aunque la expansión no forma parte de la situación operativa actual.", False, False)],
    [("Procesos de negocio principales[1]. ", True, False), ("La operativa actual comprende:", False, False)],
]
for runs in client_paragraphs:
    anchor = insert_after(anchor, runs=runs)

client_processes = [
    "Promoción de la estética y captación de potenciales clientes mediante Instagram y la web.",
    "Atención de consultas sobre tratamientos, precios, condiciones y disponibilidad.",
    "Presentación de la oferta de servicios y selección del tratamiento por parte del cliente.",
    "Coordinación, registro y confirmación de turnos.",
    "Cobro o control del pago asociado a la reserva.",
    "Prestación del tratamiento y coordinación de sesiones posteriores cuando corresponde.",
    "Administración del negocio, seguimiento de clientes y análisis de la actividad.",
]
for index, text in enumerate(client_processes, start=1):
    anchor = insert_after(
        anchor,
        style="List Paragraph",
        left_indent=Cm(0.75),
        hanging_indent=Cm(0.55),
        runs=[(f"{index}. ", True, False), (text, False, False)],
    )

anchor = problem_heading
problem_paragraphs = [
    [("El problema principal se encuentra en el proceso de agenda y cobro. ", True, False), ("La web actual permite consultar los servicios e iniciar o registrar una reserva, pero no integra una pasarela de pagos ni verifica automáticamente el cobro. En consecuencia, la operación no se completa como un flujo autónomo: la propietaria debe intervenir por WhatsApp para coordinar o confirmar la cita y controlar el pago. La misma dependencia se mantiene ante cambios, cancelaciones o reprogramaciones.", False, False)],
    [("Proceso actual de agenda y cobro. ", True, False), ("De acuerdo con el relevamiento disponible, el flujo puede resumirse de la siguiente forma:", False, False)],
]
for runs in problem_paragraphs:
    anchor = insert_after(anchor, runs=runs)

current_flow = [
    "La persona conoce la oferta mediante Instagram o la página web y consulta la información del servicio que le interesa.",
    "Solicita una fecha y hora o inicia la reserva en la web actual.",
    "Al no existir un pago integrado, debe salir del sitio para realizar una transferencia cuando corresponde; el sistema no asocia ni valida automáticamente ese pago con el turno.",
    "La propietaria continúa la coordinación por WhatsApp, revisa la disponibilidad, controla el pago y confirma o actualiza la agenda.",
    "Las cancelaciones, reprogramaciones y la coordinación de tratamientos con varias sesiones también requieren intervención manual.",
]
for index, text in enumerate(current_flow, start=1):
    anchor = insert_after(
        anchor,
        style="List Paragraph",
        left_indent=Cm(0.75),
        hanging_indent=Cm(0.55),
        runs=[(f"{index}. ", True, False), (text, False, False)],
    )

anchor = insert_after(anchor, runs=[
    ("Consecuencias del problema. ", True, False),
    ("La fragmentación entre la web, el medio de pago y WhatsApp provoca o favorece las siguientes situaciones:", False, False),
])

consequences = [
    "Mayor carga administrativa y dependencia de la disponibilidad de la propietaria para responder y confirmar cada turno.",
    "Demoras y fricción para el cliente, que debe cambiar de canal y esperar una validación manual.",
    "Reservas sin pago o seña confirmada, con riesgo de inasistencias, huecos en la agenda y pérdida de tiempo productivo.",
    "Falta de un estado único y trazable para distinguir reservas pendientes de pago, pagadas, confirmadas, reprogramadas o canceladas.",
    "Información dispersa que dificulta obtener métricas confiables sobre demanda, ocupación, ingresos, cancelaciones, recurrencia y consumo por cliente.",
    "Dificultad para escalar la operativa a un mayor volumen de turnos o a futuros locales sin aumentar proporcionalmente el trabajo manual.",
]
for text in consequences:
    anchor = insert_after(
        anchor,
        style="List Paragraph",
        left_indent=Cm(0.75),
        hanging_indent=Cm(0.45),
        runs=[("• ", True, False), (text, False, False)],
    )

closing_paragraphs = [
    [("Fortalezas y limitaciones de la situación actual. ", True, False), ("La estética ya dispone de presencia digital, una herramienta de reservas y canales conocidos por su público, lo que reduce la barrera de adopción. Sin embargo, esos componentes funcionan de forma desacoplada y no permiten completar ni controlar el ciclo reserva–pago–confirmación en un único entorno, tampoco brindan suficiente autonomía al cliente ni trazabilidad administrativa.", False, False)],
    [("Oportunidad de mejora. ", True, False), ("Existe una oportunidad concreta de convertir la agenda y el cobro en un proceso integrado, trazable y mayormente autogestionado. La mejora debería reducir la intervención manual de la propietaria, ofrecer confirmaciones claras al cliente, disminuir las reservas sin respaldo y producir información útil para la gestión y el crecimiento del negocio.", False, False)],
    [("Definiciones pendientes de validación. ", True, False), ("Las reglas específicas —pago obligatorio antes de confirmar, cantidad máxima de reprogramaciones (por ejemplo, hasta tres), retención temporal del horario (por ejemplo, 24 horas) y aceptación administrativa de transferencias mediante la carga de un comprobante— son hipótesis de solución y deberán acordarse con la cliente al definir el alcance y los requerimientos.", False, False)],
    [("Oportunidades complementarias. ", True, False), ("También se identificaron como líneas candidatas un chatbot para consultas frecuentes, reportes y métricas, promociones y recordatorios basados en el historial y la frecuencia recomendada de cada tratamiento, un catálogo para la venta de productos y una estructura preparada para múltiples locales. Estas ideas no definen el problema principal y deberán analizarse y priorizarse en las secciones posteriores del anteproyecto.", False, False)],
]
for runs in closing_paragraphs:
    anchor = insert_after(anchor, runs=runs)

document.core_properties.title = "Agenda Estética Integral — Anteproyecto"
document.core_properties.subject = "Secciones 2.1 Presentación del cliente y 2.2 Presentación del problema"
document.save(str(OUTPUT))
print(OUTPUT)
