package com.tyranor.next.age;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析并规范化 Tyranor-Next 下发的 AGE 引擎设置（SETTINGS_JSON）。
 * 保持纯 Java 实现（无 Android 依赖），供宿主与桌面 JVM 单元测试共用。
 */
public final class AgeSettings {
    public static final int MAX_SETTINGS_BYTES = 32 * 1024;

    public static final String RENDER_GL = "gl";
    public static final String RENDER_SOFTWARE = "software";
    public static final String CHINESE_AUTO = "auto";
    public static final String CHINESE_ON = "on";
    public static final String CHINESE_OFF = "off";

    private static final Pattern ENTRY_PATTERN = Pattern.compile(
        "\"([A-Za-z0-9_]+)\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\"|true|false|-?\\d+|null)"
    );

    public final String renderBackend;
    public final String chineseText;
    public final String language;
    public final boolean noMods;
    public final boolean allowBmpAsAgf;
    public final boolean touchControls;

    public AgeSettings(
        String renderBackend,
        String chineseText,
        String language,
        boolean noMods,
        boolean allowBmpAsAgf,
        boolean touchControls
    ) {
        this.renderBackend = normalizeRenderBackend(renderBackend);
        this.chineseText = normalizeChineseText(chineseText);
        this.language = normalizeLanguage(language);
        this.noMods = noMods;
        this.allowBmpAsAgf = allowBmpAsAgf;
        this.touchControls = touchControls;
    }

    public static AgeSettings defaults() {
        return new AgeSettings(RENDER_GL, CHINESE_AUTO, "", true, false, true);
    }

    public static AgeSettings parse(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return defaults();
        }
        String trimmed = rawJson.trim();
        if (trimmed.length() > MAX_SETTINGS_BYTES) {
            throw new IllegalArgumentException("SETTINGS_JSON exceeds 32 KiB limit.");
        }
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw new IllegalArgumentException("SETTINGS_JSON must be a JSON object.");
        }
        Map<String, String> scalars = parseFlatObject(trimmed);
        String render = scalars.getOrDefault("renderBackend", RENDER_GL);
        String chinese = scalars.getOrDefault("chineseText", CHINESE_AUTO);
        String lang = scalars.getOrDefault("language", "");
        boolean noMods = parseBoolean(scalars.get("noMods"), true);
        boolean allowBmp = parseBoolean(scalars.get("allowBmpAsAgf"), false);
        boolean touch = parseBoolean(scalars.get("touchControls"), true);
        return new AgeSettings(render, chinese, lang, noMods, allowBmp, touch);
    }

    public String toLaunchConfigJson(String gameDir, String localeFallback) {
        String effectiveLanguage = !language.isEmpty() ? language : normalizeLanguage(localeFallback);
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"gameRoot\": ").append(jsonString(gameDir)).append(",\n");
        sb.append("  \"noMods\": ").append(noMods).append(",\n");
        if (!effectiveLanguage.isEmpty()) {
            sb.append("  \"language\": ").append(jsonString(effectiveLanguage)).append(",\n");
        }
        sb.append("  \"chineseText\": ").append(jsonString(chineseText)).append(",\n");
        sb.append("  \"touchControls\": ").append(touchControls).append(",\n");
        sb.append("  \"tynHost\": true\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static String normalizeRenderBackend(String raw) {
        if (raw == null) return RENDER_GL;
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if ("software".equals(v) || "cpu".equals(v)) return RENDER_SOFTWARE;
        return RENDER_GL;
    }

    public static String normalizeChineseText(String raw) {
        if (raw == null) return CHINESE_AUTO;
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if (CHINESE_ON.equals(v) || "true".equals(v)) return CHINESE_ON;
        if (CHINESE_OFF.equals(v) || "false".equals(v)) return CHINESE_OFF;
        return CHINESE_AUTO;
    }

    public static String normalizeLanguage(String raw) {
        if (raw == null) return "";
        String v = raw.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        if (v.isEmpty()) return "";
        if ("zh-cn".equals(v) || "zh-sg".equals(v) || "zh-hans".equals(v) || "zh".equals(v)) {
            return "zh-hans";
        }
        if ("zh-tw".equals(v) || "zh-hk".equals(v) || "zh-mo".equals(v) || "zh-hant".equals(v)) {
            return "zh-hant";
        }
        if (v.startsWith("ja")) return "ja";
        if (v.startsWith("en")) return "en";
        return v;
    }

    private static boolean parseBoolean(String value, boolean fallback) {
        if (value == null || "null".equals(value)) return fallback;
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IllegalArgumentException("Expected boolean value, got: " + value);
    }

    private static Map<String, String> parseFlatObject(String json) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher matcher = ENTRY_PATTERN.matcher(json);
        while (matcher.find()) {
            String key = matcher.group(1);
            String rawVal = matcher.group(2);
            if (rawVal.startsWith("\"")) {
                out.put(key, unescapeJsonString(rawVal.substring(1, rawVal.length() - 1)));
            } else {
                out.put(key, rawVal);
            }
        }
        return out;
    }

    private static String unescapeJsonString(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    default: sb.append(next); break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String jsonString(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 2);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
        return sb.toString();
    }
}
