# Cambios

## 0.9.2 (2026-12-08)

- Imágenes: umbrales más holgados en los pasos 3 a 5 de sensibilidad con los dos modelos, para que manos, vídeos y tonos piel o rosas no salten tanto (sobre todo en lo sugerente, con el modo dinámico subiendo la sensibilidad).
- Aprobaciones: sin sesión iniciada ya no se cuenta como activo el compañero guardado de una cuenta anterior, así que los cambios no piden aprobación a quien ya no está.

## 0.9.0 (2026-11-30)

- Nuevas opciones de bloqueo: pausar la música o el vídeo de la app bloqueada (usa el acceso a notificaciones), añadir solas a un perfil las apps que instales, bloquear los navegadores que no se pueden leer, elegir a qué dirección va el navegador al bloquear una web y forzar la búsqueda segura sin VPN (Android 11 o superior).
- Apps ignoradas editables, en Protección. Tú eliges si quedan libres también en Ayúdame y Dormir.
- Perfiles: importar una lista, duplicar un perfil y ponerle candado hasta una hora (máximo 24 horas).
- Entrada a la app: patrón de desbloqueo y recuperación del PIN o patrón con un código al correo de tu cuenta.
- La app puede descargar del servidor tablas nuevas de identificadores y categorías. Solo añaden, no quitan.
- Aprobaciones: los envíos que fallan se reintentan, el cupo es de 5 solicitudes cada 24 horas e invitar a otro compañero lo aprueba quien ya aceptó.
- Corregido: cambiar de zona horaria ya no reinicia el uso acumulado; el lanzador, el teclado y el marcador que estés usando nunca se bloquean, aunque los hayas cambiado.
- El servidor cambia (correos, límites de acceso y de recuperación, copias de seguridad): actualízalo, a ser posible antes que la app. Una app antigua con el servidor nuevo falla al invitar a un segundo compañero.

## 0.8.6 (2026-11-19)

- Vuelve el bloqueo de pantalla dividida, ahora fiable. Solo se considera dividida cuando el sistema informa del divisor entre las dos apps (o, si el teléfono no lo informa, cuando dos ventanas reparten la pantalla sin taparse y ninguna es de pantalla completa) y la situación dura unos 0,4 segundos. Cambiar de app, abrir el teclado, ver un estado de WhatsApp o la depuración inalámbrica ya no cuentan como división ni te llevan al inicio.
- Con el modo estricto (o el compañero) y «Impedir la pantalla dividida», cualquier división se cierra. Sin esa protección, se cierra solo si una de las dos apps está bloqueada por tus perfiles.

## 0.8.4 (2026-11-18)

- Nuevo ajuste «Bloquear pestañas privadas» en la detección de imágenes (encendido de serie). Las pestañas privadas de los navegadores (Brave, incógnito de Chrome) protegen la pantalla y la captura sale negra, así que la detección no podía revisarlas y dejaba pasar lo explícito. Con la detección encendida, un navegador en una pestaña privada se bloquea con un mensaje propio. Las apps que no son navegadores no se bloquean por esto. Apagar el ajuste pide aprobación de tu compañero si lo tienes, y no se puede con el modo estricto.
- Con ese mismo ajuste encendido se cierran las páginas de experimentos de los navegadores (`chrome://flags`, `brave://flags`, `internet://flags`…). Desde ahí se puede volver a impedir que las pestañas privadas se capturen.
- Al bloquear una página flags, la pestaña pasa a una página en blanco. Así «Volver» no te deja en un bucle de bloqueos.
- Nuevo asistente «Preparar navegadores» en la detección de imágenes. Abre cada navegador instalado que tiene la opción «Incognito Screenshot» (Chrome, Brave, Edge, Vivaldi, Kiwi, Ecosia), la pone en Enabled y lo reinicia, para que sus pestañas privadas se puedan capturar y revisar. Debajo se ve cómo quedó cada uno: «Activada», «Ya estaba» o «Hazlo a mano», con las instrucciones para hacerlo a mano. Para tocar por ti, el permiso de accesibilidad ahora también puede hacer gestos.
- Corregido: FocusGuard no leía la barra de direcciones de Chrome (la tabla tenía Chrome dos veces y se quedaba con la segunda fila). Los bloqueos por dirección vuelven a funcionar en Chrome, y también en las páginas sin cifrar, a las que Chrome añade «La conexión no es segura».

## 0.8.3 (2026-11-16)

- La detección de imágenes ya no mira la cámara ni el visor de fotos del teléfono (la galería y el visor de imágenes por defecto), para no bloquear las fotos que te tomas. El resto de bloqueos sigue igual en esas apps.

## 0.8.2 (2026-11-16)

