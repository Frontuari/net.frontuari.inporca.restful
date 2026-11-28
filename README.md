# API RESTful de Manufactura Inporca – Mango (`net.frontuari.inporca.restful`)

## 1. Encabezado e Identificación del Bundle

| Atributo | Valor Verificado |
|---|---|
| **Bundle-SymbolicName** | `net.frontuari.inporca.restful` |
| **Automatic-Module-Name** | `net.frontuari.inporca.restful` |
| **Bundle-Name** | `Inporca Restful` |
| **Bundle-Version** | `12.0.0.qualifier` (Maven/Tycho: `12.0.0-SNAPSHOT`) |
| **Bundle-Vendor** | `Frontuari <http://frontuari.net>` |
| **Bundle-Category** | `idempiere-plugin` |
| **Bundle-Activator** | `net.frontuari.ws.base.CustomActivator` |
| **Bundle-ActivationPolicy** | `lazy` |
| **Tipo de Bundle OSGi** | Web Application Bundle (WAB) — Apache CXF JAX-RS + Spring Web |
| **Web-ContextPath** | `api` (endpoints publicados bajo `/api/*`) |
| **Jetty-Environment** | `ee8` (contenedor Servlet EE8 en Jetty 12 / iDempiere v12) |
| **Eclipse-BundleShape** | `dir` |
| **Java / Ejecución** | Compilador Eclipse JDT configurado en Java `17` (`release=enabled`); `Bundle-RequiredExecutionEnvironment` omitido en `MANIFEST.MF` |
| **Compatibilidad ERP** | iDempiere v12 (`org.idempiere:org.idempiere.parent:12.0.0-SNAPSHOT`) |
| **Rama / Commit auditado** | `release-12` (`73d538c`) |
| **Paquetes Exportados** | Ninguno |
| **Componentes OSGi DS** | Ninguno (`OSGI-INF/` vacío; publicación vía `WEB-INF/web.xml` y `WEB-INF/beans.xml`) |
| **Classpath Embebido (`lib/`)** | `.`, `lib/xmlbeans.jar` (`3.1.0`), `lib/cxf-rt-databinding-xmlbeans.jar` (`3.1.18`), `lib/cxf-rt-bindings-object.jar` (`3.1.18`), `lib/cxf-rt-rs-extension-providers.jar` (`3.1.18`) |
| **Paquetes `2Pack`** | Ninguno (`0` archivos) |

### Dependencias OSGi Declaradas (`META-INF/MANIFEST.MF`)

- **`Require-Bundle` (47 bundles):** `org.adempiere.base`, `org.adempiere.plugin.utils`, `jakarta.ws.rs-api` (`2.1.6`, exporta `javax.ws.rs.*`), `jakarta.xml.ws-api`, `jakarta.xml.soap-api`, `stax2-api`, `jakarta.annotation-api`, `org.eclipse.osgi`, `org.glassfish.hk2.*` (`api`, `locator`, `utils`, `osgi-resource-locator`, `external.aopalliance-repackaged`), `org.glassfish.jersey.core.jersey-common`, `org.apache.cxf.*` (`cxf-core`, `cxf-rt-frontend-jaxrs`, `cxf-rt-frontend-jaxws`, `cxf-rt-bindings-soap`, `cxf-rt-bindings-xml`, `cxf-rt-databinding-jaxb`, `cxf-rt-frontend-simple`, `cxf-rt-transports-http`, `cxf-rt-wsdl`, `cxf-rt-ws-addr`, `cxf-rt-ws-policy`, `cxf-rt-rs-service-description`), `wrapped.org.springframework.*` (`spring-aop`, `spring-beans`, `spring-context`, `spring-context-support`, `spring-core`, `spring-expression`, `spring-web`), `com.fasterxml.jackson.*` (`jackson-core`, `jackson-annotations`, `jackson-databind`, `jackson-jaxrs-json-provider`), `com.google.guava`, `org.apache.commons.*` (`discovery`, `logging`, `lang3`, `commons-codec`), `org.apache.ecs`, `org.apache.neethi`, `org.apache.ws.xmlschema.core`, `org.apache.xml.resolver`, `slf4j.api`.
- **`Import-Package`:** `javax.servlet`, `javax.servlet.http`, `javax.activation`, `javax.jws`, `javax.jws.soap`, `javax.mail`, `javax.mail.internet`, `javax.xml.bind`, `net.sf.jasperreports.engine*`, `org.apache.commons.codec.binary`, `org.apache.xerces.*` (33 paquetes), `org.apache.xml.serialize`, `org.json;version="20171018.0.0"`, `org.zkoss.json.parser`, `org.zkoss.zhtml`.
- **Dependencias implícitas de esquema BD (no declaradas en OSGi ni provistas por `2Pack`):** `ApiInporca` requiere las columnas personalizadas `M_Production.C_UOM_ID`, `M_Production.TrxType`, `M_ProductionLine.C_UOM_ID` y `M_Product.QtyScrap` (ausentes en iDempiere 12 core), además de los registros de compañía `AD_Client_ID = 1000000` y organización `AD_Org_ID = 1000001`.

