(() => {
    'use strict';

    document.querySelectorAll('[data-invite-print]').forEach(btn => {
        btn.addEventListener('click', () => window.print());
    });

    const form = document.getElementById('invite-booking-form');
    if (!form) return;

    const input = document.getElementById('invite-quantity');
    const summaryQty = document.getElementById('invite-summary-qty');
    const summaryTotal = document.getElementById('invite-summary-total');
    const unitCents = Number(form.dataset.unitCents || '0');
    const max = Number(input?.max || '1');
    const formatter = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 0, maximumFractionDigits: 2 });

    const refreshTotal = () => {
        if (!input) return;
        let qty = Number.parseInt(input.value, 10);
        if (Number.isNaN(qty) || qty < 1) qty = 1;
        if (qty > max) qty = max;
        input.value = String(qty);
        if (summaryQty) summaryQty.textContent = String(qty);
        if (summaryTotal) {
            const amount = (unitCents * qty) / 100;
            summaryTotal.textContent = `${formatter.format(amount)} DH`;
        }
    };

    document.querySelectorAll('[data-invite-qty]').forEach(btn => {
        btn.addEventListener('click', () => {
            const delta = Number.parseInt(btn.getAttribute('data-invite-qty') || '0', 10);
            const current = Number.parseInt(input.value || '1', 10) || 1;
            input.value = String(Math.max(1, Math.min(max, current + delta)));
            refreshTotal();
        });
    });

    if (input) {
        input.addEventListener('change', refreshTotal);
        refreshTotal();
    }
})();
