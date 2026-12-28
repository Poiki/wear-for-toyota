# Rendimiento y fluidez de Wear for Toyota 0.3.7

Los puntos 1–4 se aplican en la 0.3.8; este documento conserva el diagnóstico y las mediciones previas. La implementación y sus comprobaciones se documentan en `performance-0.3.8.md`.

Revisión del 5 de noviembre de 2026: código, APK oficial MyToyota 2.26.0/391 y pruebas sobre el reloj conectado, con su cuenta y vehículo existentes. Esta entrega es un diagnóstico; no cambia el comportamiento de la app.

La espera principal observada está en la actualización del coche y en cómo la interfaz la presenta. Una sola actualización mantuvo toda la esfera oculta durante más de 25 segundos. También hay tirones medibles al deslizar entre estado y controles. El arranque en frío tardó menos de medio segundo en las tres muestras.

## Qué se ha comprobado

| Pregunta | Resultado | Tipo de evidencia |
| --- | --- | --- |
| ¿La app instalada corresponde al código revisado? | Sí: el APK instalado y el release local tienen el mismo SHA-256. | Hash del dispositivo y compilación local. |
| ¿Se está midiendo un build debug? | No: release 0.3.7, código 13, sin `DEBUGGABLE`, compilación ART `speed-profile`. | `dumpsys package`. |
| ¿Cuánto tarda el arranque? | `TotalTime`: 473, 457 y 461 ms; mediana 461 ms. | Tres `am force-stop` + `am start -W`, con pantalla encendida. Mide presentación inicial, no datos del coche listos. |
| ¿Hay tirones sin red? | 22 frames tardíos de 227, 9,69 %, durante tres pares de deslizamientos entre estado y controles. P50 34 ms, P95 57 ms. | `gfxinfo`, reiniciado antes del recorrido; sin capturas durante los gestos. |
| ¿Cuánto tiempo ocupa la espera de una actualización real? | Sigue mostrando «Despertando el coche…» en la muestra de 25 s; esfera de estado recuperada en la de 35 s, con fecha del estado actualizada. | Un solo toque de actualizar y capturas periódicas. El final queda acotado aproximadamente entre ambas muestras. |
| ¿Funcionan lecturas reales? | Estado, ajustes de clima e historial accesibles. Viajes devuelve una página de 50 de 161 trayectos. | Recorrido de UI sobre la cuenta existente. |
| ¿Ha cambiado la API en el APK nuevo? | Coinciden los 23 pares verbo/ruta del servicio remoto y los 29 del servicio de vehículo con el APK 2.25.2 previamente analizado. | Anotaciones DEX; REA para identidad, clases y flujo oficial. |
| ¿Cuánto tardan cerrar, abrir y encender/apagar clima físicamente? | Pendiente: no se han enviado esas órdenes. | Su implementación se revisó estáticamente. |

Dispositivo: OnePlus `OPWWE261`, Android 16/API 36, 466 × 466 px, densidad 320, conectado por USB y cargando. PSS de la app tras el recorrido: aproximadamente 48,6 MiB. APK local: 3.041.227 bytes. Las métricas corresponden a este dispositivo y sesión, sin extrapolación a otros relojes, redes o coches.

El indicador moderno de `gfxinfo` es el empleado en la tabla. El contador «legacy» devuelve cifras diferentes y no se usa para calcular ese porcentaje. No se ha hecho un perfil de CPU/GPU que permita atribuir los frames tardíos a una función de dibujo concreta. Las capturas de la actualización cuestan aproximadamente 0,7–0,9 s cada una; el intervalo observado no mide por separado red, backend y vehículo.

## Hallazgos, por prioridad

### 1. La interfaz oculta el estado y los controles durante las operaciones

**Observado en código y reproducido en el reloj.** [`Screens.kt`](../android/watch/src/main/java/com/poiki/toyotawear/Screens.kt), líneas 210 y 548, dibuja `WaitFace` encima de la esfera completa cuando `busy != null`. Los botones de órdenes remotas también dependen del mismo estado global. [`MainActivity.kt`](../android/watch/src/main/java/com/poiki/toyotawear/MainActivity.kt), línea 301, cambia el tratamiento del gesto de volver cuando hay una operación. `WaitFace` no consume gestos, el pager sigue montado y acciones como viajes no dependen de `busy`: la evidencia demuestra ocultación y cambio de interacción, no imposibilidad de navegar.

Aunque ya existe un `snapshot`, el usuario pierde de vista el estado anterior, los controles y el contexto de la acción durante toda la espera. Además, `readAll` publica los datos principales antes de pedir ubicación y clima, pero el overlay permanece hasta que termina todo: esa carga progresiva no llega a beneficiar a la pantalla visible.

