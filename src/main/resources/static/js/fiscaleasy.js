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
            if (deductionBox) deductionBox.classList.toggle("is-disabled", !esRecibida);
            const confirmada = esRecibida && confInput?.checked;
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

        [tipoInput, baseInput, ivaInput, pctInput, confInput].filter(Boolean).forEach((el) => {
            el.addEventListener("input", updateFacturaForm);
            el.addEventListener("change", updateFacturaForm);
        });
        document.addEventListener("idioma", updateFacturaForm);
        updateFacturaForm();
    }

    // 3. Indicador de carga al procesar PDF/OCR o XLSX
    document.querySelectorAll('form[action*="/facturas/importar/previsualizar"]').forEach((form) => {
        form.addEventListener("submit", () => {
            const btn = form.querySelector('button[type="submit"]');
            if (btn) {
                btn.disabled = true;
                btn.textContent = traducir("Procesando documento...");
            }
        });
    });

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
