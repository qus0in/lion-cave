(() => {
    const initAvatarUploader = () => {
        const root = document.querySelector("[data-avatar-uploader]");
        if (!root) {
            return;
        }

        const fileInput = root.querySelector("[data-avatar-input]");
        const uploadForm = root.querySelector("[data-avatar-form]");
        const uploadButton = root.querySelector("[data-avatar-submit]");
        const uploadLabel = root.querySelector("[data-avatar-submit-label]");
        const resetButton = root.querySelector("[data-avatar-reset]");
        const feedbackBanner = root.querySelector("[data-avatar-feedback]");
        const feedbackText = root.querySelector("[data-avatar-feedback-text]");
        const feedbackIcon = root.querySelector("[data-avatar-feedback-icon]");

        const maxSizeBytes = Number(root.dataset.maxSizeBytes || "5242880");
        const allowedMimes = (root.dataset.allowedMimes || "image/jpeg,image/png,image/webp")
            .split(",")
            .map((v) => v.trim().toLowerCase())
            .filter(Boolean);

        const preview = root.querySelector("[data-avatar-preview] [data-user-avatar]");
        let savedAvatarUrl = preview.querySelector("[data-avatar-img]").getAttribute("src");
        let localPreviewObjectUrl = null;
        let pending = false;

        const setPending = (value) => {
            pending = value;
            fileInput.disabled = value;
            uploadButton.disabled = value;
            resetButton.disabled = value;
        };

        const clearFeedback = () => {
            if (!feedbackBanner || !feedbackText) {
                return;
            }
            feedbackBanner.classList.add("is-hidden");
            feedbackBanner.classList.remove("alert-banner--danger", "alert-banner--success");
            feedbackText.textContent = "";
        };

        const showFeedback = (tone, message) => {
            if (!feedbackBanner || !feedbackText) {
                return;
            }
            feedbackBanner.classList.remove("is-hidden", "alert-banner--danger", "alert-banner--success");
            feedbackBanner.classList.add(tone === "success" ? "alert-banner--success" : "alert-banner--danger");
            if (feedbackIcon) {
                feedbackIcon.setAttribute("icon", tone === "success" ? "shield-check" : "shield-alert");
            }
            feedbackText.textContent = message;
        };

        const renderAvatar = (container, avatarUrl) => {
            const img = container.querySelector("[data-avatar-img]");
            const fallback = container.querySelector("[data-avatar-fallback]");
            if (avatarUrl) {
                img.src = avatarUrl;
            } else {
                img.removeAttribute("src");
            }
            img.classList.toggle("is-hidden", !avatarUrl);
            fallback.classList.toggle("is-hidden", Boolean(avatarUrl));
        };

        const clearPreview = () => {
            renderAvatar(preview, savedAvatarUrl);
            if (localPreviewObjectUrl) {
                URL.revokeObjectURL(localPreviewObjectUrl);
                localPreviewObjectUrl = null;
            }
        };

        const saveAvatar = (avatarUrl) => {
            savedAvatarUrl = avatarUrl;
            clearPreview();
            fileInput.value = "";
            for (const container of document.querySelectorAll("[data-user-avatar]")) {
                renderAvatar(container, savedAvatarUrl);
            }
        };

        const validateFile = (file) => {
            if (!file) {
                showFeedback("danger", root.dataset.msgNoFile || "No file selected");
                return false;
            }
            if (file.size > maxSizeBytes) {
                showFeedback("danger", root.dataset.msgTooLarge || "File too large");
                return false;
            }
            const fileType = (file.type || "").toLowerCase();
            if (fileType && !allowedMimes.includes(fileType)) {
                showFeedback("danger", root.dataset.msgInvalidType || "Invalid file type");
                return false;
            }
            return true;
        };

        if (fileInput) {
            fileInput.addEventListener("change", () => {
                clearFeedback();
                clearPreview();
                const file = fileInput.files[0];
                if (!file) {
                    return;
                }
                if (!validateFile(file)) {
                    fileInput.value = "";
                    return;
                }
                localPreviewObjectUrl = URL.createObjectURL(file);
                renderAvatar(preview, localPreviewObjectUrl);
            });
        }

        if (uploadForm) {
            uploadForm.addEventListener("submit", async (event) => {
                event.preventDefault();
                if (pending) {
                    return;
                }
                clearFeedback();
                const file = fileInput && fileInput.files && fileInput.files[0];
                if (!validateFile(file)) {
                    return;
                }

                const originalText = uploadLabel ? uploadLabel.textContent : "";
                setPending(true);
                if (uploadLabel && root.dataset.msgUploading) {
                    uploadLabel.textContent = root.dataset.msgUploading;
                }

                try {
                    const formData = new FormData();
                    formData.append("file", file);
                    const result = await window.appHttp.requestJson(root.dataset.uploadEndpoint, {
                        method: "POST",
                        body: formData
                    });
                    if (result.ok && result.data) {
                        saveAvatar(result.data.avatarUrl);
                        showFeedback("success", root.dataset.msgUploadSuccess || "Uploaded");
                        return;
                    }
                    const problem = result.data || {};
                    showFeedback("danger", problem.detail || problem.title || root.dataset.msgNetwork || "Upload failed");
                } catch (_err) {
                    showFeedback("danger", root.dataset.msgNetwork || "Network error");
                } finally {
                    setPending(false);
                    if (uploadLabel) {
                        uploadLabel.textContent = originalText;
                    }
                }
            });
        }

        if (resetButton) {
            resetButton.addEventListener("click", async () => {
                if (pending) {
                    return;
                }
                clearFeedback();
                setPending(true);
                try {
                    const result = await window.appHttp.requestJson(root.dataset.resetEndpoint, {
                        method: "DELETE"
                    });
                    if (result.ok) {
                        saveAvatar(null);
                        showFeedback("success", root.dataset.msgResetSuccess || "Reset");
                        return;
                    }
                    const problem = result.data || {};
                    showFeedback("danger", problem.detail || problem.title || root.dataset.msgNetwork || "Reset failed");
                } catch (_err) {
                    showFeedback("danger", root.dataset.msgNetwork || "Network error");
                } finally {
                    setPending(false);
                }
            });
        }
    };

    document.addEventListener("DOMContentLoaded", initAvatarUploader);
})();
