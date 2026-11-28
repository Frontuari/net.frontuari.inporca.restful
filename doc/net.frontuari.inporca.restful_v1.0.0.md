# Documentación Funcional — API RESTful Inporca / Mango (`net.frontuari.inporca.restful`)

## 1. Control de Versiones del Documento

| Versión | Fecha | Autor | Descripción |
|---|---|---|---|
| `v1.0.0` | `2026-11-28` | Frontuari, C.A. | Emisión inicial de la documentación funcional y manual operativo basada en auditoría directa del código fuente y configuración CXF/Spring del bundle `net.frontuari.inporca.restful` (`12.0.0.qualifier`, rama `release-12`, commit `73d538c`). |

---

## 2. Alcance Funcional y Casos de Uso

El plugin **`net.frontuari.inporca.restful`** implementa una API RESTful alojada directamente en el servidor de aplicaciones de **iDempiere ERP v12** bajo el contexto web `/api`, diseñada específicamente para integrar la plataforma externa de control de planta **Mango** con el módulo de Producción de Inporca.

### Alcance Funcional Verificado

1. **Recepción de Órdenes de Producción desde Mango (`POST /api/mfg-orders/`):**
   - Recibe reportes de producción en formato JSON con el código de orden, el producto terminado obtenido (código y cantidad) y el detalle de materias primas consumidas (código y cantidad por insumo).
   - Crea automáticamente en iDempiere un registro en la ventana **Producción** (`M_Production`) en estado **Borrador (`DR`)** con `IsCreated = 'Y'`, su línea de producto terminado (`Line = 10`) y las líneas de consumo de materias primas (`Line = 20, 30, ...`).
   - Aplica automáticamente el porcentaje de desperdicio (`QtyScrap`) parametrizado en la ficha de cada materia prima para determinar la cantidad total consumida (`QtyUsed`) y el movimiento de inventario negativo (`MovementQty`).
2. **Consulta de Versión del Servicio (`GET /api/version`):**
   - Expone en formato JSON los metadatos de identificación del plugin (`id`, `name`, `version`, `vendor`) para verificación de disponibilidad y monitoreo del despliegue.

### Fuera de Alcance

- El plugin **no completa automáticamente** (`DocAction = CO`) el documento de Producción en iDempiere; el documento permanece en estado **Borrador** para revisión y completado por el usuario responsable.
- El plugin **no expone endpoints** de socios de negocio, órdenes de venta ni notas de crédito (los archivos existentes en `docs/` y `json/` son plantillas heredadas sin implementación activa).
- El plugin **no incorpora** procesos de menú, ventanas nuevas, formularios ZK, callouts, eventos OSGi ni reportes JasperReports.

### Casos de Uso Principales

| Código | Caso de Uso | Actor / Sistema | Endpoint / Ventana |
|---|---|---|---|
| **CU-01** | Reporte automático de lote producido y consumos reales desde planta | Sistema externo **Mango** | `POST /api/mfg-orders/` |
| **CU-02** | Revisión, validación y completado de la producción recibida en ERP | Analista / Supervisor de Producción | Ventana *Producción* (`M_Production`) en iDempiere |
| **CU-03** | Verificación de salud y versión del servicio REST desplegado | Operaciones TI / Monitoreo | `GET /api/version` |

---

## 3. Prerrequisitos y Parametrización Inicial en iDempiere

### 3.1 Diccionario de Aplicación y Base de Datos

El plugin **no contiene paquetes `2Pack`**. Antes de habilitar la integración con Mango, el equipo de consultoría/TI debe asegurar que existan en el entorno de iDempiere:

1. **Compañía y Organización fijas:**
   - El servicio opera con valores fijos en código para la compañía **`AD_Client_ID = 1000000`**, la organización **`AD_Org_ID = 1000001`** y el idioma **`es_CO`**. No admite múltiples compañías ni selección dinámica de organización por petición.