**Cambio mínimo propuesto:** conservar la esfera cuando ya tiene datos, con indicación visible de actualización y antigüedad; bloquear únicamente las acciones incompatibles con la operación. Reservar la espera completa para la primera lectura sin datos. Mantener la confirmación explícita de apertura y la distinción entre datos anteriores y estado verificado.

Alcance: `Screens`, `MainActivity`, admisión de acciones en `Store` y comprobaciones de UI. Al retirar el overlay hay que revisar también el tratamiento de los gestos y las acciones vinculadas a `busy`.

### 2. La confirmación de puertas espera a consultas que no la verifican

**Observado estáticamente.** [`Store.kt`](../android/watch/src/main/java/com/poiki/toyotawear/Store.kt), líneas 225–243 y 411–442: `lock` llama a `readAll(wake = true)` y solo construye el resultado cuando han terminado estado, telemetría, eléctrico si corresponde, ubicación y clima. Una consulta opcional lenta retrasa el resultado de puertas, incluso cuando ya llegó la evidencia necesaria.

Hay otro límite del sondeo: se detiene al avanzar `status.lastUpdateTimestamp`, pero el éxito exige después que también avance la fecha de los componentes de cierre (`Snapshot.confirmsLock`). Si el estado general avanza antes que los cierres, se abandona la comprobación demasiado pronto y se comunica «sin confirmar». El criterio final es conservador; el sondeo no sigue ese mismo criterio.

**Cambio mínimo propuesto:** verificar puertas con la respuesta de puertas y sus fechas, y comunicar el resultado en cuanto cumpla ese criterio. La actualización del resto de campos puede terminar por separado. Conservar el requisito de frescura por componente y el envío único del POST.

Alcance: `Store.lock/readAll`, `ToyotaApi.status`, `Snapshot.confirmsLock` y tests del flujo de verificación. No se ha medido aún el ahorro real de este cambio sobre una orden física.

### 3. Los «30 segundos» de actualización son solo pausas, sin plazo total

**Observado estáticamente y compatible con la espera real.** `Store.wakePollMs` programa pausas de 5, 5, 10 y 10 s. Cada consulta añade su tiempo de red. [`ToyotaApi.kt`](../android/core/src/main/java/com/poiki/toyotawear/core/ToyotaApi.kt), líneas 66–95, mantiene el monitor del cliente durante toda una llamada y sus reintentos: ante 429/5xx, un GET puede realizar cuatro intentos y sumar pausas de 2 + 4 + 8 s. Los demás consumidores de ese cliente esperan detrás.

[`Http.kt`](../android/core/src/main/java/com/poiki/toyotawear/core/Http.kt), líneas 22–23, aplica 20 s a conexión y lectura por separado; eso no establece un plazo total para el flujo completo. Tampoco hay un plazo compartido para las lecturas opcionales de `readAll`.

**Cambio mínimo propuesto:** establecer un presupuesto de tiempo para la operación y propagar el tiempo restante a sus lecturas; reducir el presupuesto de las consultas opcionales. Mantener la serialización de solicitudes y los POST sin reenvío automático. Calibrar las pausas con varias mediciones del coche antes de cambiarlas: una única actualización de 25–35 s no revela cuándo estuvo listo el backend entre dos sondeos.

Alcance: `Store`, métodos de lectura de `ToyotaApi`, timeout de `Http` y pruebas con transporte/reloj controlados. No se propone lanzar todas las consultas en paralelo contra el gateway.

### 4. El clima puede seguir esperando por extras cuando ya está funcionando

**Observado estáticamente; condición no ejercitada con una orden real.** [`Climate.kt`](../android/core/src/main/java/com/poiki/toyotawear/core/Climate.kt), líneas 46–81: `awaitStatus` retorna anticipadamente cuando se confirma el estado principal y todas las opciones deseadas. Si llega `running` fresco, pero Toyota omite un extra solicitado, continúa hasta agotar la ventana aproximada de un minuto. Después, `Store.climate` distingue el éxito principal de los extras sin verificar y muestra el aviso correspondiente.

**Cambio mínimo propuesto:** mostrar el estado principal confirmado en cuanto llega y representar por separado que faltan extras por comprobar. Mantener desconocidos los datos que Toyota no aporta; no convertir la aceptación del POST ni una lectura antigua en éxito. Evitar mantener toda la esfera ocupada por información opcional.

Alcance: `Climate.awaitStatus`, mensajes y estado de `Store.climate`, `ClimateScreen` y regresiones de opciones ausentes, estados intermedios y lecturas antiguas.

### 5. El primer garaje depende de descargar las fotos

