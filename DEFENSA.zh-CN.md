# FiscalEasy 中文项目讲解与课堂答辩

在 IntelliJ IDEA 里预览[中西双语课堂讲解导航](./课堂讲解导航.md)。点蓝色编号，直接跳到本地源码的同号注释框。快速按一下 `Ctrl+Tab` 或点讲稿标签页，就能回来继续讲。

## 01　老师希望我们讲清什么

**FiscalEasy 帮西班牙自雇人士整理发票，算出季度增值税（IVA）草稿，并能解释每一笔金额的来源。** 假设一位设计师收到一张含税 30.25 欧元的发票，这笔钱能从当季增值税里全扣掉吗？

### 30 秒开场

> 我们做的是 FiscalEasy。一个自由设计师到了季末，可能还在翻发票、抄金额、找重复项。用我们的系统，他可以上传表格或扫描件，核对识别结果，自己确认每张收票能抵扣多少。系统算出季度差额，还能点回原件核对。我们希望帮他少做重复录入，把时间留给需要自己判断的地方。

### 12 月 11 日　从基础功能讲到用户价值

按课堂记录，Spring Boot、连接数据库、调用接口和增删改查属于基础能力。展示时还要回答下面几个问题。

| 课堂关注点 | 用 FiscalEasy 怎么讲 |
|---|---|
| 额外功能（Extra） | 一张发票跨了几页，程序会逐页读取文字或识别扫描图。用户能核对每个字段的来源页。 |
| 创新亮点（WOW Factor） | 故意留一张收票不确认。系统会指出是哪一张，补完后才能生成草稿。再从结果查回发票和原件。 |
| 用户价值（Value Proposition） | 自雇者能知道缺什么、为什么要补、最后的数字怎么算出来。 |
| 商业价值（Business Value） | 重复录入和临近截止时的返工都耗时。团队设想按月订阅，每月 20 欧元，付费意愿仍需验证。 |
| 表达与推介（Communication / Elevator Pitch） | 先用半分钟介绍用户和问题，再用两张票讲清软件帮了什么忙。 |

相较于把整批材料交给财税代理，项目让用户先自己整理日常资料，再把疑难项交给专业人员。与同类软件比较时，可以现场展示逐笔追溯，尚无依据声称功能独有或价格最低。

### 12 月 14 日　从界面讲到数据访问

老师还要看你能否亲自解释一条请求怎样进入 Java、怎样读文件或处理输入、怎样返回 JSON，以及出错时谁来处理。**能对着代码讲清楚自己用过的部分，包括 AI 辅助编写的部分，也是课堂要求。**

下文沿用项目核对表的编号。T 对应功能，A 对应架构，E 对应异常处理。OCR、AEAT 导出和定价由团队选择。Docker、JWT、指定数据库及 PUT、DELETE 未列为必做项。分值、提交平台、格式和截止日期仍待老师确认。

## 02　两张发票怎么算出 18.37 欧元

**先区分开票和收票。** 你给客户开票，发票上的 IVA 计入销项税。供应商给你开票，程序只扣除你确认可抵扣的那部分 IVA。下面用虚构数据演示程序算法。

### 在网页里走一遍

在 `Contribuyentes`（纳税人）新增 `Estudio Aula`，练习税号 `12345678Z`，活动填 `Diseño`，保留一般税制。在 `Facturas`（发票）给同一纳税人录入两张票。先让第二张保持未确认。

| 发票与日期 | 类型和交易方 | 不含税金额 × 税率 | 含税合计 |
|---|---|---|---|
| A-001 · 2026-11-02 | 开票 Expedida · Cliente | 100.00 × 21% = 21.00 | 121.00 |
| B-001 · 2026-11-03 | 收票 Recibida · Proveedor | 25.00 × 21% = 5.25 | 30.25 |

进入 `IVA trimestral`（季度增值税），选 2026 年第 4 季度，点击 `Calcular borrador`。若只剩 B-001 待确认，系统会打开这张票。选 `50 %`，勾选确认，点 `Guardar y calcular` 就能看草稿。

> 收票合计 30.25 欧元，其中 25.00 是不含税金额，5.25 才是 IVA。按演示比例计算，5.25 × 50% = 2.625，四舍五入为 2.63。季度差额为 **21.00 − 2.63 = 18.37 欧元**。

[发票服务](src/main/java/com/fiscaleasy/service/Facturas_发票服务.java)用 `BigDecimal` 做十进制运算，先逐票把税额和抵扣额按 `HALF_UP` 保留两位，再汇总。50% 只是示例。确认 0% 表示已决定不抵扣，空着未确认则会阻止生成草稿。

