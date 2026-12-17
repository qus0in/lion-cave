(() => {
    const IDB_NAME = "sajagul_client_db";
    const IDB_VERSION = 1;
    const CHAT_CACHE_STORE = "chat_messages";

    const memoryFallback = new Map();

    const createSafeWebStorage = (storageGetter, prefix) => ({
        get(key, fallback = null) {
            const fullKey = `${prefix}.${key}`;
            try {
                const value = storageGetter().getItem(fullKey);
                return value !== null ? value : fallback;
            } catch (_err) {
                return memoryFallback.has(fullKey) ? memoryFallback.get(fullKey) : fallback;
            }
        },
        set(key, value) {
            const fullKey = `${prefix}.${key}`;
            try {
                storageGetter().setItem(fullKey, String(value));
            } catch (_err) {
                memoryFallback.set(fullKey, String(value));
            }
        },
        remove(key) {
            const fullKey = `${prefix}.${key}`;
            memoryFallback.delete(fullKey);
            try {
                storageGetter().removeItem(fullKey);
            } catch (_err) {
                // Storage blocked; memory fallback already cleared.
            }
        }
    });

    const prefs = createSafeWebStorage(() => window.localStorage, "sajagul.prefs");
    const session = createSafeWebStorage(() => window.sessionStorage, "sajagul.session");

    const openDb = () => new Promise((resolve, reject) => {
        if (!("indexedDB" in window)) {
            resolve(null);
            return;
        }
        const request = window.indexedDB.open(IDB_NAME, IDB_VERSION);
        request.onupgradeneeded = () => {
            const db = request.result;
            if (!db.objectStoreNames.contains(CHAT_CACHE_STORE)) {
                db.createObjectStore(CHAT_CACHE_STORE, { keyPath: "id" });
            }
        };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
    });

    const clearChatCache = async () => {
        try {
            const db = await openDb();
            if (!db) {
                return;
            }
            await new Promise((resolve, reject) => {
                const tx = db.transaction(CHAT_CACHE_STORE, "readwrite");
                tx.objectStore(CHAT_CACHE_STORE).clear();
                tx.oncomplete = () => resolve();
                tx.onerror = () => reject(tx.error);
            });
            db.close();
        } catch (_err) {
            // IndexedDB unavailable in restricted browsing modes.
        }
    };

    const clearSessionCaches = async () => {
        session.remove("bearerToken");
        session.remove("chatDraft");
        session.remove("returnUrl");
        await clearChatCache();
    };

    window.appStorage = Object.freeze({
        prefs,
        session,
        openDb,
        clearChatCache,
        clearSessionCaches
    });
})();
