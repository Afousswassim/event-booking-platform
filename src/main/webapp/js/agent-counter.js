(() => {
    const form = document.getElementById('counter-form');
    if (!form) return;

    const modeRadios = [...form.querySelectorAll('input[name="beneficiaryType"]')];
    const existingPanel = document.getElementById('beneficiary-existing-panel');
    const walkinPanel = document.getElementById('beneficiary-walkin-panel');
    const clientSelect = document.getElementById('counter-client-select');
    const clientFilter = document.getElementById('counter-client-filter');
    const walkinName = document.getElementById('counter-beneficiary-name');
    const priorityBanner = document.getElementById('counter-client-priority-banner');
    const qtyHint = document.getElementById('counter-qty-hint');
    const quantityInput = document.getElementById('counter-quantity');
    const baseMax = Number(form.dataset.baseMax || quantityInput?.max || 1);
    const publicRemaining = Number(form.dataset.publicRemaining || baseMax);

    function currentAccessibleSeats() {
        const mode = form.querySelector('input[name="beneficiaryType"]:checked')?.value || 'existing';
        if (mode === 'walkin') {
            return { level: 'STANDARD', label: 'Standard', accessible: publicRemaining, selected: true };
        }
        const opt = clientSelect?.selectedOptions?.[0];
        if (!opt || !opt.value) {
            return { level: 'STANDARD', label: 'Standard', accessible: publicRemaining, selected: false };
        }
        const level = opt.dataset.priority || 'STANDARD';
        const label = opt.dataset.priorityLabel || 'Standard';
        const accessible = Number(opt.dataset.accessible ?? publicRemaining);
        return { level, label, accessible, selected: true };
    }

    function syncPriorityInfo() {
        const info = currentAccessibleSeats();
        const effectiveMax = Math.max(1, Math.min(baseMax, info.accessible > 0 ? info.accessible : baseMax));
        if (quantityInput) {
            quantityInput.max = String(effectiveMax);
            if (Number(quantityInput.value) > effectiveMax) {
                quantityInput.value = String(effectiveMax);
            }
        }
        if (qtyHint) {
            if (info.accessible === 0) {
                qtyHint.textContent = 'Aucune place accessible pour ce profil (' + info.label + ').';
            } else {
                qtyHint.textContent = 'Plafond opération : ' + effectiveMax + ' billet(s) · ' + info.accessible + ' place(s) accessible(s) (' + info.label + ').';
            }
        }
        if (priorityBanner) {
            if (info.selected && form.querySelector('input[name="beneficiaryType"]:checked')?.value === 'existing') {
                priorityBanner.hidden = false;
                priorityBanner.textContent = 'Priorité du client : ' + info.label + ' — ' + info.accessible + ' place(s) accessible(s) sur cet événement.';
            } else {
                priorityBanner.hidden = true;
            }
        }
        updateQuantity();
    }

    function syncMode() {
        const mode = form.querySelector('input[name="beneficiaryType"]:checked')?.value || 'existing';
        const isExisting = mode === 'existing';
        if (existingPanel) existingPanel.hidden = !isExisting;
        if (walkinPanel) walkinPanel.hidden = isExisting;
        if (clientSelect) clientSelect.required = isExisting;
        if (walkinName) walkinName.required = !isExisting;
        syncPriorityInfo();
    }

    for (const radio of modeRadios) {
        radio.addEventListener('change', syncMode);
    }

    if (clientFilter && clientSelect) {
        const allOptions = [...clientSelect.options].map(opt => ({
            value: opt.value,
            text: opt.textContent,
            priority: opt.dataset.priority || 'STANDARD',
            priorityLabel: opt.dataset.priorityLabel || 'Standard',
            accessible: opt.dataset.accessible ?? String(publicRemaining),
            selected: opt.selected
        }));
        clientFilter.addEventListener('input', () => {
            const q = clientFilter.value.trim().toLowerCase();
            const current = clientSelect.value;
            clientSelect.innerHTML = '';
            for (const opt of allOptions) {
                if (!opt.value || opt.text.toLowerCase().includes(q)) {
                    const el = document.createElement('option');
                    el.value = opt.value;
                    el.textContent = opt.text;
                    el.dataset.priority = opt.priority;
                    el.dataset.priorityLabel = opt.priorityLabel;
                    el.dataset.accessible = opt.accessible;
                    if (opt.value === current) el.selected = true;
                    clientSelect.appendChild(el);
                }
            }
            syncPriorityInfo();
        });
        clientSelect.addEventListener('change', syncPriorityInfo);
    }

    const stepButtons = [...form.querySelectorAll('[data-counter-step]')];
    const totalOutputs = [...document.querySelectorAll('[data-counter-total]')];
    const qtyOutputs = [...document.querySelectorAll('[data-counter-qty]')];
    const unitCents = Number(form.dataset.unitCents || 0);
    const money = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

    function updateQuantity() {
        if (!quantityInput) return;
        const min = Number(quantityInput.min || 1);
        const max = Number(quantityInput.max || 1);
        let val = Number(quantityInput.value);
        if (!Number.isInteger(val) || val < min) val = min;
        if (val > max) val = max;
        const totalText = money.format((unitCents * val) / 100) + ' DH';
        for (const out of totalOutputs) out.textContent = totalText;
        for (const out of qtyOutputs) out.textContent = String(val);
        if (stepButtons.length === 2) {
            stepButtons[0].disabled = val <= min;
            stepButtons[1].disabled = val >= max;
        }
    }

    for (const btn of stepButtons) {
        btn.hidden = false;
        btn.addEventListener('click', () => {
            const min = Number(quantityInput.min || 1);
            const max = Number(quantityInput.max || 1);
            const current = Number(quantityInput.value) || min;
            const delta = Number(btn.dataset.counterStep);
            quantityInput.value = String(Math.min(max, Math.max(min, current + delta)));
            updateQuantity();
        });
    }
    if (quantityInput) {
        quantityInput.addEventListener('input', updateQuantity);
    }

    let submitting = false;
    const submitBtn = form.querySelector('button[type="submit"]');
    form.addEventListener('submit', (event) => {
        if (submitting) {
            event.preventDefault();
            return;
        }
        if (form.checkValidity()) {
            submitting = true;
            if (submitBtn) submitBtn.disabled = true;
        }
    });

    syncMode();
    updateQuantity();
})();
