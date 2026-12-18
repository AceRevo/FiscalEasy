# Análisis Crítico de FiscalEasy (Estado actual · `5d0346e`)

> **Base analizada:** `32` clases Java en `src/main/java`, `4` suites de pruebas (`35` tests en verde, `0` fallos), `8` plantillas Thymeleaf, `fiscaleasy.css`, `fiscaleasy.js`, `idioma.js` y esquema SQL MariaDB/H2.

---

## Resumen de evaluación por criterio

| Criterio evaluado | Nota (Académica) | Nota (Producción) | Diagnóstico principal |
| --- | :---: | :---: | --- |
| **1. Estructuración y arquitectura** | **8.5 / 10** | **7.0 / 10** | Capas claras y subpaquetes por dominio (`excel`, `importar`, `iva`), pero controladores demasiado grandes y fuga directa a repositorio en `FacturasWeb`. |
| **2. Repetitividad de código (DRY)** | **7.5 / 10** | **6.5 / 10** | Buen uso de fragmentos Thymeleaf y `Libro_工作簿`, pero `try/catch`, respuestas de error y descargas HTTP se repiten entre controladores. |
| **3. Menor cantidad de salidas y flujo** | **7.5 / 10** | **7.0 / 10** | Exceso de `return`/`throw`/`catch` en `DeclaracionesWeb` (15/7/12), `Plantilla` (23/13/5) e `ImportarWeb` (18/0/6). |
| **4. Manejo de Spring Boot** | **8.5 / 10** | **6.5 / 10** | Excelente uso de `@Transactional`, bloqueo pesimista, proyecciones JPA y MockMvc; faltan `@ControllerAdvice`, `@Valid` + DTOs, `open-in-view=false`, Flyway y Spring Security. |
| **5. Reglas de programación (SOLID / Clean Code)** | **7.5 / 10** | **6.5 / 10** | Muy buen manejo de `BigDecimal`, `LocalDate` y `try-with-resources`; penalizan `String` en vez de `enum`, números mágicos AEAT, acoplamiento al año `2026` e identificadores no-ASCII. |

---

## 1. Estructuración del proyecto

### Puntos fuertes
* **Separación clara por capas y subdominios:** `controller/`, `model/`, `repository/`, `service/` con subpaquetes bien cohesionados (`service/excel`, `service/importar`, `service/iva`).
* **Frontend desacoplado de frameworks pesados:** HTML semántico puro en `templates/` con fragmentos reutilizables (`fragments/navbar_导航栏.html`, `fragments/comunes_共用片段.html`), CSS centralizado (`fiscaleasy.css`) y JS modular sin dependencias externas (`fiscaleasy.js`, `idioma.js`).
* **Pruebas bien organizadas por funcionalidad:** 4 suites independientes (`TestFiscalEasy`, `TestFacturasJson`, `TestImportacionFacturas`, `TestImportacionFacturaPdf`) con perfil `test` aislado en H2.

### Fallos estructurales a corregir
1. **Controladores "gordos" (violación de SRP — Principio de Responsabilidad Única):**
   * [DeclaracionesWeb_申报.java](src/main/java/com/fiscaleasy/controller/DeclaracionesWeb_申报.java) tiene **296 líneas** (es el archivo más largo del proyecto) mezclando enrutamiento MVC, construcción de nombres de ficheros, cabeceras HTTP y traducción de excepciones.
   * [ImportarWeb_导入.java](src/main/java/com/fiscaleasy/controller/ImportarWeb_导入.java) tiene **258 líneas** gestionando el ciclo de vida de sesión HTTP (`HttpSession`) y la máquina de estados del asistente PDF/XLSX dentro del controlador.
2. **Salto de capa (`Controller → Repository`):**
   * [FacturasWeb_发票.java](src/main/java/com/fiscaleasy/controller/FacturasWeb_发票.java) inyecta directamente `OriginalRepo_原件` en vez de pasar por un servicio.
3. **Identificadores no-ASCII (`*_中文`) en nombres de clases, métodos y archivos:**
   * Rompe las convenciones estándar de Java y causó fallos reales de arranque en Windows `CP1252` (mitigado con el lanzador ASCII [FiscalEasyApplication.java](src/main/java/com/fiscaleasy/FiscalEasyApplication.java), pero sigue afectando a logs de Surefire donde se imprime `TestFiscalEasy_??????`).

---

## 2. Repetitividad de código (Principio DRY)

### Lo que está bien factorizado
* [Libro_工作簿.java](src/main/java/com/fiscaleasy/service/excel/Libro_工作簿.java) centraliza la creación de hojas, estilos y filas de Apache POI.
* [comunes_共用片段.html](src/main/resources/templates/fragments/comunes_共用片段.html) elimina repetición en formularios de borrado `POST`, mensajes flash, selectores de periodo y resumen KPI.

