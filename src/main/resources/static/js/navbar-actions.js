(() => {
    const initLogoutButtons = () => {
        const buttons = document.querySelectorAll("[data-logout-button]");
        for (const button of buttons) {
            button.addEventListener("click", async () => {
                const endpoint = button.dataset.endpoint || "/api/auth/logout";
                const redirectTarget = button.dataset.redirect || "/login";
                button.disabled = true;
                try {
                    await window.appHttp.requestJson(endpoint, { method: "POST" });
                } finally {
                    window.location.assign(redirectTarget);
                }
            });
        }
    };

    document.addEventListener("DOMContentLoaded", initLogoutButtons);
})();
