package com.tyranor.next.age;

import java.io.IOException;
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
        testSaveMigration();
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

    private static void testSaveMigration() throws Exception {
        Path base = Files.createTempDirectory("age-saves").toRealPath();
        try {
            Path game = Files.createDirectory(base.resolve("游戏 目录"));
            Path external = Files.createDirectory(base.resolve("external"));
            String key = "0123456789abcdef";
            Path old = external.resolve("games/" + key + "/ome-data");
            Path root = game.resolve("ome-data");
            String config = AgeSettings.defaults().toLaunchConfigJson(game.toString(), "ja");
            Files.createDirectories(old.resolve("SAVE/.ome-recovery/versions/1"));
            Files.writeString(old.resolve("tyn-launch.json"), config);
            Files.writeString(old.resolve("SAVE/.ome-recovery/versions/1/manifest.txt"), "snapshot");
            Files.writeString(old.resolve("SAVE/SAVE00.DAT"), "old");
            Files.writeString(old.resolve("SAVE/SAVE00.STH"), "thumbnail");
            Files.writeString(old.resolve("SAVE/RT.BAK"), "backup");
            Files.writeString(old.resolve("SYS4REG.INI"), "settings");
            Files.writeString(old.resolve("run.lock"), "stale");
            Files.createDirectory(old.resolve("diagnostics"));

            Path other = Files.createDirectory(base.resolve("other"));
            try {
                AgeDataRoot.prepare(other.toFile(), external.toFile(), key, "moved", false);
                throw new AssertionError("游戏目录变更后应先确认");
            } catch (AgeDataRoot.ConfirmationRequired prompt) {
                assertEquals(old, prompt.source.toPath());
                assertEquals(other.resolve("ome-data"), prompt.destination.toPath());
            }
            AgeDataRoot.prepare(other.toFile(), external.toFile(), key, "moved", true);
            assertEquals("old", Files.readString(other.resolve("ome-data/SAVE/SAVE00.DAT")));
            Path link = Files.createSymbolicLink(old.resolve("SAVE/link"), other);
            expectMigrationFailure(game, external, key);
            try (var leftovers = Files.list(game)) {
                assertEquals(0L, leftovers.count());
            }
            Files.delete(link);
            Files.createSymbolicLink(root, other);
            expectMigrationFailure(game, external, key);
            Files.delete(root);
            Files.createDirectory(root);
            assertEquals(root, AgeDataRoot.prepare(game.toFile(), external.toFile(), key, "new", false).toPath());
            assertEquals("new", Files.readString(root.resolve("tyn-launch.json")));
            assertEquals("old", Files.readString(root.resolve("SAVE/SAVE00.DAT")));
            assertEquals("thumbnail", Files.readString(root.resolve("SAVE/SAVE00.STH")));
            assertEquals("backup", Files.readString(root.resolve("SAVE/RT.BAK")));
            assertEquals("snapshot", Files.readString(root.resolve("SAVE/.ome-recovery/versions/1/manifest.txt")));
            assertEquals("settings", Files.readString(root.resolve("SYS4REG.INI")));
            assertTrue(!Files.exists(root.resolve("run.lock")), "旧进程锁不应迁移");
            assertTrue(!Files.exists(root.resolve("diagnostics")), "诊断数据不应迁移");

            Files.writeString(root.resolve("SAVE/SAVE00.DAT"), "new progress");
            Files.delete(root.resolve("SAVE/SAVE00.STH"));
            AgeDataRoot.prepare(game.toFile(), external.toFile(), key, "again", false);
            assertEquals("new progress", Files.readString(root.resolve("SAVE/SAVE00.DAT")));
            assertTrue(!Files.exists(root.resolve("SAVE/SAVE00.STH")), "已删除的文件不应从旧档复活");
            assertEquals("old", Files.readString(old.resolve("SAVE/SAVE00.DAT")));
            assertEquals(config, Files.readString(old.resolve("tyn-launch.json")));
            assertEquals("again", Files.readString(root.resolve("tyn-launch.json")));

            Path moved = Files.move(game, base.resolve("moved"));
            AgeDataRoot.prepare(moved.toFile(), null, "abcdef0123456789", "after move", false);
            assertEquals("new progress", Files.readString(moved.resolve("ome-data/SAVE/SAVE00.DAT")));

            other = Files.createDirectory(base.resolve("fresh"));
            AgeDataRoot.prepare(other.toFile(), external.toFile(), "abcdef0123456789", "fresh", false);
            assertEquals("fresh", Files.readString(other.resolve("ome-data/tyn-launch.json")));
            assertTrue(!Files.exists(other.resolve("ome-data/SAVE")), "新游戏不应读到其他游戏的存档");
        } finally {
            try (var paths = Files.walk(base)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void expectMigrationFailure(Path game, Path external, String key) throws Exception {
        try {
            AgeDataRoot.prepare(game.toFile(), external.toFile(), key, "ignored", false);
            throw new AssertionError("不安全的迁移应被拒绝");
        } catch (IOException expected) {
            assertTrue(!Files.exists(game.resolve("ome-data/tyn-launch.json")), "迁移失败时不应发布配置");
        }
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