### Duplicación real detectada
1. **Bloques `try / catch (IllegalArgumentException | IllegalStateException)` repetidos en todos los controladores:**
   * `DeclaracionesWeb` tiene **12 `catch`**, `ImportarWeb` **6 `catch`**, `FacturasWeb` **2 `catch`**, `ContribuyentesWeb` **1 `catch`**. Todos traducen las mismas excepciones a `flash.addFlashAttribute("error", ...)` o `ResponseEntity` `400/409`.
2. **Cabeceras de descarga binaria duplicadas:**
   * `FacturasWeb.descargar_发送原件` y `DeclaracionesWeb.descargaExcel_下载表格` / `aeat_下载税务文件` construyen por separado `Content-Disposition`, `Cache-Control: no-store` y `X-Content-Type-Options: nosniff`. Un helper común (`DescargasHttp`) eliminaría esa repetición y evitaría olvidos de seguridad.
3. **Constantes de negocio repetidas (tasas de IVA y año `2026`):**
   * Los tipos de IVA (`4`, `10`, `21`) aparecen en `Factura_发票`, `Declaraciones_申报服务`, `Aeat_税务导出`, `DatosPdf_复核数据` y las plantillas HTML.
   * El literal `2026` está hardcodeado en varios puntos de [Aeat_税务导出.java](src/main/java/com/fiscaleasy/service/iva/Aeat_税务导出.java) y [DeclaracionesWeb_申报.java](src/main/java/com/fiscaleasy/controller/DeclaracionesWeb_申报.java).
4. **Doble consulta al guardar factura:**
   * `FacturasWeb.guardarFactura_保存发票` consulta `contribuyente` y `factura` antes de llamar a `Facturas_发票服务.guardar_保存发票`, que vuelve a cargarlos bajo bloqueo pesimista.

---

## 3. Menor cantidad de salidas y control de flujo

### Métricas reales de las clases con más puntos de salida

| Clase | Líneas | `return` | `throw` | `catch` | Diagnóstico |
| --- | :---: | :---: | :---: | :---: | --- |
| `DeclaracionesWeb_申报.java` | 296 | **15** | **7** | **12** | **Alto:** `aeat_下载税务文件` tiene 4 ramas de salida distintas (`.303`, `.xlsx`, `400`, `409`) + excepciones lanzadas para ser capturadas dentro del mismo método (`try { throw ... } catch`). |
| `Plantilla_发票模板.java` | 294 | **23** | **13** | **5** | **Alto:** múltiples `return null` en métodos de parseo (`texto`, `fecha`, `decimal`, `dato`) mezclando retorno `null` con mutación de la lista `errores`. |
| `ImportarWeb_导入.java` | 258 | **18** | 0 | **6** | **Medio-Alto:** `revisarPdf` tiene 4 `return` distintos en un solo método según validez de sesión, excepciones y estado importable. |
| `Facturas_发票服务.java` | 263 | **15** | **12** | 0 | **Aceptable:** usa *guard clauses* claras en métodos cortos, pero concentra 12 `throw` que podrían simplificarse con Bean Validation (`@Valid`). |
| `Aeat_税务导出.java` | 199 | **7** | **11** | **2** | **Medio:** validación inline mezclada con formateo binario posicional. |
| `OcrPdf_扫描识别.java` | 194 | **6** | **10** | **4** | **Aceptable:** las salidas tempranas protegen recursos (semáforo, timeout, tamaño) con limpieza garantizada en `finally`. |

> **Antipatrón concreto detectado (`throw` usado como flujo de control local):**
> En [DeclaracionesWeb_申报.java](src/main/java/com/fiscaleasy/controller/DeclaracionesWeb_申报.java), `aeat_下载税务文件` lanza `throw new IllegalStateException(...)` y `throw new IllegalArgumentException(...)` **dentro de su propio bloque `try`** únicamente para capturarlos líneas más abajo y devolver `400/409`. Usar un método auxiliar o un `@ExceptionHandler` / `@ControllerAdvice` reduce las salidas y hace el flujo mucho más limpio.

---

## 4. Manejo correcto de Spring Boot

### Lo que está muy bien aplicado
* **Inyección de dependencias por constructor** en el 100 % de controladores y servicios (cero `@Autowired` en campos → fácil de testear e inmutable).
* **Gestión transaccional madura:** `@Transactional`, `Isolation.READ_COMMITTED`, `@Transactional(readOnly = true)` y bloqueo pesimista `@Lock(LockModeType.PESSIMISTIC_WRITE)` en [ContribuyenteRepo_纳税人.java](src/main/java/com/fiscaleasy/repository/ContribuyenteRepo_纳税人.java).
* **Optimización JPA con proyecciones:** `OriginalRepo_原件` evita cargar `LONGBLOB` en memoria al detallar borradores.
* **Perfiles y tests de integración:** uso correcto de `application-test.properties` con H2 y `@SpringBootTest` + `MockMvc`.