2. **Columnas personalizadas requeridas en BD y Diccionario de Aplicación:**
   - En `M_Production`: `C_UOM_ID` (Unidad de Medida) y `TrxType` (Tipo de Transacción; el plugin asigna el valor `"P"`).
   - En `M_ProductionLine`: `C_UOM_ID` (Unidad de Medida).
   - En `M_Product`: **`QtyScrap`** (numérico/`BigDecimal`, porcentaje de desperdicio aplicable al insumo).
3. **Tipo de Documento por defecto:**
   - Debe existir un Tipo de Documento (`C_DocType`) activo para la compañía `1000000` con `DocBaseType = 'MMP'` (*Producción de Materiales*). El plugin lo resuelve mediante `MDocType.getDocType("MMP")`.

### 3.2 Parametrización de Datos Maestros (`M_Product` y `PP_Product_BOM`)

Para que cada orden recibida desde Mango se registre sin errores:

1. **Productos terminados y materias primas (`M_Product`):**
   - Todos los productos reportados (tanto `production_output.product.code` como cada `consumptions[].product.code`) deben existir en `M_Product` con **`IsActive = 'Y'`** y **`AD_Client_ID = 1000000`**, coincidiendo exactamente con la columna **`Value`** (*Clave de Búsqueda*).
   - **Ubicación por defecto (`M_Locator_ID`):** Tanto el producto terminado como cada materia prima deben tener configurada una **Ubicación (`M_Locator_ID`)** válida en su ficha de Producto; el plugin la asigna directamente a la cabecera y a cada línea de producción.
   - **Unidad de Medida (`C_UOM_ID`):** Obligatoria en todos los productos.
   - **Porcentaje de Desperdicio (`M_Product.QtyScrap`):**
     > [!IMPORTANT]
     > **Requisito crítico de datos:** En **todas las materias primas consumidas**, la columna `M_Product.QtyScrap` **debe tener un valor numérico (al menos `0`) y nunca estar vacía (`NULL`)**. El código actual ejecuta `scrap.compareTo(BigDecimal.ZERO)` sin validación contra nulo; un valor `NULL` provoca un error interno silencioso (`NullPointerException`) que deja la orden a medio guardar en iDempiere.
2. **Lista de Materiales (`PP_Product_BOM`):**
   - Si se desea vincular automáticamente `M_Production.PP_Product_BOM_ID`, el producto terminado debe tener una Lista de Materiales activa en `PP_Product_BOM` cuya columna `M_Product_ID` y cuya clave `Value` coincidan exactamente con `M_Product.M_Product_ID` y `M_Product.Value`. Si no existe coincidencia, el plugin asigna `0`.

### 3.3 Variables del Sistema (`MSysConfig`)

Este plugin **no define ni requiere ninguna variable `MSysConfig`**.

### 3.4 Permisos, Roles y Seguridad de Red

- **Roles dentro de iDempiere:**
  - Los analistas que revisarán y completarán las producciones creadas por el API requieren acceso de lectura/escritura y acción documental (*Completar*) sobre la ventana estándar **Producción** (`M_Production`) en la organización `1000001`.
- **Seguridad perimetral del API REST:**
  > [!WARNING]
  > Los endpoints `POST /api/mfg-orders/` y `GET /api/version` **no requieren autenticación a nivel de aplicación**. Es responsabilidad del administrador de infraestructura restringir el acceso a `/api/*` mediante firewall, VPN o *reverse proxy* de modo que únicamente el servidor autorizado de **Mango** pueda invocar el servicio.

---

## 4. Manual Operativo Paso a Paso

### 4.1 Envío de Reporte de Producción desde Mango (`POST /api/mfg-orders/`)

#### Contrato de Petición HTTP

- **Método y URL:** `POST http(s)://<servidor-idempiere>:<puerto>/api/mfg-orders/`
- **Encabezado requerido:** `Content-Type: application/json`
- **Estructura JSON exacta esperada por `ApiInporca`:**

```json
{
  "production_order": {
    "code": "OP-2026-0001",
    "production_output": {
      "amount": 1000.00,
      "product": {
        "code": "PT-001",
        "name": "Producto Terminado Ejemplo"
      }
    },
    "consumptions": [
      {
        "amount": 500.00,
        "product": {
          "code": "MP-001",
          "name": "Materia Prima A"
        }
      },
      {
        "amount": 250.50,
        "product": {
          "code": "MP-002",
          "name": "Materia Prima B"
        }
      }
    ]
  }
}
```

