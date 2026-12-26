# Salgo a caminar — diseño

App Android gratuita, sin fines comerciales, para que personas de más de 70–75 años caminen más.
**Idea central: caminar desbloquea la historia del propio barrio.** Lo demás acompaña.

## Qué tiene que cumplir
- Se entiende casi sin leer: letra enorme, ilustraciones, un botón principal por pantalla.
- Conviene salir o no: consejo, temperatura, probabilidad de lluvia y una hora mejor si la hay.
- Paseo guiado: al llegar a cada lugar, el teléfono vibra y cuenta la historia en voz alta.
- Pasos por día, semana y mes; porcentaje de una meta personal.
- Beneficios de salud con fuente, dichos como resultados de estudios.
- Historias verdaderas y verificadas. Fotos de los lugares.
- Primero Android y zona norte. Primer paseo: calle Corrientes, de Maipú al puerto de Olivos.

## Qué no es
- No es un negocio. Sin publicidad, sin cuenta, sin descuentos en comercios.
- No promete recuperar un órgano ni reemplaza al médico.
- No publica historias generadas o sin confirmar.

## Decisiones
| Tema | Decisión | Por qué |
|---|---|---|
| Tecnología | Android nativo (Kotlin, Compose) | Una web no cuenta pasos con la pantalla apagada |
| Historias | Voz primero, texto grande después | Leer caminando puede causar caídas |
| Llegada | GPS a 35 m; o "Ya llegué" tras 150 pasos | Si el GPS falla, nadie queda trabado |
| Meta | Promedio propio + 10 %, de 1.000 a 8.000 | 60 y 85 años no caminan igual |
| Clima | Open-Meteo, con el centro del barrio | Gratis para uso no comercial; no envía la ubicación de la persona |
| Datos | Solo en el teléfono | Privacidad y costo cero |

Los umbrales del clima (`nucleo/.../Clima.kt`) son un criterio prudente del proyecto, no una norma médica.

## Alternativas descartadas
- **Página web:** más fácil de distribuir, pero no cuenta pasos de forma confiable.
- **Historias automáticas para cualquier dirección:** cubre todo, con riesgo alto de anécdotas inventadas.

## Historias: cómo se verifican
Cada parada de `app/src/main/assets/paseo_olivos.json` lleva `fuente`, `enlace` y `verificada`.
`verificada` pasa a `true` solo cuando una persona leyó la fuente original y confirmó el texto y el lugar.
Mientras tanto la app muestra "Versión de prueba".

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
1. **Caminar el recorrido.** Confirmar que cada parada está donde se dice y en ese orden (sobre todo la casa San Roque),
   y anotar latitud y longitud. Hoy están vacías: hasta entonces se avanza con "Ya llegué".
2. **Leer las fichas originales.** Los textos salen de resúmenes de un buscador; al 26/12/2026 los enlaces del archivo
   municipal respondían 404. Contacto natural: el Archivo Histórico de Vicente López.
3. **Fotos.** Faltan. Lo mejor es sacarlas en el recorrido; las históricas requieren permiso del archivo.
4. **Probar en teléfonos reales:** pasos con pantalla apagada, voz, GPS y ahorro de batería.
5. **Revisión de un profesional de la salud** de beneficios, avisos y umbrales de clima.
