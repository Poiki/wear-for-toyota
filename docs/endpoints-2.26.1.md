# MyToyota 2.26.1/395 y el corte del 16 de diciembre de 2026

Revisión del 28 de diciembre de 2026. Síntoma en la 0.3.7: "Toyota rechazó el acceso (APIGW-403)" y, tras iniciar sesión de nuevo, "No hay vehículos en la cuenta".

## Causa

Toyota cambió una comprobación de su gateway. Las rutas y el login siguen igual. Respuestas en vivo de `GET /v2/vehicle/guid` con un token inventado, sin usar ninguna cuenta:

| `x-osname` | `x-appversion` | Respuesta |
| --- | --- | --- |
| ausente | 2.14.0 | 403, `Missing required field: x-osname` |
| `Android` | 2.14.0 | 403, `2.14.0 is not allowed` |
| `Android` | 2.26.0 | 403, `2.26.0 is not allowed` |
| `Android` | 2.26.1 | supera ambas comprobaciones y pide `x-client-ref` |
| `Android` | 2.26.1 con `x-client-ref` falso | 403, `Key mismatch authentication failed` |
| `Android` | 2.26.1 con las cabeceras de la 0.3.9 | 403, solo por el token inventado |

pytoyoda sufrió lo mismo y publicó el mismo arreglo en la 7.0.4: [incidencia 378](https://github.com/pytoyoda/pytoyoda/issues/378), [PR 379](https://github.com/pytoyoda/pytoyoda/pull/379). Allí hay varias cuentas europeas reales que confirman las lecturas.

El mensaje "No hay vehículos en la cuenta" era un fallo de la app del reloj. Tras el 403, `MainActivity` lanzaba otra lectura sin ningún coche y su 404 interno tapaba el error de Toyota.

## Contraste con el APK

- Paquete `com.toyota.oneapp.eu`, versión 2.26.1, código 395. Misma firma que la 2.26.0. SHA-256 del APK base: `3379ec8a30120d74dfcb6f60ecb7a22355dc61c6e3441222780a526e37e6ae72`.
- `oneapp.framework.network.interceptor.a` envía `X-osname` desde `appType()`, que devuelve `Android`, y `x-appversion` desde `version()`.
- `ClientRefGenerator.generate` calcula HMAC-SHA256 del guid con `version()` como clave. La versión y `x-client-ref` tienen que cambiar juntas.
- La 2.26.0 ya enviaba `X-osname`. Los literales del código que monta las cabeceras son idénticos en las dos versiones.
- 302 declaraciones Retrofit y 286 pares de método y ruta en cada versión. No cambia ninguna ruta ni parámetro. Las 12 rutas de `ToyotaApi` siguen presentes.

## Riesgo pendiente

El mínimo que acepta el gateway es la última versión publicada de MyToyota. Toyota puede volver a subirlo con la siguiente. En ese caso basta con cambiar `ToyotaConst.CLIENT_VERSION` y publicar.
