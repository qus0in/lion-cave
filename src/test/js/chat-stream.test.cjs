const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const test = require("node:test");
const { runInNewContext } = require("node:vm");

const script = readFileSync(join(__dirname, "../../main/resources/static/js/chat-stream.js"), "utf8");

test("a pending send preserves new input and does not advance the bearer replay cursor", async () => {
    const listeners = {};
    const session = new Map([["bearerToken", "token"]]);
    const textarea = { value: "", addEventListener: (name, fn) => { listeners[name] = fn; } };
    const form = { addEventListener: (name, fn) => { listeners[name] = fn; } };
    const root = {
        dataset: {},
        querySelector: (selector) => ({
            "[data-chat-input]": textarea,
            "[data-chat-form]": form,
            "[data-chat-messages]": { querySelectorAll: () => [], insertBefore() {} }
        })[selector]
    };
    const send = Promise.withResolvers();
    const stream = Promise.withResolvers();
    const cursors = [];
    let sends = 0;
    let reconnect;
    runInNewContext(script, {
        document: {
            querySelector: () => root,
            documentElement: {},
            createElement: () => ({ dataset: {}, appendChild() {} }),
            addEventListener: (_name, fn) => fn()
        },
        window: {
            appStorage: { session: { get: session.get.bind(session), set: session.set.bind(session), remove: session.delete.bind(session) } },
            appHttp: {
                getAuthTransport: () => "bearer",
                requestJson: () => { sends += 1; return send.promise; }
            },
            addEventListener() {}
        },
        AbortController,
        TextDecoder,
        fetch: (_url, options) => {
            cursors.push(options.headers["Last-Event-ID"]);
            return stream.promise;
        },
        setTimeout: (fn) => { reconnect = fn; return 1; },
        clearTimeout() {}
    });

    textarea.value = "first";
    listeners.input();
    const event = { preventDefault() {} };
    const submitted = listeners.submit(event);
    await listeners.submit(event);
    assert.equal(sends, 1);
    textarea.value = "next draft";
    listeners.input();
    send.resolve({ ok: true, data: { id: 12 } });
    await submitted;
    assert.equal(textarea.value, "next draft");
    assert.equal(session.get("chatDraft"), "next draft");

    const chunks = ["event:message\r\ndata:{\"id\":10}\r", "\n\r\n"];
    stream.resolve({
        ok: true,
        body: {
            getReader: () => ({
                read: async () => chunks.length
                    ? { value: new TextEncoder().encode(chunks.shift()) }
                    : { done: true }
            })
        }
    });
    await new Promise(setImmediate);
    reconnect();
    assert.deepEqual(cursors, ["0", "10"]);
});
