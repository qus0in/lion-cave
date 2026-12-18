const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const test = require("node:test");
const { runInNewContext } = require("node:vm");

const script = readFileSync(join(__dirname, "../../main/resources/static/js/client-storage.js"), "utf8");

test("failed writes and removals take precedence over readable stale session storage", () => {
    let persisted = "old token";
    let writable = false;
    const window = {
        sessionStorage: {
            getItem: () => persisted,
            setItem: (_key, value) => {
                if (!writable) throw new Error("write denied");
                persisted = value;
            },
            removeItem: () => { throw new Error("remove denied"); }
        }
    };
    runInNewContext(script, { window });
    const { session } = window.appStorage;
    session.set("bearerToken", "new token");
    assert.equal(session.get("bearerToken"), "new token");
    session.remove("bearerToken");
    assert.equal(session.get("bearerToken"), null);
    writable = true;
    session.set("bearerToken", "persisted token");
    assert.equal(session.get("bearerToken"), "persisted token");
});

test("blocked cache open lets session cleanup finish and closes any late connection", async () => {
    const request = {};
    const window = { indexedDB: { open: () => request } };
    runInNewContext(script, { window });
    window.appStorage.session.set("bearerToken", "token");
    const cleanup = window.appStorage.clearSessionCaches();
    request.onblocked();
    await cleanup;
    assert.equal(window.appStorage.session.get("bearerToken"), null);

    let closed = false;
    request.result = { close: () => { closed = true; } };
    request.onsuccess();
    assert.equal(closed, true);
});
