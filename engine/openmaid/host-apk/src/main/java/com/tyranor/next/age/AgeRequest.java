package com.tyranor.next.age;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Tyranor-Next 外部启动请求校验器与规范化模型（按不可信输入校验，无 Android 依赖）。
 */
public final class AgeRequest {
    private static final Pattern GAME_KEY_REGEX = Pattern.compile("^[0-9a-f]{16,64}$");
    private static final Pattern PROFILE_REGEX = Pattern.compile("^[a-z0-9_-]{1,64}$");

    public static final class RawInput {
        public final int protocolVersion;
        public final String engine;
        public final String gameId;
        public final String gameName;
        public final String gameKey;
        public final String gameDir;
        public final String launchTarget;
        public final String settingsJson;
        public final String locale;

        public RawInput(
            int protocolVersion,
            String engine,
            String gameId,
            String gameName,
            String gameKey,
            String gameDir,
            String launchTarget,
            String settingsJson,
            String locale
        ) {
            this.protocolVersion = protocolVersion;
            this.engine = engine;
            this.gameId = gameId;
            this.gameName = gameName;
            this.gameKey = gameKey;
            this.gameDir = gameDir;
            this.launchTarget = launchTarget;
            this.settingsJson = settingsJson;
            this.locale = locale;
        }
    }

    public static final class ParseResult {
        public final AgeRequest request;
        public final String error;

        private ParseResult(AgeRequest request, String error) {
            this.request = request;
            this.error = error;
        }

        public static ParseResult ok(AgeRequest request) {
            return new ParseResult(request, null);
        }

        public static ParseResult fail(String error) {
            return new ParseResult(null, error);
        }

        public boolean isOk() {
            return request != null;
        }
    }

    public final String gameId;
    public final String gameName;
    public final String gameKey;
    public final String gameDir;
    public final String profileId;
    public final AgeSettings settings;
    public final String locale;

    private AgeRequest(
        String gameId,
        String gameName,
        String gameKey,
        String gameDir,
        String profileId,
        AgeSettings settings,
        String locale
    ) {
        this.gameId = gameId;
        this.gameName = gameName;
        this.gameKey = gameKey;
        this.gameDir = gameDir;
        this.profileId = profileId;
        this.settings = settings;
        this.locale = locale;
    }

    public static ParseResult tryParse(RawInput input, AgeCatalog catalog, Predicate<String> directoryExists) {
        if (input == null) {
            return ParseResult.fail("Missing launch request.");
        }
        if (input.protocolVersion != AgeContract.PROTOCOL_VERSION) {
            return ParseResult.fail("Unsupported protocolVersion: " + input.protocolVersion);
        }
        if (input.engine == null || !AgeContract.ENGINE_ID.equals(input.engine.trim())) {
            return ParseResult.fail("Mismatched engine: " + input.engine);
        }

        String canonicalDir;
        try {
            canonicalDir = validateDirectory(input.gameDir, directoryExists);
        } catch (IllegalArgumentException ex) {
            return ParseResult.fail(ex.getMessage());
        }

        String cleanProfile = null;
        if (input.launchTarget != null && !input.launchTarget.trim().isEmpty()) {
            String candidate = input.launchTarget.trim().toLowerCase(Locale.ROOT);
            if (!PROFILE_REGEX.matcher(candidate).matches()) {
                return ParseResult.fail("Invalid launchTarget profile format: " + input.launchTarget);
            }
            if (catalog != null && !catalog.containsProfile(candidate)) {
                return ParseResult.fail("Unknown AGE profile in launchTarget: " + candidate);
            }
            cleanProfile = candidate;
        }

        AgeSettings settings;
        try {
            settings = AgeSettings.parse(input.settingsJson);
        } catch (IllegalArgumentException ex) {
            return ParseResult.fail("Invalid settingsJson: " + ex.getMessage());
        }

        String gameKey;
        if (input.gameKey != null && !input.gameKey.trim().isEmpty()) {
            String candidateKey = input.gameKey.trim().toLowerCase(Locale.ROOT);
            if (!GAME_KEY_REGEX.matcher(candidateKey).matches()) {
                return ParseResult.fail("Invalid gameKey format (expected 16-64 lower hex chars).");
            }
            gameKey = candidateKey;
        } else {
            gameKey = computeGameKey(canonicalDir, cleanProfile != null ? cleanProfile : "");
        }

        String gameName = sanitizeDisplayText(input.gameName);
        if (gameName == null) {
            int slash = Math.max(canonicalDir.lastIndexOf('/'), canonicalDir.lastIndexOf('\\'));
            gameName = (slash >= 0 && slash + 1 < canonicalDir.length())
                ? canonicalDir.substring(slash + 1)
                : "AGE Game";
        }
        String gameId = sanitizeDisplayText(input.gameId);
        if (gameId == null) {
            gameId = gameKey;
        }
        String locale = AgeSettings.normalizeLanguage(input.locale);
        return ParseResult.ok(new AgeRequest(
            gameId,
            gameName,
            gameKey,
            canonicalDir,
            cleanProfile,
            settings,
            locale.isEmpty() ? null : locale
        ));
    }

