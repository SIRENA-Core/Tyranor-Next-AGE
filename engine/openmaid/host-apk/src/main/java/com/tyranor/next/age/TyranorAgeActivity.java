package com.tyranor.next.age;

import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Process;
import android.text.TextUtils;

import com.godot.game.GodotApp;

import java.util.ArrayList;
import java.util.List;

/**
 * 隔离在 :game 子进程中的 OpenMaidEngine Godot 游戏运行窗口，不对外导出。
 */
public final class TyranorAgeActivity extends GodotApp {
    private List<String> hostCommandLine = new ArrayList<>();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        if (!readHostCommandLine(getIntent())) {
            super.onCreate(savedInstanceState);
            finishAndRemoveTask();
            return;
        }
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readHostCommandLine(intent);
    }

    @Override
    public List<String> getCommandLine() {
        List<String> base = super.getCommandLine();
        List<String> merged = base == null ? new ArrayList<>() : new ArrayList<>(base);
        if (!hostCommandLine.isEmpty()) {
            if (!merged.contains("--")) {
                merged.add("--");
            }
            merged.addAll(hostCommandLine);
        }
        return merged;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            Process.killProcess(Process.myPid());
        }
    }

    private boolean readHostCommandLine(Intent intent) {
        if (intent == null) {
            return false;
        }
        String gameDir = intent.getStringExtra(AgeContract.INTERNAL_GAME_DIR);
        String dataRoot = intent.getStringExtra(AgeContract.INTERNAL_DATA_ROOT);
        String gameKey = intent.getStringExtra(AgeContract.INTERNAL_GAME_KEY);
        if (TextUtils.isEmpty(gameDir) || TextUtils.isEmpty(dataRoot) || TextUtils.isEmpty(gameKey)) {
            return false;
        }

        List<String> args = new ArrayList<>();
        args.add("--game-root");
        args.add(gameDir);
        args.add("--data-root");
        args.add(dataRoot);

        String profile = intent.getStringExtra(AgeContract.INTERNAL_PROFILE);
        if (!TextUtils.isEmpty(profile)) {
            args.add("--game");
            args.add(profile);
        }
        if (intent.getBooleanExtra(AgeContract.INTERNAL_NO_MODS, true)) {
            args.add("--no-mods");
        }
        if (intent.getBooleanExtra(AgeContract.INTERNAL_ALLOW_BMP_AS_AGF, false)) {
            args.add("--allow-bmp-as-agf");
        }
        String renderBackend = intent.getStringExtra(AgeContract.INTERNAL_RENDER_BACKEND);
        if (AgeSettings.RENDER_SOFTWARE.equals(renderBackend)) {
            args.add("--render-backend");
            args.add("software");
        }

        hostCommandLine = args;
        return true;
    }
}
