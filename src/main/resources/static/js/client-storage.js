(() => {
    const IDB_NAME = "sajagul_client_db";
    const IDB_VERSION = 1;
    const CHAT_CACHE_STORE = "chat_messages";
    const MAX_CACHED_MESSAGES = 200;

    const memoryFallback = new Map();

    const createSafeWebStorage = (storageGetter, prefix) => ({
        get(key, fallback = null) {
            const fullKey = `${prefix}.${key}`;
            if (memoryFallback.has(fullKey)) {
                return memoryFallback.get(fullKey) ?? fallback;
            }
            try {
                const value = storageGetter().getItem(fullKey);
                return value !== null ? value : fallback;
            } catch (_err) {
                return fallback;
            }
        },
        set(key, value) {
            const fullKey = `${prefix}.${key}`;
            try {
                storageGetter().setItem(fullKey, String(value));
                memoryFallback.delete(fullKey);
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
                memoryFallback.set(fullKey, null);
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
        let blocked = false;
        request.onblocked = () => {
            blocked = true;
            resolve(null);
        };
        request.onsuccess = () => {
            const db = request.result;
            if (blocked) {
                db.close();
                return;
            }
            db.onversionchange = () => db.close();
            resolve(db);
        };
        request.onerror = () => reject(request.error);
    });

    const saveChatMessages = async (messages) => {
        if (!Array.isArray(messages) || messages.length === 0) {
            return;
        }
        try {
            const db = await openDb();
            if (!db) {
                return;
            }
            await new Promise((resolve, reject) => {
                const tx = db.transaction(CHAT_CACHE_STORE, "readwrite");
                const store = tx.objectStore(CHAT_CACHE_STORE);
                for (const msg of messages) {
                    if (msg && msg.id != null) {
                        store.put(msg);
                    }
                }
                const keysReq = store.getAllKeys();
                keysReq.onsuccess = () => {
                    const keys = (keysReq.result || []).sort((a, b) => Number(a) - Number(b));
                    const overflow = keys.length - MAX_CACHED_MESSAGES;
                    for (let i = 0; i < overflow; i += 1) {
                        store.delete(keys[i]);
                    }
                };
                tx.oncomplete = () => resolve();
                tx.onerror = () => reject(tx.error);
            });
            db.close();
        } catch (_err) {
            // IndexedDB unavailable in restricted browsing modes.
        }
    };

    const loadRecentChatMessages = async (limit = 30) => {
        try {
            const db = await openDb();
            if (!db) {
                return [];
            }
            const all = await new Promise((resolve, reject) => {
                const tx = db.transaction(CHAT_CACHE_STORE, "readonly");
                const req = tx.objectStore(CHAT_CACHE_STORE).getAll();
                req.onsuccess = () => resolve(req.result || []);
                req.onerror = () => reject(req.error);
            });
            db.close();
            all.sort((a, b) => Number(a.id) - Number(b.id));
            return all.slice(-limit);
        } catch (_err) {
            return [];
        }
    };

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
        chatCache: Object.freeze({
            saveMessages: saveChatMessages,
            loadRecent: loadRecentChatMessages,
            clear: clearChatCache
        }),
        clearChatCache,
        clearSessionCaches
    });
})();
