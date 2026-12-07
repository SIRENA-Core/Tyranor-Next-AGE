package com.tyranor.next.age;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * 无第三方依赖的纯 JVM 契约测试，覆盖 AgeRequest、AgeSettings、AgeCatalog 与 GAME_KEY 黄金向量。
 */
public final class AgeHostTests {
    public static void main(String[] args) throws Exception {
        testContractConstants();
        testComputeGameKeyGoldenVector();
        testRejectsTraversalAndForeignAppData();
        testAcceptsValidRequestAndDerivesGameKey();
        testSettingsParsingAndLaunchJson();
        testRepositoryProfilesCatalog(args.length > 0 ? Path.of(args[0]) : null);
        System.out.println("[AgeHostTests] OK: all contract tests passed.");
    }

    private static void testContractConstants() {
        assertEquals("com.tyranor.next.age", AgeContract.PACKAGE_NAME);
        assertEquals("com.tyranor.next.age.AgeLaunchActivity", AgeContract.LAUNCH_ACTIVITY);
        assertEquals("com.tyranor.next.age.TyranorAgeActivity", AgeContract.RUNTIME_ACTIVITY);
        assertEquals("com.tyranor.next.action.LAUNCH_AGE", AgeContract.ACTION_LAUNCH);
        assertEquals("age", AgeContract.ENGINE_ID);
        assertEquals(1, AgeContract.PROTOCOL_VERSION);
    }

    private static void testComputeGameKeyGoldenVector() {
        String key = AgeRequest.computeGameKey("/storage/emulated/0/Games/bg0/", "bg0");
        String same = AgeRequest.computeGameKey("/storage/emulated/0/Games/bg0", "bg0");
        assertEquals(same, key);
        assertEquals(64, key.length());
        assertEquals("45b63255c94779bb7a19684a74b292c54d248db2b30a77dc573b2b7ead9da0cb", key);
    }

    private static void testRejectsTraversalAndForeignAppData() {
        AgeCatalog catalog = AgeCatalog.parse("{\"profiles\":[{\"id\":\"bg0\"}]}");
        String[] badDirs = {
            null,
            "",
            "relative/path",
            "/storage/emulated/0/../bg0",
            "/storage/emulated/0/./bg0",
            "/storage/emulated/0/Games\u0000/bg0",
            "/storage/emulated/0/Android/data/com.other.app/files/bg0",
            "/storage/emulated/0/Android/obb/com.other.app/bg0"
        };
        for (String bad : badDirs) {
            AgeRequest.ParseResult res = AgeRequest.tryParse(
                new AgeRequest.RawInput(1, "age", null, "BG0", null, bad, "bg0", null, "zh-CN"),
                catalog,
                p -> true
            );
            assertTrue(!res.isOk(), "Expected rejection for dir=" + bad);
        }

        // 错误协议版本或引擎名必须被拒绝
        assertTrue(!AgeRequest.tryParse(
            new AgeRequest.RawInput(2, "age", null, null, null, "/sdcard/Games/bg0", "bg0", null, null),
            catalog,
            p -> true
        ).isOk(), "Expected rejection for protocolVersion=2");

        assertTrue(!AgeRequest.tryParse(
            new AgeRequest.RawInput(1, "shiinario", null, null, null, "/sdcard/Games/bg0", "bg0", null, null),
            catalog,
            p -> true
        ).isOk(), "Expected rejection for wrong engine");

        assertTrue(!AgeRequest.tryParse(
            new AgeRequest.RawInput(1, "age", null, null, null, "/sdcard/Games/bg0", "unknown_game", null, null),
            catalog,
            p -> true
        ).isOk(), "Expected rejection for unknown profile");
    }

    private static void testAcceptsValidRequestAndDerivesGameKey() {
        AgeCatalog catalog = AgeCatalog.parse("{\"profiles\":[{\"id\":\"bg0\"},{\"id\":\"arterial\"}]}");
        AgeRequest.ParseResult res = AgeRequest.tryParse(
            new AgeRequest.RawInput(
                1,
                "age",
                null,
                "戦女神ZERO",
                null,
                "/storage/emulated/0/Games/bg0/",
                "bg0",
                "{\"renderBackend\":\"software\",\"chineseText\":\"on\",\"touchControls\":false}",
                "zh-CN"
            ),
            catalog,
            p -> "/storage/emulated/0/Games/bg0".equals(p)
        );
        assertTrue(res.isOk(), "Expected valid request to parse: " + res.error);
        assertEquals("/storage/emulated/0/Games/bg0", res.request.gameDir);
        assertEquals("bg0", res.request.profileId);
        assertEquals("zh-hans", res.request.locale);
        assertEquals(
            AgeRequest.computeGameKey("/storage/emulated/0/Games/bg0", "bg0"),
            res.request.gameKey
        );
        assertEquals("software", res.request.settings.renderBackend);
        assertEquals("on", res.request.settings.chineseText);
        assertTrue(!res.request.settings.touchControls, "Expected touchControls=false");
    }

    private static void testSettingsParsingAndLaunchJson() {
        AgeSettings defaults = AgeSettings.parse(null);
        assertEquals("gl", defaults.renderBackend);
        assertEquals("auto", defaults.chineseText);
        assertTrue(defaults.noMods, "noMods default true");
        assertTrue(defaults.touchControls, "touchControls default true");

        AgeSettings custom = AgeSettings.parse(
            "{\"renderBackend\":\"CPU\",\"chineseText\":\"true\",\"language\":\"zh_TW\",\"noMods\":false,\"allowBmpAsAgf\":true,\"touchControls\":false}"
        );
        assertEquals("software", custom.renderBackend);
        assertEquals("on", custom.chineseText);
        assertEquals("zh-hant", custom.language);
        assertTrue(!custom.noMods, "noMods=false");
        assertTrue(custom.allowBmpAsAgf, "allowBmpAsAgf=true");
        assertTrue(!custom.touchControls, "touchControls=false");

        String json = custom.toLaunchConfigJson("/sdcard/Games/arterial", "ja");
        assertTrue(json.contains("\"gameRoot\": \"/sdcard/Games/arterial\""), "missing gameRoot");
        assertTrue(json.contains("\"language\": \"zh-hant\""), "missing language");
        assertTrue(json.contains("\"tynHost\": true"), "missing tynHost");
        assertTrue(json.contains("\"touchControls\": false"), "missing touchControls");
    }

    private static void testRepositoryProfilesCatalog(Path profilesPath) throws Exception {
        if (profilesPath == null || !Files.isRegularFile(profilesPath)) {
            return;
        }
        String text = Files.readString(profilesPath);
        AgeCatalog catalog = AgeCatalog.parse(text);
        assertTrue(catalog.getProfileIds().size() >= 13, "Expected at least 13 AGE profiles");
        assertTrue(catalog.containsProfile("bg0"), "Missing bg0");
        assertTrue(catalog.containsProfile("verita"), "Missing verita");
        assertTrue(catalog.containsProfile("arterial"), "Missing arterial");
    }

    private static void assertTrue(boolean cond, String message) {
        if (!cond) throw new AssertionError(message);
    }

    private static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected <" + expected + "> but got <" + actual + ">");
        }
    }
}
