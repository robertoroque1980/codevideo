# Ficha y respuestas para Google Play

Identificador definitivo: `ar.andares.historias`. Nombre (30 letras como máximo): **Andares: historias al caminar**

**Descripción corta**
Salga a caminar y escuche historias verdaderas de las calles por donde pasa.

**Descripción completa**
Andares acompaña a personas mayores que quieren caminar un poco más. Usted camina por donde quiere, con el teléfono en el bolsillo, y la app le cuenta en voz alta lo que hay en su camino.

QUÉ LE CUENTA
• Por qué una calle se llama así
• Historias de lugares y edificios por los que pasa
• Árboles, datos curiosos y efemérides
Cada historia muestra su fuente para que pueda leer más.

USTED ELIGE
• Cuánto quiere escuchar: lo justo, intermedio o completo
• Silencio, pajaritos, Bach o Chopin de fondo

PENSADA PARA QUE SEA FÁCIL
• Letra grande y un botón principal por pantalla
• Consejo del clima antes de salir
• Pasos del día, la semana y el mes, con una meta a su medida
• Mapa de sus caminatas y álbum de lo que descubrió

GRATIS Y SIN PUBLICIDAD
No hace falta registrarse. Sus pasos y recorridos quedan en su teléfono. Usa la ubicación solo durante el paseo, aunque la pantalla esté apagada.

BUENO SABER
• Necesita internet para buscar lo que hay cerca. En algunas zonas hay más historias que en otras; las propias empiezan por Olivos, en Vicente López.
• La cantidad de pasos es aproximada y depende del teléfono.
• Los consejos son generales. No es un dispositivo médico, no diagnostica ni reemplaza a su médico. Si hace mucho que no camina, consulte antes de empezar.

Mapas y calles: © colaboradores de OpenStreetMap. Clima: Open-Meteo. Parte de las historias: Wikipedia.
Creada por Roberto Roqué.

## Imágenes
`gradle :app:testDebugUnitTest --tests '*FichaTest'` las deja en `app/build/ficha`. Para que se vea el mapa, antes hay que guardar en `app/build/teselas` las teselas `x-y.png` de nivel 16 (x 22118 a 22124, y 39466 a 39472). Los pasos y la caminata son de ejemplo.

## Respuestas para Play Console
Salen de leer el código. Si cambia lo que la app envía, hay que cambiar también esto y `privacidad.txt`.

| Pregunta | Respuesta |
|---|---|
| App o juego / precio | App, gratis |
| Categoría | Salud y bienestar |
| Anuncios | No |
| Acceso restringido | No. El registro se puede saltear con "Ahora no" |
| Público | 18 años o más |
| Noticias, gobierno, finanzas | No |
| Salud | Actividad y ejercicio físico. No es dispositivo médico |

**Seguridad de los datos**
| Dato | ¿Sale del teléfono? | Para qué | Optativo |
|---|---|---|---|
| Ubicación precisa (a unos 11 m) | Sí, a Google, Wikipedia y OpenStreetMap; no a nosotros | Funciones de la app | No: es la función central |
| Ubicación aproximada (unos 11 km) | Sí, a Open-Meteo | Funciones de la app | No |
| Nombre | Sí, a Firebase | Estadísticas de uso | Sí |
| Edad y barrio ("Otra información personal") | Sí, a Firebase | Estadísticas de uso | Sí |
| Último día de uso y versión ("Interacciones con la app") | Sí, a Firebase | Estadísticas de uso | Sí |
| Pasos, recorridos y álbum | No | | |

Cifrado en tránsito: sí. Se puede pedir el borrado: sí, en la app o por correo. Sin publicidad ni venta de datos.
Declarar la ubicación como recopilada y también como compartida: es la respuesta prudente, porque va a servicios ajenos.

**Servicio en primer plano**
- *Ubicación:* la persona toca "Salir a caminar" y guarda el teléfono en el bolsillo. La app necesita saber por qué calle va para contarle lo que hay ahí. Si se interrumpe, la guía queda muda. Termina con "Terminar por hoy" o sola tras 30 minutos sin moverse.
- *Salud:* cuenta los pasos del paseo con la pantalla apagada. Si se interrumpe, los pasos quedan mal contados.
- *Video (30 a 60 s):* abrir la app, tocar "Salir a caminar", mostrar el aviso fijo arriba, apagar la pantalla, caminar hasta que cuente algo, prenderla y tocar "Terminar por hoy".

## Firma
`registro/andares.jks` y `registro/firma.properties` no se versionan. `gradle :app:bundleRelease` arma el paquete para la tienda.