**Observado estáticamente; no se ha vaciado la caché del usuario para reproducirlo.** `Store.loadVehicles`, líneas 199–215, descarga las imágenes que faltan antes de publicar la lista nueva y de seleccionar coche. La precarga del estado espera después a `loadVehicles` (`MainActivity`, líneas 210–212). La descarga usa `URL.openStream()` sin timeout explícito (`Store`, línea 482).

La foto de cualquier coche sin caché retrasa también el acceso a los demás y al estado. Con las fotos ya guardadas, esta ruta no descarga de nuevo: no explica por sí sola todas las aperturas lentas del reloj probado.

**Cambio mínimo propuesto:** publicar primero los vehículos y su selección; descargar las imágenes fuera del tramo que permite consultar el estado, con límites de conexión y lectura. Ya existe una imagen sustituta en `CarPicture`.

Alcance: `Store.loadVehicles/fetchCarImage` y su llamada inicial; comprobar primera carga con CDN lento o caído sin borrar datos reales del usuario.

### 6. Hay trabajo visual repetido, pero falta atribuir su coste

**Tirones observados; causa concreta pendiente de perfil.** La esfera combina pager animado, fundidos, entrada de imagen, arco de 800 ms y contador numérico de 900 ms. `countUp`, `Screens.kt:727`, lee el valor animado en composición; `cockpit` y `NeonGauge` construyen parte del dibujo dentro de cada pasada. Son candidatos para un perfil, no causas demostradas por el porcentaje de frames tardíos.

La captura de apertura enseña transitoriamente 79 % antes de llegar al 100 % ya leído: el contador introduce valores visuales que no son nuevas lecturas del coche.

**Cambio mínimo propuesto:** mostrar directamente el número recibido y conservar, si compensa al medir, la animación del arco. Medir de nuevo los mismos seis gestos antes de recortar dibujos o cambiar el diseño. Mantener soporte de movimiento reducido y accesibilidad.

## Qué aporta el APK MyToyota nuevo

La [revisión ampliada de endpoints](endpoints-2.26.0.md) contrasta las 12 rutas usadas, autenticación europea y el inventario completo de las interfaces principales comparadas, incluidas diferencias ajenas al reloj.

Identidad estática: `com.toyota.oneapp.eu`, versión `2.26.0`, build `391`, 48.113 clases. Los servicios relevantes pasan de los nombres ofuscados `i60.a0`/`i60.d0` a `a70.a0`/`a70.e0`. Las anotaciones HTTP conservan las rutas usadas por el cliente actual: estado, telemetría, posición, eléctrico, wake, comandos, clima y ajustes. Esta comparación no cubre exhaustivamente todas las APIs de MyToyota ni demuestra compatibilidad de todas las cuentas y regiones.

El flujo oficial de actualización marca `WAIT_ON_SILENT_PUSH` tras aceptar el wake; utiliza estado observable y un worker de lectura único con política `KEEP`. Es evidencia de su organización interna. No demuestra que el sondeo 5/5/10/10 sea obligatorio, ni que podamos usar su push en un reloj sin implementar y verificar esa integración. Una constante de 120 s encontrada en la app no se ha enlazado con suficiente certeza a un timeout de este flujo y no se usa para recomendar intervalos.

Se mantienen las rutas y cabeceras actuales. El análisis de este APK no justifica cambiar `x-appversion`, añadir Firebase, servicios residentes o una arquitectura nueva. No se ha ejecutado la app oficial ni observado su tráfico autenticado, firma de distribución o latencia real.

| Identidad | SHA-256 |
| --- | --- |
| APK Wear instalado y release local | `fe39c926203abfaf91bf202515ec8a1b292e651e3d4a84853ab5e5ed70912794` |
| APKS MyToyota 2.26.0/391 aportado | `5c052dee5489d31fde1d014f744963a84081a15a8c04f2b9c952f13ce6456cef` |
| `base.apk` MyToyota | `535cfa6120cf370cc15b43694137ef3eba9c0a3f2fa1c5bff4442b97de175a62` |

Evidencia REA retenida localmente en `notes/performance-2026-11-05/apk-evidence/evidence-bundle.json`, junto con los dos servicios en smali. Las rutas se contrastaron con las anotaciones DEX de `apkanalyzer`, porque el inventario de miembros REA no las expone.

| Evidencia REA | Contenido |
| --- | --- |
| `ev_1a00b482fd9c9347d86c389316c7af2e2db5dcc2234437aa406ecaeb8b3e1149` | Inventario APKS. |
| `ev_8313793ae70215cc900da474dddf753bb5ec669617db2c50f9627401ba37a2b5` | Identidad y manifiesto. |
| `ev_b77eff13901a6685570bcfcf071ba294f9216d52098d1a83440beece6f933abf` | Servicio remoto. |
| `ev_7a1f8893d143379a59655c5ae18c28370cea6adccdedfc060266dd2dc62903c5` | Servicio de vehículo. |
| `ev_7acd3965368bf77b57b90e807cee6738bb2d79b4f00f14e179d13729931d98a0` | Wake y espera de push. |
| `ev_c41b5958faf464aa6884b41333a6f59df8cf920cef2a426b2546f311503b6817` | Worker de lectura único. |