### Propósito Ejecutivo

`net.frontuari.inporca.restful` es un *Web Application Bundle* (WAB) basado en Apache CXF (JAX-RS) y Spring Web que expone una API RESTful embebida en el servidor Jetty de iDempiere v12 bajo el contexto `/api`. Su función principal es recibir reportes de órdenes de producción provenientes de la plataforma externa **Mango** (`POST /api/mfg-orders/`) para registrar automáticamente documentos de Producción (`M_Production`) en estado Borrador con su línea de producto terminado y sus líneas de consumo de materias primas —calculando el desperdicio configurado en cada insumo (`M_Product.QtyScrap`)—, además de exponer un endpoint de verificación de versión del plugin (`GET /api/version`).

---

## 2. Valor Funcional sobre iDempiere ERP

En la operación manufacturera de Inporca, los reportes de lotes de producción y consumos reales de materias primas se capturan en el sistema externo de planta (**Mango**). Sin esta integración, los analistas de producción deberían digitar manualmente en iDempiere cada cabecera de producción (`M_Production`) y cada línea de consumo (`M_ProductionLine`), junto con el recálculo manual de merma/desperdicio por insumo.

El plugin extiende iDempiere ERP en los siguientes flujos operativos:

1. **Ingesta automatizada de reportes de manufactura (`POST /api/mfg-orders/`):**
   - Recibe un documento JSON con la orden de producción (`production_order`), su producto terminado y cantidad producida (`production_output`), y el arreglo de materias primas consumidas (`consumptions`).
   - Resuelve los códigos (`Value`) de producto terminado e insumos en `M_Product` y busca automáticamente la Lista de Materiales (`PP_Product_BOM`) activa que coincida con el producto y su clave (`Value`).
   - Asigna el tipo de documento por defecto de Producción de Materiales (`MDocType.DOCBASETYPE_MaterialProduction`) y crea la cabecera `M_Production` con `IsCreated = 'Y'`, `TrxType = 'P'`, `C_UOM_ID` del producto y descripción `"Produccion reportada desde Mango"`.
2. **Cálculo automático de desperdicio (*scrap*) por insumo:**
   - Crea la línea `10` para el producto terminado (`IsEndProduct = true`) con la cantidad reportada en `PlannedQty`, `QtyUsed` y `MovementQty` positivos.
   - Para cada consumo en `consumptions`, genera líneas consecutivas (`20`, `30`, `40`, ...) con `IsEndProduct = false`, leyendo el porcentaje de desperdicio `M_Product.QtyScrap` del insumo:
     - Si `QtyScrap > 0`: calcula `scrapQty = ROUND(amount × (QtyScrap / 100), 2)` (con división intermedia a 4 decimales, `RoundingMode.HALF_UP`).
     - Registra `PlannedQty = amount`, `QtyUsed = amount + scrapQty`, `MovementQty = -(amount + scrapQty)` y documenta el desglose completo en `M_ProductionLine.Description`.
3. **Verificación de despliegue del servicio (`GET /api/version`):**
   - Expone los metadatos del manifiesto OSGi (`Bundle-Name`, `Bundle-SymbolicName`, `Bundle-Version`, `Bundle-Vendor`) como respuesta JSON.

---

## 3. Arquitectura y Estructura del Plugin

### 3.1 Árbol Real de Directorios y Paquetes