    public static String computeGameKey(String canonicalGameDir, String profileOrTarget) {
        String trimmedDir = canonicalGameDir == null ? "" : canonicalGameDir.trim();
        while (trimmedDir.length() > 1 && (trimmedDir.endsWith("/") || trimmedDir.endsWith("\\"))) {
            trimmedDir = trimmedDir.substring(0, trimmedDir.length() - 1);
        }
        String trimmedTarget = profileOrTarget == null ? "" : profileOrTarget.trim();
        String payload = trimmedTarget + "\n" + trimmedDir;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String validateDirectory(String rawDir, Predicate<String> directoryExists) {
        if (rawDir == null || rawDir.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing gameDir.");
        }
        String trimmed = rawDir.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '\0' || Character.isISOControl(c)) {
                throw new IllegalArgumentException("gameDir contains control characters.");
            }
        }
        boolean isWindowsAbs = trimmed.length() >= 3
            && Character.isLetter(trimmed.charAt(0))
            && trimmed.charAt(1) == ':'
            && (trimmed.charAt(2) == '/' || trimmed.charAt(2) == '\\');
        if (!trimmed.startsWith("/") && !isWindowsAbs) {
            throw new IllegalArgumentException("gameDir must be an absolute path.");
        }
        for (String segment : trimmed.split("[/\\\\]")) {
            if (".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("gameDir must not contain '.' or '..' segments.");
            }
        }
        String normalized = trimmed;
        while (normalized.length() > 1 && (normalized.endsWith("/") || normalized.endsWith("\\"))) {
            if (isWindowsAbs && normalized.length() == 3) break;
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (isPrivateForeignAppDataPath(normalized)) {
            throw new IllegalArgumentException("gameDir must not point inside another app's Android/data or Android/obb.");
        }
        if (directoryExists == null || !directoryExists.test(normalized)) {
            throw new IllegalArgumentException("Game directory does not exist: " + normalized);
        }
        return normalized;
    }

    private static boolean isPrivateForeignAppDataPath(String normalized) {
        String lower = normalized.toLowerCase(Locale.ROOT).replace('\\', '/');
        if (!lower.contains("/android/data/") && !lower.contains("/android/obb/")) {
            return false;
        }
        return !lower.contains("/android/data/" + AgeContract.PACKAGE_NAME + "/");
    }

    private static String sanitizeDisplayText(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String trimmed = raw.trim();
        StringBuilder clean = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (!Character.isISOControl(c)) {
                clean.append(c);
            }
        }
        if (clean.length() == 0) {
            return null;
        }
        return clean.length() > 200 ? clean.substring(0, 200) : clean.toString();
    }
}