- Registro de fallos en Ajustes: lo que falla dentro de la app (detección de imágenes, servicio de bloqueo, filtro DNS, avisos, widgets, racha), cuándo se detiene el servicio de bloqueo y los fallos que cierran la app. Se guarda en el teléfono aunque pasen días (los 60 más recientes), no se envía a ningún sitio y se puede copiar o borrar.

## 0.8.1 (2026-11-16)

Corrección de la detección de imágenes; no cambia ninguna función.

- La detección de imágenes podía quedarse parada sin avisar, con el interruptor encendido, hasta volver a abrir la app. Ahora una captura que el sistema no entrega se da por fallida a los 5 s, un fallo suelto no para la detección y, si pasa 30 s sin avanzar, se vuelve a poner en marcha sola.
- El registro del sistema (`FGimg`) apunta también las capturas saltadas, las fallidas y cada vez que se vuelve a poner en marcha.

## 0.8.0 (2026-11-13)

Interfaz nueva. No cambia ninguna función ni lo que se bloquea: cambia dónde está cada cosa y cómo se ve.

- Aspecto más sobrio: listas agrupadas de filas cortas, sin bordes ni tarjetas dentro de tarjetas, títulos grandes y barra de arriba centrada.
- Cinco pestañas: Inicio, Perfiles, Progreso, Protección y Ajustes.
- Inicio queda en lo urgente: el estado de ahora, Bloquear ya, Enfoque, Dormir, Tengo un impulso, lo que está en curso, la racha y Ayúdame.
- Perfiles tiene su pestaña. Cada perfil es una ficha de filas (apps, webs, categorías, horario, condiciones, límite, pausa, candado) y cada fila abre su propia pantalla.
- Progreso reúne la racha, las estadísticas, los informes, el diario, el programa de recuperación, el test y los hábitos.
- Protección reúne modo estricto, aprobaciones, contenido adulto, filtro DNS y detección de imágenes (antes en Ajustes).
- Ajustes y las demás pantallas largas se reparten en subpantallas: se entra a lo que se busca en vez de desplazarse por una página.

## 0.7.2 (2026-11-11)

Correcciones de una auditoría general; no cambia ninguna función.

- El servicio de bloqueo ya no se cae por un fallo suelto al guardar o limpiar datos (disco lleno, error de la base): pierde ese segundo y sigue bloqueando.
- Una solicitud aprobada con datos que no se entienden (editar, apagar o borrar un perfil, cambiar el método de aprobación) se descarta con un mensaje en vez de cerrar la app.
- Pruebas del servidor: más margen para arrancar la base de pruebas. El servidor desplegado no cambia; no hace falta actualizarlo.

## 0.7.1 (2026-11-09)

- Panel del compañero: avisos de lo bloqueado por clase de cosa y por perfil, y una casilla por cada función de la app (perfiles, filtros, imágenes, ajustes sensibles…) cuyo cambio aprueba siempre el compañero, sin modo estricto.

## 0.7.0 (2026-11-09)

- Varios bloques horarios el mismo día en un perfil (ya se admitían; ahora el editor los ordena y lo explica).
- Panel del compañero (Cuenta): qué avisos manda el teléfono y qué protecciones valen con compañero sin activar el modo estricto, por separado para «Avisarle lo que pasa» y para el modo parental. Quitar algo lo aprueba el compañero.

## 0.6.0 (2026-11-08)

**App**
- Límite de uso con alcance: «Entre todas» (un contador por perfil) o «Cada app aparte».
- Notificación fija y silenciosa con lo que llevas y lo que queda del límite más cercano (Ajustes → Avisos).
- Candado por perfil, sin modo estricto: no se apaga, pausa, edita ni borra hasta cumplir los métodos de salida elegidos.
- Desactivar el administrador (desinstalar) con compañero vinculado lo aprueba él por correo; la espera de Aprobaciones, si la hay, va antes del envío.
- Detección de imágenes con menos falsos avisos: sensibilidad de serie «Baja», un bloqueo cuenta 6 h en el modo dinámico y umbrales más altos en los pasos 4 y 5.
- Base de datos versión 20 (migración 19 → 20, sin pérdida de datos).

**Servidor**
- Los correos salen con el diseño de la app (HTML y modo oscuro): la cola de envío guardaba solo el texto (migración 13).
- El correo de solicitud lleva un solo botón que abre la página con «Aprobar» y «Rechazar».

**Se actualiza así:** instala el APK encima de la versión anterior (misma firma) y, en el servidor, `git pull && docker compose up -d --build`.

## 0.5.22 y anteriores

Ver el historial de git: varios compañeros de responsabilidad (hasta 3), ayuda con 39 fichas, filtro adulto, detección de imágenes con GantMan y NudeNet, licencia AGPL-3.0.
