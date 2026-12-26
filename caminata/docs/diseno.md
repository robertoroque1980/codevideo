# Salgo a caminar — diseño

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
- No es un negocio. Sin publicidad, sin cuenta, sin descuentos en comercios.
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
| Meta | Promedio propio + 10 %, de 1.000 a 8.000 | 60 y 85 años no caminan igual |
| Clima | Open-Meteo, con la zona redondeada a 11 km | Gratis para uso no comercial |
| Datos | Pasos y álbum solo en el teléfono. La posición (redondeada a 11 m) se consulta a Google, Wikipedia y OpenStreetMap. Los recorridos se guardan solo en el teléfono | Privacidad y costo cero |
| Mapa | Propio, con teselas de OpenStreetMap guardadas 14 días | Sin salir de la app ni pagar; nombres de calles grandes |
| Vehículos | Velocidad del GPS durante el paseo + aviso de actividad de Android con la app cerrada | Los pasos y las historias se pausan solos |
| Modo bicicleta | No hay: se detecta y se pausa | Elegir modo suma un paso más, y escuchar historias pedaleando distrae |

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

Los dos últimos son observacionales: muestran asociación, no causa. Falta la revisión de un profesional de la salud.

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

## Próxima decisión: búsqueda web en vivo
Las fuentes abiertas no alcanzan en muchas calles. Una búsqueda en toda la web necesita un servidor propio (la clave no puede
ir dentro de la app) y un servicio pago que busque y resuma citando fuentes. Condiciones: mostrar siempre el enlace, no contar
nada sin fuente, guardar lo encontrado por calle para no pagar dos veces y un tope de gasto mensual. Falta la decisión del dueño.

Las teselas públicas de OpenStreetMap sirven para pruebas y uso liviano; con muchos usuarios hay que pasar a otro proveedor:
https://operations.osmfoundation.org/policies/tiles/
