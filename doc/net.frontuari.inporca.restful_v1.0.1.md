# Notas de Versión y Remediación Técnica — `net.frontuari.inporca.restful` (`v1.0.1`)

## Control de Versiones

| Versión | Fecha | Autor | Descripción |
|---|---|---|---|
| `v1.0.0` | `2026-11-28` | Frontuari, C.A. | Documentación funcional y auditoría inicial del bundle WAB `net.frontuari.inporca.restful` (`release-12`). |
| `v1.0.1` | `2026-11-29` | Frontuari, C.A. | Autenticación Bearer Token/API Key opcional vía `MSysConfig`, atomicidad transaccional y limpieza de `ServerContext`, eliminación de estado mutable singleton, idempotencia por `DocumentNo`, validaciones de dominio y retiro de librerías CXF `3.1.18`/XMLBeans obsoletas. |

---

## 1. Resumen de Cambios Técnicos (`v1.0.1`)

### 1.1 Autenticación REST Opcional (`BearerTokenAuthInterceptor` + `WEB-INF/beans.xml`)
- **Archivo:** `src/net/frontuari/ws/base/BearerTokenAuthInterceptor.java`
- Registrado en `WEB-INF/beans.xml` en fase `PRE_INVOKE` (tras `ConfigContextInterceptor`).
- Mantiene `GET /api/version` como *health-check* público.
- Para el resto de endpoints (`POST /api/mfg-orders/`):
  - Lee `INPORCA_REST_API_TOKEN` desde `AD_SysConfig` (por `AD_Client_ID`/`AD_Org_ID`).
  - Si está configurado (no vacío), exige `Authorization: Bearer <token>` o `X-API-Key: <token>` usando comparación en tiempo constante (`MessageDigest.isEqual`) y rechaza solicitudes inválidas con HTTP `401 Unauthorized` en JSON.
  - Si no está configurado, permite continuar temporalmente por red interna/VPN mientras se actualiza la configuración de Mango.

### 1.2 Ciclo Transaccional Atómico y Limpieza de `ServerContext`
- **`RequestEnv.java`:** Guardas contra `PhaseInterceptorChain.getCurrentMessage() == null` y métodos `markRollback(...)`, `isRollbackMarked(...)` y `rollbackCurrentTrx()`.
- **`CloseTransactionInterceptor.java` + `WEB-INF/beans.xml`:** Registrado en `<jaxrs:outInterceptors>` y `<jaxrs:outFaultInterceptors>`; verifica `trx != null` (corrigiendo el `NullPointerException` en todas las peticiones sin transacción abierta), realiza `rollback()` ante errores/status `>= 400` o `commit()` en éxito, cierra la transacción y siempre libera `ServerContext.dispose()` en `finally`.
- **`AdempiereExceptionHandler.java` y `ExceptionHandler.java`:** Invocan `RequestEnv.rollbackCurrentTrx()`, registran vía `CLogger` y responden explícitamente con `MediaType.APPLICATION_JSON`.
- **`ConfigContextInterceptor.java`:** Parametriza `INPORCA_REST_CLIENT_ID`, `INPORCA_REST_ORG_ID`, `INPORCA_REST_LANGUAGE` e `INPORCA_REST_USER_ID` vía `MSysConfig` (conservando los valores anteriores como respaldo).

### 1.3 Thread-Safety, Idempotencia y Validaciones en `ApiInporca`
- **Archivo:** `src/net/frontuari/ws/controller/ApiInporca.java`
- Eliminado el campo mutable compartido `JSONObject salida` del bean singleton; todas las respuestas se construyen con `JSONObject` local y `MediaType.APPLICATION_JSON` explícito.
- Propagado `RequestEnv.getCurrentTrxName()` en todas las consultas y modelos (`MProduction`, `MProductionLine`, `MProduct`, `DB.getSQLValue`, `Query`) con `saveEx(trxName)` y `rollback` ante cualquier error (sin devoluciones `null` / HTTP `204` ni `e.printStackTrace()`).
- Reemplazado `AD_Client_ID = 1000000` fijo por `Env.getAD_Client_ID(ctx)`.
- Añadido control de idempotencia por `DocumentNo` (HTTP `409 Conflict` si ya existe una producción activa no anulada/reversada con el mismo número).
- Validación de cuerpo no vacío, `amount > 0`, `M_Locator_ID > 0`, nulidad de `QtyScrap`, existencia de columnas personalizadas (`C_UOM_ID`, `TrxType`, `PP_Product_BOM_ID`) y corrección de errata `"% de Desperdicio"`.

### 1.4 Cierre de Recursos y Depuración de Dependencias Legacy
- **`BundleInfo.java`:** Cierre garantizado del `InputStream` con *try-with-resources* y prioridad al manifiesto con `Bundle-SymbolicName: net.frontuari.inporca.restful`.
- **`pom.xml`, `META-INF/MANIFEST.MF`, `build.properties`, `.classpath`:** Retirados los 4 JAR obsoletos de CXF `3.1.18` y XMLBeans `3.1.0` (el bundle utiliza CXF `3.6.5` de iDempiere v12) y añadido `Bundle-RequiredExecutionEnvironment: JavaSE-17`.

---

## 2. Configuración Recomendada en `AD_SysConfig`

1. **`INPORCA_REST_API_TOKEN`** *(Client / Org)*: definir un token secreto largo cuando Mango esté listo para enviar `Authorization: Bearer <token>` (o `X-API-Key: <token>`).
2. **`INPORCA_REST_CLIENT_ID`**, **`INPORCA_REST_ORG_ID`**, **`INPORCA_REST_LANGUAGE`**, **`INPORCA_REST_USER_ID`**: configurar explícitamente si difieren de los valores por defecto (`1000000`, `1000001`, `es_CO`, `0`).
