// 西语始终在前，中文仅作注释 | Las notas no cambian valores, importes ni archivos para la AEAT.
const traducir = (() => {
    const notas = {
        "Idioma": "语言", "Español": "西班牙语", "Español con notas en chino": "西语加中文注释", "Ir al contenido": "跳到正文",
        "Navegación principal": "主导航", "Régimen general": "一般税制",
        "Elige a quién pertenecen las facturas o añade un titular.": "选择记账对象，第一次使用请先建档。",
        "Importa un archivo o registra una factura a mano.": "上传文件或手动录入发票，任选一种。",
        "Confirmar e importar": "确认并导入", "Revisar datos de la factura": "检查发票信息",
        "¿Qué porcentaje puedes deducir?": "这张发票能抵扣多少？",
        "Guardar y calcular": "保存并计算", "Revisar antes de guardar": "保存前手动检查",
        "Elige el trimestre y abre el borrador para ver el resultado.": "选好季度，点击计算即可查看草稿。",
        "Elige un archivo. Si hay dudas, te pediremos que lo revises.": "选择文件，遇到问题时会提示你核对。",
        "Importar y calcular": "导入并计算", "Tipo de factura PDF": "PDF 发票类型",
        "PDF o Excel (.xlsx)": "选择发票文件", "1 MB · PDF de hasta 5 páginas o Excel de hasta 200 filas.": "限 1 MB，PDF 最多 5 页，Excel 最多 200 行。",
        "Guarda las facturas válidas del mismo trimestre y abre el borrador. Las compras requieren confirmar la deducción.": "同一季度的发票全部通过校验后自动入账并打开草稿。收票仍须确认抵扣比例。",
        "Hay varios trimestres. Confirma la importación y elige cuál calcular.": "文件包含多个季度，请确认导入后选择要计算的季度。",
        "Avisos": "提醒", "Ver Modelo 303": "查看 303 表单", "Revisión manual": "手动检查",
        "Editar": "编辑", "Eliminar": "删除", "Guardar": "保存", "Actualizar": "更新", "Cancelar": "取消",
        "Acciones": "操作", "¿Seguro que quieres eliminar este registro?": "确定删除这条记录吗？", "Contribuyente": "纳税人",
        "Contribuyentes": "纳税人", "Todos los contribuyentes": "全部纳税人", "Selecciona": "请选择",
        "Accede a las facturas y al IVA de cada contribuyente.": "查看各纳税人的发票和增值税。", "Registrados": "已登记",
        "Tabla de contribuyentes": "纳税人列表", "Nombre": "名称", "Actividad y régimen": "业务和税制",
        "Correo electrónico": "电子邮箱", "No hay contribuyentes registrados.": "暂无纳税人。", "NIF": "税号",
        "Ej: B12345674": "税号示例", "Nombre / Razón social": "姓名或企业名称", "Actividad": "业务",
        "Régimen fiscal": "税制", "Añadir contribuyente": "添加纳税人", "Editar contribuyente": "编辑纳税人",
        "Ir a la edición": "前往编辑", "IVA": "增值税", "IVA trimestral": "季度增值税",
        "Consulta el trimestre y prepara el borrador interno del modelo 303.": "查看季度数据并生成 303 内部草稿。",
        "Ver historial": "查看历史", "Ver las facturas del trimestre": "查看本季度发票", "Período de trabajo": "申报期间",
        "Añade un contribuyente para consultar el IVA.": "请先添加纳税人。", "Ejercicio": "年度", "Trimestre": "季度",
        "Todos": "全部", "Todos los trimestres": "所有季度", "1T · Ene a mar": "第一季度 1–3 月",
        "2T · Abr a jun": "第二季度 4–6 月", "3T · Jul a sep": "第三季度 7–9 月", "4T · Oct a dic": "第四季度 10–12 月",
        "Ver desglose": "查看明细", "Calcular borrador": "计算草稿", "Libros internos acumulados": "内部累计账簿",
        "Resumen de IVA": "增值税汇总", "IVA devengado": "销项税", "IVA deducible": "可抵扣进项税",
        "Resultado estimado": "预计结果",
        "Resultado estimado negativo. Revisa este borrador antes de decidir cómo tratar el saldo.": "预计差额为负，请复核后再决定如何处理余额。",
        "Desglose por tipo de IVA": "按税率汇总", "Devengado": "销项税", "Deducible": "可抵扣税额",
        "Tabla de desglose por tipo de IVA": "税率明细表", "Tipo IVA": "增值税税率", "Base expedida": "销项税基",
        "Base recibida": "进项税基", "Historial de borradores": "草稿历史",
        "Tabla del historial de borradores": "历史草稿列表", "Período": "期间", "Resultado": "结果", "Estado": "状态",
        "Preparación": "申报明细", "Preparación · 303": "申报明细", "Borrador": "草稿", "Revisada": "已复核",
        "Revisar": "复核", "Libros internos": "内部账簿", "Recalcula para guardar el detalle.": "请重新计算以保存明细。",
        "No hay declaraciones guardadas.": "暂无已保存的申报。", "Facturas": "发票",
        "Consulta importes, originales y deducciones pendientes.": "查看金额、原件和待确认的抵扣。",
        "Importar facturas": "导入发票", "Registro manual": "手动录入", "Filtrar facturas": "筛选发票",
        "Aplicar filtros": "应用筛选", "Registro": "发票记录", "Tabla del registro de facturas": "发票列表",
        "Factura": "发票", "Tipo": "类型", "Contraparte": "交易对方", "Base": "税基", "Total": "合计", "Expedida": "开票",
        "Recibida": "收票", "EXPEDIDA": "开票", "RECIBIDA": "收票", "Pendiente": "待确认",
        "Pendiente de confirmar": "待确认", "Origen": "来源",
        "No hay facturas registradas para este filtro.": "没有符合条件的发票。", "Número": "发票号",
        "Ej: F-2026-020": "发票号示例", "Fecha": "日期", "Cliente / Proveedor": "客户或供应商",
        "NIF/ID fiscal del proveedor": "供应商税号", "Opcional. Solo se usa en facturas recibidas.": "选填，仅用于收票。",
        "% Deducible": "抵扣比例", "Solo se aplica a facturas RECIBIDA": "仅用于收票", "Descripción": "说明",
        "Confirmo el porcentaje deducible de esta factura recibida": "我确认这张收票的抵扣比例",
        "Confirma el porcentaje para calcular. Si no deduces nada, confirma un 0 %.": "勾选确认后才能计算。不抵扣时请确认 0%。", "Cuota IVA": "增值税额",
        "Cuota deducible": "可抵扣税额", "Total estimado": "预计总额", "Editar factura": "编辑发票",
        "Registrar factura manualmente": "手动录入发票", "Actualizar Factura": "更新发票", "Guardar Factura": "保存发票",
        "Sube un XLSX o un PDF. Revisa los datos antes de guardar.": "上传 XLSX 或 PDF，保存前请核对。",
        "Subir otro archivo": "上传其他文件", "Ver facturas": "查看发票", "Registra un contribuyente": "登记纳税人",
        "para empezar.": "后即可开始。", "Lote XLSX": "批量导入",
        "Rellena la plantilla para un solo contribuyente. Hasta 200 filas y 1 MB.": "每个模板只填一位纳税人，最多 200 行、1 MB。",
        "Descargar plantilla XLSX": "下载模板", "Archivo XLSX": "电子表格", "Previsualizar": "预览",
        "Factura en PDF": "PDF 发票",
        "Una factura de hasta 5 páginas y 1 MB. OCR en español para páginas escaneadas.": "限一张发票，最多 5 页、1 MB。扫描页使用西语识别。",
        "El modelo 303 solo está disponible para borradores de 2026 en régimen general.": "仅支持 2026 年一般税制的 303 草稿。",
        "Archivo PDF": "PDF 文件", "Usar OCR aunque el PDF tenga texto": "即使已有文字也使用扫描识别", "Leer PDF": "读取 PDF",
        "Procesando documento...": "正在处理文件", "Revisión del PDF": "核对 PDF", "DD/MM/AAAA": "日/月/年",
        "Base imponible": "计税基数", "Descripción (opcional)": "说明，选填",
        "NIF/ID fiscal del proveedor (opcional)": "供应商税号，选填", "Validar datos del PDF": "校验 PDF 数据",
        "Previsualización": "预览", "Lista para confirmar": "可以确认", "Con incidencias": "存在问题",
        "Revisa las facturas y confirma para guardarlas.": "核对后确认保存。",
        "Corrige las incidencias en el archivo y vuelve a subirlo.": "请在原文件中修正问题并重新上传。",
        "Las facturas recibidas quedarán pendientes de confirmar su deducción.": "收票入库后仍需确认抵扣。",
        "Tabla de previsualización": "导入预览表", "Fila XLSX": "表格行号", "Incidencias": "问题",
        "Sin incidencias": "无异常", "Confirmar importación": "确认导入", "Volver a editar": "返回编辑",
        "Origen de la factura": "发票来源", "Volver a facturas": "返回发票", "Descargar original": "下载原件",
        "Archivo y procedencia": "文件和来源", "Archivo original": "原始文件", "Huella SHA-256": "文件指纹",
        "Origen registrado al importar": "导入时记录的来源", "Introducido manualmente": "手动填写",
        "Preparación del IVA": "增值税申报准备", "Volver al trimestre": "返回季度申报",
        "Borrador interno de IVA": "增值税内部草稿", "Descargar preparación XLSX": "下载内部准备表",
        "Desactualizado.": "已过期",
        "Esta copia conserva los datos del cálculo anterior. Calcula un nuevo borrador para revisar el trimestre.": "这里保留了上次计算的数据，请重新计算本季度草稿。",
        "Resultado del borrador": "草稿结果", "Modelo 303": "增值税申报表", "Descargar PDF": "下载 PDF",
        "Solo régimen general trimestral, operaciones interiores corrientes y deducciones en el mismo trimestre. El PDF es un borrador sin validez para presentar.": "仅适用于一般税制下按季申报的境内普通业务和当季抵扣。PDF 仅供核对，不能用来申报。",
        "Validar archivos en la sede de la AEAT": "前往税务局校验文件", "Ampliar borrador": "放大草稿",
        "Vista previa del modelo 303": "303 表预览",
        "No se pudo cargar el borrador. Actualiza la página.": "草稿加载失败，请刷新页面。",
        "Archivo .303 para la AEAT": "税务局导入文件", "NIF del desarrollador del programa": "软件开发者税号",
        "Confirmo declaración ordinaria, 100 % Estado, con obligación de presentar el 390, sin SII, regímenes especiales, prorrata, concurso, bienes de inversión, saldos previos ni otros ajustes. Resultado": "我确认属于普通申报，100% 归国家，须报 390，无 SII、特殊税制、比例分摊、破产程序、投资资产、以前余额及其他调整。结果",
        "a ingresar sin domiciliación": "应缴款，无自动扣款", "a compensar": "留抵下期", "cero": "零",
        "Descargar Modelo 303 (.303)": "下载申报数据", "Libros AEAT XLSX · desde enero": "税务局账簿，从一月累计",
        "Actividad y epígrafe IAE (A03, A04 o A05)": "业务和 IAE 分类代码", "Ej. A036533": "代码示例",
        "Cliente o proveedor": "客户或供应商", "NIF español": "西班牙税号", "Recepción": "收票日期",
        "Confirmo una actividad, facturas completas F1, operaciones en la fecha de expedición, sin inversión del sujeto pasivo ni recargo. He revisado las fechas de recepción.": "我确认只有一项业务，均为完整 F1 发票，交易日与开票日相同，无反向征税或附加税，并已核对收票日期。",
        "Descargar libros AEAT": "下载税务局账簿", "Facturas del cálculo": "参与计算的发票",
        "Tabla de facturas del cálculo": "参与计算的发票列表", "Fecha y tipo": "日期和类型", "Base y tipo": "税基和税率",
        "% deducible": "抵扣比例", "Original al importar": "导入原件", "Sin archivo": "无原件",
        "Avisos al calcular": "计算提醒", "Sin avisos en el momento del cálculo.": "计算时没有异常。",
        "Cálculo trimestral interno con los tipos 4 %, 10 % y 21 %.": "按 4%、10%、21% 三档税率计算。",
        "Cuota IVA = base × tipo / 100. Las expedidas aportan su cuota al IVA devengado.": "税额等于税基乘以税率，开票税额计入销项税。",
        "Cuota deducible = cuota IVA × porcentaje confirmado / 100. Las recibidas aportan su cuota deducible.": "收票税额乘以已确认的抵扣比例，计入可抵扣进项税。",
        "Resultado = suma del IVA devengado − suma del IVA deducible.": "结果等于销项税合计减去可抵扣进项税合计。",
        "Cuotas de cada factura redondeadas a dos decimales (HALF_UP) antes de sumar.": "逐张发票四舍五入到两位小数，再求和。",
        "Sin original archivado. Comprueba el justificante.": "未保存原件，请核对凭证。",
        "Falta el ID fiscal del proveedor.": "缺少供应商税号。",
        "Deducción parcial confirmada. Conserva su justificación.": "已确认部分抵扣，请保留依据。",
        "Resultado negativo. Revisa el tratamiento antes de presentar.": "结果为负，申报前请核对处理方式。",
        "Contribuyente guardado correctamente.": "纳税人已保存。", "Contribuyente eliminado.": "纳税人已删除。",
        "Contribuyente no encontrado.": "找不到纳税人。",
        "El carácter de control del NIF no es válido.": "税号的校验字符不正确。",
        "Documento no encontrado.": "找不到原件。",
        "Formato de NIF no válido (ej: 12345678Z o B12345674).": "税号格式有误，请参考示例。",
        "Ya existe un contribuyente con ese NIF.": "该税号已登记。", "Factura guardada correctamente.": "发票已保存。",
        "Factura eliminada.": "发票已删除。", "Factura no encontrada.": "找不到发票。",
        "La factura importada debe conservar el contribuyente de su original.": "导入发票的纳税人须与原件一致。",
        "El tipo debe ser EXPEDIDA o RECIBIDA.": "请选择开票或收票。",
        "Indica un número de factura de hasta 40 caracteres.": "请填写发票号，最多 40 个字符。",
        "La fecha es obligatoria.": "日期必填。",
        "Indica un cliente o proveedor de hasta 120 caracteres.": "请填写客户或供应商，最多 120 个字符。",
        "La base imponible debe ser mayor que cero.": "税基须大于零。",
        "El tipo de IVA debe ser 4%, 10% o 21%.": "税率须为 4%、10% 或 21%。",
        "La base o el total de la factura está fuera del rango admitido.": "税基或总额超出范围。",
        "Indica el porcentaje deducible que quieres confirmar.": "请填写要确认的抵扣比例。",
        "El porcentaje deducible debe estar entre 0% y 100%.": "抵扣比例应在 0% 至 100% 之间。",
        "NIF/ID fiscal del proveedor: usa entre 3 y 20 letras o números.": "供应商税号须为 3 至 20 位字母或数字。",
        "Borrador interno de IVA calculado y guardado.": "已计算并保存增值税草稿。",
        "Declaración marcada como REVISADA.": "申报已标记为已复核。", "Declaración eliminada.": "申报已删除。",
        "El ejercicio debe estar entre 1000 y 9999.": "年度须在 1000 至 9999 之间。",
        "El trimestre debe estar entre 1 y 4.": "季度须为 1 至 4。",
        "No hay facturas registradas para este trimestre.": "本季度暂无发票。",
        "No se pudo guardar el detalle del borrador.": "无法保存草稿明细。",
        "Este borrador anterior no tiene detalle guardado. Calcula un nuevo borrador.": "旧草稿没有明细，请重新计算。",
        "El detalle del borrador está incompleto. Calcula un nuevo borrador.": "草稿明细不完整，请重新计算。",
        "No se pudo leer el detalle del borrador.": "无法读取草稿明细。", "Borrador no encontrado.": "找不到草稿。",
        "Los datos del borrador han cambiado. Calcula un nuevo borrador.": "数据已变更，请重新计算。",
        "Revisa el nombre fiscal del titular (hasta 80 caracteres latinos).": "请核对纳税人名称，限 80 个拉丁字符。",
        "Tipo de IVA no admitido.": "不支持该增值税税率。", "No se pudo leer el archivo subido.": "无法读取上传文件。",
        "No se pudo leer el PDF subido.": "无法读取上传的 PDF。",
        "La revisión ya no está disponible. Vuelve a subir el PDF.": "复核已失效，请重新上传 PDF。",
        "La previsualización ya no está disponible. Vuelve a subir el archivo.": "预览已失效，请重新上传。",
        "Selecciona si la factura PDF es expedida o recibida.": "请选择 PDF 属于开票还是收票。",
        "Corrige las incidencias del archivo y vuelve a previsualizarlo.": "请修正文件中的问题并重新预览。",
        "Número repetido en el archivo para este tipo de factura.": "文件中同类型发票号码重复。",
        "Ya existe en FiscalEasy para este contribuyente y tipo de factura.": "此纳税人已有同类型同号发票。",
        "El archivo supera el límite de 1 MB.": "文件超过 1 MB。",
        "El archivo XLSX debe ocupar entre 1 byte y 1 MB.": "表格不能为空或超过 1 MB。",
        "La plantilla no contiene facturas.": "模板中没有发票。",
        "El XLSX contiene demasiadas entradas.": "表格文件条目过多。",
        "El XLSX supera el límite de tamaño descomprimido.": "表格解压后过大。",
        "Usa la plantilla XLSX con una única hoja llamada Facturas.": "请使用仅有一张名为 Facturas 的工作表的模板。",
        "Las cabeceras no coinciden con la plantilla de FiscalEasy.": "表头与模板不符。",
        "La plantilla no admite columnas adicionales.": "模板不允许额外列。",
        "La plantilla admite hasta 200 filas de datos.": "最多 200 行数据。",
        "La fila contiene datos fuera de las columnas de la plantilla.": "该行有模板列范围以外的数据。",
        "No se pudo leer el archivo. Descarga y rellena la plantilla XLSX.": "无法读取文件，请下载并填写模板。",
        "tipo: indica EXPEDIDA o RECIBIDA.": "类型请填 EXPEDIDA 或 RECIBIDA。",
        "base_imponible: usa un importe con hasta dos decimales.": "税基最多保留两位小数。",
        "fecha: usa una fecha válida de Excel o AAAA-MM-DD (ejercicio 1000 a 9999).": "使用 Excel 日期或年-月-日，年份范围 1000 至 9999。",
        "fecha: usa una fecha válida en DD/MM/AAAA o AAAA-MM-DD (ejercicio 1000 a 9999).": "日期应为日/月/年或年-月-日，年份范围 1000 至 9999。",
        "base imponible: usa un importe con hasta dos decimales. Si hay dudas, quita el separador de miles.": "税基最多两位小数，必要时去掉千位分隔符。",
        "tipo de IVA: indica 4, 10 o 21.": "税率请填 4、10 或 21。",
        "Selecciona un documento PDF válido de hasta 1 MB.": "请选择不超过 1 MB 的有效 PDF。",
        "El PDF está protegido. Usa una copia sin protección.": "PDF 已加密，请使用未加密的副本。",
        "Sube una sola factura en un PDF de hasta 5 páginas.": "每个 PDF 限一张发票，最多 5 页。",
        "El PDF no contiene texto extraíble. Usa un escaneo legible o registra la factura manualmente.": "没有可提取的文字，请上传清晰扫描件或手动录入。",
        "No se pudo leer el PDF. Comprueba que el archivo se abre.": "无法读取 PDF，请确认文件能正常打开。",
        "Datos propuestos por OCR. Comprueba todos los campos con tu factura antes de confirmar.": "数据来自扫描识别，确认前请逐项核对原件。",
        "el OCR no encontró texto. Comprueba el original.": "没有识别到文字，请核对原件。",
        "La página contiene demasiado texto para esta importación.": "本页文字超出导入限制。",
        "Hay otro OCR en curso. Vuelve a intentarlo en unos segundos.": "正在识别其他文件，请稍后重试。",
        "La página es demasiado grande para el OCR. Usa un escaneo A4 o similar.": "页面过大，请使用 A4 或相近尺寸的扫描件。",
        "No se pudo preparar la página escaneada para el OCR.": "无法处理该扫描页。",
        "El OCR tardó demasiado. Usa un escaneo más claro o registra los datos manualmente.": "识别超时，请上传清晰扫描件或手动录入。",
        "No se pudo leer el escaneo con OCR. Comprueba el idioma español de Tesseract.": "识别失败，请检查 Tesseract 西语包。",
        "Se interrumpió el OCR. Vuelve a intentarlo.": "识别中断，请重试。",
        "No se pudo obtener el resultado del OCR.": "无法获取识别结果。",
        "El OCR local no está disponible. Configura Tesseract o registra la factura manualmente.": "本机识别不可用，请配置 Tesseract 或手动录入。",
        "Seleccionar archivo": "选择文件", "Sin archivo seleccionado": "未选择文件", "Completa este campo.": "请填写此项。",
        "Revisa el valor de este campo.": "请核对此项的值或格式。", "Marca esta casilla para continuar.": "请勾选后再继续。",
        "Selecciona una opción.": "请选择一项。", "Selecciona un archivo.": "请选择文件。",
        "Se requiere un borrador vigente de 2026 en régimen general.": "需要一般税制下有效的 2026 年草稿。",
        "Confirma las condiciones.": "请确认适用条件。", "Revisa la actividad y el epígrafe IAE.": "请核对业务和 IAE 分类代码。",
        "Importe fuera de rango para el 303.": "金额超出 303 文件支持的范围。", "El libro supera 4 MB.": "账簿超过 4 MB。",
        "No se pudo generar el libro AEAT.": "无法生成税务局账簿。",
        "No se pudo descargar el archivo. Actualiza la página e inténtalo de nuevo.": "无法下载，请刷新页面后重试。",
    };

    // 保留动态编号和金额 | Conserva las referencias del documento y los importes.
    function nota(es) {
        const clave = es.replace(/\s+· FiscalEasy$| \(€\)$| \(%\)$| \(\d+\)$|^.* · (?=EXPEDIDA$|RECIBIDA$)/, "");
        if (typeof notas[clave] === "string") return notas[clave];
        const aviso = es.split(" · ").at(-1);
        if (aviso.endsWith(".") && typeof notas[aviso] === "string") return notas[aviso];
        if (/^Falta la fecha de recepción de |^Revisa la recepción de /.test(es)) return "请核对收票日期，须在同一季度内";
        if (/^Revisa el tipo, nombre o número de /.test(es)) return "请核对发票类型、名称或编号";
        if (/^Selecciona un archivo /.test(es)) return "请选择对应格式的文件";
        if (es.endsWith("Vuelve a previsualizarlo.")) return "本批次未保存，请重新预览";
        if (/^\d+ facturas?$/.test(es)) return "发票数";
        if (/^\d+ contribuyentes?$/.test(es)) return "纳税人数";
        if (/^IVA \d+%$/.test(es)) return "税率";
        if (/^Titular · /.test(es)) return "纳税人";
        if (/^Confirmar deducción · /.test(es)) return "确认抵扣";
        if (/^Reglas aplicadas · /.test(es)) return "计算规则";
        if (/^Previsualización · /.test(es)) return "导入预览";
        if (/^ID fiscal: |^NIF de /.test(es)) return "税号";
        if (/^Recepción de /.test(es)) return "收票日期";
        if (/^Facturas importadas:/.test(es)) return "已导入发票数";
        if (/^Confirma el porcentaje deducible de/.test(es)) return "请先确认收票的抵扣比例";
        if (/^Ya existe una factura /.test(es)) return "该纳税人已有同号发票";
        if (/^Revisa la factura /.test(es)) return "请核对超出草稿适用范围的发票";
        if (/^Facturas · fila /.test(es)) return "表格来源行";
        if (/ · Factura (recibida|expedida) ·/.test(es)) return es.includes("· Factura recibida") ? "收票及页数" : "开票及页数";
        if (/^Página \d+: /.test(es)) return notas[es.replace(/^Página \d+: /, "")] || "请检查这一页";
        if (/^Página \d+ /.test(es)) return es.replace(/página (\d+) \((OCR|texto)\)/gi, (_, n, tipo) =>
            "第 " + n + " 页·" + (tipo === "OCR" ? "扫描识别" : "文本"));
        if (/: obligatorio\.$/.test(es)) return "必填";
        if (/: máximo /.test(es)) return "超过字符数上限";
        if (/: usa texto/.test(es)) return "请使用文本";
        if (/: usa un número/.test(es)) return "数字请勿使用千位分隔符";
        if (/: no se admiten fórmulas/.test(es)) return "不接受公式";
        if (/: se encontraron varios valores/.test(es)) return "检测到多个值，请核对发票";
        if (/: rellena el dato/.test(es)) return "请按发票补填";
    }

    // ┌─ D16d · 在西语后附加中文 | Añadir notas en chino ──────────────────────────┐
    const botones = document.querySelectorAll("[data-lang]");
    const vista = document.querySelector(".vista-303 img");
    const cambios = [];
    const bilingue = () => document.body.classList.contains("bilingue");
    function traducir(es) {
        const zh = bilingue() && nota(es);
        return zh ? es + "（" + zh + "）" : es;
    }
    // └─ D16d · 结束 Fin ──────────────────────────────────────────────────────────┘

    // 只修改界面文字，切换时不刷新表单 | Cambia las etiquetas sin perder la edición o el lote pendiente.
    const nodos = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    while (nodos.nextNode()) {
        const nodo = nodos.currentNode, padre = nodo.parentElement;
        if (padre.closest('script, code, textarea, [translate=no], select[name=contribuyenteId] option:not([value=""])')) continue;
        const original = nodo.nodeValue, es = original.trim().replace(/\s+/g, " ");
        if (!es) continue;
        if (padre.classList.contains("source-lines")) {
            const campos = {numero: "发票号", fecha: "日期", contraparte: "交易对方", descripcion: "说明",
                baseImponible: "税基", tipoIva: "税率", nifProveedor: "供应商税号"};
            const anotado = original.split("\n").map(linea => {
                const [campo, fuente] = linea.split(" · ");
                const zh = fuente && Object.hasOwn(campos, campo) ? campos[campo] + " · " + (nota(fuente) || fuente) : nota(linea);
                return zh ? linea + "（" + zh + "）" : linea;
            }).join("\n");
            cambios.push(activo => nodo.nodeValue = activo ? anotado : original);
            continue;
        }
        const zh = nota(es);
        if (zh) {
            if (padre.tagName === "OPTION") {
                cambios.push(() => nodo.nodeValue = traducir(es));
            } else {
                const notaZh = document.createElement("span");
                notaZh.lang = "zh";
                notaZh.textContent = "（" + zh + "）";
                cambios.push(activo => activo ? nodo.after(notaZh) : notaZh.remove());
            }
        }
    }
    const titulo = document.title;
    cambios.push(() => document.title = traducir(titulo));
    for (const attr of ["aria-label", "placeholder", "title", "alt"]) {
        for (const el of document.querySelectorAll("[" + attr + "]")) {
            const es = el.getAttribute(attr);
            cambios.push(() => el.setAttribute(attr, traducir(es)));
        }
    }
    // 浏览器自带的文件按钮和提示会随操作系统变换语言 | Usa el idioma de la aplicación.
    document.querySelectorAll('input[type="file"]').forEach(input => {
        const caja = document.createElement("div"), elegir = document.createElement("strong"), nombre = document.createElement("small");
        caja.className = "selector-archivo";
        input.before(caja);
        caja.append(input, elegir, nombre);
        const mostrar = () => {
            elegir.textContent = traducir("Seleccionar archivo");
            nombre.textContent = input.files[0]?.name || traducir("Sin archivo seleccionado");
        };
        input.addEventListener("change", mostrar);
        cambios.push(mostrar);
    });
    document.addEventListener("invalid", ({target: el}) => {
        const mensaje = !el.validity.valueMissing ? "Revisa el valor de este campo." :
            el.type === "checkbox" ? "Marca esta casilla para continuar." :
            el.type === "file" ? "Selecciona un archivo." :
            el.tagName === "SELECT" ? "Selecciona una opción." : "Completa este campo.";
        el.setCustomValidity(traducir(mensaje));
    }, true);
    document.addEventListener("input", e => e.target.setCustomValidity?.(""));
    // 下载失败时显示原表单和错误 | Conserva los campos y traduce el aviso del servidor.
    document.querySelectorAll(".aeat form").forEach(form => {
        const aviso = document.createElement("p");
        aviso.className = "full alert danger";
        aviso.setAttribute("role", "alert");
        aviso.hidden = true;
        form.prepend(aviso);
        let error = "";
        cambios.push(() => aviso.textContent = traducir(error));
        form.addEventListener("submit", async evento => {
            evento.preventDefault();
            aviso.hidden = true;
            const campos = new FormData(form, evento.submitter);
            try {
                const r = await fetch(form.action, {method: "POST", body: new URLSearchParams(campos)});
                const nombre = r.headers.get("Content-Disposition") || "";
                if (r.ok && nombre.includes("attachment")) {
                    const enlace = document.createElement("a");
                    const utf8 = nombre.match(/filename\*=UTF-8''([^;]+)/i);
                    enlace.download = utf8 ? decodeURIComponent(utf8[1]) : nombre.match(/filename="([^"]+)"/)[1];
                    enlace.href = URL.createObjectURL(await r.blob());
                    enlace.click();
                    setTimeout(() => URL.revokeObjectURL(enlace.href), 30000);
                    return;
                }
                if (!r.headers.get("Content-Type")?.startsWith("text/plain")) throw new Error();
                error = await r.text();
            } catch {
                error = "No se pudo descargar el archivo. Actualiza la página e inténtalo de nuevo.";
            }
            aviso.textContent = traducir(error);
            aviso.hidden = false;
            aviso.scrollIntoView({block: "center"});
        });
    });
    if (vista) {
        const aviso = vista.closest(".vista-303").querySelector("[role=alert]");
        vista.onerror = () => { aviso.hidden = false; vista.parentElement.hidden = true; };
        vista.onload = () => { aviso.hidden = true; vista.parentElement.hidden = false; };
        if (vista.complete && !vista.naturalWidth) vista.onerror();
    }
    function aplicar(idioma) {
        const activo = idioma === "zh";
        document.body.classList.toggle("bilingue", activo);
        botones.forEach(btn => {
            btn.setAttribute("aria-pressed", String(btn.dataset.lang === idioma));
            if (btn.dataset.lang === "zh") btn.textContent = activo ? "ES + 中文" : "ES + ZH";
        });
        cambios.forEach(cambiar => cambiar(activo));
        document.querySelectorAll("[data-303]").forEach(el => {
            const attr = el === vista ? "src" : "href";
            const url = new URL(el[attr]);
            if (activo) url.searchParams.set("idioma", "zh");
            else url.searchParams.delete("idioma");
            if (url.href !== el[attr]) el[attr] = url.href;
        });
        document.dispatchEvent(new Event("idioma"));
    }
    botones.forEach(btn => btn.addEventListener("click", () => {
        aplicar(btn.dataset.lang);
        document.cookie = "idioma=" + btn.dataset.lang + "; Path=/; SameSite=Lax; Max-Age=31536000";
    }));
    const restaurar = () => aplicar(/(?:^|; )idioma=zh(?:;|$)/.test(document.cookie) ? "zh" : "es");
    window.addEventListener("pageshow", evento => { if (evento.persisted) restaurar(); });
    restaurar();
    return traducir;
})();
