# Contraste de endpoints con MyToyota 2.26.0/391

Revisión ampliada del APK aportado, el cliente actual y el inventario retenido de MyToyota 2.25.2/382. No se ha cambiado ninguna ruta, cabecera ni implementación de la app del reloj.

**Las 12 rutas de `ToyotaApi` coinciden en método y ruta con el APK 2.26.0. Las tres rutas de autenticación también coinciden al aplicar la configuración europea.** El inventario más amplio de la app original sí presenta diferencias entre versiones; no sería correcto decir que ninguna declaración de toda MyToyota ha cambiado.

## Rutas usadas por el proyecto

| Función | Método | Ruta en el cliente y en el APK 2.26.0 |
| --- | --- | --- |
| Garaje | GET | `/v2/vehicle/guid` |
| Estado del vehículo | GET | `/v1/vehicle/status` |
| Telemetría | GET | `/v3/telemetry` |
| Estado eléctrico | GET | `/v1/vehicle/electric/status` |
| Ubicación | GET | `/v1/location` |
| Estado del climatizador | GET | `/v1/vehicle/climate-status` |
| Ajustes del climatizador | GET | `/v1/vehicle/climate-settings` |
| Solicitar estado nuevo | POST | `/v1/remote/status` |
| Solicitar clima nuevo | POST | `/v1/remote/refresh-climate-status` |
| Órdenes de puertas | POST | `/v1/global/remote/command` |
| Orden de clima | POST | `/v2/remote/climate-control` |
| Historial de viajes | GET | `/v1/trips` |

Fuentes del proyecto: [`ToyotaConst.kt`](../android/core/src/main/java/com/poiki/toyotawear/core/ToyotaConst.kt) y [`ToyotaApi.kt`](../android/core/src/main/java/com/poiki/toyotawear/core/ToyotaApi.kt). Fuentes del APK: anotaciones Retrofit de `a70.a0`, `a70.e0` y `a70.h`.

El proveedor europeo de producción `oneapp.framework.network.f.b.s` devuelve `https://ctpa-oneapi.tceu-ctp-prd.toyotaconnectedeurope.io/`, el mismo host de `ToyotaConst.API_BASE`. La fábrica de proveedores selecciona esa implementación para `PRODUCTION`. Se comprobó el vínculo de selección y el retorno del método, además de las declaraciones de ruta.

Se comprobó también que los parámetros de viajes enviados por el cliente —`from`, `to`, `route`, `summary`, `limit`, `offset`— siguen declarados. El APK conserva además `category`, parámetro nullable que el reloj no usa. La lectura real del historial funcionó en la sesión de diagnóstico anterior. No se deduce de las anotaciones el límite máximo de página admitido por el servidor.

**Cambio de firma observado en clima:** el método oficial de `POST /v2/remote/climate-control` añade una cabecera `vin` explícita respecto a 2.25.2. El cliente actual ya añade `vin` a las llamadas de un vehículo (`ToyotaApi.headers`), por lo que no necesita una corrección por ese cambio. Ruta, método y presencia de cuerpo se mantienen. No se presenta esta revisión como una comparación exhaustiva de todos los campos de los cuerpos JSON.

## Autenticación europea

| Operación | Método | Ruta |
| --- | --- | --- |
| Login por callbacks | POST | `/json/realms/root/realms/tme/authenticate?authIndexType=service&authIndexValue=oneapp` |
| Código de autorización | GET | `/oauth2/realms/root/realms/tme/authorize` |
| Canje y renovación de tokens | POST | `/oauth2/realms/root/realms/tme/access_token` |

`a70.l` declara las tres rutas con `{realm}` como parámetro. `OAuth2Client` conserva las rutas de autorización y canje. La configuración europea inspeccionada declara `https://b2c-login.toyota-europe.com/`, realm `tme`, cliente `oneapp`, redirect `com.toyota.oneapp:/oauth2Callback` y scope `openid profile write`; coinciden con el cliente del proyecto.

Las anotaciones del nuevo método de autorización conservan `client_id`, `code_challenge`, `code_challenge_method`, `redirect_uri`, `response_type`, `scope` y la cabecera Cookie. El canje conserva los campos de código, verificador PKCE y redirect. La renovación tiene su propia declaración de formulario. Se han verificado las rutas y sus parámetros declarados; no se afirma que todos los formularios y cabeceras globales sean idénticos byte por byte.

El APK también incluye recursos de producción del SDK con host `login.toyotadriverslogin.com` y realm de Norteamérica. Esos recursos son idénticos en los dos APK comparados y no son evidencia de una migración del login europeo. La revisión siguió el proveedor europeo y `AppBrand` para evitar confundir ambas configuraciones. No se ha cambiado el host de login a partir de esos valores por defecto.

## Cambios en el inventario más amplio de MyToyota

El barrido cubre las 32 clases `i60.*` retenidas de 2.25.2 y las 33 clases `a70.*` identificadas en 2.26.0. Incluye las anotaciones GET/POST/PUT/DELETE/PATCH/HEAD/OPTIONS y el DELETE con cuerpo expresado mediante `@HTTP`.