#### Campos Mapeados en iDempiere

| Campo JSON | Destino en iDempiere | Regla de Negocio Aplicada |
|---|---|---|
| `production_order.code` | `M_Production.DocumentNo` | Se asigna textualmente sin validación de duplicados previos. |
| `production_output.product.code` | `M_Production.M_Product_ID` y línea `10` | Búsqueda exacta en `M_Product.Value` (`IsActive='Y'`, `AD_Client_ID=1000000`). También determina `C_UOM_ID`, `M_Locator_ID` y búsqueda en `PP_Product_BOM`. |
| `production_output.amount` | `M_Production.ProductionQty` y línea `10` (`PlannedQty`, `QtyUsed`, `MovementQty`) | Se asigna positivo en la línea `10` (`IsEndProduct = 'Y'`). |
| *(Fijo por sistema)* | `M_Production.DatePromised`, `MovementDate` | Fecha/hora actual del servidor (`System.currentTimeMillis()`). |
| *(Fijo por sistema)* | `M_Production.Description` | `"Produccion reportada desde Mango"` |
| *(Fijo por sistema)* | `M_Production.IsCreated`, `TrxType` | `IsCreated = 'Y'`, `TrxType = 'P'`. |
| `consumptions[i].product.code` | `M_ProductionLine.M_Product_ID` (líneas `20`, `30`, ...) | Búsqueda exacta en `M_Product.Value` (`IsActive='Y'`, `AD_Client_ID=1000000`). Determina `M_Locator_ID`, `C_UOM_ID` y `QtyScrap`. |
| `consumptions[i].amount` | `M_ProductionLine.PlannedQty` | Base para calcular `scrapQty`, `QtyUsed` y `MovementQty`. |

#### Regla de Cálculo de Desperdicio (*Scrap*) en Consumos

Para cada ítem en `consumptions`:

1. El servicio lee el porcentaje `scrap = M_Product.QtyScrap` de la materia prima.
2. Si `scrap > 0`:
   $$\text{scrapQty} = \text{round}_2\!\left(\text{amount} \times \text{round}_4\!\left(\frac{\text{scrap}}{100}\right)\right)$$
   *(Redondeo `HALF_UP`: 4 decimales en la división `scrap / 100` y 2 decimales en `scrapQty`.)*
   Si `scrap <= 0`: `scrapQty = 0`.
3. Se asignan en la línea de consumo (`IsEndProduct = 'N'`):
   - `PlannedQty = amount`
   - `QtyUsed = amount + scrapQty`
   - `MovementQty = -(amount + scrapQty)`
   - `Description = "Cantidad Reportada por Mango: <amount>, % de Despercicio del Producto: <scrap>, Cantidad Desperdicio: <scrapQty>, Total Consumido: <amount + scrapQty>"`

**Ejemplo numérico:** Si Mango reporta `amount = 500.00` de `MP-001` y en iDempiere `MP-001` tiene `QtyScrap = 2.5` (2,5%):
- `2.5 / 100 = 0.0250`
- `scrapQty = 500.00 × 0.0250 = 12.50`
- `PlannedQty = 500.00`, `QtyUsed = 512.50`, `MovementQty = -512.50`.

#### Respuestas, Validaciones y Mensajes Exactos del Código