[期间校验](src/main/java/com/fiscaleasy/service/iva/Periodo_纳税期间.java)限定年份 1000 至 9999、季度 1 至 4。第 4 季度包括 10 月 1 日到 12 月 31 日。程序支持 4%、10%、21% 三档税率。

### 试算、保存和导出有什么区别

`Ver desglose` 只查看按税率分组的试算。`Calcular borrador` 通过 POST 保存一份新草稿。生成后自动打开草稿，点 `Ver Modelo 303` 看表单。展开 `Revisión manual` 看逐票明细、待核对项和规则。两种账簿从年初累计，准备包和 303 只看当季。

| 文件 | 取数范围 | 用途 |
|---|---|---|
| 内部准备包 XLSX | 保存时的季度快照 | 核对汇总、逐票明细、异常和规则 |
| 内部累计账簿 XLSX | 年初至季度末 | 分开查看开票和收票 |
| AEAT 账簿 XLSX | 2026 年初至季度末 | 按模板整理，补交易方税号、活动编码等 |
| Modelo 303 预览和 PDF | 2026 年当季有效快照 | 按栏号核对金额，ES 为西语，ES + ZH 在西语后加中文说明，仅供核对 |
| Modelo 303 文件 | 2026 年当季有效快照 | 补开发方税号等资料后生成 `.303` 文件 |