### Lo que falta para un Spring Boot de nivel profesional
1. **`@ControllerAdvice` / `@RestControllerAdvice` centralizado:** hoy solo `FacturasApi_发票接口` usa `@ExceptionHandler` local; los controladores MVC no tienen manejador global.
2. **Bean Validation (`spring-boot-starter-validation`) + DTOs de formulario:** en lugar de recibir 10–12 `@RequestParam` sueltos y validarlos a mano en cada método, Spring Boot recomienda objetos DTO con `@NotBlank`, `@Positive`, `@DecimalMin`, `@Valid` y `BindingResult`.
3. **`spring.jpa.open-in-view=false` + `@EntityGraph`:** hoy `open-in-view` está activado por defecto (warning en cada arranque) y `@ManyToOne` es `EAGER`, generando consultas **N+1** en los listados de facturas y declaraciones.
4. **Migraciones automáticas (Flyway / Liquibase):** los scripts en `sql/migrations/` deben aplicarse a mano; con Flyway Spring Boot versiona y valida el esquema automáticamente.
5. **Spring Security + CSRF:** no hay autenticación ni tokens CSRF en los formularios `POST` (imprescindible si la app pasa de local a red/internet).
6. **Inyección de beans frente a `new` / `static`:** `Importacion_发票导入` instancia `new Plantilla_发票模板()` manualmente en lugar de inyectarlo como `@Component`, y `Aeat_税务导出` / `Vista303_申报预览` son clases `static` (dificulta sustitución o pruebas unitarias con mocks).

---

## 5. Demás reglas de programación (SOLID, Clean Code, Seguridad y Rendimiento)

* **Tipado fuerte (`enum` vs `String`):** `Factura.tipo` (`"EXPEDIDA"`, `"RECIBIDA"`) y `Declaracion.estado` (`"BORRADOR"`, `"REVISADA"`) se manejan como `String`. Cambiarlos a `enum` con `@Enumerated(EnumType.STRING)` elimina errores de texto y simplifica los `if`/`switch`.
* **Números mágicos (Clean Code):** en [Aeat_税务导出.java](src/main/java/com/fiscaleasy/service/iva/Aeat_税务导出.java), las posiciones del fichero `.303` (`209`, `225`, `287`, `326`, `696`, `713`, `730`, `1002`, `1019`, `199`, `221`, `340`, `408`) son literales numéricos directos; deberían ser constantes con nombre (`POS_CASILLA_01_BASE_4`, `POS_CASILLA_27_DEVENGADO`, etc.).
* **Principio Abierto/Cerrado (OCP):** la exportación AEAT está acoplada al ejercicio `2026` (`d.getEjercicio() == 2026`). Abstraer una interfaz `ExportadorAeat` por ejercicio permitiría añadir `2027` sin modificar código existente.
* **Índices en base de datos:** en [fiscaleasy.sql](sql/fiscaleasy.sql) faltan índices compuestos `(contribuyente_id, fecha)` y `(contribuyente_id, tipo, numero)` en `factura`, y `(contribuyente_id, ejercicio, trimestre)` en `declaracion`.
* **Validación de NIF incompleta:** `Contribuyentes_纳税人服务.validarNif_校验税号` comprueba formato por regex pero no el dígito/letra de control matemático (DNI módulo 23 / NIE / CIF).
* **Precisión financiera y gestión de recursos (Puntos excelentes):** uso impecable de `BigDecimal` con `HALF_UP`, `LocalDate`, `try-with-resources` en todos los streams/POI/PDFBox (0 fugas de descriptores), protección anti-ZipBomb y `AtomicReference` contra doble envío.

---

## Plan de mejora recomendado

1. **Alto impacto / bajo riesgo:** crear `@ControllerAdvice`, extraer `DescargasHttp` para eliminar duplicación de descargas, y sustituir números mágicos en `Aeat_税务导出` por constantes nombradas.
2. **Calidad Spring Boot:** añadir `spring-boot-starter-validation` + DTOs `@Valid` en `FacturasWeb` y `ContribuyentesWeb`, y añadir índices compuestos en `sql/fiscaleasy.sql`.
3. **Arquitectura avanzada:** desactivar `open-in-view` + `@EntityGraph` contra N+1, migrar `tipo`/`estado` a `enum`, y añadir Flyway + Spring Security si el proyecto evoluciona a producción.