```text
inporca-restfull/
├── README.md                                        # Documentación técnica (este archivo)
├── doc/
│   └── net.frontuari.inporca.restful_v1.0.0.md      # Documentación funcional y manual operativo
├── META-INF/
│   ├── MANIFEST.MF                                  # Descriptor OSGi WAB (Web-ContextPath: api, Jetty-Environment: ee8)
│   └── spring.handlers                              # Registro de namespace handlers CXF jaxws / jaxrs para Spring
├── WEB-INF/
│   ├── web.xml                                      # CustomContextLoaderListener + CXFServlet (/*)
│   └── beans.xml                                    # Configuración jaxrs:server (beans, providers, interceptors)
├── OSGI-INF/                                        # Vacío (no usa OSGi Declarative Services)
├── lib/                                             # Librerías embebidas copiadas por Maven (2.7 MB total)
│   ├── cxf-rt-bindings-object.jar                   # CXF 3.1.18
│   ├── cxf-rt-databinding-xmlbeans.jar              # CXF 3.1.18
│   ├── cxf-rt-rs-extension-providers.jar            # CXF 3.1.18
│   └── xmlbeans.jar                                 # XMLBeans 3.1.0 (2.58 MB)
├── docs/
│   └── com.ingeint.restful.postman_collection.json  # Remanente de plantilla (PartnerController, no corresponde a ApiInporca)
├── json/
│   ├── CreateCreditNote.json                        # Remanente de muestra no utilizado por el código
│   └── CreateOrder.json                             # Remanente de muestra no utilizado por el código
├── build.properties
├── pom.xml
└── src/net/frontuari/ws/                            # 15 clases .java totales
    ├── base/                                        # 10 clases de infraestructura WAB/CXF/Spring
    │   ├── AdempiereExceptionHandler.java
    │   ├── BundleInfo.java
    │   ├── CloseTransactionInterceptor.java
    │   ├── ConfigContextInterceptor.java
    │   ├── CustomActivator.java
    │   ├── CustomContextLoaderListener.java
    │   ├── CustomObjectMapper.java
    │   ├── ExceptionHandler.java
    │   ├── OpenTransactionInterceptor.java
    │   └── RequestEnv.java
    ├── controller/                                  # 2 controladores JAX-RS
    │   ├── ApiInporca.java                          # POST /api/mfg-orders/
    │   └── VersionController.java                   # GET  /api/version
    ├── exception/
    │   └── InactiveRecord.java                      # Excepción 404 (no utilizada)
    └── presenter/                                   # 2 DTOs de respuesta
        ├── ExceptionMessage.java
        └── Version.java
```

### 3.2 Componentes WAB, Spring y Apache CXF (`WEB-INF/web.xml` y `WEB-INF/beans.xml`)

Este plugin **no registra servicios OSGi Declarative Services** (`OSGI-INF/` está vacío). Su ciclo de vida se gobierna mediante `Bundle-Activator` y el contenedor Servlet EE8 de Jetty a través de `Web-ContextPath: api`:

| Tipo de Componente | Clase | Configuración / Fase | Propósito |
|---|---|---|---|
| **Bundle Activator** | `net.frontuari.ws.base.CustomActivator` | `MANIFEST.MF` (`Bundle-Activator`) | Almacena la referencia estática al `BundleContext` del bundle. |
| **Servlet Listener** | `net.frontuari.ws.base.CustomContextLoaderListener` | `WEB-INF/web.xml` (`contextConfigLocation = classpath:/WEB-INF/beans.xml`) | Inicializa el `WebApplicationContext` de Spring sustituyendo el *Thread Context ClassLoader* por el *ClassLoader* del bundle. |
| **Servlet JAX-RS** | `org.apache.cxf.transport.servlet.CXFServlet` | `WEB-INF/web.xml` (`url-pattern: /*`) | Enruta todas las peticiones bajo `/api/*` hacia el servidor `jaxrs:server address="/"`. |
| **In-Interceptor (1)** | `net.frontuari.ws.base.OpenTransactionInterceptor` | `Phase.PRE_LOGICAL` (`beans.xml`) | Crea un nombre de transacción con `Trx.createTrxName()` y lo guarda en el `Exchange` bajo clave `"trx.name"`. |
| **In-Interceptor (2)** | `net.frontuari.ws.base.ConfigContextInterceptor` | `Phase.PRE_LOGICAL` (`beans.xml`) | Construye un `Properties` con `#AD_Client_ID=1000000`, `#AD_Language=es_CO`, `#AD_Org_ID=1000001` y ejecuta `Env.setCtx(ctx)`. |
| **Out-Interceptor** | `net.frontuari.ws.base.CloseTransactionInterceptor` | `Phase.POST_LOGICAL` (`beans.xml`) | Obtiene `Trx.get(RequestEnv.getCurrentTrxName(), false)` e invoca `trx.close()`. |
| **Provider JSON** | `net.frontuari.ws.base.CustomObjectMapper` + `JacksonJaxbJsonProvider` | `jaxrs:providers` (`beans.xml`) | Serialización/deserialización Jackson con `FAIL_ON_UNKNOWN_PROPERTIES` deshabilitado. |
| **Exception Mappers** | `AdempiereExceptionHandler`, `ExceptionHandler` | `jaxrs:providers` (`beans.xml`) | Convierten `AdempiereException` y `Exception` en HTTP `500` con entidad `ExceptionMessage`. |
| **Service Bean (1)** | `net.frontuari.ws.controller.ApiInporca` | `POST /api/mfg-orders/` (`Consumes: application/json`) | Crea órdenes de producción `M_Production` + `M_ProductionLine` desde el payload JSON de Mango. |
| **Service Bean (2)** | `net.frontuari.ws.controller.VersionController` | `GET /api/version` (`Produces: application/json`) | Retorna `Version` (`id`, `name`, `version`, `vendor`) leyendo el `MANIFEST.MF` vía `BundleInfo`. |

