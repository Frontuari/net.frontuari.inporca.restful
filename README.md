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
| **Java / Ejecución** | Java `17` (`Bundle-RequiredExecutionEnvironment: JavaSE-17`) |
| **Compatibilidad ERP** | iDempiere v12 (`org.idempiere:org.idempiere.parent:12.0.0-SNAPSHOT`) |
| **Rama / Commit auditado** | `release-12` (remediación `v1.0.1`) |
| **Paquetes Exportados** | Ninguno |
| **Componentes OSGi DS** | Ninguno (`OSGI-INF/` vacío; publicación vía `WEB-INF/web.xml` y `WEB-INF/beans.xml`) |
| **Classpath Embebido** | `.` *(retirados en `v1.0.1` los 4 JAR obsoletos CXF `3.1.18` / XMLBeans `3.1.0` de `lib/`)* |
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
│   ├── net.frontuari.inporca.restful_v1.0.0.md      # Documentación funcional y manual operativo
│   └── net.frontuari.inporca.restful_v1.0.1.md      # Notas de versión y remediación técnica v1.0.1
├── META-INF/
│   ├── MANIFEST.MF                                  # Descriptor OSGi WAB (Web-ContextPath: api, Jetty-Environment: ee8)
│   └── spring.handlers                              # Registro de namespace handlers CXF jaxws / jaxrs para Spring
├── WEB-INF/
│   ├── web.xml                                      # CustomContextLoaderListener + CXFServlet (/*)
│   └── beans.xml                                    # Configuración jaxrs:server (beans, providers, interceptors, outFaultInterceptors)
├── OSGI-INF/                                        # Vacío (no usa OSGi Declarative Services)
├── docs/
│   └── com.ingeint.restful.postman_collection.json  # Remanente de plantilla (PartnerController, no corresponde a ApiInporca)
├── json/
│   ├── CreateCreditNote.json                        # Remanente de muestra no utilizado por el código
│   └── CreateOrder.json                             # Remanente de muestra no utilizado por el código
├── build.properties
├── pom.xml
└── src/net/frontuari/ws/                            # 16 clases .java totales
    ├── base/                                        # 11 clases de infraestructura WAB/CXF/Spring
    │   ├── AdempiereExceptionHandler.java
    │   ├── BearerTokenAuthInterceptor.java          # Autenticación Bearer / X-API-Key opcional vía MSysConfig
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

### 3.4 Hallazgos Técnicos de Auditoría y Estado de Remediación (`v1.0.1`)

#### Severidad Crítica (`[CRÍTICO]`)

1. **[RESUELTO v1.0.1] Autenticación Bearer Token / API Key opcional en los endpoints REST:**
   - Implementado `BearerTokenAuthInterceptor` (registrado en `WEB-INF/beans.xml` en fase `PRE_INVOKE`): deja `GET /api/version` como *health-check* público y valida `Authorization: Bearer <token>` o `X-API-Key` en tiempo constante (`MessageDigest.isEqual`) cuando `INPORCA_REST_API_TOKEN` está definido en `AD_SysConfig` (respondiendo HTTP `401 Unauthorized` JSON si falta o no coincide). Si `INPORCA_REST_API_TOKEN` no está definido, permite continuar temporalmente por red interna/VPN mientras se actualiza la configuración en Mango.
2. **[RESUELTO v1.0.1] Atomicidad transaccional en `ApiInporca`, cierre seguro y `rollback` en `CloseTransactionInterceptor`:**
   - `ApiInporca` propaga `RequestEnv.getCurrentTrxName()` en todas las operaciones (`MProduction`, `MProductionLine`, `MProduct`, `DB.getSQLValue`, `Query`) y usa `saveEx(trxName)`.
   - `CloseTransactionInterceptor` (registrado en `<jaxrs:outInterceptors>` y `<jaxrs:outFaultInterceptors>`) valida `trx != null`, ejecuta `rollback()` ante fallas/errores HTTP `>= 400` o `commit()` en éxito, cierra la transacción y siempre invoca `ServerContext.dispose()` en `finally`.
   - `AdempiereExceptionHandler` y `ExceptionHandler` ejecutan `RequestEnv.rollbackCurrentTrx()` y responden con `MediaType.APPLICATION_JSON`.
