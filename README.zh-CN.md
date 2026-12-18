# FiscalEasy 中文使用说明

上台演示时，在 IntelliJ IDEA 里预览[中西双语课堂讲解导航](./课堂讲解导航.md)，点蓝色编号就能跳到本地源码里的同号注释框。老师的要求、计算过程和答辩要点见[中文项目讲解与课堂答辩](DEFENSA.zh-CN.md)。

FiscalEasy 是一个用 Java 17 和 Spring Boot 编写的课堂项目。它能管理纳税人、登记发票、计算季度增值税（IVA），并把计算依据导出为 Excel。

**2026 年一般税制季度草稿支持网页预览 Modelo 303、下载 PDF、导出 .303 和 AEAT 账簿。** 详见[第四节](#四季度草稿和文件导出)。下载和“已复核”都不会提交申报，也不会生成税务局回执。

[快速启动](#一本机快速启动) · [试算一季](#二用两张发票试算一个季度) · [导入发票](#三批量导入和扫描识别) · [文件导出](#四季度草稿和文件导出) · [修改界面](#五修改界面和提交代码) · [接口演示](#六用接口演示发票读取和试算)

## 一、本机快速启动

只想改界面、做课堂演示或熟悉操作时，用下面的内存数据库模式即可。只需准备 **JDK 17**，首次启动需要联网下载依赖。

1. 打开项目根目录，也就是能看到 `pom.xml` 和 `mvnw.cmd` 的文件夹。
2. 在这个目录打开 PowerShell，执行下面一整行命令。

```powershell
.\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.addResources=true" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.thymeleaf.cache=false"
```

3. 启动完成后打开 [FiscalEasy 首页](http://127.0.0.1:8080/)。如果想看页面改动，保存 HTML 或 CSS 后刷新浏览器。
4. 按 `Ctrl+C` 停止服务。**这种模式用 H2 在内存中保存数据，停止后数据会清空。** 无需启动 XAMPP 或执行建表脚本。

在 macOS 或 Linux 终端中，把命令开头的 `.\mvnw.cmd` 换成 `./mvnw`。如果端口被占用，可在最后一对引号内追加 ` --server.port=8081`，然后访问 [备用端口](http://127.0.0.1:8081/)。

## 二、用两张发票试算一个季度

打开 [纳税人页面](http://127.0.0.1:8080/contribuyentes)，新建一条练习记录。税号可填 `12345678Z`，名称填 `Estudio Aula`，经营活动填 `Diseño`，税制沿用默认值。

**用[演示文件](./ejemplos/)快速试一遍**。如果已经手动录入了某张票，跳过对应的导入步骤。

1. 点 **② Facturas → Importar facturas**，选择[设计费 A-001](./ejemplos/01-Diseno-A-001.xlsx)。展开 **Revisar antes de guardar**，点 **Previsualizar**，确认导入。
2. 再上传[买纸 B-001](./ejemplos/02-Papel-Aula-B-001.pdf)，选 **Recibida → Importar y calcular**。选 **50%**，勾选确认，点 **Guardar y calcular**。第四季度的草稿结果是 **18.37 欧元**。
3. 如果要演示 OCR，第二步改用[双页扫描样票](./ejemplos/FiscalEasy-B-001.pdf)，需要 Tesseract。两份 B-001 只传一份。[另外 10 张发票](./ejemplos/Extra-3T-2026.xlsx)用于第三季度批量导入演示。

**也可以手动录入两张票。** 在纳税人那一行点 **② Facturas**，展开 **Registro manual**。第一张用 **Guardar Factura** 只保存，第二张确认抵扣后点 **Guardar y calcular**，按发票日期直接打开第③步的季度草稿。金额单位为欧元。

| 类型 | 票号 | 日期 | 交易对方 | 不含税金额 | 税率 | 抵扣操作 |
|---|---|---|---|---:|---:|---|
| 开给客户的发票 | A-001 | 2026-11-02 | 示例客户 | 100.00 | 21% | 无需填写 |
| 从供应商收到的发票 | B-001 | 2026-11-03 | 示例供应商 | 25.00 | 21% | 填入 `50` 并勾选确认 |

如果两张票都只点了保存，进入 [③ IVA trimestral](http://127.0.0.1:8080/declaraciones)，选该纳税人、2026 年和第 4 季度，点 **Calcular borrador**。

| 核对项 | 计算过程 | 结果 |
|---|---|---:|
| 销项税额 | 100.00 × 21% | 21.00 |
| 收票税额 | 25.00 × 21% | 5.25 |
| 可抵扣税额 | 5.25 × 50% = 2.625，按分四舍五入 | 2.63 |
| 季度差额 | 21.00 − 2.63 | **18.37** |

这里的 50% 是演示输入。程序要求用户自行填写并确认每张收票的抵扣比例。即使抵扣比例为零，也要填 `0` 并勾选确认。

## 三、批量导入和扫描识别

在 **② Facturas → [Importar facturas](http://127.0.0.1:8080/facturas/importar)** 选纳税人和文件。PDF 还要指定开票或收票。

- **Importar y calcular** 会授权本次入账。系统校验并查重，同一季度的整批发票都通过才会保存，再按票面日期生成季度草稿。遇到 OCR 提示、字段冲突、缺项、重复或跨季度会停下，请按页面提示核对。
- 要先看再存，展开 **Revisar antes de guardar**，点 **Previsualizar**。预览不会入账。PDF 可先改字段，再点 **Validar datos del PDF**，最后点 **Confirmar importación**。
- 收票仍须自行决定抵扣比例。只有一张待确认时，自动流程直接打开该票。选择或填写比例，勾选确认，再点 **Guardar y calcular**。有多张时按页面列出的票号逐张处理。

### 从 Excel 导入

先从页面下载模板。保留工作表名 `Facturas` 和原有表头，最多填写 200 行数据，文件大小上限为 1 MB。

| 模板原列名 | 中文含义 | 怎么填 |
|---|---|---|
| `tipo` | 发票类型 | 开票填 `EXPEDIDA`，收票填 `RECIBIDA` |
| `numero` | 发票号码 | 建议设为文本，避免丢失开头的零 |
| `fecha` | 发票日期 | 用 Excel 日期或 `2026-11-02` 这样的格式 |
| `contraparte` | 交易对方 | 客户或供应商名称 |
| `base_imponible` | 不含税金额 | 大于零，最多两位小数，不加千位分隔符 |
| `tipo_iva` | 增值税率 | 填 `4`、`10` 或 `21`，省略百分号 |
| `descripcion` | 说明 | 选填 |
| `nif_proveedor` | 供应商税号 | 收票时选填。旧模板可以没有这一列 |

预览会标出缺项、同一文件内的重复发票和数据库中已有的记录。同一纳税人的开票按票号查重，忽略字母大小写。两张收票号码相同时，只有能确认供应商税号不同，才允许同时保留。缺少任一方的税号时，先核对旧记录。

### 从 PDF 导入

每次上传一张发票，允许跨页，最多 5 页、1 MB。先选开票或收票，再上传文件。

- 文字页直接提取文字，扫描页使用本机的光学字符识别（OCR）。文字层残缺时，可以勾选强制识别全部页面。
- 复核时，每个字段下方会标明来源页和读取方式。不同页面识别出多个候选值时，对照原件补全或修正。修改后的字段会标为手动填写。
- 校验字段并检查重复项后，再确认导入。入库后可从发票的来源页面查看原件、文件指纹（SHA-256）、表格行号或 PDF 来源页。

### 配置扫描识别

从 GitHub 下载的源码不包含识别引擎。需要识别扫描页时，安装 [Tesseract](https://tesseract-ocr.github.io/tessdoc/Installation.html) 和[西班牙语识别模型](https://github.com/tesseract-ocr/tessdata_fast/blob/4.1.0/spa.traineddata)。

从项目根目录启动时，程序会查找 `.local/ocr/bin` 下的可执行文件和 `.local/ocr/tessdata/spa.traineddata`。也可以使用系统 `PATH` 中的 `tesseract`。如果装在其他位置，可在启动前设置下列环境变量。

| 环境变量 | 填写内容 |
|---|---|
| `FISCALEASY_OCR_EJECUTABLE` | 识别程序的完整路径，Windows 下以 `tesseract.exe` 结尾 |
| `FISCALEASY_OCR_TESSDATA` | 存放 `spa.traineddata` 的目录 |

对应的 Spring 配置项是 `fiscaleasy.ocr.ejecutable` 和 `fiscaleasy.ocr.tessdata`。识别过程在本机完成。

## 四、季度草稿和文件导出

年份范围为 `1000–9999`，季度填 `1–4`。如果不能计算，先检查当前季度是否已有发票，再逐张处理待确认的收票。

| 功能 | 统计范围 | 文件内容 |
|---|---|---|
| 季度准备包 | 选中季度，按保存草稿时的数据生成 | 汇总、逐张发票、待核对事项、计算规则 |
| 内部累计账簿 | 当年 1 月 1 日至所选季度末 | 开票和收票分两张工作表，每张表 9 列 |
| AEAT 账簿 `.xlsx` | 2026 年初至所选季度末 | 按官方模板生成开票表 36 列、收票表 42 列 |
| Modelo 303 预览和 PDF | 2026 年所选季度 | 一页 A4 草稿，按栏号显示税号、税基、税率、税额和结果 |
| Modelo 303 `.303` | 2026 年所选季度 | 按 2026 年 v1.01 定长格式填写身份、税基、销项税、抵扣和结果 |

例如，第三季度草稿只看 7 月至 9 月。导出第三季度累计账簿时，系统还会检查 1 月至 6 月的收票是否确认抵扣。

保存草稿时，系统会保留当时的计算输入、原件来源和规则版本。之后即使总金额相同，只要相关明细发生变化，旧草稿也可能被标记为历史记录。此时重新计算，再复核新草稿。

### 预览和下载

生成草稿后点 **Ver Modelo 303**。展开 **Revisión manual** 可查逐票明细、提醒、规则并下载准备包。要查旧草稿，展开 **③ IVA trimestral → Historial de borradores**，选择 **Preparación · 303**。点表单放大，点 **Descargar PDF** 下载相同内容。用第二节的样例核对第 27 栏的 21,00 €、第 45 栏的 2,63 € 和第 71 栏的 18,37 €。

电脑左下角或手机顶部的 **ES** 显示纯西语，**ES + ZH** 在西语后加中文注释。页面和 PDF 跟随选择，浏览器会记住设置。原始数据、`.303` 和 Excel 的格式保持不变。

PDF 参考[官方表样](https://www.boe.es/boe/dias/2026/01/26/pdfs/BOE-A-2026-1761.pdf#page=12)，只列本项目适用的栏位，仅供核对。向税务局网站导入数据请使用 `.303`。

303 预览和税务文件仅适用于仍有效的 2026 年季度草稿、一般税制（`Régimen general`）、西班牙境内普通业务、4% / 10% / 21% 税率及当季抵扣。纳税人名称须符合现有文件的拉丁字符限制。

1. **Archivo .303 para la AEAT** 需要填写软件开发方的 NIF，不能拿客户税号代填。程序按国家税务局占比 100%、有年度 390 申报义务、无前期余额和特殊调整处理。正数为自行缴款，负数为留抵，零为零结果。退税、自动扣款、更正申报、投资品、跨境交易、特殊税制和 SII 等情况请另行处理。
2. **Libros AEAT XLSX** 需要填写单一活动编码与 IAE 细目（A03、A04 或 A05 开头），补全交易方西班牙税号，逐张核对收票日期。日期预填开票日，实际收票必须在开票当季。支持完整 F1 发票，交易日与开票日一致，无附加税或反向征税。收票按接收时间顺序编号，补填内容只用于本次下载。
3. 下载前确认页面列出的条件。用 [AEAT 官方账簿校验器](https://www2.agenciatributaria.gob.es/wlpl/PACM-SERV/validarLLRs.html) 选择 2026 年核验 Excel，用 [303 模拟器](https://www2.agenciatributaria.gob.es/wlpl/A303-FWME/E2026/OPEN/index.zul) 的 **Importar → Validar** 核验申报文件。程序会核对西班牙税号的格式和校验字符，仍需核实登记信息、提示和申报金额。

代码使用 [AEAT 账簿模板](https://sede.agenciatributaria.gob.es/Sede/iva/libros-registro.html) 的三行表头，导出时只保留 IVA 所需的两张表。[Modelo 303 记录设计](https://sede.agenciatributaria.gob.es/static_files/Sede/Disenyo_registro/DR_300_399/archivos_26/DR303e26v101.xlsx) 的字段位置见 [AEAT 导出代码](src/main/java/com/fiscaleasy/service/iva/Aeat_税务导出.java)。

## 五、修改界面和提交代码

| 想修改的内容 | 文件位置 |
|---|---|
| 颜色、字体、间距和手机布局 | [全站样式](src/main/resources/static/css/fiscaleasy.css) |
| 界面中文注释和 303 阅读版 | [双语词表](src/main/resources/static/js/idioma.js) · [PDF 绘制](src/main/java/com/fiscaleasy/service/iva/Vista303_申报预览.java) |
| 导航栏和共用组件 | [导航栏](src/main/resources/templates/fragments/navbar_导航栏.html) · [共用片段](src/main/resources/templates/fragments/comunes_共用片段.html) |
| 纳税人和发票管理 | [纳税人页面](src/main/resources/templates/contribuyentes_纳税人.html) · [发票页面](src/main/resources/templates/facturas_发票.html) |
| 文件上传、预览和来源 | [导入页面](src/main/resources/templates/importar-facturas_导入发票.html) · [来源页面](src/main/resources/templates/origen-factura_发票来源.html) |
| 季度计算和草稿明细 | [季度申报](src/main/resources/templates/declaraciones_季度申报.html) · [申报明细](src/main/resources/templates/preparacion-iva_申报明细.html) |

页面由 Thymeleaf 渲染。改布局时保留 `th:*` 属性、表单字段的 `name`、请求方式和提交地址。否则页面可能正常显示，但提交后后端收不到数据。

1. 在 GitHub 上[创建自己的仓库副本](https://github.com/muomuomuoyu/FiscalEasy/fork)，将副本克隆到本机，运行 `git switch -c ui/rediseno` 新建分支。
2. 按第一节启动页面，用虚构数据检查电脑和手机布局。提交前运行 `git status`，确认只包含打算分享的文件。
3. 如果只改了模板和样式，可以执行以下命令。

```powershell
git add -- src/main/resources/templates src/main/resources/static
git commit -m "更新发票管理界面"
git push -u origin HEAD
```

4. 在 GitHub 上向 `muomuomuoyu/FiscalEasy` 的 `main` 分支发起合并请求，附上界面截图。下一轮修改前，先在 GitHub 同步副本，再在本地执行 `git switch main` 和 `git pull --ff-only`。

## 六、用接口演示发票读取和试算

保持服务运行，另开一个 PowerShell 窗口。先读取[发票样例文件](src/main/resources/datos/facturas.json)，再将第一张发票作为请求正文发送给同一接口。

```powershell
$api = 'http://127.0.0.1:8080/api/facturas'
$facturas = Invoke-RestMethod -Uri $api
$facturas
$cuerpo = $facturas[0] | ConvertTo-Json
Invoke-RestMethod -Uri $api -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($cuerpo))
```

| 请求 | 行为 |
|---|---|
| `GET /api/facturas` | 每次请求重新读取样例文件，返回发票数组。文件内容为 `[]` 时返回空数组 |
| `POST /api/facturas` | 接收单张发票的 JSON 对象，校验后返回税额、含税合计和是否待确认抵扣 |

第一张样例的预期响应如下。

```json
{"numero":"AULA-01","cuotaIva":21.00,"total":121.00,"deduccionPendiente":false}
```

将 `$facturas[0]` 换成 `$facturas[1]` 可试算第二张收票，含税合计为 55.00，`deduccionPendiente` 为 `true`。这两个接口都不会改写文件或把发票存入数据库。要保存发票，请走网页录入或导入确认流程。

需要演示文件内容变化时，先把样例复制到项目根目录，命名为 `ejemplos.json`。在第一节启动命令的最后一对引号内追加 ` --fiscaleasy.facturas-json=file:./ejemplos.json` 并重启。修改副本后再次发送 GET 即可看到变化。JSON 文件中不要写注释。

常见错误码包括 `400`（请求正文或字段有误）、`404`（找不到样例文件）、`409`（样例文件内容无效）、`415`（请求格式不受支持）和 `503`（文件暂时无法读取）。

## 七、使用 MariaDB 持久保存数据

只改界面时可以跳过本节。默认连接配置见 [application.properties](src/main/resources/application.properties)，地址为 `jdbc:mariadb://localhost:3306/fiscaleasy`，本地默认用户为 `root`，密码为空。启动时程序会检查表结构。

> **请先确认数据库实例。** [初始化脚本](sql/fiscaleasy.sql) 的第一条 SQL 会删除已存在的 `fiscaleasy` 数据库。只在独立、可丢弃的演示实例中使用。已有数据时请先备份，并按实际表结构选择迁移脚本。

- **新建演示库时**，在 XAMPP 中启动独立的 MariaDB 服务，确认连接的实例后，通过数据库客户端执行初始化脚本。脚本会创建纳税人、发票、导入原件和申报草稿四张表，并写入演示数据。
- **升级旧库时**，先选择已备份的目标库。如果还没有抵扣确认字段，先应用[迁移脚本 001](sql/migrations/001_confirmacion_deduccion.sql)。原有收票将等待重新确认。再按需应用[迁移脚本 002](sql/migrations/002_preparacion_iva.sql)，增加原件、供应商税号和草稿明细。旧草稿可以保留，需要逐笔明细时重新计算。

确认连接指向准备好的数据库，并停掉占用相同端口的预览服务，再运行下面的命令。

```powershell
.\mvnw.cmd spring-boot:run
```

## 八、读代码和运行测试

日常改代码主要看 [src](src/)。[pom.xml](pom.xml) 记录依赖和构建方式，`.mvn`、`mvnw` 和 `mvnw.cmd` 让不同电脑使用同一套 Maven。运行后出现的 `target` 存放编译产物和测试报告，修改源码请回到 `src`。

一个网页请求从 `controller` 进入，业务计算在 `service` 完成，`repository` 负责读写数据库，`model` 定义数据对象。建议先看一个完整的发票请求，再看导入和季度计算。

| 阅读顺序 | 重点 |
|---|---|
| [启动器](src/main/java/com/fiscaleasy/FiscalEasyApplication_启动器.java) | 找到 `main` 方法，了解项目从哪里启动 |
| [发票接口](src/main/java/com/fiscaleasy/controller/FacturasApi_发票接口.java) 和 [样例文件服务](src/main/java/com/fiscaleasy/service/FacturasJson_发票文件.java) | 跟踪 GET 如何读取文件、POST 如何接收请求正文并试算 |
| [发票服务](src/main/java/com/fiscaleasy/service/Facturas_发票服务.java) | 查看金额校验、逐票舍入、抵扣确认和查重 |
| [发票导入](src/main/java/com/fiscaleasy/service/importar/Importacion_发票导入.java) 和 [导入会话](src/main/java/com/fiscaleasy/service/importar/SesionImportacion_导入会话.java) | 查看预览、复核、一次性确认码和批量保存 |
| [下载控制器](src/main/java/com/fiscaleasy/controller/DescargasWeb_下载.java) 和 [网页异常处理](src/main/java/com/fiscaleasy/controller/ErroresWeb_网页异常.java) | 查看附件、页面内预览和错误提示如何返回浏览器 |
| [申报服务](src/main/java/com/fiscaleasy/service/Declaraciones_申报服务.java) 和 [表格导出](src/main/java/com/fiscaleasy/service/excel/Exportar_表格导出.java) | 查看季度汇总、历史明细和两种工作簿的生成过程 |
| [发票接口测试](src/test/java/com/fiscaleasy/TestFacturasJson_发票接口测试.java) | 了解怎样模拟请求并检查成功和失败的响应 |

代码文件使用 UTF-8。类名、业务方法和变量中的下划线后面是中文含义。例如 `@RequestParam("id") Long id_编号` 表示浏览器提交 `id`，Java 方法内部使用 `id_编号`。修改名称时保留接口参数、JSON 字段、数据库列名和框架约定的方法名。

在项目根目录运行全部自动化测试。

```powershell
.\mvnw.cmd test
```

测试使用 [H2 内存库配置](src/test/resources/application-test.properties)，覆盖发票接口、数据保存、季度计算、文件导入和导出。要运行依赖真实识别引擎的测试，请先设置第三节的 OCR 环境变量。