### 3.3 Tablas y Columnas de Base de Datos Utilizadas

El plugin **no crea tablas, ventanas, procesos, callouts, eventos, formularios ni reportes Jasper** en iDempiere. Opera exclusivamente sobre las siguientes tablas:

| Tabla | Operación | Columnas Estándar iDempiere 12 | Columnas Personalizadas / No Estándar Requeridas |
|---|---|---|---|
| `M_Product` | Lectura (`DB.getSQLValue`, `MProduct`) | `M_Product_ID`, `Value`, `IsActive`, `AD_Client_ID`, `C_UOM_ID`, `M_Locator_ID` | **`QtyScrap`** (`BigDecimal`, porcentaje de desperdicio del insumo) |
| `PP_Product_BOM` | Lectura (`Query`) | `PP_Product_BOM_ID`, `M_Product_ID`, `Value`, `AD_Client_ID`, `IsActive` | — |
| `C_DocType` | Lectura (`MDocType.getDocType("MMP")`) | `C_DocType_ID`, `DocBaseType` | — |
| `M_Production` | Inserción (`MProduction.save()`) | `DocumentNo`, `AD_Org_ID`, `M_Product_ID`, `C_DocType_ID`, `DatePromised`, `MovementDate`, `M_Locator_ID`, `IsCreated`, `Description`, `ProductionQty`, `PP_Product_BOM_ID` | **`C_UOM_ID`**, **`TrxType`** (valor asignado: `"P"`) |
| `M_ProductionLine` | Inserción (`MProductionLine.save()`) | `M_Production_ID`, `AD_Org_ID`, `M_Product_ID`, `Description`, `Line`, `PlannedQty`, `QtyUsed`, `MovementQty`, `IsEndProduct`, `M_Locator_ID` | **`C_UOM_ID`** (solo en líneas de consumo) |

### 3.4 Hallazgos Técnicos de Auditoría (Solo Diagnóstico — Código Intacto)

> [!CAUTION]
> Los siguientes hallazgos provienen estrictamente de la auditoría de solo lectura del código fuente, manifiestos y configuración de Spring/CXF. **No se modificó ningún archivo fuente ni de configuración del plugin.**

#### Severidad Crítica (`[CRÍTICO]`)

1. **Ausencia total de autenticación y autorización en los endpoints REST:**
   - Ni `WEB-INF/web.xml`, ni `WEB-INF/beans.xml`, ni `ApiInporca` implementan validación de credenciales (sin HTTP Basic, sin JWT/Bearer, sin API Key, sin `WS_WebServiceType` ni filtros de origen). Cualquier cliente con alcance de red al servidor iDempiere puede invocar `POST /api/mfg-orders/` sin autenticarse e insertar registros `M_Production` en la base de datos.