| Escenario | HTTP | Cuerpo / Comportamiento Real | Acción Operativa |
|---|---:|---|---|
| Registro exitoso de cabecera y todas las líneas | `200` | `{"success":true,"message":"Guardado exitosamente"}` | Proceder a la revisión y completado en iDempiere (sección 4.2). |
| Código de producto terminado inexistente o inactivo | `500` | `{"success":false*,"message":"El producto a producir de codigo: <code> - <name> no existe"}` | Crear o activar el producto en `M_Product` (compañía `1000000`) y reenviar desde Mango. |
| Código de insumo inexistente o inactivo | `500` | `{"success":false*,"message":"El producto a consumir de codigo: <code> - <name> no existe"}` | **Atención:** Eliminar o corregir la cabecera `M_Production` parcial que quedó guardada en Borrador antes de reenviar desde Mango. |
| Error al guardar cabecera `M_Production` | `500` | `{"success":false*,"message":"Error al importar el documento"}` | Revisar log del servidor iDempiere (ubicación faltante, tipo de documento, restricciones de BD). |
| JSON mal formado, clave faltante o `QtyScrap = NULL` | `204` *(cuerpo vacío)* | Las excepciones `JSONException`, `SQLException`, `ParseException` y `Exception` (incluido NPE en `QtyScrap`) son capturadas retornando `null` | **Atención:** Un HTTP `204` indica error silencioso del servidor; revisar el *stack trace* en el log de consola de iDempiere y verificar si quedó un documento `M_Production` incompleto. |

*\*Nota operativa verificada en código: debido a que el campo `salida` es compartido en el controlador singleton y no reinicia `success = false` en errores, después de la primera petición exitosa las respuestas HTTP `500` pueden mostrar `"success": true` en el JSON. El sistema consumidor (Mango) debe evaluar el **código de estado HTTP (`200` vs `500`/`204`)** y no confiar únicamente en el atributo `success`.*

---

### 4.2 Revisión y Completado de la Producción en iDempiere

1. Iniciar sesión en iDempiere en la Compañía `1000000` / Organización `1000001`.
2. Abrir la ventana **Producción** (`M_Production`).
3. Filtrar los registros en estado **Borrador (`DR`)** con descripción `"Produccion reportada desde Mango"` o buscar por `DocumentNo` igual al `code` de la orden en Mango.
4. En la pestaña principal (**Producción**):
   - Verificar `DocumentNo`, Producto Terminado, Cantidad de Producción (`ProductionQty`), Ubicación (`M_Locator_ID`), Lista de Materiales (`PP_Product_BOM_ID`) y Fecha de Movimiento (`MovementDate`).
   - Confirmar que no exista otra orden duplicada con el mismo `DocumentNo`.
5. En la pestaña hija (**Línea de Producción**):
   - Confirmar la línea `10` de producto terminado (`Es Producto Final = Sí`) y todas las líneas de consumo (`20`, `30`, ...) verificando en el campo *Descripción* el cálculo aplicado de desperdicio (`QtyScrap`).
   - Verificar que todas las líneas tengan ubicación válida y disponibilidad de inventario en almacén.
6. Ejecutar la acción documental **Completar (`CO`)** desde el botón *Acción de Documento* en la cabecera de Producción.

---

### 4.3 Verificación de Versión del Servicio (`GET /api/version`)

1. Desde un navegador, `curl` o herramienta de monitoreo, consultar:
   ```text
   GET http(s)://<servidor-idempiere>:<puerto>/api/version
   ```
2. Respuesta esperada (`HTTP 200`, `Content-Type: application/json`):
   ```json
   {
     "id": "net.frontuari.inporca.restful",
     "name": "Inporca Restful",
     "version": "12.0.0.qualifier",
     "vendor": "Frontuari <http://frontuari.net>"
   }
   ```

---

### 4.4 Efectos Contables y de Inventario

- **Al recibir el JSON por API (`POST /api/mfg-orders/`):**
  - **Inventario:** **Sin impacto inmediato.** El documento `M_Production` se guarda en estado **Borrador (`DR`)**, por lo que no altera `M_StorageOnHand` ni crea registros en `M_Transaction`.
  - **Contabilidad:** **Sin impacto inmediato.** No genera asientos en `Fact_Acct`.
- **Al completar manualmente el documento en iDempiere (`DocAction = CO`):**
  - **Inventario:** Se aplica la lógica estándar de iDempiere `MProduction.completeIt()`: ingresa al almacén la cantidad positiva de la línea `10` (`IsEndProduct = 'Y'`) y rebaja de inventario las cantidades negativas (`MovementQty = -(amount + scrapQty)`) de cada insumo en las líneas `20+`.
  - **Contabilidad:** Al contabilizar la producción completada (`Doc_Production`), iDempiere registra la capitalización del costo de materias primas consumidas (incluyendo el desperdicio absorbido en `MovementQty`) contra el inventario de producto terminado según el esquema contable vigente.

