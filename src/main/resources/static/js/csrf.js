(() => {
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

        if (method !== "GET" && method !== "HEAD" && method !== "OPTIONS") {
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

        return {
            ok: response.ok,
            status: response.status,
            data: payload
        };
    };

    window.appHttp = Object.freeze({ requestJson });
})();
