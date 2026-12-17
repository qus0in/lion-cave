(() => {
    const PROBE_COOKIE = "sajagul_cookie_probe";

    const readCookie = (name) => {
        const prefix = `${name}=`;
        const parts = document.cookie ? document.cookie.split(";") : [];
        for (const rawPart of parts) {
            const trimmed = rawPart.trim();
            if (trimmed.startsWith(prefix)) {
                return decodeURIComponent(trimmed.slice(prefix.length));
            }
        }
        return null;
    };

    const probeCookiesEnabled = () => {
        try {
            document.cookie = `${PROBE_COOKIE}=1; path=/; SameSite=Lax`;
            const enabled = readCookie(PROBE_COOKIE) === "1";
            document.cookie = `${PROBE_COOKIE}=; path=/; Max-Age=0; SameSite=Lax`;
            return enabled;
        } catch (_err) {
            return false;
        }
    };

    const cookiesEnabled = probeCookiesEnabled();
    const getAuthTransport = () => (cookiesEnabled ? "cookie" : "bearer");

    const getBearerToken = () => {
        if (cookiesEnabled || !window.appStorage) {
            return null;
        }
        return window.appStorage.session.get("bearerToken", null);
    };

    const storeBearerToken = (token) => {
        if (!cookiesEnabled && window.appStorage && token) {
            window.appStorage.session.set("bearerToken", token);
        }
    };

    const clearBearerToken = () => {
        if (window.appStorage) {
            window.appStorage.session.remove("bearerToken");
        }
    };

    const resolveCsrf = () => {
        const headerMeta = document.querySelector('meta[name="_csrf_header"]');
        const tokenMeta = document.querySelector('meta[name="_csrf"]');
        const headerName = headerMeta ? headerMeta.getAttribute("content") : "X-XSRF-TOKEN";
        const cookieToken = readCookie("XSRF-TOKEN");
        const token = cookieToken || (tokenMeta ? tokenMeta.getAttribute("content") : null);
        return { headerName, token };
    };

    const requestJson = async (url, options = {}) => {
        const method = (options.method || "GET").toUpperCase();
        const headers = new Headers(options.headers || {});
        headers.set("Accept", "application/json, application/problem+json");

        if (options.body !== undefined && !(options.body instanceof FormData)) {
            headers.set("Content-Type", "application/json");
        }

        const transport = getAuthTransport();
        headers.set("X-Auth-Transport", transport);

        const bearerToken = getBearerToken();
        if (bearerToken) {
            headers.set("Authorization", `Bearer ${bearerToken}`);
        } else if (method !== "GET" && method !== "HEAD" && method !== "OPTIONS") {
            const { headerName, token } = resolveCsrf();
            if (headerName && token) {
                headers.set(headerName, token);
            }
        }

        const response = await fetch(url, {
            ...options,
            method,
            headers,
            credentials: "same-origin"
        });

        const contentType = response.headers.get("content-type") || "";
        const isJson = contentType.includes("json");
        const payload = response.status === 204 || !isJson ? null : await response.json();

        if (response.status === 401 && bearerToken) {
            clearBearerToken();
        }

        return {
            ok: response.ok,
            status: response.status,
            data: payload
        };
    };

    window.appHttp = Object.freeze({
        requestJson,
        getAuthTransport,
        cookiesEnabled: () => cookiesEnabled,
        storeBearerToken,
        clearBearerToken
    });
})();
