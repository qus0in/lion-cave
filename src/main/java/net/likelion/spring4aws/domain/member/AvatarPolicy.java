package net.likelion.spring4aws.domain.member;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;

public final class AvatarPolicy {

    private AvatarPolicy() {
    }

    public record ValidatedAvatar(
            String objectKey,
            String contentType,
            byte[] bytes
    ) {
    }

    public static ValidatedAvatar validateAndBuildKey(
            Long memberId,
            String originalFilename,
            String rawContentType,
            byte[] bytes,
            long maxSizeBytes,
            List<String> allowedContentTypes,
            List<String> allowedExtensions
    ) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "error.avatar.empty");
        }
        if (bytes.length > maxSizeBytes) {
            throw new BusinessException(ErrorCode.PAYLOAD_TOO_LARGE, "error.avatar.too-large");
        }

        String contentType = rawContentType == null ? "" : rawContentType.trim().toLowerCase(Locale.ROOT);
        if (!allowedContentTypes.contains(contentType)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "error.avatar.invalid-type");
        }

        String extension = extractExtension(originalFilename);
        if (extension == null || !allowedExtensions.contains(extension)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "error.avatar.invalid-type");
        }

        String detectedType = detectMagicContentType(bytes);
        if (detectedType == null || !detectedType.equals(contentType) || !matchesExtension(detectedType, extension)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "error.avatar.invalid-signature");
        }

        String canonicalExt = canonicalExtension(detectedType);
        String key = "avatars/" + memberId + "/" + UUID.randomUUID() + "." + canonicalExt;
        return new ValidatedAvatar(key, detectedType, bytes);
    }

    private static String extractExtension(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == filename.length() - 1) {
            return null;
        }
        return filename.substring(dotIndex + 1).trim().toLowerCase(Locale.ROOT);
    }

    private static String detectMagicContentType(byte[] bytes) {
        // JPEG: FF D8 FF
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "image/png";
        }
        // WebP: RIFF....WEBP
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static boolean matchesExtension(String contentType, String extension) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg".equals(extension) || "jpeg".equals(extension);
            case "image/png" -> "png".equals(extension);
            case "image/webp" -> "webp".equals(extension);
            default -> false;
        };
    }

    private static String canonicalExtension(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new IllegalArgumentException("Unsupported contentType: " + contentType);
        };
    }
}