2. **Falta de atomicidad transaccional en `ApiInporca` y `NullPointerException` en `CloseTransactionInterceptor`:**
   - `ApiInporca.java` nunca utiliza `RequestEnv.getCurrentTrxName()`: pasa `trxName = null` en `MProduction` (L61), `MProductionLine` (L103, L124), `DB.getSQLValue` (L63, L127) y `Query` (L73). Cada `.save()` ejecuta *autocommit* inmediato; si un insumo falla en el bucle (L129–130 o excepción posterior), **la cabecera `M_Production` y las líneas previas quedan persistidas de forma incompleta/huérfana** en la base de datos.
   - Al no haberse abierto nunca una transacción bajo el nombre generado por `OpenTransactionInterceptor`, al salir de **cualquier** petición (`POST /api/mfg-orders/` o `GET /api/version`), `CloseTransactionInterceptor.handleMessage()` (L36–37) ejecuta `Trx trx = Trx.get(RequestEnv.getCurrentTrxName(), false); trx.close();` sobre un `trx == null`, disparando un **`NullPointerException`** en la fase `POST_LOGICAL` de CXF.
   - Adicionalmente, ni `AdempiereExceptionHandler` ni `ExceptionHandler` invocan `trx.rollback()` en caso de falla, y `CloseTransactionInterceptor` no está registrado en `<jaxrs:outFaultInterceptors>`; si en el futuro se pasara el `trxName` real, `trx.close()` haría *commit* implícito tras una excepción.
3. **Campo mutable compartido en bean Singleton (`ApiInporca`) — condición de carrera y estado `success` corrupto:**
   - `ApiInporca` se instancia como **singleton** en Spring (`WEB-INF/beans.xml` L13) y declara un campo de instancia compartido `JSONObject salida = new JSONObject("{\"success\":false,\"message\":null}");` (L32).
   - Bajo peticiones concurrentes, múltiples hilos mutan simultáneamente `salida`, cruzando mensajes y resultados entre clientes.
   - En `msj(String msj, boolean tipo)` (L166–175), cuando `tipo == true` fija `salida.put("success", true)`, pero en el bloque `else` (`tipo == false`) **no restablece `salida.put("success", false)`**: después de la primera petición exitosa, todos los errores subsiguientes responden HTTP `500` con cuerpo `{"success": true, "message": "..."}`.
4. **Excepciones silenciadas devolviendo `null` (HTTP `204 No Content`) y `NullPointerException` en `QtyScrap`:**
   - En `ApiInporca.app()` (L41–52), los bloques `catch (SQLException)`, `catch (JSONException)` y `catch (ParseException)` solo invocan `e.printStackTrace()` y retornan `null` (que JAX-RS traduce a HTTP `204 No Content`, ocultando el error al cliente). En `catch (Exception)` (L47–50), la llamada `msj(e.getLocalizedMessage(), false);` **descarta el `Response` devuelto** y también retorna `null`.
   - En `ApiInporca.registerProduction()` (L136–138), `BigDecimal scrap = (BigDecimal) pLine.get_Value("QtyScrap");` seguido de `if (scrap.compareTo(BigDecimal.ZERO) > 0)` carece de verificación de nulidad: si un insumo tiene `QtyScrap = NULL` (o la columna no existe), lanza `NullPointerException`, deja la producción a medio guardar y devuelve `null` (HTTP `204`).
5. **Hardcodeo de compañía/organización, fuga de `ServerContext` y ausencia de idempotencia:**
   - `ConfigContextInterceptor.java` (L38–40) fija `#AD_Client_ID = "1000000"`, `#AD_Language = "es_CO"` y `#AD_Org_ID = "1000001"` sin definir `#AD_User_ID` ni `#AD_Role_ID` y sin limpiar el `ServerContext` al finalizar la petición (fuga de contexto en hilos del pool de Jetty). `ApiInporca.java` (L63, L127) también hardcodea `AND AD_Client_ID = 1000000`.
   - No existe control de duplicidad por `DocumentNo` (`production_order.code`): reintentos desde Mango crean múltiples registros `M_Production` duplicados.
   - No se valida que `M_Locator_ID > 0` ni se comprueba el retorno booleano de `proL.save()` (L117) o `proE.save()` (L156); los documentos se dejan únicamente en estado Borrador (`DR`) sin completarse (`DocAction`).

#### Severidad Alta (`[ALTO]`)