La sesión binaria REA se ha cerrado. Los nombres ofuscados y evidencias corresponden únicamente al artefacto identificado.

## Plan de limpieza acotado y verificación

Orden propuesto: recuperar la carga progresiva visible; desacoplar la verificación de puertas de los datos secundarios; acotar los tiempos de lectura; separar resultado climático principal y extras; retirar las fotos del camino crítico; medir y simplificar las animaciones que aporten coste. No se plantea una reescritura, nuevas dependencias ni más pantallas.

Antes de implementar, fijar con regresiones: publicación del estado principal con ubicación/clima lentos; presupuesto de sondeo; fechas de cierre todavía antiguas cuando avanza la fecha general; clima fresco sin extras; CDN sin respuesta; navegación durante una lectura y ausencia de doble envío. Los 47 tests actuales cubren contratos del núcleo, pero no sustituyen esas pruebas de orquestación de `Store` y UI.

### AI SLOP CLEANUP REPORT

- **Scope:** diagnóstico de inicio, actualización, comandos, navegación, clima y viajes. Código leído: `Store`, `MainActivity`, `Screens`, `Cockpit`, `TripsScreen`, cliente HTTP/API, `Snapshot`, `Climate` y sus consumidores/pruebas. Comparación acotada del APK oficial.
- **Behavior Lock:** 47 tests JVM ejecutados de nuevo, cero fallos/errores/omitidos. Conservan validación, sesiones, no reenvío de POST, confirmación fresca, opciones y fallos transitorios. No se han añadido tests ni cambiado código funcional en este diagnóstico.
- **Cleanup Plan:** orden anterior; antes de editar, añadir las regresiones de orquestación indicadas. Plan, evidencia APK y límites contrastados mediante revisión independiente de solo lectura.
- **Fallback Findings:** GET con backoff y serialización: compatibilidad fundamentada ante el gateway, mantener con presupuesto. Refresco climático auxiliar fallido seguido de GET autoritativo: fail-safe fundamentado y probado, mantener. Valores desconocidos y fechas por componente: fail-safe fundamentado, mantener. `optional` preserva autenticación y cancelación, pero captura el resto de `Exception` y solo registra la clase del error: puede enmascarar fallos de parseo como dato ausente y dificulta identificar el endpoint; reparación de diagnóstico pendiente, sin registrar payloads, tokens ni VIN. Imagen sustituta: presentación fundamentada, ya permite desacoplar descargas. No se ha eliminado ningún fallback ni hecho un cambio arquitectónico que requiera escalado.
- **UI/Design Findings:** overlay global y gestos dependientes de `busy`, reproducidos/revisados; contador animado que muestra valores intermedios; tipografía pequeña y decoración existentes se mantienen durante el diagnóstico. No se atribuye un coste de GPU ni un defecto de accesibilidad concreto sin la prueba correspondiente.
- **Passes Completed:** inventario y clasificación de fallbacks; plan y evidencia. Pasadas de eliminación, deduplicación, manejo de errores y refuerzo de tests: aplazadas a implementación. No se presenta una limpieza como realizada.
- **Quality Gates:** regresiones existentes PASS, 47/47; compilación release y comprobación de tipos mediante compilador PASS; lint release PASS, con 0 errores, 24 avisos y 1 recomendación; `git diff --check` PASS. Escáner de seguridad externo N/A; pruebas físicas de cerrar/abrir/clima N/A. Evidencia visual y pruebas de lectura real realizadas con los límites descritos.
- **Changed Files:** solo este informe. Capturas, tiempos, métricas, logs de tests y evidencia APK permanecen bajo `notes/`, ignorado por Git. No se ha instalado otro APK ni cambiado credenciales. Se conservan la eliminación previa de `scripts/install.ps1` y el APKS aportado.
- **Remaining Risks:** una actualización real y una muestra corta de gestos; sin tiempos por endpoint ni perfil CPU/GPU; sin órdenes físicas ni pérdida de red controlada; comportamiento en otros vehículos pendiente. Las mejoras propuestas siguen sin implementar.

Comandos de verificación: `:core:testDebugUnitTest :watch:assembleRelease :watch:lintRelease`; repetición efectiva de tests con `:core:testDebugUnitTest --rerun-tasks`. Se activó temporalmente `svc power stayon usb` para retirar la pantalla de carga de OnePlus y se restauró el valor original `0` al terminar. No se borró la caché del usuario ni se usó el modo demo sobre la sesión real.