[AEAT 导出](src/main/java/com/fiscaleasy/service/iva/Aeat_税务导出.java)限程序支持的 2026 年一般税制、境内普通业务等条件。下载文件和标记 `Revisada`（已复核）都不会向西班牙税务局提交申报或缴款。具体限制见[中文使用说明第四节](README.zh-CN.md#四季度草稿和文件导出)。

## 03　老师问 GET 和 POST 时怎么讲

**Web Service 让客户端通过网络使用服务器的功能。** REST API 用路径标识资源，用 HTTP 方法表达操作。方法和路径一起确定端点（Endpoint）。响应里的状态码和正文告诉客户端处理结果。

### T01、T02　请求从哪里进入

[启动器](src/main/java/com/fiscaleasy/FiscalEasyApplication_启动器.java)用 `@SpringBootApplication` 开启自动配置和组件扫描。`main` 调用 `SpringApplication.run` 启动服务。打开[发票接口控制器](src/main/java/com/fiscaleasy/controller/FacturasApi_发票接口.java)，从类名上方往下读。

| 注解 | 在这段程序里的作用 |
|---|---|
| `@RestController` | 方法返回的对象直接写入 HTTP 响应正文，这里用 JSON 表示。 |
| `@RequestMapping` | 给整个类设置公共路径 `/api/facturas` 和响应格式。 |
| `@GetMapping` | 将 GET 请求交给 `listar_读取发票列表`。 |
| `@PostMapping` | 将 POST 请求交给 `calcular_试算发票`，要求正文为 JSON。 |
| `@RequestBody` | 将请求正文中的一张发票转为 Java 输入对象。 |

### T03　GET /api/facturas 读的是哪个文件

[发票文件服务](src/main/java/com/fiscaleasy/service/FacturasJson_发票文件.java)每次请求都打开服务器配置的资源，默认是 [datos/facturas.json](src/main/resources/datos/facturas.json)。Jackson 把数组读成 `List<Entrada_发票输入>`。服务逐条试算以校验数据，最后返回输入列表。离开 `try` 代码块时，Java 自动关闭输入流。

### T04、T05　POST /api/facturas 如何生成 JSON

把 GET 返回的第一项作为请求正文，`Content-Type` 设为 `application/json`。这里发送一个对象，代表一张发票。

```json
{
  "numero": "AULA-01", "tipo": "EXPEDIDA", "fecha": "2026-11-02",
  "contraparte": "Cliente de ejemplo", "baseImponible": 100, "tipoIva": 21
}
```

Jackson 把 JSON 读成六个字段的 Java 对象，叫反序列化。服务创建临时发票，调用 `prepararParaGuardar_校验并计算`。Spring 再用 Jackson 把四个结果字段写成 JSON，叫序列化。

```json
{"numero":"AULA-01","cuotaIva":21.00,"total":121.00,"deduccionPendiente":false}
```

**为什么 POST 后网页里找不到 AULA-01？** 这个端点只返回试算结果，没有调用仓库的 `save`，也不改写样例文件。老师允许 JSON 或 XML 二选一，这里用 JSON 完成读取与生成，无需加入 XML 示例中的 DOM 或 NodeList。

## 04　从保存按钮追到数据库

**一个 Spring Boot 应用有两类入口。** JSON 接口给程序调用，网页给人操作。两者共用 Java 的发票计算规则。API 读取样例或返回试算，网页通过数据库查询和保存业务记录。

### A01　用一次保存说明分层架构

| 在哪里看 | 用户点下 Guardar Factura 后发生了什么 |
|---|---|
| [网页模板](src/main/resources/templates/facturas_发票.html) | Thymeleaf 把数据渲染成 HTML。浏览器将表单 POST 到 `/facturas/guardar`。JavaScript 提供即时预览。 |
| [控制器 Controller](src/main/java/com/fiscaleasy/controller/FacturasWeb_发票.java) | `@RequestParam` 接收表单字段，把纳税人编号和发票对象一起交给服务。保存后重定向到列表页。 |
| [业务层 Service](src/main/java/com/fiscaleasy/service/Facturas_发票服务.java) | `guardar_保存发票` 在事务中查找并锁定纳税人，校验发票、重新计算金额、排查重复，最后调用 `save`。 |
| [仓库 Repository](src/main/java/com/fiscaleasy/repository/FacturaRepo_发票.java) | Spring Data JPA 提供保存和查询方法。Hibernate 把实体的变化转换成数据库操作。 |
| [数据库表](sql/fiscaleasy.sql) | 平时用 MariaDB 持久保存。演示用 H2 内存库，同一套 Java 代码可以在独立的数据上运行。 |

网页采用 MVC。模型承载数据，视图负责显示，控制器协调请求。`@Controller` 常返回模板名或重定向地址，`@RestController` 直接返回数据。**两条路径都在服务端校验金额。**

如果老师问为什么发票多了也不用逐张查询纳税人，可以打开 `FacturaRepo` 的 `listar_筛选发票`。`join fetch` 让数据库一次取回发票及其纳税人。整页另查一次纳税人名单供下拉框使用，原件只在查看来源或下载时读取。

[下载控制器](src/main/java/com/fiscaleasy/controller/DescargasWeb_下载.java)统一处理文件名、格式和缓存。[网页异常处理](src/main/java/com/fiscaleasy/controller/ErroresWeb_网页异常.java)用 `@ControllerAdvice` 处理错误。下载时，无效税号返回 400，找不到原件返回 404，草稿过期返回 409。表单提交失败时把提示带回页面，发票 API 保留 JSON 错误响应。

### A02　为什么把输入、结果和实体分开

`Entrada_发票输入` 和 `Resultado_试算结果` 是两个 Java `record`，分别约定接口收什么、回什么。[Factura_发票](src/main/java/com/fiscaleasy/model/Factura_发票.java)是有独立编号的实体。它把“是否收票”“是否待确认”封装成方法，调用方可以复用这些判断。

| 数据表 | 存放什么，如何关联 |
|---|---|
| `contribuyente` | 纳税人。税号 NIF 唯一，一名纳税人可以有多张发票和多份草稿。 |
| `factura` | 单张开票或收票的金额、抵扣状态和所属纳税人。手工票可以没有原件。 |
| `documento_importado` | 文件内容和 SHA-256 指纹。同一批发票可以共用一份原件。 |
| `declaracion` | 某人某季度的草稿、汇总金额、复核状态和保存时的 JSON 快照。 |

### A03、A04　为什么分模块，谁能接触数据

构造器列出每个类需要的组件，由 Spring 创建并传入，这叫依赖注入。要换样例文件，只改服务端配置。要改金额舍入，先看共享发票服务。客户端通过 HTTP 请求数据，无需拿到数据库密码或指定服务器文件路径。这种资源隔离仍需要配合账号和权限控制，才能用于多用户线上服务。

## 05　遇到错误，程序怎么处理

**E01 要求区分具体错误，E02 要求把错误交给能处理它的那一层。** 同样是 JSON 少了一个括号，错误发生在用户提交的正文里，和发生在服务器文件里，处理办法不同。

### 谁应该修正数据

| 场景 | HTTP 结果 | 怎样解释 |
|---|---|---|
| GET 读到 `[]` | 200 | 数组合法，只是没有记录。服务返回空数组。 |
| POST 发来残缺 JSON 或税率 18% | 400 | 请求格式或业务字段有误，客户端需要改输入。 |
| GET 找不到样例文件 | 404 | 检查服务器配置的资源路径。 |
| GET 读到 `[` 或 `[null]` | 409 | 项目约定用 409 表示样例文件内容无效。 |
| POST 用 `text/plain` | 415 | Spring 要求正文格式为 `application/json`。 |
| GET 访问文件时发生其他 I/O 错误 | 503 | 文件暂时无法读取，检查文件占用或访问权限。 |

[文件服务](src/main/java/com/fiscaleasy/service/FacturasJson_发票文件.java)能判断是文件内容无效，就把解析或校验异常连同原始原因包装成 `IllegalStateException`。文件打开失败则向上传递 `IOException`。[接口控制器](src/main/java/com/fiscaleasy/controller/FacturasApi_发票接口.java)用 `@ExceptionHandler` 转成相应状态码和错误消息。这样调用者可以决定改请求还是检查服务端。

### 导入时为什么要确认两次

**第一次确认的是发票内容。** 在 ② `Facturas → Importar facturas` 里，Apache POI 读取固定模板 XLSX，PDFBox 提取 PDF 文字，扫描页调用本机 Tesseract。一个 PDF 对应一张发票，最多五页。预览标出缺项、来源行或页码，PDF 识别冲突可以手工修正。

[导入服务](src/main/java/com/fiscaleasy/service/importar/Importacion_发票导入.java)检查文件内及库内的重复项。对同一纳税人，开票按票号查重，忽略大小写。同号收票要同时保留，必须有两个不同的供应商税号。

[导入会话](src/main/java/com/fiscaleasy/service/importar/SesionImportacion_导入会话.java)用 `@SessionScope` 隔离不同浏览器的预览。点 `Importar y calcular` 后，同季且无异常的文件可以直接入账。想先核对就展开 `Revisar antes de guardar`，预览后再确认。两条路径都会在服务器上核对一次性确认码，在事务中锁定纳税人，再次查重并保存发票和原件。即使两人同时操作，也能防止重复入账。中途出错会回滚，避免只保存半批。

**第二次确认的是抵扣比例。** 发票识别正确，也不能据此推断支出能抵扣多少。[申报服务](src/main/java/com/fiscaleasy/service/Declaraciones_申报服务.java)遇到未确认收票会将待处理的票号交给页面，空季度也不生成草稿。手工票缺原件则列入核对提示，仍可参与内部计算。

### 为什么只改票号也要重算

[快照](src/main/java/com/fiscaleasy/service/iva/Preparacion_申报快照.java)保存当时的逐票输入、原件信息、核对项和规则 `IVA-INTERNO-1`。把 B-001 改成 B-002，金额相同，依据已经变了。重新打开旧草稿会显示 `Desactualizado`，仍可查看历史明细，但复核和 AEAT 下载需要新的有效草稿。

## 06　五分钟课堂演示

### 上课前　用文件副本和内存库做演示

准备 JDK 17，在项目根目录打开 PowerShell。以下命令使用 H2 内存库，复制练习文件到 `target`。服务只在本机监听，停止后练习数据清空。首次运行需下载依赖。

```powershell
New-Item -ItemType Directory -Force target | Out-Null
Copy-Item src/main/resources/datos/facturas.json target/aula-demo.json
$op = '--server.address=127.0.0.1 --server.port=48756'
$op += ' --fiscaleasy.facturas-json=file:./target/aula-demo.json'
.\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.profiles=test" `
    "-Dspring-boot.run.arguments=$op"
```

### 0:00 到 2:00　先讲用户，再讲 API

用第 1 节的开场白。保持服务运行，在项目根目录另开 PowerShell，执行下面的代码。先展示 GET 的两条记录，再逐张 POST。

```powershell
$api = 'http://127.0.0.1:48756/api/facturas'
$lista = Invoke-RestMethod $api
$lista | Format-Table numero,tipo,baseImponible,tipoIva
function ProbarFactura($f) {
    $json = $f | ConvertTo-Json
    Invoke-RestMethod $api -Method Post -ContentType 'application/json' -Body $json
}
ProbarFactura $lista[0]
ProbarFactura $lista[1]
```

AULA-01 合计 121.00。**接口自带的 AULA-02 是另一张收票**，税基 50、税率 10%，合计 55.00，`deduccionPendiente` 为 `true`。打开 [发票网页](http://127.0.0.1:48756/facturas)，两张样例都没有入账。

### 2:00 到 3:00　证明文件真的被读取

只编辑 `target/aula-demo.json`。在第二个窗口用 `curl.exe -i $api` 反复查询。保存为 `[]` 得到 200 和空数组，改成 `[` 得到 409。再执行开头的 `Copy-Item` 恢复副本。先运行 `$lista[0].tipoIva = 18`，再运行 `ProbarFactura $lista[0]`，展示 400，说明这次该改请求。

### 3:00 到 5:00　解释结果，再回答追问

照第 2 节演示未确认、确认 50%、得到 18.37，再只改票号并重开旧草稿。指给老师看，原票号仍保存在快照中。结束时在第一个窗口按 `Ctrl+C`。

**自测**　关掉讲稿，能否从 `@RequestBody` 讲到 JSON 响应，从网页保存讲到 `save`，再说出 400 和 409 的区别？[自动化测试](src/test/java/com/fiscaleasy/)还会核对税号校验字符、列表查询次数、缺失原件和 303 文件栏位。

依据为 2026 年 12 月 11 日、14 日的课堂记录和 [本项目源码](src/main/java/com/fiscaleasy/)。核对日期为 2026 年 12 月 18 日。