- 2.25.2: **198 declaraciones, 192 pares método/ruta distintos**.
- 2.26.0: **205 declaraciones, 196 pares distintos**.
- Entre ambos inventarios: **5 pares dejan de aparecer y 9 aparecen**. No hay cambios en nombres de parámetros Query, Path o Field de los pares comunes. Hay dos diferencias de cabeceras por parámetro explícitas, descritas abajo.

Para comparar rutas se normalizó únicamente la barra inicial; los literales originales se conservan en la evidencia. Los nombres de clases y métodos ofuscados no se utilizaron como identidad de un endpoint.

| Declaraciones que dejan de aparecer en el grupo comparado | Uso en el reloj |
| --- | --- |
| GET y PUT `/v1/trips/preferences` | Ninguno: se consulta `/v1/trips`. |
| GET `/v1/videos` | Ninguno. |
| POST `/acn/v1/accidents/{id}/attachments` | Ninguno. |
| DELETE `/acn/v1/accidents/{accidentId}/attachments/{attachmentId}` | Ninguno. |

| Declaraciones que aparecen en el grupo comparado | Uso en el reloj |
| --- | --- |
| GET y PUT `/note/{vin}` | Ninguno. |
| GET y POST `/v1/consents` | Ninguno. |
| GET `/v1/customer/allowUpdate` | Ninguno. |
| GET `/v1/sso-token-exchange` | Ninguno. |
| POST authenticate, GET authorize y POST access_token del realm parametrizado | Las rutas de autenticación ya existían en el flujo OAuth; ahora aparecen también en estas interfaces Retrofit. |

Las dos diferencias de cabeceras explícitas en pares comunes son `vin` en la orden de clima, ya enviado por nuestro cliente, y `accept` en `POST /oauth2/realms/root/realms/{realm}/device/user`, flujo que el proyecto no implementa.

**Que una declaración aparezca o desaparezca de estas interfaces no demuestra que un endpoint se haya creado o eliminado del backend.** Puede haber otra implementación o configuración; la comparación se limita al código y artefactos indicados. Tampoco equivale a un inventario de todas las bibliotecas, URLs dinámicas o regiones de MyToyota.

## Evidencia y comprobación

El análisis reutiliza la identidad y evidencia REA del [diagnóstico de rendimiento](performance-0.3.7.md). SHA-256 del APK base 2.26.0: `535cfa6120cf370cc15b43694137ef3eba9c0a3f2fa1c5bff4442b97de175a62`; del base 2.25.2: `11cb9f6d9a8f1c8f4d8d2949ce8a6c4caed355f07028edb8e7415038e6f8ccf5`.

Evidencia local, ignorada por Git, bajo `notes/performance-2026-11-05/endpoint-audit/`:

- Smali de las 33 clases y `smali-sha256.json`.
- `old-endpoints.json`, `new-endpoints.json` y `delta.json`: inventarios y diferencias calculadas.
- `client-matches.json`: correspondencia de las 12 rutas usadas.
- `auth-evidence-bundle.json`: 78 registros REA de autenticación, propiedades europeas, marcas y selección del proveedor de producción. La sesión REA quedó cerrada.
- Script reproducible `../audit_endpoints.py`, con comprobaciones de parseo, identidad del APK y cobertura de las rutas del cliente. Incluye una prueba de `@HTTP`, ausente del contador de 197 anotaciones simples de la revisión anterior.

| Evidencia REA adicional | Observación |
| --- | --- |
| `ev_fea6b76ccd97868a7e57402aab328702f1d095d4f44f98f410f0db07657f5ad4` | Retorno del host API del proveedor europeo de producción. |
| `ev_35ec7e78db9308b8b4350e9fda980efbfc6c0541aafb1765179de4cd0095a701` | Selección de proveedor por entorno. |
| `ev_b299bb1cf6206a4ec549140e625bafd0064f6d1b838b5163d80b91e1b2d48db9` | Correspondencia del selector con `PRODUCTION`. |
| `ev_d3861987566a9f9eb87e0306a42d7e0781c30f9d82121cda19345077ebb000e8` | Propiedades de autenticación europeas. |
| `ev_1360163339a2ba87f66fcd39223c4d797faa6437aad19c0eef06735c2550138b` | Uso de propiedades y realm por `IdpRetrofitSource`. |
| `ev_c971acfad5762c43c2260733d43b9d349c226e3cb654b265696a6bf075a2bcd7` | Realm `tme` de Toyota y Lexus. |

La comprobación automática de las 12 correspondencias y los parámetros del historial pasó. La cabecera VIN existente se comprobó en código. No se necesitan cambios funcionales ni repetir la suite de la app para esta ampliación de análisis; no se ha tocado código de producción. Se han usado REA y `apkanalyzer` ya disponibles, sin instalar herramientas.

La revisión independiente de autenticación y hosts contrastó también el informe final; no detectó afirmaciones incorrectas en ese ámbito.

Límites: comparación estática de los APK aportados y el código local. No se han enviado órdenes al coche, iniciado otra sesión ni probado experimentalmente la retirada de endpoints del backend. El valor efectivo de cualquier configuración remota en una ejecución distinta requiere observación de esa ejecución.