6. **Desajuste de versiones de Apache CXF (`3.1.18` embebido vs `3.6.5` en plataforma iDempiere 12) y dependencias sobredimensionadas:**
   - `pom.xml` copia en `lib/` tres artefactos de Apache CXF `3.1.18` (`cxf-rt-databinding-xmlbeans`, `cxf-rt-bindings-object`, `cxf-rt-rs-extension-providers`) más `xmlbeans 3.1.0` (`2.58 MB`), mientras iDempiere 12 suministra Apache CXF `3.6.5` vía `Require-Bundle`. Ninguno de esos 4 JARs es invocado por el código fuente actual.
   - `MANIFEST.MF` omite `Bundle-RequiredExecutionEnvironment: JavaSE-17`, exige `org.json;version="20171018.0.0"`, e importa decenas de paquetes no utilizados (JasperReports, JavaMail, Xerces, ZK, Jersey/HK2, SOAP/WSDL).
   - `ApiInporca.msj()` (L170, L173) construye `Response.status(...).entity(salida.toString()).build()` sin especificar `MediaType.APPLICATION_JSON` (el método `app` tampoco lleva `@Produces(MediaType.APPLICATION_JSON)`), por lo que la respuesta puede emitirse como `text/plain` o `application/octet-stream`.

#### Severidad Media (`[MEDIO]`)

7. **Artefactos residuales de plantilla, lectura imprecisa de manifiesto y detalles de modelo:**
   - `docs/com.ingeint.restful.postman_collection.json` (colección de `PartnerController`), `json/CreateOrder.json`, `json/CreateCreditNote.json` y `net.frontuari.ws.exception.InactiveRecord` son remanentes sin relación con los endpoints reales de este bundle.
   - `BundleInfo.java` (L48–56) itera sobre `getClassLoader().getResources("META-INF/MANIFEST.MF")` tomando el primero con `Bundle-Category: idempiere-plugin` sin filtrar por `Bundle-SymbolicName` y sin cerrar el `InputStream` de `openStream()`.
   - En `ApiInporca.java` L113, la línea del producto terminado (`IsEndProduct = true`) asigna `proL.setQtyUsed(monto)` (cuando normalmente `QtyUsed` aplica a componentes consumidos), y L145 contiene la errata `"% de Despercicio"`.

---

## 4. Variables del Sistema (`MSysConfig`)

Este plugin **no define ni requiere ninguna variable del sistema (`MSysConfig`)** en su código fuente ni en paquetes `2Pack`.

> [!NOTE]
> Los parámetros de contexto de ejecución (`#AD_Client_ID = 1000000`, `#AD_Org_ID = 1000001`, `#AD_Language = es_CO`) se encuentran codificados de forma fija en `ConfigContextInterceptor` y `ApiInporca`.

---

## 5. Compilación y Empaquetado (Build)

### 5.1 Requisitos Previos

- **JDK 17** (`JAVA_HOME` apuntando a Java 17).
- **Apache Maven 3.8+** con acceso a Maven Central durante la fase `validate` para descargar `xmlbeans:3.1.0` y los tres artefactos de `org.apache.cxf:3.1.18` hacia `lib/`.
- **Núcleo de iDempiere v12** disponible en la ruta relativa declarada en `pom.xml`:
  ```text
  ../../../idempiere-release12/org.idempiere.parent/pom.xml
  ```
  *(Desde `/opt/Development/frontuari-plugins/iD12/inporca-restfull`, resuelve a `/opt/Development/idempiere-release12/org.idempiere.parent/pom.xml`).*

### 5.2 Compilación con Maven / Tycho

Al tratarse de un repositorio plano (*flat*), el comando se ejecuta directamente en la raíz del repositorio:

```bash
cd /opt/Development/frontuari-plugins/iD12/inporca-restfull
mvn clean verify
```

Durante la fase `validate`, `maven-clean-plugin` limpia `lib/*.jar` y `maven-dependency-plugin` copia las 4 dependencias embebidas sin sufijo de versión (`stripVersion=true`).

### 5.3 Compilación en Eclipse PDE

1. Importar el proyecto raíz `inporca-restfull` mediante *File → Import → Existing Projects into Workspace*.
2. Verificar que el *Target Platform* activo corresponda a iDempiere v12 y que los 4 JAR existan en `lib/` (ejecutando `mvn validate` si faltan).
3. Exportar el bundle desde *File → Export → Plug-in Development → Deployable plug-ins and fragments* (teniendo presente que `MANIFEST.MF` declara `Eclipse-BundleShape: dir`).

### 5.4 Artefacto Generado y Paquetes `2Pack`

- **JAR OSGi compilado:**
  ```text
  target/net.frontuari.inporca.restful-12.0.0-SNAPSHOT.jar
  ```
  *(Tycho genera además la versión con marca de tiempo, p. ej. `target/net.frontuari.inporca.restful-12.0.0.<timestamp>.jar`.)*
