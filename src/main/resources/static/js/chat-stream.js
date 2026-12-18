(() => {
    // Wire values shared with the server (SessionEndReason): SSE `session-expired` payload and /login?reason=...
    const REASON_DUPLICATE_LOGIN = "duplicate_login";
    const REASON_LOGOUT = "logout";
    const REASON_EXPIRED = "session_expired";

    const RECONNECT_BASE_DELAY_MS = 1000;
    const RECONNECT_MAX_DELAY_MS = 30000;
    const RESYNC_RETRY_DELAY_MS = 5000;

    const initChatLounge = () => {
        const root = document.querySelector("[data-chat-lounge]");
        if (!root) {
            return;
        }

        const currentMemberId = Number(root.dataset.currentMemberId || "0");
        const maxLength = Number(root.dataset.maxLength || "1000");
        const streamEndpoint = root.dataset.streamEndpoint || "/api/chat/stream";
        const messagesEndpoint = root.dataset.messagesEndpoint || "/api/chat/messages";
        const sessionEndpoint = root.dataset.sessionEndpoint || "/api/members/me";
        const loginUrl = root.dataset.loginUrl || "/login";
        const locale = document.documentElement.lang || undefined;
        const useBearerTransport = Boolean(window.appHttp) && window.appHttp.getAuthTransport() === "bearer";

        const messageList = root.querySelector("[data-chat-messages]");
        const emptyState = root.querySelector("[data-chat-empty]");
        const loadMoreWrap = root.querySelector("[data-load-more-wrap]");
        const loadMoreBtn = root.querySelector("[data-load-more-btn]");
        const composerForm = root.querySelector("[data-chat-form]");
        const textarea = root.querySelector("[data-chat-input]");
        const sendButton = root.querySelector("[data-chat-send]");
        const sendLabel = root.querySelector("[data-chat-send-label]");
        const charCount = root.querySelector("[data-chat-char-count]");
        const errorBanner = root.querySelector("[data-chat-error]");
        const errorText = root.querySelector("[data-chat-error-text]");
        const statusPill = root.querySelector("[data-sse-status]");
        const statusIcon = root.querySelector("[data-sse-status-icon]");
        const statusText = root.querySelector("[data-sse-status-text]");
        const onlineCountEl = root.querySelector("[data-online-count]");

        let nextBeforeId = root.dataset.nextBeforeId ? Number(root.dataset.nextBeforeId) : null;
        // Highest message id from the initial page, SSE, or a successful resync; 0 asks the server for everything when the lounge started empty.
        let lastEventId = 0;
        let activeEventSource = null;
        let activeFetchAbort = null;
        let reconnectTimer = null;
        let reconnectAttempts = 0;
        let recovering = false;
        let sending = false;
        let draftRevision = 0;
        let closedIntentionally = false;

        const formatTime = (isoString) => {
            const date = new Date(isoString);
            if (Number.isNaN(date.getTime())) {
                return "";
            }
            return date.toLocaleTimeString(locale, { hour: "2-digit", minute: "2-digit", hourCycle: "h23" });
        };

        const renderedIds = new Set();
        if (messageList) {
            for (const node of messageList.querySelectorAll("[data-message-id]")) {
                const id = Number(node.dataset.messageId);
                if (!Number.isNaN(id)) {
                    renderedIds.add(id);
                    lastEventId = Math.max(lastEventId, id);
                }
            }
            // Server-rendered times use a fixed zone; show them in the viewer's zone like live messages.
            for (const timeEl of messageList.querySelectorAll("time[datetime]")) {
                const localized = formatTime(timeEl.dateTime);
                if (localized) {
                    timeEl.textContent = localized;
                }
            }
        }

        const setStatus = (state) => {
            if (!statusPill || !statusText) {
                return;
            }
            statusPill.classList.remove("status-pill--success", "status-pill--warning", "status-pill--danger");
            if (state === "connected") {
                statusPill.classList.add("status-pill--success");
                if (statusIcon) statusIcon.setAttribute("icon", "wifi");
                statusText.textContent = statusPill.dataset.labelConnected || "Connected";
            } else if (state === "reconnecting") {
                statusPill.classList.add("status-pill--warning");
                if (statusIcon) statusIcon.setAttribute("icon", "refresh-cw");
                statusText.textContent = statusPill.dataset.labelReconnecting || "Reconnecting";
            } else {
                statusPill.classList.add("status-pill--danger");
                if (statusIcon) statusIcon.setAttribute("icon", "wifi-off");
                statusText.textContent = statusPill.dataset.labelOffline || "Offline";
            }
        };

        const updateOnlineCount = (count) => {
            if (onlineCountEl && typeof count === "number") {
                onlineCountEl.textContent = String(count);
            }
        };

        const showError = (msg) => {
            if (!errorBanner || !errorText) {
                return;
            }
            errorText.textContent = msg;
            errorBanner.classList.remove("is-hidden");
        };

        const clearError = () => {
            if (!errorBanner || !errorText) {
                return;
            }
            errorBanner.classList.add("is-hidden");
            errorText.textContent = "";
        };

        const isNearBottom = () => {
            if (!messageList) {
                return true;
            }
            return messageList.scrollHeight - messageList.scrollTop - messageList.clientHeight < 120;
        };

        const scrollToBottom = () => {
            if (messageList) {
                messageList.scrollTop = messageList.scrollHeight;
            }
        };

        const cacheMessages = (messages) => {
            if (window.appStorage && window.appStorage.chatCache) {
                window.appStorage.chatCache.saveMessages(messages);
            }
        };

        // XSS-safe DOM builder: never uses innerHTML on untrusted content
        const buildMessageElement = (msg) => {
            const isMine = Number(msg.senderId) === currentMemberId;
            const article = document.createElement("article");
            article.className = isMine ? "chat-msg chat-msg--mine" : "chat-msg";
            article.dataset.messageId = String(msg.id);

            const avatar = document.createElement("span");
            avatar.className = "avatar avatar--sm";
            if (msg.senderAvatarUrl) {
                const img = document.createElement("img");
                img.className = "avatar__img";
                img.src = msg.senderAvatarUrl;
                img.alt = msg.senderUsername || "";
                avatar.appendChild(img);
            } else {
                const fallback = document.createElement("span");
                fallback.className = "avatar__fallback";
                fallback.textContent = msg.senderUsername ? msg.senderUsername.charAt(0) : "?";
                avatar.appendChild(fallback);
            }

            const body = document.createElement("div");
            body.className = "chat-msg__body";

            const meta = document.createElement("div");
            meta.className = "chat-msg__meta";

            const author = document.createElement("span");
            author.className = "chat-msg__author";
            author.textContent = msg.senderUsername || "";

            const time = document.createElement("time");
            time.className = "chat-msg__time";
            if (msg.createdAt) {
                time.dateTime = msg.createdAt;
            }
            time.textContent = formatTime(msg.createdAt);

            meta.appendChild(author);
            meta.appendChild(time);

            const bubble = document.createElement("p");
            bubble.className = "chat-msg__bubble";
            bubble.textContent = msg.content || "";

            body.appendChild(meta);
            body.appendChild(bubble);

            article.appendChild(avatar);
            article.appendChild(body);
            return article;
        };

        // Replayed, live and older-page messages can arrive in any order, so the position always follows the id.
        // Returns false for a message that is already on screen.
        const insertMessage = (msg) => {
            if (!messageList || !msg || msg.id == null) {
                return false;
            }
            const id = Number(msg.id);
            if (Number.isNaN(id) || renderedIds.has(id)) {
                return false;
            }
            renderedIds.add(id);

            let successor = null;
            let cursor = messageList.lastElementChild;
            while (cursor && cursor.dataset.messageId && Number(cursor.dataset.messageId) > id) {
                successor = cursor;
                cursor = cursor.previousElementSibling;
            }
            messageList.insertBefore(buildMessageElement(msg), successor);
            if (emptyState) {
                emptyState.classList.add("is-hidden");
            }
            return true;
        };

        const appendMessage = (msg) => {
            const shouldScroll = isNearBottom();
            if (!insertMessage(msg)) {
                return;
            }
            if (shouldScroll) {
                scrollToBottom();
            }
            cacheMessages([msg]);
        };

        const prependMessages = (messages) => {
            if (!messageList || !Array.isArray(messages)) {
                return;
            }
            const previousHeight = messageList.scrollHeight;
            const added = messages.filter((msg) => insertMessage(msg));
            if (added.length > 0) {
                // Keep the messages the reader was looking at in place.
                messageList.scrollTop += messageList.scrollHeight - previousHeight;
                cacheMessages(added);
            }
        };

        const setNextBeforeId = (page) => {
            nextBeforeId = page.hasMore ? page.nextBeforeId : null;
            if (loadMoreWrap) {
                loadMoreWrap.classList.toggle("is-hidden", nextBeforeId === null);
            }
        };

        const closeActiveStream = () => {
            if (reconnectTimer) {
                clearTimeout(reconnectTimer);
                reconnectTimer = null;
            }
            if (activeEventSource) {
                activeEventSource.close();
                activeEventSource = null;
            }
            if (activeFetchAbort) {
                activeFetchAbort.abort();
                activeFetchAbort = null;
            }
        };

        const reasonFromProblem = (problem) => (
            problem && problem.code === "DUPLICATE_LOGIN" ? REASON_DUPLICATE_LOGIN : REASON_EXPIRED
        );

        const endSession = async (reason) => {
            if (closedIntentionally) {
                return;
            }
            closedIntentionally = true;
            closeActiveStream();
            setStatus("offline");
            if (window.appStorage) {
                if (reason === REASON_EXPIRED) {
                    // The same person will most likely sign in again, so the unsent draft is kept.
                    window.appStorage.session.remove("bearerToken");
                    await window.appStorage.clearChatCache();
                } else {
                    await window.appStorage.clearSessionCaches();
                }
            }
            window.location.assign(
                reason === REASON_LOGOUT ? loginUrl : `${loginUrl}?reason=${encodeURIComponent(reason)}`
            );
        };

        // The server could not replay the gap (more than one page behind): rebuild from the latest page.
        const resyncLatest = async () => {
            if (closedIntentionally) {
                return;
            }
            let page = null;
            try {
                const result = await window.appHttp.requestJson(messagesEndpoint);
                if (result.status === 401) {
                    await endSession(reasonFromProblem(result.data));
                    return;
                }
                if (result.ok && result.data) {
                    page = result.data;
                }
            } catch (_err) {
                // Retried below.
            }
            if (closedIntentionally) {
                return;
            }
            if (!page) {
                setTimeout(resyncLatest, RESYNC_RETRY_DELAY_MS);
                return;
            }
            const messages = Array.isArray(page.messages) ? page.messages : [];
            if (messages.length === 0 || !messageList) {
                return;
            }
            // Everything older than the fetched page is no longer contiguous with it; "load more" brings it back.
            const ids = messages.map((msg) => Number(msg.id));
            const oldestId = Math.min(...ids);
            lastEventId = Math.max(lastEventId, ...ids);
            for (const node of messageList.querySelectorAll("[data-message-id]")) {
                const id = Number(node.dataset.messageId);
                if (id < oldestId) {
                    renderedIds.delete(id);
                    node.remove();
                }
            }
            const added = messages.filter((msg) => insertMessage(msg));
            setNextBeforeId(page);
            scrollToBottom();
            cacheMessages(added);
        };

        const handleSseEvent = (eventName, rawData) => {
            if (closedIntentionally) {
                return;
            }
            let data = null;
            try {
                data = JSON.parse(rawData);
            } catch (_err) {
                // Ignore a malformed payload; the event name alone is still meaningful below.
            }
            if (eventName === "session-expired") {
                const reason = data && data.reason;
                endSession(reason === REASON_LOGOUT || reason === REASON_EXPIRED ? reason : REASON_DUPLICATE_LOGIN);
                return;
            }
            if (eventName === "connected" || eventName === "heartbeat") {
                reconnectAttempts = 0;
                setStatus("connected");
                if (data) {
                    updateOnlineCount(data.onlineCount);
                }
                return;
            }
            if (eventName === "resync") {
                resyncLatest();
                return;
            }
            if (eventName === "message" && data) {
                const id = Number(data.id);
                if (Number.isSafeInteger(id) && id > 0) {
                    lastEventId = Math.max(lastEventId, id);
                    appendMessage(data);
                }
            }
        };

        const scheduleReconnect = () => {
            if (closedIntentionally) {
                return;
            }
            setStatus("reconnecting");
            const ceiling = Math.min(RECONNECT_MAX_DELAY_MS, RECONNECT_BASE_DELAY_MS * 2 ** reconnectAttempts);
            reconnectAttempts += 1;
            // Jitter keeps every client from reconnecting at the same instant after a server restart.
            const delay = ceiling / 2 + Math.random() * (ceiling / 2);
            reconnectTimer = setTimeout(connectStream, delay);
        };

        // EventSource hides the HTTP status. Once it gives up (readyState CLOSED, e.g. on a 401 or 5xx response),
        // ask the session endpoint whether the session ended or the server was only briefly unavailable.
        const recoverEventSource = async () => {
            if (closedIntentionally || recovering) {
                return;
            }
            recovering = true;
            closeActiveStream();
            setStatus("reconnecting");
            try {
                const result = await window.appHttp.requestJson(sessionEndpoint);
                if (result.status === 401) {
                    await endSession(reasonFromProblem(result.data));
                    return;
                }
            } catch (_err) {
                // Network failure: keep retrying with backoff.
            } finally {
                recovering = false;
            }
            scheduleReconnect();
        };

        const connectEventSource = () => {
            closeActiveStream();
            // A new EventSource cannot send Last-Event-ID, so the resume point travels in the query string.
            // The browser's own retries add the header, which the server prefers.
            const es = new EventSource(`${streamEndpoint}?lastEventId=${lastEventId}`, { withCredentials: true });
            activeEventSource = es;

            for (const eventName of ["connected", "heartbeat", "message", "resync", "session-expired"]) {
                es.addEventListener(eventName, (e) => {
                    if (es === activeEventSource) {
                        handleSseEvent(eventName, e.data);
                    }
                });
            }
            es.onerror = () => {
                if (closedIntentionally || es !== activeEventSource) {
                    return;
                }
                if (es.readyState === EventSource.CLOSED) {
                    recoverEventSource();
                } else {
                    setStatus("reconnecting");
                }
            };
        };

        // ADR-0016 Bearer fallback: fetch ReadableStream SSE parser (no token in URL query!)
        const connectBearerFetchStream = async () => {
            closeActiveStream();
            const token = window.appStorage ? window.appStorage.session.get("bearerToken", null) : null;
            if (!token) {
                await endSession(REASON_EXPIRED);
                return;
            }
            const controller = new AbortController();
            activeFetchAbort = controller;

            try {
                const response = await fetch(streamEndpoint, {
                    method: "GET",
                    headers: {
                        Accept: "text/event-stream",
                        Authorization: `Bearer ${token}`,
                        "Last-Event-ID": String(lastEventId)
                    },
                    signal: controller.signal
                });
                if (response.status === 401) {
                    const problem = await response.json().catch(() => null);
                    await endSession(reasonFromProblem(problem));
                    return;
                }
                if (!response.ok || !response.body) {
                    scheduleReconnect();
                    return;
                }
                const reader = response.body.getReader();
                const decoder = new TextDecoder("utf-8");
                let buffer = "";

                while (!closedIntentionally) {
                    const { value, done } = await reader.read();
                    if (done) {
                        break;
                    }
                    buffer += decoder.decode(value, { stream: true });
                    const frames = buffer.split(/\r?\n\r?\n/);
                    buffer = frames.pop() || "";
                    for (const frame of frames) {
                        let eventName = "message";
                        const dataLines = [];
                        for (const line of frame.split(/\r?\n/)) {
                            if (line.startsWith("event:")) {
                                eventName = line.slice(6).trim();
                            } else if (line.startsWith("data:")) {
                                dataLines.push(line.slice(5).trim());
                            }
                        }
                        if (dataLines.length > 0) {
                            handleSseEvent(eventName, dataLines.join("\n"));
                        }
                    }
                }
                scheduleReconnect();
            } catch (_err) {
                // An aborted fetch was replaced or closed on purpose; only a real failure reconnects.
                if (!controller.signal.aborted) {
                    scheduleReconnect();
                }
            }
        };

        // Cookie EventSource vs bearer fetch ReadableStream
        const connectStream = () => {
            if (useBearerTransport) {
                connectBearerFetchStream();
            } else {
                connectEventSource();
            }
        };

        // Draft persistence via sessionStorage (ADR-0015)
        const syncCharCount = () => {
            if (charCount && textarea) {
                charCount.textContent = `${textarea.value.length} / ${maxLength}`;
            }
        };

        if (textarea) {
            const savedDraft = window.appStorage ? window.appStorage.session.get("chatDraft", "") : "";
            if (savedDraft) {
                textarea.value = savedDraft;
            }
            syncCharCount();

            textarea.addEventListener("input", () => {
                draftRevision += 1;
                syncCharCount();
                if (!closedIntentionally && window.appStorage) {
                    if (textarea.value) {
                        window.appStorage.session.set("chatDraft", textarea.value);
                    } else {
                        window.appStorage.session.remove("chatDraft");
                    }
                }
            });

            textarea.addEventListener("keydown", (event) => {
                if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
                    event.preventDefault();
                    if (composerForm) {
                        composerForm.requestSubmit();
                    }
                }
            });
        }

        if (composerForm) {
            composerForm.addEventListener("submit", async (event) => {
                event.preventDefault();
                if (closedIntentionally || sending || !textarea) {
                    return;
                }
                const content = textarea.value.trim();
                if (!content) {
                    return;
                }
                clearError();
                sending = true;
                const submittedRevision = draftRevision;
                const originalLabel = sendLabel ? sendLabel.textContent : "";
                if (sendButton) sendButton.disabled = true;
                if (sendLabel && root.dataset.msgSending) {
                    sendLabel.textContent = root.dataset.msgSending;
                }
                try {
                    const result = await window.appHttp.requestJson(messagesEndpoint, {
                        method: "POST",
                        body: JSON.stringify({ content })
                    });
                    if (closedIntentionally) {
                        return;
                    }
                    if (result.ok && result.data) {
                        if (draftRevision === submittedRevision) {
                            textarea.value = "";
                            syncCharCount();
                            if (window.appStorage) {
                                window.appStorage.session.remove("chatDraft");
                            }
                        }
                        appendMessage(result.data);
                        return;
                    }
                    if (result.status === 401) {
                        await endSession(reasonFromProblem(result.data));
                        return;
                    }
                    const problem = result.data || {};
                    showError(problem.detail || problem.title || root.dataset.msgNetwork || "Send failed");
                } catch (_err) {
                    showError(root.dataset.msgNetwork || "Network error");
                } finally {
                    sending = false;
                    if (sendButton) sendButton.disabled = false;
                    if (sendLabel) sendLabel.textContent = originalLabel;
                }
            });
        }

        if (loadMoreBtn) {
            loadMoreBtn.addEventListener("click", async () => {
                if (closedIntentionally || nextBeforeId === null || loadMoreBtn.disabled) {
                    return;
                }
                clearError();
                const originalText = loadMoreBtn.textContent;
                loadMoreBtn.disabled = true;
                if (root.dataset.msgLoadingMore) {
                    loadMoreBtn.textContent = root.dataset.msgLoadingMore;
                }
                try {
                    const result = await window.appHttp.requestJson(
                        `${messagesEndpoint}?beforeId=${encodeURIComponent(nextBeforeId)}`
                    );
                    if (closedIntentionally) {
                        return;
                    }
                    if (result.ok && result.data) {
                        prependMessages(result.data.messages || []);
                        setNextBeforeId(result.data);
                        return;
                    }
                    if (result.status === 401) {
                        await endSession(reasonFromProblem(result.data));
                        return;
                    }
                    const problem = result.data || {};
                    showError(problem.detail || problem.title || root.dataset.msgNetwork || "Load failed");
                } catch (_err) {
                    showError(root.dataset.msgNetwork || "Network error");
                } finally {
                    loadMoreBtn.disabled = false;
                    loadMoreBtn.textContent = originalText;
                }
            });
        }

        // The server-rendered list is the source of truth. If it is empty, anything still cached belongs to an
        // earlier state of the lounge and its ids would collide with the messages that come next.
        if (renderedIds.size === 0 && window.appStorage && window.appStorage.chatCache) {
            window.appStorage.chatCache.clear();
        }
        scrollToBottom();

        connectStream();

        window.addEventListener("beforeunload", () => {
            closedIntentionally = true;
            closeActiveStream();
        });
    };

    document.addEventListener("DOMContentLoaded", initChatLounge);
})();