---

## 5. Glosario de Endpoints, Componentes, Procesos, Callouts, Eventos, Formularios, Ventanas, *Info Windows*, *Workflows* y Reportes

### 5.1 Endpoints RESTful Publicados (`/api/*`)

| Verbo y Ruta | Controlador | Media Type | Función |
|---|---|---|---|
| `POST /api/mfg-orders/` | `net.frontuari.ws.controller.ApiInporca` | Consume `application/json` | Registra una cabecera `M_Production` en borrador y sus líneas `M_ProductionLine` (producto terminado + consumos con cálculo de `QtyScrap`) desde Mango. |
| `GET /api/version` | `net.frontuari.ws.controller.VersionController` | Produce `application/json` | Devuelve los metadatos OSGi (`id`, `name`, `version`, `vendor`) del bundle. |

### 5.2 Clases de Infraestructura WAB / CXF / Spring (`net.frontuari.ws.*`)

| Clase | Rol | Descripción |
|---|---|---|
| `CustomActivator` | `BundleActivator` | Guarda el `BundleContext` al iniciar el bundle. |
| `CustomContextLoaderListener` | `ContextLoaderListener` | Arranca Spring cargando `classpath:/WEB-INF/beans.xml` con el *ClassLoader* del bundle. |
| `OpenTransactionInterceptor` | Interceptor CXF (`PRE_LOGICAL`) | Genera un `trxName` por petición y lo guarda en `Exchange`. |
| `ConfigContextInterceptor` | Interceptor CXF (`PRE_LOGICAL`) | Inicializa `Env` con `#AD_Client_ID=1000000`, `#AD_Org_ID=1000001`, `#AD_Language=es_CO`. |
| `CloseTransactionInterceptor` | Interceptor CXF (`POST_LOGICAL`) | Intenta cerrar la transacción asociada al `Exchange`. |
| `RequestEnv` | Utilidad de contexto | Expone `getCurrentTrxName()` y `getCtx()` (no invocada por `ApiInporca`). |
| `CustomObjectMapper` | `ContextResolver<ObjectMapper>` | Configura Jackson deshabilitando `FAIL_ON_UNKNOWN_PROPERTIES`. |
| `AdempiereExceptionHandler` / `ExceptionHandler` | `ExceptionMapper` | Traducen excepciones no capturadas a HTTP `500` con `ExceptionMessage`. |
| `BundleInfo` | Utilidad de manifiesto | Lee atributos del `MANIFEST.MF` para `VersionController`. |
| `Version` / `ExceptionMessage` | Presentadores (DTOs) | Estructuras JSON para `/api/version` y mensajes de error de los mappers. |
| `InactiveRecord` | `WebApplicationException` (404) | Clase residual de plantilla no utilizada por ningún controlador. |

### 5.3 Otros Componentes de iDempiere

| Categoría | Estado en `net.frontuari.inporca.restful` |
|---|---|
| **Procesos (`SvrProcess` / `@Process`)** | **Ninguno.** |
| **Callouts (`IColumnCallout`)** | **Ninguno.** |
| **Eventos OSGi (`AbstractEventHandler` / `@ModelEventTopic`)** | **Ninguno.** |
| **Formularios ZK (`AD_Form`)** | **Ninguno.** |
| **Ventanas y Pestañas nuevas (`AD_Window` / `AD_Tab`)** | **Ninguna.** Opera sobre la ventana estándar *Producción* (`M_Production` / `M_ProductionLine`). |
| ***Info Windows* (`AD_InfoWindow`)** | **Ninguna.** |
| ***Workflows* (`AD_Workflow`)** | **Ninguno.** |
| **Reportes JasperReports (`.jrxml` / `.jasper`)** | **Ninguno.** |
