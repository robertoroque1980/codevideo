# Andares — diseño

Creada por Roberto Roqué. Hasta la versión 0.5 se llamó "Salgo a caminar".

App Android gratuita, sin fines comerciales, para que personas de más de 70–75 años caminen más.
**Idea central: la persona camina por donde quiere y la app le cuenta lo que hay ahí.** Lo demás acompaña.

## Qué tiene que cumplir
- Se entiende casi sin leer: letra enorme, ilustraciones, un botón principal por pantalla.
- Conviene salir o no: consejo, temperatura, probabilidad de lluvia y una hora mejor si la hay.
- Caminata libre, sin ruta: reconoce la calle, vibra y cuenta en voz alta. Un botón, "¿Qué hay por acá?", para preguntar.
- Temas: por qué la calle se llama así, historia, arquitectura, árboles y datos curiosos.
- Pasos por día, semana y mes; porcentaje de una meta personal.
- Beneficios de salud con fuente, dichos como resultados de estudios.
- Historias verdaderas y verificadas. Fotos de los lugares.
- Primero Android y zona norte. Las historias propias empiezan por Olivos; el resto lo cubren fuentes abiertas.

## Qué no es
- No es un negocio. Sin publicidad, sin mail ni contraseña, sin descuentos en comercios.
- No promete recuperar un órgano ni reemplaza al médico.
- No publica historias generadas o sin confirmar.

## Decisiones
| Tema | Decisión | Por qué |
|---|---|---|
| Tecnología | Android nativo (Kotlin, Compose) | Una web no cuenta pasos con la pantalla apagada |
| Historias | Voz primero, texto grande después | Leer caminando puede causar caídas |
| Recorrido | Libre (reemplaza la ruta fija de la versión 0.1) | La persona puede doblar en cualquier esquina |
| Calle y barrio | Servicio de ubicación de Google del teléfono | Sin clave ni pago |
| Contenido | Historias propias → Wikipedia cercana → nombre de la calle → árboles | De lo más confiable y local a lo más general |
| Ritmo | Busca cada 50 m, cuenta sola cada 120 m como mínimo | Que acompañe sin hablar todo el tiempo |
| Voz | La mejor voz en español del teléfono; con internet usa su versión más natural. "Probar otra voz" cambia de hablante | Gratis y sin agrandar la app |
| Olvido | Tras 30 minutos sin moverse, el paseo se guarda y se cierra | Que el GPS no quede prendido gastando batería |
| Lejanía | Desde 150 m, la voz dice a cuántas cuadras queda | Con el teléfono en el bolsillo no se ve la distancia |
| Meta | Promedio propio + 10 %, de 1.000 a 8.000 | 60 y 85 años no caminan igual |
| Clima | Open-Meteo, con la zona redondeada a 11 km. Un pedido trae hoy y mañana, se guarda y se renueva cada 30 minutos; sin señal sirve hasta 12 horas, avisando la hora | Gratis para uso no comercial; menos datos y batería, y no se queda en blanco |
| Beneficios | Un dato por día, con una idea para probar y su fuente (`nucleo/.../Salud.kt`) | Que haya algo nuevo cada día; el texto aclara si el estudio es chico o solo muestra una relación |
| Datos | Pasos y álbum solo en el teléfono. La posición (redondeada a 11 m) se consulta a Google, Wikipedia y OpenStreetMap. Los recorridos se guardan solo en el teléfono | Privacidad y costo cero |
| Registro | Optativo: nombre, edad, barrio, fecha de registro, último día de uso y versión. Firestore, plan gratuito | Saber cuántas personas la usan, con el mínimo de datos |
| Panel | Página aparte (`registro/panel.html`) con usuario de administrador | Que nadie más pueda leer el registro |
| Mapa | Propio, con teselas de OpenStreetMap guardadas 14 días | Sin salir de la app ni pagar; nombres de calles grandes |
| Imagen | Paisaje de la costa pintado por la app a pantalla completa (`Paisaje.kt`) | Sin descargas ni licencias, y puede cambiar con la luz |
| Guía | Habla solo del lugar por donde pasa y dice primero calle, altura y vereda (`nucleo/.../Guia.kt`). Lo de más adelante no se anuncia: distrae y obliga a mirar el teléfono. Con más de tres cosas acumuladas propone un desvío, cerca de la esquina, y guía por voz | El teléfono va en el bolsillo. Lo que no se sabe (vereda, esquina) se omite, no se supone |
| Calles | Trazado de OpenStreetMap (Overpass) alrededor; la altura, del servicio de ubicación del teléfono | Gratis. Sin trazado, la app sigue con la calle y la altura, pero no propone desvíos |
| Materiales | PBR calculado en el teléfono (`Materia.kt`): relieve, cavidades y rugosidad, con brillo GGX. Se hace una vez por cambio de luz, en segundo plano | Sin descargas, licencias ni placa de video nueva |
| Luz | Altura real del sol según fecha, hora y zona (`nucleo/.../Sol.kt`), más nubes y lluvia del pronóstico y fase de la luna | Que la app se vea como la calle en ese momento |
| Vidrio | Desenfoque propio de una copia mínima del fondo (`Luz.kt`) | Funciona desde Android 8, sin exigir un teléfono nuevo |

