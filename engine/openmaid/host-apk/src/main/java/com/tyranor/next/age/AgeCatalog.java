package com.tyranor.next.age;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析随 APK 打包的 assets/tyn/profiles.json 游戏识别清单。
 */
public final class AgeCatalog {
    private static final Pattern PROFILE_ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([a-z0-9_-]+)\"");

    private final Set<String> profileIds;

    private AgeCatalog(Set<String> profileIds) {
        this.profileIds = Collections.unmodifiableSet(profileIds);
    }

    public static AgeCatalog parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("profiles.json is empty.");
        }
        if (!json.contains("\"profiles\"")) {
            throw new IllegalArgumentException("profiles.json missing profiles array.");
        }
        Set<String> ids = new TreeSet<>();
        Matcher matcher = PROFILE_ID_PATTERN.matcher(json);
        while (matcher.find()) {
            ids.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("profiles.json contains no profile entries.");
        }
        return new AgeCatalog(ids);
    }

    public boolean containsProfile(String profileId) {
        if (profileId == null || profileId.trim().isEmpty()) {
            return false;
        }
        return profileIds.contains(profileId.trim().toLowerCase(Locale.ROOT));
    }

    public Set<String> getProfileIds() {
        return profileIds;
    }
}
