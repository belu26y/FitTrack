"""Diagramas UML editables en SVG, sin dependencias. Ejecutar con Python 3."""
from html import escape
from pathlib import Path

OUT = Path(__file__).resolve().parent
INK = "#182538"
ACCENT = "#5e429e"
MUTED = "#485970"


class Canvas:
    def __init__(self, title, subtitle):
        self.parts = ['<svg xmlns="http://www.w3.org/2000/svg" width="1480" height="820" viewBox="0 0 1480 820" role="img">',
                      f'<title>{escape(title)}</title>',
                      '<defs><marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto">'
                      '<path d="M 0 1 L 9 5 L 0 9" fill="none" stroke="#5e429e" stroke-width="1.4"/></marker></defs>',
                      '<rect width="1480" height="820" fill="#f6f8fc"/>']
        self.text(38, 52, title, 31, 700)
        self.text(38, 82, subtitle, 15, color=MUTED)

    def text(self, x, y, value, size=15, weight=400, color=INK):
        self.parts.append(f'<text x="{x}" y="{y}" fill="{color}" font-family="Segoe UI, Arial, sans-serif" font-size="{size}" font-weight="{weight}">{escape(value)}</text>')

    def box(self, x, y, w, h, stereotype, title, lines=(), kind="normal"):
        fill = {"normal": "#ffffff", "group": "#eaf0fc", "candidate": "#f0eafa"}[kind]
        dash = ' stroke-dasharray="8 6"' if kind == "candidate" else ""
        self.parts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="10" fill="{fill}" stroke="#8274ad" stroke-width="1.3"{dash}/>')
        self.text(x+14, y+22, f"«{stereotype}»", 12, color=ACCENT)
        self.text(x+14, y+45, title, 17, 700)
        for n, line in enumerate(lines):
            self.text(x+14, y+68+19*n, line, 14, color=MUTED)

    def edge(self, points, label, x, y, *, dashed=False):
        coordinates = " ".join(f"{px},{py}" for px,py in points)
        dash = ' stroke-dasharray="7 6"' if dashed else ""
        self.parts.append(f'<polyline points="{coordinates}" fill="none" stroke="{ACCENT}" stroke-width="2" marker-end="url(#arrow)"{dash}/>')
        if label:
            self.text(x,y,label,12,600,ACCENT)

    def save(self, name):
        (OUT / name).write_text("\n".join([*self.parts, "</svg>", ""]), encoding="utf-8")


def componentes():
    c=Canvas("FITTRACK · Diagrama de componentes",
             "Candidata postdefensa · Dependencias dirigidas y responsabilidades contrastadas con el repositorio")
    c.box(38,153,238,107,"component","Cliente Vue",["Usuario y administración","Navegador · Vue / TypeScript"])
    c.box(38,355,238,107,"component","Cliente Flutter",["Usuario · Android","Entrena y valora la sesión"])
    c.box(390,130,620,540,"component","API REST Java / Spring Boot",kind="group")
    c.box(410,197,280,114,"component","Identidad y perfil",["Autenticación y autorización","Objetivos, experiencia y datos de perfil"])
    c.box(710,197,280,114,"component","Catálogo y rutinas",["Ejercicios, planificación y","reglas de elegibilidad / dosificación"])
    c.box(410,332,280,114,"component","Entrenamiento y progreso",["Series, sesiones, comparaciones","y reglas de tendencias y avisos"])
    c.box(710,332,280,114,"component","Gestión administrativa",["Catálogo, cuentas con permisos","y revisión autorizada"])
    c.box(410,467,280,114,"component","Experiencias de IA",["Consentimiento, valoraciones,","revocación y trazabilidad"])
    c.box(710,467,280,114,"component","Cliente de IA",["Envía contexto de catálogo al ML","Valida filtros y respuesta"])
    c.box(1140,139,303,131,"component","Python / FastAPI",["RandomForestClassifier · prioridad","Reglas jornada · selección y dosis base","Workbook y artefacto versionados"])
    c.box(1140,328,303,110,"external","Google Identity Services",["Inicio de sesión · OIDC","Spring verifica el ID token"])
    c.box(1140,463,303,110,"external","Proveedor de correo",["Resend / Brevo HTTPS o SMTP","según configuración efectiva"])
    c.box(570,698,450,102,"database","PostgreSQL",["Datos operativos y vistas autorizadas","SQL de progreso · regresión lineal y agregación"])
    c.box(38,602,370,132,"artifact","Exportación experimental local",["Extracción de vista autorizada","Consentimiento, deduplicación y procedencia","Entrenamiento futuro sujeto a revisión"],kind="candidate")
    c.edge([(276,210),(390,210)],"REST HTTPS",288,198)
    c.edge([(276,412),(390,412)],"REST HTTPS",288,401)
    c.edge([(1010,205),(1140,205)],"REST HTTPS",1023,193)
    c.edge([(1010,380),(1140,380)],"HTTPS",1030,369)
    c.edge([(1010,518),(1140,518)],"HTTPS / SMTP",1018,507)
    c.edge([(815,670),(815,698)],"JDBC",826,689)
    c.edge([(408,714),(570,714)],"Lectura local",427,704,dashed=True)
    c.save("componentes.svg")


def despliegue():
    c=Canvas("FITTRACK · Diagrama de despliegue",
             "Topología de servicios existentes · La franja discontinua describe cambios candidatos, sin publicar")
    c.box(38,146,245,112,"device","Equipo del usuario",["«executionEnvironment» Navegador","Carga SPA, ejecuta Vue"])
    c.box(38,353,245,112,"device","Teléfono Android",["«executionEnvironment» Android","«artifact» com.yara.fittrack"])
    c.box(411,146,322,112,"node","Vercel · fittrack-web",["«artifact» paquete Vite / SPA","Entrega estática y rutas de cliente"])
    c.box(411,353,322,132,"node","Render · fittrack-backend",["«executionEnvironment» JVM","«artifact» aplicación Spring Boot","API REST y arranque Flyway"])
    c.box(865,353,286,132,"node","Render · fittrack-ml",["«executionEnvironment» Python / ASGI","«artifact» FastAPI, XLSX y .joblib","Mismos recursos productivos previstos"])
    c.box(411,558,322,110,"node","Neon · PostgreSQL",["«executionEnvironment» PostgreSQL","Esquema existente; revisión por confirmar"])
    c.box(1193,145,250,112,"external","Google Identity",["OIDC de cliente","Validación HTTPS en Spring"])
    c.box(1193,558,250,110,"external","Correo transaccional",["HTTPS API o SMTP STARTTLS","Proveedor activo por confirmar"])
    c.box(38,715,1405,84,"artifact","Candidata local · requiere ventana y autorización",
          ["Migraciones V36 y V37 según versión observada; vistas y permisos · Build Web · APK 1.0.9+10 prevista, sin firma confirmada"],kind="candidate")
    c.edge([(283,190),(411,190)],"HTTPS SPA",302,180)
    c.edge([(184,258),(184,302),(540,302),(540,353)],"HTTPS API",289,291)
    c.edge([(283,411),(411,411)],"HTTPS API",300,401)
    c.edge([(733,410),(865,410)],"HTTPS JSON",749,398)
    c.edge([(568,485),(568,558)],"JDBC/TLS",581,526)
    c.edge([(678,353),(678,288),(1318,288),(1318,257)],"HTTPS · verificación OIDC",887,278)
    c.edge([(733,451),(793,451),(793,613),(1193,613)],"HTTPS / SMTP STARTTLS",873,603)
    c.save("despliegue.svg")


if __name__ == "__main__":
    componentes()
    despliegue()