## Sistema visual (0.7)
- **Jerarquía:** un solo elemento macizo por pantalla, el botón principal. Después números, títulos, texto y notas.
- **Cuadrícula de 8 puntos** (`Esp`). `LuzTest` falla si aparece otra medida en `Pantallas.kt`.
- **Escala tipográfica** (`Letra`): 18, 24, 32, 40 y 56, con renglones múltiplos de 8. Nada por debajo de 18, salvo el crédito del mapa.
- **Contraste:** `LuzTest` exige 4,5 a 1 en todo texto sobre vidrio, a cualquier hora y con fondo blanco o negro puros.
- **Sin animaciones:** cuidan la batería y evitan mareos.

Los umbrales del clima (`nucleo/.../Clima.kt`) son un criterio prudente del proyecto, no una norma médica.

## Alternativas descartadas
- **Página web:** más fácil de distribuir, pero no cuenta pasos de forma confiable.
- **Historias redactadas por IA para cualquier dirección:** cubre todo, con riesgo alto de anécdotas inventadas.
- **Google Places:** exige clave y cuenta de facturación, y ofrece comercios y horarios más que historia. El mapa propio reemplazó al enlace a Google Maps.

## Historias
- **Propias** (`app/src/main/assets/historias_zona.json`): se activan por calle, altura y zona. Llevan `fuente` y `enlace`.
  La mayoría sale de la página del Centro Histórico Vicente López, leída completa el 26/12/2026; sus autores avisan que
  contiene errores. Las de la escuela y la arboleda salen de resúmenes de fichas municipales que ese día daban 404.
- **Wikipedia:** textual, recortado al final de una oración. Si coincide con el nombre de la calle, se avisa que el origen es probable.
- **OpenStreetMap:** especies de árboles, arquitectos, fechas y origen de nombres, donde los vecinos los hayan cargado.

## Salud: fuentes
- LIFE, JAMA 2014 (70–89 años): https://pubmed.ncbi.nlm.nih.gov/24866862/
- Lee y otros, JAMA Intern Med 2019 (mujeres, 72 años en promedio): https://pubmed.ncbi.nlm.nih.gov/31141585/
- Paluch y otros, Lancet Public Health 2022: https://pubmed.ncbi.nlm.nih.gov/35247352/

Lee 2019 y Paluch 2022 son observacionales: muestran asociación, no causa. Falta la revisión de un profesional de la salud.

Agregados en la 0.8, contrastados el 29/12/2026 con los resúmenes originales en Europe PMC (no con los artículos completos): Sturm 2020,
Erickson 2011, WalkBack 2024, Cochrane 2021, DiPietro 2013, del Pozo Cruz 2022, Lo 2022, Pearce 2022 y White 2019. La falta de mejora del dolor
ya frecuente (Lo 2022) no figura en el resumen: sale de lo que el buscador citó del artículo.
Los enlaces están en `Salud.kt`.