3. **[RESUELTO v1.0.1] Eliminación de campo mutable compartido en bean Singleton (`ApiInporca`):**
   - Retirado el campo de instancia `JSONObject salida`; cada respuesta construye un `JSONObject` local e inmutable por petición (`buildJsonResponse`) con `MediaType.APPLICATION_JSON`.
4. **[RESUELTO v1.0.1] Eliminación de retornos `null` (HTTP 204) y `NullPointerException` en `QtyScrap`:**
   - Las excepciones `JSONException` devuelven HTTP `400 Bad Request` JSON y cualquier otra excepción devuelve HTTP `500` JSON (siempre con `rollback` y sin `e.printStackTrace()`).
   - `QtyScrap` se verifica con `get_ColumnIndex("QtyScrap") >= 0 && get_Value("QtyScrap") instanceof BigDecimal` (defecto `BigDecimal.ZERO`).
5. **[RESUELTO v1.0.1] Parametrización de contexto, limpieza de `ServerContext` e idempotencia:**
   - `ConfigContextInterceptor` lee `INPORCA_REST_CLIENT_ID`, `INPORCA_REST_ORG_ID`, `INPORCA_REST_LANGUAGE` e `INPORCA_REST_USER_ID` vía `MSysConfig` (conservando los valores previos como respaldo), y `ApiInporca` usa `Env.getAD_Client_ID(ctx)` en lugar de `1000000` fijo.
   - `ApiInporca` valida duplicidad por `DocumentNo` (retornando HTTP `409 Conflict`), valida `M_Locator_ID > 0`, `amount > 0`, usa `saveEx(trxName)` y `CloseTransactionInterceptor` invoca `ServerContext.dispose()`.

#### Severidad Alta (`[ALTO]`)

6. **[RESUELTO v1.0.1] Retiro de Apache CXF `3.1.18` / XMLBeans `3.1.0` y encabezados REST/OSGi:**
   - Retirados los 4 JAR heredados de `pom.xml`, `build.properties`, `.classpath` y `MANIFEST.MF`, usando exclusivamente CXF `3.6.5` de la plataforma iDempiere v12.
   - Añadido `Bundle-RequiredExecutionEnvironment: JavaSE-17` en `MANIFEST.MF` y `@Produces(MediaType.APPLICATION_JSON)` / `.type(MediaType.APPLICATION_JSON)` en `ApiInporca` y los *exception mappers*.

#### Severidad Media (`[MEDIO]`)

7. **[PARCIALMENTE RESUELTO v1.0.1] Lectura segura de manifiesto y detalles de modelo:**
   - `BundleInfo.java` ahora cierra el `InputStream` con *try-with-resources* y prioriza el manifiesto con `Bundle-SymbolicName: net.frontuari.inporca.restful`.
   - Corregida la errata `"% de Despercicio"` → `"% de Desperdicio"` en `ApiInporca`. Los archivos de muestra heredados (`docs/`, `json/`) se conservan intactos.

---

## 4. Variables del Sistema (`MSysConfig`)

En `v1.0.1` el plugin soporta **5 variables `MSysConfig`** (configurables desde *System Configurator* en iDempiere):

| Nombre de la Variable | Tipo / Valor por Defecto | Nivel | Propósito y Comportamiento |
|---|---|---|---|
| `INPORCA_REST_API_TOKEN` | `String` / `null` *(opcional durante transición)* | `Org` / `Client` | Si se configura (no vacío), `BearerTokenAuthInterceptor` exige `Authorization: Bearer <token>` o `X-API-Key: <token>` en `POST /api/mfg-orders/` (HTTP `401` si falta o no coincide). Si está vacío, permite continuar temporalmente por red interna/VPN. |
| `INPORCA_REST_CLIENT_ID` | `Integer` / `1000000` | `System` | `AD_Client_ID` asignado al contexto de ejecución REST. |
| `INPORCA_REST_ORG_ID` | `Integer` / `1000001` | `Client` | `AD_Org_ID` asignado al contexto de ejecución REST y a los registros `M_Production` / `M_ProductionLine`. |
| `INPORCA_REST_LANGUAGE` | `String` / `"es_CO"` | `Org` / `Client` | Idioma (`#AD_Language`) del contexto de ejecución REST. |
| `INPORCA_REST_USER_ID` | `Integer` / `0` *(opcional)* | `Org` / `Client` | Si es `> 0`, asigna `#AD_User_ID` en el contexto para trazabilidad de auditoría (`CreatedBy`/`UpdatedBy`). |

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
