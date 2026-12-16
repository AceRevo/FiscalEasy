(() => {
    // 1. Confirmación preventiva antes de eliminar registros (formularios POST)
    document.querySelectorAll('form[action*="/eliminar"]').forEach((form) => {
        form.addEventListener("submit", (event) => {
            if (!window.confirm("¿Seguro que quieres eliminar este registro?")) {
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
            if (pctInput) pctInput.disabled = !esRecibida;
            if (confInput) confInput.disabled = !esRecibida;
            if (nifInput) nifInput.disabled = !esRecibida;

            const base = parseFloat(baseInput.value);
            const iva = parseFloat(ivaInput.value);
            if (!Number.isFinite(base) || base <= 0 || !Number.isFinite(iva)) {
                preview.hidden = true;
                return;
            }
            const cuota = Math.round(base * iva) / 100;
            const total = base + cuota;
            const pct = pctInput ? Math.min(100, Math.max(0, parseFloat(pctInput.value) || 0)) : 0;
            const confirmada = confInput ? confInput.checked : false;
            const deducible = esRecibida && confirmada ? Math.round(cuota * pct) / 100 : 0;

            outCuota.textContent = fmt(cuota);
            outDeducible.textContent = esRecibida ? (confirmada ? fmt(deducible) : "Pendiente") : "\u2014";
            outTotal.textContent = fmt(total);
            preview.hidden = false;
        };

        [tipoInput, baseInput, ivaInput, pctInput, confInput].filter(Boolean).forEach((el) => {
            el.addEventListener("input", updateFacturaForm);
            el.addEventListener("change", updateFacturaForm);
        });
        updateFacturaForm();
    }

    // 3. Indicador de carga al procesar PDF/OCR o XLSX
    document.querySelectorAll('form[action*="/facturas/importar/previsualizar"]').forEach((form) => {
        form.addEventListener("submit", () => {
            const btn = form.querySelector('button[type="submit"]');
            if (btn) {
                btn.disabled = true;
                btn.textContent = "Procesando documento...";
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

        groups.forEach((el) => {
            const dev = Math.abs(parseFloat(el.dataset.dev) || 0);
            const ded = Math.abs(parseFloat(el.dataset.ded) || 0);
            const devPct = maxVal > 0 ? Math.max(8, Math.round((dev / maxVal) * 100)) : 8;
            const dedPct = maxVal > 0 ? Math.max(8, Math.round((ded / maxVal) * 100)) : 8;
            const barDev = el.querySelector(".js-bar-dev");
            const barDed = el.querySelector(".js-bar-ded");
            if (barDev) barDev.style.height = devPct + "%";
            if (barDed) barDed.style.height = dedPct + "%";
        });
    }
})();
