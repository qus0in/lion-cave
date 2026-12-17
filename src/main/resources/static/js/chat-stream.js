(() => {
    const initChatLounge = () => {
        const root = document.querySelector("[data-chat-lounge]");
        if (!root) {
            return;
        }

        const currentMemberId = Number(root.dataset.currentMemberId || "0");
        const maxLength = Number(root.dataset.maxLength || "1000");
        const streamEndpoint = root.dataset.streamEndpoint || "/api/chat/stream";
        const messagesEndpoint = root.dataset.messagesEndpoint || "/api/chat/messages";
        const duplicateRedirect = root.dataset.duplicateRedirect || "/login?reason=duplicate_login";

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
        let lastEventId = root.dataset.lastMessageId ? Number(root.dataset.lastMessageId) : null;
        let activeEventSource = null;
        let activeFetchAbort = null;
        let reconnectTimer = null;
        let closedIntentionally = false;

        const renderedIds = new Set();
        const existingNodes = messageList ? messageList.querySelectorAll("[data-message-id]") : [];
        for (const node of existingNodes) {
            const id = Number(node.dataset.messageId);
            if (!Number.isNaN(id)) {
                renderedIds.add(id);
                if (lastEventId === null || id > lastEventId) {
                    lastEventId = id;
                }
            }
        }

        const formatTime = (isoString) => {
            try {
                const date = new Date(isoString);
                if (Number.isNaN(date.getTime())) {
                    return "";
                }
                return date.toLocaleTimeString("ko-KR", { hour: "2-digit", minute: "2-digit", hour12: false });
            } catch (_err) {
                return "";
            }
        };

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

        const appendMessage = (msg, autoScroll = true) => {
            if (!messageList || !msg || msg.id == null) {
                return;
            }
            const id = Number(msg.id);
            if (renderedIds.has(id)) {
                return;
            }
            const shouldScroll = autoScroll && isNearBottom();
            renderedIds.add(id);
            if (lastEventId === null || id > lastEventId) {
                lastEventId = id;
            }
            if (emptyState) {
                emptyState.classList.add("is-hidden");
            }
            messageList.appendChild(buildMessageElement(msg));
            if (shouldScroll) {
                scrollToBottom();
            }
            if (window.appStorage && window.appStorage.chatCache) {
                window.appStorage.chatCache.saveMessages([msg]);
            }
        };

        const prependMessages = (messages) => {
            if (!messageList || !Array.isArray(messages) || messages.length === 0) {
                return;
            }
            const previousHeight = messageList.scrollHeight;
            const anchor = loadMoreWrap ? loadMoreWrap.nextSibling : messageList.firstChild;
            const fragment = document.createDocumentFragment();
            const newlyAdded = [];

            for (const msg of messages) {
                const id = Number(msg.id);
                if (!renderedIds.has(id)) {
                    renderedIds.add(id);
                    fragment.appendChild(buildMessageElement(msg));
                    newlyAdded.push(msg);
                }
            }
            if (newlyAdded.length > 0) {
                if (emptyState) {
                    emptyState.classList.add("is-hidden");
                }
                messageList.insertBefore(fragment, anchor);
                messageList.scrollTop += messageList.scrollHeight - previousHeight;
                if (window.appStorage && window.appStorage.chatCache) {
                    window.appStorage.chatCache.saveMessages(newlyAdded);
                }
            }
        };

        const handleSessionExpired = async () => {
            closedIntentionally = true;
            closeActiveStream();
            setStatus("offline");
            if (window.appStorage) {
                await window.appStorage.clearSessionCaches();
            }
            window.location.assign(duplicateRedirect);
        };

        const handleSseEvent = (eventName, rawData, eventId) => {
            if (eventId) {
                const parsedId = Number(eventId);
                if (!Number.isNaN(parsedId) && (lastEventId === null || parsedId > lastEventId)) {
                    lastEventId = parsedId;
                }
            }
            if (eventName === "session-expired") {
                handleSessionExpired();
                return;
            }
            if (eventName === "connected" || eventName === "heartbeat") {
                setStatus("connected");
                try {
                    const data = JSON.parse(rawData);
                    updateOnlineCount(data.onlineCount);
                } catch (_err) {
                    // Ignore malformed ping payload
                }
                return;
            }
            if (eventName === "message") {
                try {
                    const msg = JSON.parse(rawData);
                    appendMessage(msg, true);
                } catch (_err) {
                    // Ignore malformed message payload
                }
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

        const scheduleReconnect = (connectFn) => {
            if (closedIntentionally) {
                return;
            }
            setStatus("reconnecting");
            reconnectTimer = setTimeout(() => connectFn(), 3000);
        };

        const connectEventSource = () => {
            closeActiveStream();
            const es = new EventSource(streamEndpoint, { withCredentials: true });
            activeEventSource = es;

            es.addEventListener("connected", (e) => handleSseEvent("connected", e.data, e.lastEventId));
            es.addEventListener("heartbeat", (e) => handleSseEvent("heartbeat", e.data, e.lastEventId));
            es.addEventListener("message", (e) => handleSseEvent("message", e.data, e.lastEventId));
            es.addEventListener("session-expired", (e) => handleSseEvent("session-expired", e.data, e.lastEventId));
            es.onerror = () => {
                if (!closedIntentionally) {
                    setStatus("reconnecting");
                }
            };
        };

        // ADR-0016 Bearer fallback: fetch ReadableStream SSE parser (no token in URL query!)
        const connectBearerFetchStream = async () => {
            closeActiveStream();
            const token = window.appStorage ? window.appStorage.session.get("bearerToken", null) : null;
            if (!token) {
                setStatus("offline");
                return;
            }
            const controller = new AbortController();
            activeFetchAbort = controller;

            try {
                const headers = new Headers({
                    Accept: "text/event-stream",
                    Authorization: `Bearer ${token}`
                });
                if (lastEventId !== null) {
                    headers.set("Last-Event-ID", String(lastEventId));
                }
                const response = await fetch(streamEndpoint, {
                    method: "GET",
                    headers,
                    signal: controller.signal
                });
                if (response.status === 401) {
                    await handleSessionExpired();
                    return;
                }
                if (!response.ok || !response.body) {
                    scheduleReconnect(connectBearerFetchStream);
                    return;
                }
                setStatus("connected");
                const reader = response.body.getReader();
                const decoder = new TextDecoder("utf-8");
                let buffer = "";

                while (!closedIntentionally) {
                    const { value, done } = await reader.read();
                    if (done) {
                        break;
                    }
                    buffer += decoder.decode(value, { stream: true });
                    const frames = buffer.split("\n\n");
                    buffer = frames.pop() || "";
                    for (const frame of frames) {
                        let eventName = "message";
                        let eventId = null;
                        const dataLines = [];
                        for (const line of frame.split("\n")) {
                            if (line.startsWith("event:")) {
                                eventName = line.slice(6).trim();
                            } else if (line.startsWith("id:")) {
                                eventId = line.slice(3).trim();
                            } else if (line.startsWith("data:")) {
                                dataLines.push(line.slice(5).trim());
                            }
                        }
                        if (dataLines.length > 0) {
                            handleSseEvent(eventName, dataLines.join("\n"), eventId);
                        }
                    }
                }
                if (!closedIntentionally) {
                    scheduleReconnect(connectBearerFetchStream);
                }
            } catch (_err) {
                if (!closedIntentionally) {
                    scheduleReconnect(connectBearerFetchStream);
                }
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
                syncCharCount();
                if (window.appStorage) {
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
                clearError();
                if (!textarea) {
                    return;
                }
                const content = textarea.value.trim();
                if (!content) {
                    return;
                }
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
                    if (result.ok && result.data) {
                        textarea.value = "";
                        syncCharCount();
                        if (window.appStorage) {
                            window.appStorage.session.remove("chatDraft");
                        }
                        appendMessage(result.data, true);
                        return;
                    }
                    if (result.status === 401 && result.data && result.data.code === "DUPLICATE_LOGIN") {
                        await handleSessionExpired();
                        return;
                    }
                    const problem = result.data || {};
                    showError(problem.detail || problem.title || root.dataset.msgNetwork || "Send failed");
                } catch (_err) {
                    showError(root.dataset.msgNetwork || "Network error");
                } finally {
                    if (sendButton) sendButton.disabled = false;
                    if (sendLabel) sendLabel.textContent = originalLabel;
                }
            });
        }

        if (loadMoreBtn) {
            loadMoreBtn.addEventListener("click", async () => {
                if (nextBeforeId === null) {
                    return;
                }
                const originalText = loadMoreBtn.textContent;
                loadMoreBtn.disabled = true;
                if (root.dataset.msgLoadingMore) {
                    loadMoreBtn.textContent = root.dataset.msgLoadingMore;
                }
                try {
                    const result = await window.appHttp.requestJson(
                        `${messagesEndpoint}?beforeId=${encodeURIComponent(nextBeforeId)}`
                    );
                    if (result.ok && result.data) {
                        prependMessages(result.data.messages || []);
                        nextBeforeId = result.data.hasMore ? result.data.nextBeforeId : null;
                        if (nextBeforeId === null && loadMoreWrap) {
                            loadMoreWrap.classList.add("is-hidden");
                        }
                    }
                } finally {
                    loadMoreBtn.disabled = false;
                    loadMoreBtn.textContent = originalText;
                }
            });
        }

        // Hydrate from IndexedDB if SSR rendered empty list (e.g. cold cache)
        if (renderedIds.size === 0 && window.appStorage && window.appStorage.chatCache) {
            window.appStorage.chatCache.loadRecent(30).then((cached) => {
                for (const msg of cached) {
                    appendMessage(msg, false);
                }
                scrollToBottom();
            });
        } else {
            scrollToBottom();
        }

        // Start SSE stream (cookie EventSource vs bearer fetch ReadableStream)
        if (window.appHttp && window.appHttp.getAuthTransport() === "bearer") {
            connectBearerFetchStream();
        } else {
            connectEventSource();
        }

        window.addEventListener("beforeunload", () => {
            closedIntentionally = true;
            closeActiveStream();
        });
    };

    document.addEventListener("DOMContentLoaded", initChatLounge);
})();
