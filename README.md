# FiscalEasy

[简体中文说明](README.zh-CN.md) · [Guía de clase en español y chino · 中西双语课堂讲解导航](./课堂讲解导航.md)

Aplicación web sencilla en **Spring Boot + Spring Data JPA + Thymeleaf + MariaDB (XAMPP)** para la gestión de contribuyentes, facturas, cálculo trimestral del IVA y exportación de libros registro a Excel (`.xlsx`).

La aplicación registra facturas manualmente o mediante la importación de XLSX y PDF. Los borradores vigentes del régimen general de 2026 permiten descargar libros de IVA y un fichero del modelo 303 para validar en la AEAT. FiscalEasy no presenta declaraciones.

## Probar la importación con [facturas ficticias](./ejemplos/)

1. Crea `Estudio Aula` con el NIF de prueba `12345678Z` y la actividad `Diseño`. En **Facturas → Importar facturas**, sube [la venta A-001](./ejemplos/01-Diseno-A-001.xlsx). En **Revisar antes de guardar**, pulsa **Previsualizar** y confirma la importación.
2. Sube [la compra B-001](./ejemplos/02-Papel-Aula-B-001.pdf) como **Recibida** y pulsa **Importar y calcular**. Elige **50 %**, marca la casilla de confirmación y pulsa **Guardar y calcular**. El borrador del cuarto trimestre de 2026 debe mostrar **18,37 €**.
3. Para practicar el OCR con Tesseract, usa [la versión de dos páginas](./ejemplos/FiscalEasy-B-001.pdf) en lugar del PDF anterior. Es la misma compra. El [lote opcional de diez facturas](./ejemplos/Extra-3T-2026.xlsx) corresponde al tercer trimestre.

## Colaborar en la interfaz · 界面协作

Desde la raíz del proyecto, con **JDK 17** y PowerShell, ejecuta esta línea completa.

```powershell
.\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.addResources=true" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.thymeleaf.cache=false"
```