## Éxito a los tres meses
La instalan sin ayuda complicada, entienden la pantalla y **vuelven a salir por su cuenta**.
Prueba sugerida: 5 personas de más de 70 años, dos semanas; mirar cuántas repiten el paseo sin que nadie se lo pida.

## Compilar
`gradle -PsinApp :nucleo:test` prueba la lógica sin el SDK de Android.
`gradle :app:testDebugUnitTest` prueba las pantallas y deja capturas en `app/build/pantallas/`.
`gradle :app:assembleDebug` genera el instalador en `app/build/outputs/apk/debug/`.

## Pendiente antes de dársela a alguien
1. **Probar los servicios en la calle.** Wikipedia (429) y Overpass (sin respuesta) no se pudieron consultar desde el
   entorno de desarrollo: la lectura de sus respuestas se probó con ejemplos, no con datos reales.
2. **Revisar las historias propias** con el Centro Histórico o el Archivo Histórico de Vicente López.
3. **Ampliar historias propias** al resto de zona norte: en calles residenciales las fuentes abiertas pueden tener poco.
4. **Probar en teléfonos reales:** pasos con pantalla apagada, voz, GPS y ahorro de batería.
5. **Revisión de un profesional de la salud** de beneficios, avisos y umbrales de clima.

## Límites decididos (26/12/2026)
- **Solo caminar.** Sin detección de autos ni modo bicicleta (se probó en la 0.3 y se quitó).
- **Todo gratis.** Ningún servicio pago ni contratado; por eso no hay búsqueda con IA en toda la web.
- **Registro mínimo.** Sin pasos, recorridos, mail ni contraseña.
- **Sin más funciones** hasta probar la app con personas mayores.

Las teselas públicas de OpenStreetMap sirven para pruebas y uso liviano; con muchos usuarios habría que buscar otra opción gratuita:
https://operations.osmfoundation.org/policies/tiles/

## Conectar el registro
1. Crear el proyecto en Firebase, plan Spark, con Firestore y Authentication (correo y contraseña).
2. Crear el usuario administrador y anotar su UID.
3. Crear `registro/firebase.properties` (no se versiona: el repositorio es público) con `proyecto`, `clave`, `administrador` y `contacto` (mail que se muestra en la app).
4. `python3 registro/conectar.py <carpeta>` deja ahí el panel y las reglas ya completos. Publicar esas reglas en Firestore.
Sin ese archivo, la app no muestra el registro y el panel usa datos de ejemplo.
Antes de abrirla al público: revisar la ley 25.326, incluida la inscripción de la base.

## Compañía durante el paseo (0.10)

- Cada cuadra tiene algo al empezar y algo antes de la esquina. Nunca se habla mientras se cruza. Sin plano de calles, cada media cuadra.
- Orden: historia del lugar → a quién recuerda la calle de la esquina → más sobre la calle o el barrio → efeméride del día → curiosidad guardada (`assets/curiosidades.json`, anda sin señal).
- Los datos cortos no van al álbum, no se repiten entre paseos hasta agotarse y dicen de dónde salen.
- Tono: siempre positivo. Las efemérides y los artículos pasan por un filtro que saca muertes, guerras, golpes y crímenes.
- Cuidados al salir y cada tanto, según temperatura, sensación y rayos UV (protector desde 3, como la OMS y los CDC). Son consejos generales: falta la revisión de un profesional de la salud.
- Sonido de fondo opcional y apagado de entrada, muy bajo; baja más cuando habla la voz.
  - Bach, Aria de la Suite n.º 3: The USAF Strings, dominio público (Wikimedia Commons, `Air.ogg`).
  - Chopin, Nocturno op. 9 n.º 2: Musopen, CC0 (`Chopin Nocturne No. 2 in E Flat Major, Op. 9.ogg`).
  - Pájaros: ambiente de bosque, nille / PDSounds, dominio público (`20090610 0 ambience.ogg`).
- Cuánto cuenta lo elige la persona (0.11): lo justo (solo lugares), intermedio (una cosa por cuadra) o completo (dos). Los cuidados por calor o sol se dicen siempre.
