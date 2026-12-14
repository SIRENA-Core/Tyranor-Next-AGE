package com.tyranor.next.age;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 游戏目录随游戏移动，旧版按 gameKey 分配的目录只作为迁移来源。 */
final class AgeDataRoot {
    private static final String CONFIG = "tyn-launch.json";

    private AgeDataRoot() {}

    static final class ConfirmationRequired extends IOException {
        final File source;
        final File destination;

        ConfirmationRequired(File source, File destination) {
            this.source = source;
            this.destination = destination;
        }
    }

    static File prepare(File game, File external, String gameKey, String config,
                        boolean confirmed) throws IOException {
        File root = child(game.getCanonicalFile(), "ome-data");
        if (!root.exists() || entries(root).length == 0) {
            if (external == null) {
                throw new IOException("External app files directory unavailable.");
            }
            File games = child(external.getCanonicalFile(), "games");
            File legacy = child(child(games, gameKey), "ome-data");
            if (legacy.exists() && !legacy.equals(root)) {
                if (root.getPath().startsWith(legacy.getPath() + File.separator)) {
                    throw new IOException("Game directory overlaps legacy saves.");
                }
                // 外部调用方可以指定 gameKey，无法核对原目录时由用户确认迁移。
                if (!confirmed && entries(legacy).length > 0 && !matchesGame(legacy, root.getParentFile())) {
                    throw new ConfirmationRequired(legacy, root);
                }
                migrate(legacy, root);
            } else if (!root.isDirectory() && !root.mkdir()) {
                throw new IOException("Cannot create data root: " + root);
            }
        }

        // 配置每次重新生成。使用同目录随机临时文件，避免跟随游戏目录中预置的临时文件链接。
        File target = child(root, CONFIG);
        File tmp = File.createTempFile(".tyn-launch-", ".tmp", root);
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(config.getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            if (!tmp.renameTo(target)) throw new IOException("Cannot publish " + target);
        } finally {
            tmp.delete();
        }
        return root;
    }

    private static boolean matchesGame(File legacy, File game) throws IOException {
        File previous = child(legacy, CONFIG);
        long size = previous.length();
        if (!previous.isFile() || size == 0 || size > AgeSettings.MAX_SETTINGS_BYTES) return false;
        byte[] bytes = new byte[(int) size];
        try (DataInputStream in = new DataInputStream(new FileInputStream(previous))) {
            in.readFully(bytes);
        }
        String oldGame = AgeSettings.parseFlatObject(new String(bytes, StandardCharsets.UTF_8)).get("gameRoot");
        return oldGame != null && new File(oldGame).getCanonicalFile().equals(game);
    }

    private static void migrate(File legacy, File root) throws IOException {
        // 同一文件系统内整目录发布，避免半份存档被引擎恢复或被下一次启动当作新进度。
        File stage = new File(root.getParentFile(), ".ome-migrate-" + UUID.randomUUID());
        if (!stage.mkdir()) throw new IOException("Cannot create " + stage);
        try {
            byte[] buffer = new byte[65536];
            for (String name : entries(legacy)) {
                if (CONFIG.equals(name) || "diagnostics".equals(name) || "run.lock".equals(name)) continue;
                copy(child(legacy, name), new File(stage, name), buffer);
            }
            if (!stage.renameTo(root)) throw new IOException("Cannot publish " + root);
        } finally {
            if (stage.exists()) discard(stage);
        }
    }

    private static void copy(File source, File dest, byte[] buffer) throws IOException {
        if (source.isDirectory()) {
            if (!dest.mkdir()) throw new IOException("Cannot create " + dest);
            for (String name : entries(source)) {
                copy(child(source, name), new File(dest, name), buffer);
            }
            return;
        }
        if (!source.isFile() || !dest.createNewFile()) throw new IOException("Cannot copy " + source);
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest)) {
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            out.getFD().sync();
        }
    }

    private static File child(File parent, String name) throws IOException {
        File file = new File(parent, name);
        if (!file.equals(file.getCanonicalFile())) throw new IOException("Unsafe path: " + file);
        return file;
    }

    private static String[] entries(File directory) throws IOException {
        String[] names = directory.list();
        if (names == null) throw new IOException("Cannot read directory: " + directory);
        return names;
    }

    private static void discard(File file) throws IOException {
        if (file.isDirectory() && file.equals(file.getCanonicalFile())) {
            for (String name : entries(file)) discard(new File(file, name));
        }
        file.delete();
    }
}