En macOS o Linux, sustituye `.\mvnw.cmd` por `./mvnw`. Maven descarga las dependencias la primera vez. Abre [FiscalEasy en tu equipo](http://127.0.0.1:8080/). Esta vista usa **H2 en memoria**. Puedes crear un contribuyente de prueba con NIF `12345678Z` y añadir facturas. Los datos se pierden al detener el servidor con `Ctrl+C`. Para trabajar en la interfaz puedes omitir XAMPP y los scripts SQL.

| Para cambiar | Edita |
|---|---|
| Colores, tipografía y diseño adaptable | [fiscaleasy.css](src/main/resources/static/css/fiscaleasy.css) |
| Navegación y elementos compartidos | [templates/fragments](src/main/resources/templates/fragments/) |
| Contribuyentes, facturas, importación y declaraciones | [templates](src/main/resources/templates/) |

Guarda los cambios y recarga el navegador. Conserva los atributos `th:*`, los nombres de los campos y las rutas de los formularios para mantener la conexión con Spring.

1. Haz un [fork](https://github.com/muomuomuoyu/FiscalEasy/fork) y clona tu copia. Crea una rama con `git switch -c ui/rediseno`.
2. Prueba las pantallas con datos ficticios. Revisa los cambios con `git status` y añade los archivos modificados con `git add`.
3. Ejecuta `git commit -m "Actualizar la interfaz"` y `git push -u origin HEAD`. Abre un pull request hacia `muomuomuoyu/FiscalEasy:main` con una captura de la nueva interfaz.
4. Antes de empezar otra ronda, usa **Sync fork** en GitHub. En tu copia local vuelve a `main` con `git switch main` y actualiza con `git pull --ff-only`.

Para calcular el IVA, selecciona un ejercicio de cuatro cifras (1000–9999) y un trimestre del 1 al 4. En cada factura recibida, indica y confirma el porcentaje deducible. Si la deducción es cero, confirma un **0 %**. El cálculo y la revisión del borrador se habilitan cuando se han confirmado las facturas recibidas del trimestre. El Excel comprueba las facturas recibidas desde enero hasta el trimestre seleccionado.

## 代码阅读路线 | Guía de lectura

`controller` 接收请求，`service` 处理业务，`repository` 读写数据。导入、季度计算和表格导出分别在 `service/importar`、`service/iva` 和 `service/excel`。

Los controladores reciben las peticiones y llaman al servicio correspondiente. Los repositorios acceden a los datos. El sufijo chino indica la función de cada clase.

| 从哪里看 · Punto de entrada | 重点 · Qué observar |
|---|---|
| [FiscalEasyApplication_启动器](src/main/java/com/fiscaleasy/FiscalEasyApplication_启动器.java) | `main` 启动 Spring · Inicio y descubrimiento de componentes |
| [FacturasApi_发票接口](src/main/java/com/fiscaleasy/controller/FacturasApi_发票接口.java) | `@GetMapping` 查询、`@RequestBody` 绑定正文 · Petición y respuesta HTTP |
| [FacturasJson_发票文件](src/main/java/com/fiscaleasy/service/FacturasJson_发票文件.java) | `leer_解析发票列表` 读文件，`calcular_试算发票` 仅试算 · Lectura y cálculo sin persistir |
| [Facturas_发票服务](src/main/java/com/fiscaleasy/service/Facturas_发票服务.java) | `calcularImportes_计算发票金额` 逐票舍入 · Redondeo y deducción por factura |
| [Importacion_发票导入](src/main/java/com/fiscaleasy/service/importar/Importacion_发票导入.java) · [Sesión](src/main/java/com/fiscaleasy/service/importar/SesionImportacion_导入会话.java) | 预览、查重、一次性确认 · Revisión y confirmación de un solo uso |
| [DescargasWeb_下载](src/main/java/com/fiscaleasy/controller/DescargasWeb_下载.java) · [ErroresWeb_网页异常](src/main/java/com/fiscaleasy/controller/ErroresWeb_网页异常.java) | 附件和错误响应 · Archivos y errores web |
| [Declaraciones_申报服务](src/main/java/com/fiscaleasy/service/Declaraciones_申报服务.java) | `calcularYGuardar_计算并保存` 保存季度明细 · Cálculo y copia histórica |
| [TestFacturasJson_发票接口测试](src/test/java/com/fiscaleasy/TestFacturasJson_发票接口测试.java) | 改文件、发请求、核对结果 · Casos de éxito y error con MockMvc |

`@RequestParam("id") Long id_编号` 中，浏览器发送 `id`，Java 代码使用 `id_编号`。入口 `main`、框架回调、按属性名派生的仓库方法、JavaBean 访问器和对外数据字段保留约定拼写。

Las rutas, los nombres del formulario, los campos JSON y las columnas SQL conservan su forma original. Los archivos se guardan en UTF-8. El JSON de ejemplo mantiene la sintaxis estándar sin comentarios.

## Práctica de clase · GET y POST de facturas

Con el servidor en marcha, ejecuta estas líneas en PowerShell desde la raíz del proyecto. Usa la URL del servidor de pruebas si tu puerto es distinto.

```powershell
$api = 'http://localhost:8080/api/facturas'
$facturas = Invoke-RestMethod -Uri $api
$facturas
$cuerpo = $facturas[0] | ConvertTo-Json
Invoke-RestMethod -Uri $api -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($cuerpo))
```

- **GET /api/facturas** abre [facturas.json](src/main/resources/datos/facturas.json) en cada consulta y devuelve una lista. Un fichero con `[]` devuelve `200` y `[]`.
- **POST /api/facturas** acepta un objeto de esa lista, valida los campos y devuelve JSON con la cuota y el total. La primera factura devuelve `{"numero":"AULA-01","cuotaIva":21.00,"total":121.00,"deduccionPendiente":false}`. La segunda queda pendiente de confirmar la deducción.
- Ambas operaciones trabajan en memoria sin guardar facturas ni modificar el fichero. El registro definitivo sigue en los formularios de FiscalEasy.
- El servidor responde con un campo `error` si el cuerpo es incorrecto (400), falta el fichero (404), los datos del fichero son inválidos (409) o falla la lectura (503).

Para demostrar cambios sin recompilar, copia el JSON fuera del directorio público. Por ejemplo, crea `ejemplos.json` en el directorio de trabajo y arranca con `--fiscaleasy.facturas-json=file:./ejemplos.json` como argumento de aplicación. Solo el servidor elige la ruta. Cambia la copia entre dos GET y vuelve a consultar. Para el POST, envía un único objeto.

## 1. Base de datos en XAMPP (opcional para la interfaz)

1. Inicia **MySQL / MariaDB** en el panel de control de XAMPP.
2. Solo para un entorno local desechable y sin datos que conservar, ejecuta `sql/fiscaleasy.sql` en phpMyAdmin o por consola. El script elimina la base `fiscaleasy` si existe y la vuelve a crear con las tablas (`contribuyente`, `factura`, `documento_importado`, `declaracion`) y los datos de prueba.
3. La configuración de `src/main/resources/application.properties` usa `jdbc:mariadb://localhost:3306/fiscaleasy` con usuario `root` y contraseña vacía.

Para actualizar una instalación existente, haz una copia de seguridad y ejecuta [la migración de confirmación](sql/migrations/001_confirmacion_deduccion.sql) con la base `fiscaleasy` seleccionada. La migración añade una columna, conserva los importes y marca las facturas recibidas antiguas como pendientes. El script de inicialización anterior es para bases desechables.

Con el esquema P0 instalado, aplica [la migración 002](sql/migrations/002_preparacion_iva.sql) antes de iniciar la versión con preparación trimestral. Añade el archivo original y su relación con las facturas, el ID fiscal del proveedor y el detalle guardado del borrador. Las facturas y los borradores anteriores siguen disponibles. Para obtener el detalle de un borrador anterior, calcula uno nuevo.

## 2. Ejecución del proyecto

Desde IntelliJ IDEA (panel Maven → `spring-boot:run`) o desde terminal con JDK 17:

```powershell
.\mvnw.cmd spring-boot:run
```

## 3. Acceso en el navegador

- Contribuyentes: `http://localhost:8080/contribuyentes`
- Facturas: `http://localhost:8080/facturas`
- Declaraciones y Excel: `http://localhost:8080/declaraciones`

## 4. Importar facturas desde XLSX

En **① Contribuyentes**, elige el titular. En **② Facturas → Importar facturas**, selecciona un PDF o un XLSX. **Importar y calcular** autoriza el registro de un lote válido de un solo trimestre y abre **③ IVA trimestral** con su borrador. Si hay avisos de OCR, datos incompletos, duplicados o varios trimestres, revisa el resultado. Confirma siempre la deducción de las compras.

Para comprobar el archivo sin guardar, despliega **Revisar antes de guardar** y pulsa **Previsualizar**. Puedes descargar la plantilla en la misma pantalla. La hoja `Facturas` admite hasta 200 filas de datos y el archivo hasta 1 MB.

| Columna | Qué introducir |
| --- | --- |
| `tipo` | `EXPEDIDA` o `RECIBIDA` |
| `numero` | Número como texto, incluidos los ceros iniciales |
| `fecha` | Fecha de Excel o `AAAA-MM-DD` |
| `contraparte` | Nombre del cliente o proveedor |
| `base_imponible` | Importe positivo de hasta dos decimales, sin separador de miles |
| `tipo_iva` | `4`, `10` o `21` |
| `descripcion` | Texto opcional |
| `nif_proveedor` | ID fiscal opcional de la factura recibida. También se aceptan plantillas anteriores sin esta columna. |

La previsualización indica por fila los campos que faltan y los números repetidos en el archivo o ya registrados. En las expedidas, la comprobación usa el contribuyente y el número sin distinguir mayúsculas. En las recibidas, se permiten números iguales cuando ambos proveedores tienen identificadores fiscales distintos. Para un NIF español se normaliza el prefijo ES y se comprueba el carácter de control. Esta comprobación local no acredita el alta censal. Si falta uno de esos identificadores, el número repetido requiere comprobar la factura anterior. Al confirmar se guarda el lote completo y las facturas recibidas pasan al flujo habitual de confirmación de la deducción.

### Factura en PDF

Selecciona el contribuyente y el tipo de factura y sube una sola factura en PDF, de hasta 5 páginas y 1 MB. FiscalEasy lee el texto seleccionable y aplica OCR local en español a las páginas escaneadas del mismo documento. Si la capa de texto está incompleta, marca **Usar OCR aunque el PDF tenga texto** para leer todas las páginas con OCR.

La revisión y la previsualización final indican debajo de cada dato su página y el método de lectura. Si se detectan varios valores para el mismo campo, aparece un aviso con las páginas y el campo queda disponible para rellenar. Los cambios que envíes se indican como introducidos manualmente. Pulsa **Validar datos del PDF** para comprobar los campos y buscar duplicados antes de confirmar. Las facturas recibidas requieren después la confirmación del porcentaje deducible.

En **Facturas → Origen**, una factura confirmada desde XLSX o PDF enlaza al original archivado con su SHA-256 y su fila o las páginas de los campos al importar. Un PDF recibido puede proponer el ID fiscal a partir de una etiqueta explícita del proveedor. Revisa ese dato junto con el resto de campos.

Al arrancar desde la raíz del proyecto, FiscalEasy busca el ejecutable en `.local/ocr/bin` y el modelo `spa.traineddata` en `.local/ocr/tessdata`. También puede usar `tesseract` desde el `PATH` con el modelo español instalado. Para indicar otras rutas, usa `FISCALEASY_OCR_EJECUTABLE` y `FISCALEASY_OCR_TESSDATA`, o las propiedades Spring `fiscaleasy.ocr.ejecutable` y `fiscaleasy.ocr.tessdata`. El OCR procesa el PDF localmente y utiliza el esquema de base de datos de P0. [Instalación de Tesseract](https://tesseract-ocr.github.io/tessdoc/Installation.html) · [Datos de idioma](https://github.com/tesseract-ocr/tessdata_fast/tree/4.1.0).

## 5. Preparar un trimestre de IVA

En **Declaraciones**, revisa las facturas recibidas que tengan deducciones pendientes y calcula el trimestre. La acción **Preparación** de cada borrador nuevo muestra las entradas guardadas, el cálculo de cada factura, el original, los avisos y la versión de reglas internas. Si los datos cambian, incluso con el mismo total, la vista identifica la copia histórica y pide recalcular para revisar.

**Descargar preparación XLSX** genera las hojas **Resumen**, **Facturas**, **Incidencias** y **Reglas** a partir de esa copia guardada. **Libros internos** conserva la exportación sencilla acumulada.

### Preparación · 303 (2026)

En **IVA trimestral → Historial de borradores → Preparación · 303**, pulsa la imagen para ampliarla o **Descargar PDF** para guardar la misma página. El PDF resume en una hoja A4 las casillas aplicables del [modelo publicado en el BOE](https://www.boe.es/boe/dias/2026/01/26/pdfs/BOE-A-2026-1761.pdf#page=12). Es un borrador de consulta sin validez para presentar.

**ES** muestra la interfaz y el PDF en español. **ES + ZH** añade notas en chino después del texto en español. El navegador recuerda la selección. Los datos originales, el fichero `.303` y los libros de Excel conservan su formato.

El borrador se abre al calcularlo. Pulsa **Ver Modelo 303** o despliega **Revisión manual** para consultar el detalle y descargar el Excel. Los anteriores se encuentran en **Historial de borradores**. Solo se admiten operaciones interiores corrientes en régimen general trimestral al 4 %, 10 % o 21 %, con deducción en el trimestre de expedición. Los datos adicionales se utilizan solo en la descarga.

- **Libros AEAT XLSX**. Confirma la actividad única (A03, A04 o A05 y epígrafe IAE), los NIF españoles y las fechas reales de recepción. Para facturas F1, operación en la fecha de expedición, sin recargo ni inversión del sujeto pasivo. El fichero conserva las tres filas de cabeceras de la [plantilla de la AEAT](https://sede.agenciatributaria.gob.es/Sede/iva/libros-registro.html) y acumula desde enero. Compruébalo con el [validador de libros](https://www2.agenciatributaria.gob.es/wlpl/PACM-SERV/validarLLRs.html).
- **Archivo .303 para la AEAT**. Indica el NIF del desarrollador del programa y verifica las condiciones antes de descargar el [formato 2026 v1.01](https://sede.agenciatributaria.gob.es/static_files/Sede/Disenyo_registro/DR_300_399/archivos_26/DR303e26v101.xlsx). Solo declaración ordinaria, 100 % Estado, obligación de presentar el 390, sin SII, bienes de inversión, saldos previos ni ajustes. Resultado a ingresar sin domiciliación, a compensar o cero. Comprueba los datos censales y los avisos en el [simulador 303](https://www2.agenciatributaria.gob.es/wlpl/A303-FWME/E2026/OPEN/index.zul) mediante **Importar → Validar**.

## 6. Pruebas automatizadas

```powershell
.\mvnw.cmd test
```

Las pruebas usan el perfil `test` con H2 en memoria. Comprueban servicios, persistencia JPA, rutas MVC y el Excel sin arrancar XAMPP.

Para incluir las pruebas que ejecutan el motor OCR, define `FISCALEASY_OCR_EJECUTABLE`. Si el modelo español está en una carpeta independiente, define también `FISCALEASY_OCR_TESSDATA`.