- **Paquetes `2Pack`:** Ninguno (`0`). Este plugin no incluye archivos `2Pack*.zip` ni usa `Incremental2PackActivator`.

---

## 6. Guía de Instalación y Despliegue en iDempiere v12

### Prerrequisitos de Despliegue

1. Instancia de **iDempiere v12** en ejecución sobre Java 17 con soporte **Jetty EE8**, **Apache CXF** y **Spring Web** activos (incluidos en los *plugins* estándar del servidor iDempiere 12 para servicios web).
2. Confirmar que existan en base de datos las columnas personalizadas requeridas por `ApiInporca`: `M_Production.C_UOM_ID`, `M_Production.TrxType`, `M_ProductionLine.C_UOM_ID` y `M_Product.QtyScrap`, así como la compañía `AD_Client_ID = 1000000` y la organización `AD_Org_ID = 1000001`.
3. **Aislamiento de red obligatorio:** Dado que los endpoints bajo `/api/*` no poseen autenticación implementada, restringir el acceso a `/api/mfg-orders/` mediante firewall, VPN o *reverse proxy* (Nginx/HAProxy con autenticación o lista blanca de IPs del servidor Mango).

### Método A: Consola Web de Apache Felix

1. Acceder a la consola OSGi Web:
   ```text
   https://<servidor-idempiere>/osgi/system/console/bundles
   ```
   Iniciar sesión con credenciales de administrador OSGi (`System`).
2. Seleccionar **Install/Update...**, elegir `target/net.frontuari.inporca.restful-12.0.0-SNAPSHOT.jar`, marcar **Start Bundle** (y *Refresh Packages* si es una actualización) y confirmar.
3. Buscar `net.frontuari.inporca.restful` y verificar que pase a estado **`Active`** (Jetty detectará automáticamente los encabezados `Web-ContextPath: api` y `Jetty-Environment: ee8` para desplegar el contexto web).

### Método B: Consola OSGi por Telnet (`12612`)

1. Conectarse localmente a la consola OSGi:
   ```bash
   telnet localhost 12612
   ```
2. Instalar e iniciar el bundle:
   ```osgi
   install file:///ruta/absoluta/net.frontuari.inporca.restful-12.0.0-SNAPSHOT.jar
   ```
   *(Tomar nota del `<ID>` numérico asignado.)*
   ```osgi
   start <ID>
   ```
   Para actualizar una versión ya instalada:
   ```osgi
   update <ID> file:///ruta/absoluta/net.frontuari.inporca.restful-12.0.0-SNAPSHOT.jar
   refresh <ID>
   ```
3. Verificar estado y diagnóstico de dependencias:
   ```osgi
   ss net.frontuari.inporca.restful
   diag <ID>
   scr:list net.frontuari.inporca.restful
   ```

### Verificación Post-Despliegue

1. **Resolución OSGi:** `ss net.frontuari.inporca.restful` debe reportar `ACTIVE` y `diag <ID>` no debe mostrar paquetes/bundles sin resolver (en particular `org.json;version="20171018.0.0"`, `org.apache.cxf.*` y `wrapped.org.springframework.*`). `scr:list` no devolverá componentes Declarative Services porque este bundle es un WAB Spring/CXF.
2. **Despliegue del contexto web `/api` en Jetty:** Revisar los logs del servidor iDempiere confirmando que `CustomContextLoaderListener` inicializó `classpath:/WEB-INF/beans.xml` y que `CXFServlet` publicó los endpoints bajo `/api`.
3. **Prueba de humo sobre `/api/version`:**
   ```bash
   curl -i http://<servidor-idempiere>:<puerto>/api/version
   ```
   Debe responder HTTP `200` con los metadatos JSON del bundle *(si aparece un `NullPointerException` en log del servidor asociado a `CloseTransactionInterceptor`, corresponde al hallazgo #2 documentado en la sección 3.4)*.
4. **Prueba controlada sobre `/api/mfg-orders/`:** Enviar un JSON de prueba en ambiente de desarrollo/QA (ver formato exacto en `doc/net.frontuari.inporca.restful_v1.0.0.md`) y confirmar la creación del documento `M_Production` en estado Borrador (`DR`) con sus líneas en la ventana *Producción* de iDempiere.
