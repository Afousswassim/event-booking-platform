document.addEventListener("DOMContentLoaded", () => {
    const confirmation = document.querySelector("[data-admin-confirm]");
    let pendingSubmission;
    let approvedForm;

    document.addEventListener("submit", (event) => {
        const form = event.target;
        const message = form.dataset.confirm;
        if (!message || form === approvedForm || event.defaultPrevented) return;
        if (!confirmation?.showModal) {
            if (!window.confirm(message)) event.preventDefault();
            return;
        }
        event.preventDefault();
        if (confirmation.open) return;
        pendingSubmission = { form, submitter: event.submitter };
        confirmation.querySelector("#admin-confirm-message").textContent = message;
        confirmation.returnValue = "";
        confirmation.showModal();
    });

    confirmation?.addEventListener("close", () => {
        const submission = pendingSubmission;
        pendingSubmission = undefined;
        if (confirmation.returnValue !== "confirm" || !submission?.form.isConnected) return;
        approvedForm = submission.form;
        try {
            if (submission.submitter) submission.form.requestSubmit(submission.submitter);
            else submission.form.requestSubmit();
        } finally {
            approvedForm = undefined;
        }
    });

    const copyText = async (value, input) => {
        if (!value) return false;
        if (navigator.clipboard && window.isSecureContext) {
            try {
                await navigator.clipboard.writeText(value);
                return true;
            } catch {
                // Fallback below
            }
        }
        if (input) {
            input.focus();
            input.select();
            try {
                if (document.execCommand("copy")) return true;
            } catch {
                // Fallback below
            }
        }
        const temp = document.createElement("textarea");
        temp.value = value;
        temp.setAttribute("readonly", "");
        temp.style.position = "fixed";
        temp.style.opacity = "0";
        document.body.appendChild(temp);
        temp.select();
        let copied = false;
        try {
            copied = document.execCommand("copy");
        } catch {
            copied = false;
        }
        document.body.removeChild(temp);
        return copied;
    };

    document.querySelectorAll("[data-copy-invite]").forEach((button) => {
        const defaultLabel = button.textContent.trim();
        button.addEventListener("click", async () => {
            const targetId = button.getAttribute("data-copy-target");
            const input = targetId ? document.getElementById(targetId) : null;
            const value = input ? input.value : button.getAttribute("data-copy-invite");
            const ok = await copyText(value, input);
            button.textContent = ok ? "Lien copié ✓" : "Sélectionné (Ctrl+C)";
            window.setTimeout(() => {
                button.textContent = defaultLabel;
            }, 2200);
        });
    });

    const inviteEventSelect = document.getElementById("inv-event");
    if (inviteEventSelect) {
        const maxUsesInput = document.getElementById("inv-max-uses");
        const validityInput = document.getElementById("inv-validity-hours");
        const maxUsesHint = document.getElementById("inv-max-uses-hint");
        const validityHint = document.getElementById("inv-validity-hint");
        const statusBanner = document.getElementById("inv-rule-warning");
        const submitButton = document.getElementById("inv-submit");

        const syncEventRules = () => {
            const option = inviteEventSelect.options[inviteEventSelect.selectedIndex];
            if (!option || !option.value) return;
            const enabled = option.dataset.enabled === "true";
            const maxUses = parseInt(option.dataset.maxUses || "1", 10);
            const validity = parseInt(option.dataset.validityHours || "48", 10);

            if (maxUsesInput) {
                maxUsesInput.max = String(maxUses);
                if (!maxUsesInput.value || parseInt(maxUsesInput.value, 10) > maxUses) {
                    maxUsesInput.value = String(maxUses);
                }
            }
            if (maxUsesHint) {
                maxUsesHint.textContent = `Plafond configuré pour cet événement : ${maxUses} utilisation(s) maximum.`;
            }
            if (validityInput) {
                validityInput.max = String(validity);
                if (!validityInput.value || parseInt(validityInput.value, 10) > validity) {
                    validityInput.value = String(validity);
                }
            }
            if (validityHint) {
                validityHint.textContent = `Durée maximale autorisée : ${validity} heure(s).`;
            }
            if (statusBanner) {
                statusBanner.hidden = enabled;
            }
            if (submitButton) {
                submitButton.disabled = !enabled;
            }
        };

        inviteEventSelect.addEventListener("change", syncEventRules);
        syncEventRules();
    }

    document.querySelectorAll('input[name="expiryMode"]').forEach((radio) => {
        radio.addEventListener("change", () => {
            const mode = document.querySelector('input[name="expiryMode"]:checked')?.value || "duration";
            const durBox = document.getElementById("inv-duration-box");
            const dateBox = document.getElementById("inv-datetime-box");
            if (durBox) durBox.hidden = mode !== "duration";
            if (dateBox) dateBox.hidden = mode !== "datetime";
        });
    });

    const scopeRadios = document.querySelectorAll('input[name="scope"]');
    if (scopeRadios.length) {
        const eventBox = document.getElementById("priority-event-box");
        const eventSelect = document.getElementById("priority-event");
        const syncScope = () => {
            const scope = document.querySelector('input[name="scope"]:checked')?.value || "global";
            if (eventBox) eventBox.hidden = scope !== "event";
            if (eventSelect) eventSelect.required = scope === "event";
        };
        scopeRadios.forEach((radio) => radio.addEventListener("change", syncScope));
        syncScope();
    }
});
