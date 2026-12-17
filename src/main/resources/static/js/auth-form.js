(() => {
    const initAuthForms = () => {
        if (window.appHttp && !window.appHttp.cookiesEnabled()) {
            const cookieWarning = document.querySelector("[data-cookie-blocked-banner]");
            if (cookieWarning) {
                cookieWarning.classList.remove("is-hidden");
            }
        }

        const forms = document.querySelectorAll("[data-auth-form]");
        for (const form of forms) {
            form.addEventListener("submit", async (event) => {
                event.preventDefault();
                await handleSubmit(form);
            });
        }
    };

    const clearErrors = (form) => {
        const banner = document.querySelector("[data-form-error]");
        const bannerText = document.querySelector("[data-form-error-text]");
        if (banner && bannerText) {
            banner.classList.add("is-hidden");
            bannerText.textContent = "";
        }
        const fieldErrors = form.querySelectorAll("[data-field-error]");
        for (const element of fieldErrors) {
            element.classList.add("is-hidden");
            element.textContent = "";
        }
    };

    const showBannerError = (message) => {
        const banner = document.querySelector("[data-form-error]");
        const bannerText = document.querySelector("[data-form-error-text]");
        if (banner && bannerText) {
            bannerText.textContent = message;
            banner.classList.remove("is-hidden");
        }
    };

    const showFieldErrors = (form, fieldErrors) => {
        if (!fieldErrors || typeof fieldErrors !== "object") {
            return;
        }
        for (const [field, message] of Object.entries(fieldErrors)) {
            const target = form.querySelector(`[data-field-error="${field}"]`);
            if (target) {
                target.textContent = String(message);
                target.classList.remove("is-hidden");
            }
        }
    };

    const handleSubmit = async (form) => {
        clearErrors(form);

        const endpoint = form.dataset.endpoint;
        const redirectTarget = form.dataset.redirect || "/lounge";
        const submitButton = form.querySelector("[data-submit-button]");
        const submitLabel = form.querySelector("[data-submit-label]");
        const originalLabel = submitLabel ? submitLabel.textContent : "";

        const usernameInput = form.querySelector('input[name="username"]');
        const passwordInput = form.querySelector('input[name="password"]');
        const body = JSON.stringify({
            username: usernameInput ? usernameInput.value : "",
            password: passwordInput ? passwordInput.value : ""
        });

        if (submitButton) {
            submitButton.disabled = true;
        }
        if (submitLabel && form.dataset.msgSubmitting) {
            submitLabel.textContent = form.dataset.msgSubmitting;
        }

        try {
            const result = await window.appHttp.requestJson(endpoint, {
                method: "POST",
                body
            });

            if (result.ok) {
                if (result.data && result.data.accessToken) {
                    window.appHttp.storeBearerToken(result.data.accessToken);
                }
                window.location.assign(redirectTarget);
                return;
            }

            const problem = result.data || {};
            if (problem.fieldErrors) {
                showFieldErrors(form, problem.fieldErrors);
            }
            showBannerError(problem.detail || problem.title || form.dataset.msgNetwork || "Error");
        } catch (_err) {
            showBannerError(form.dataset.msgNetwork || "Network error");
        } finally {
            if (submitButton) {
                submitButton.disabled = false;
            }
            if (submitLabel) {
                submitLabel.textContent = originalLabel;
            }
        }
    };

    document.addEventListener("DOMContentLoaded", initAuthForms);
})();
