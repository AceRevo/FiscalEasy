(() => {
    // 1. Confirmación preventiva antes de eliminar registros (formularios POST)
    document.querySelectorAll('form[action*="/eliminar"]').forEach((form) => {
        form.addEventListener("submit", (event) => {
            if (!window.confirm(traducir("¿Seguro que quieres eliminar este registro?"))) {
                event.preventDefault();
            }
        });
    });

    // 2. Vista previa en vivo del cálculo de IVA en el formulario de Facturas
    const preview = document.getElementById("live-factura-preview");
    const tipoInput = document.getElementById("tipo");
    const baseInput = document.getElementById("baseImponible");
    const ivaInput = document.getElementById("tipoIva");
    const pctInput = document.getElementById("porcentajeDeducible");
    const confInput = document.getElementById("deduccionConfirmada");
    const nifInput = document.getElementById("nifProveedor");
    const deductionBox = confInput ? confInput.closest(".deduction-box") : null;

    if (preview && tipoInput && baseInput && ivaInput) {
        const outCuota = document.getElementById("prev-cuota");
        const outDeducible = document.getElementById("prev-deducible");
        const outTotal = document.getElementById("prev-total");
        const fmt = (val) => val.toLocaleString("es-ES", {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        }) + " \u20ac";

        const updateFacturaForm = () => {
            const esRecibida = tipoInput.value === "RECIBIDA";
            if (deductionBox) deductionBox.hidden = !esRecibida;
            document.getElementById("campo-porcentaje").hidden = nifInput.parentElement.hidden = !esRecibida;
            const confirmada = esRecibida && confInput?.checked;
            tipoInput.form.elements.calcular.disabled = esRecibida && !confirmada;
            if (pctInput) {
                pctInput.disabled = !esRecibida;
                pctInput.required = confirmada;
            }
            if (confInput) confInput.disabled = !esRecibida;
            if (nifInput) nifInput.disabled = !esRecibida;

            const base = parseFloat(baseInput.value);
            const iva = parseFloat(ivaInput.value);
            if (!baseInput.validity.valid || !Number.isFinite(base) || base <= 0 || !Number.isFinite(iva)) {
                preview.hidden = true;
                return;
            }
            // 先按分舍入税额，再算抵扣 | Redondear primero la cuota en céntimos, igual que en Java.
            const centimos = Math.round(base * 100);
            const cuota = Math.round(centimos * iva / 100);
            outCuota.textContent = fmt(cuota / 100);
            outTotal.textContent = fmt((centimos + cuota) / 100);
            outDeducible.textContent = esRecibida ? traducir("Pendiente") : "\u2014";
            if (confirmada && pctInput?.validity.valid) {
                const porcentaje = Math.round(pctInput.valueAsNumber * 100);
                outDeducible.textContent = fmt(Math.round(cuota * porcentaje / 10000) / 100);
            }
            preview.hidden = false;
        };

        // 快选只填比例，用户仍须勾选确认 | Los atajos no confirman la deducción.
        document.querySelectorAll(".porcentaje button").forEach(btn => btn.addEventListener("click", () => {
            pctInput.value = btn.value;
            pctInput.dispatchEvent(new Event("input", {bubbles: true}));
        }));
        [tipoInput, baseInput, ivaInput, pctInput, confInput].filter(Boolean).forEach((el) => {
            el.addEventListener("input", updateFacturaForm);
            el.addEventListener("change", updateFacturaForm);
        });
        document.addEventListener("idioma", updateFacturaForm);
        updateFacturaForm();
    }

    // 根据文件显示必填项，不替用户选择票据方向 | Solo el PDF necesita indicar el tipo.
    const archivo = document.getElementById("archivo");
    if (archivo) {
        const tipo = document.getElementById("tipoPdf");
        const ocr = document.getElementById("opcionOcr");
        const manual = archivo.form.querySelector("details");
        const automatico = archivo.form.querySelector("[name=automatico]");
        const actualizar = () => {
            automatico.disabled = automatico.parentElement.hidden = manual.open;
            const pdf = archivo.files[0]?.name.toLowerCase().endsWith(".pdf");
            tipo.hidden = tipo.disabled = ocr.hidden = !pdf;
            tipo.querySelectorAll("input").forEach(input => input.required = !!pdf);
        };
        manual.addEventListener("toggle", actualizar);
        archivo.addEventListener("change", actualizar);
        window.addEventListener("pageshow", actualizar);
        actualizar();
        // 保留提交按钮的值 | No desactivar el botón que indica si se autoriza el guardado.
        archivo.form.addEventListener("submit", e => {
            if (archivo.form.hasAttribute("aria-busy")) return e.preventDefault();
            archivo.form.setAttribute("aria-busy", "true");
            archivo.form.querySelector("[role=status]").hidden = false;
        });
        window.addEventListener("pageshow", e => {
            if (e.persisted) {
                archivo.form.removeAttribute("aria-busy");
                archivo.form.querySelector("[role=status]").hidden = true;
            }
        });
    }

    // 4. Escala dinámica de las barras cápsula en IVA trimestral
    const capsuleChart = document.getElementById("iva-capsule-chart");
    if (capsuleChart) {
        const groups = Array.from(capsuleChart.querySelectorAll(".capsule-group"));
        const maxVal = groups.reduce((max, el) => {
            const dev = Math.abs(parseFloat(el.dataset.dev) || 0);
            const ded = Math.abs(parseFloat(el.dataset.ded) || 0);
            return Math.max(max, dev, ded);
        }, 0);

        const altura = (valor) => {
            const num = Number(valor);
            return maxVal > 0 && Number.isFinite(num) ? (Math.abs(num) * 100 / maxVal) + "%" : "0%";
        };
        groups.forEach((el) => {
            const barDev = el.querySelector(".js-bar-dev");
            const barDed = el.querySelector(".js-bar-ded");
            if (barDev) barDev.style.height = altura(el.dataset.dev);
            if (barDed) barDed.style.height = altura(el.dataset.ded);
        });
    }
})();
