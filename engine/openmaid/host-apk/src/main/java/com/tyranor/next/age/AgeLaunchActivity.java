package com.tyranor.next.age;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;

import com.godot.game.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * 唯一向外部导出的显式启动入口（无桌面启动图标），校验参数并准备独立运行目录后拉起 :game 进程。
 */
public final class AgeLaunchActivity extends Activity {
    private static final Executor STORAGE = Executors.newSingleThreadExecutor();
    private static final int REQUEST_WRITE = 1;
    private AgeRequest pendingRequest;
    private boolean askedStoragePermission;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        pendingRequest = null;
        askedStoragePermission = false;
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingRequest != null && hasStorageAccess()) {
            AgeRequest ready = pendingRequest;
            pendingRequest = null;
            startGameProcess(ready, false);
        } else if (askedStoragePermission && pendingRequest != null) {
            pendingRequest = null;
            showErrorAndFinish(getString(R.string.tyn_err_storage_permission));
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null || !AgeContract.ACTION_LAUNCH.equals(intent.getAction())) {
            String action = intent == null ? "null" : String.valueOf(intent.getAction());
            showErrorAndFinish(getString(R.string.tyn_err_invalid_request, action));
            return;
        }

        AgeCatalog catalog;
        try {
            catalog = loadCatalogFromAssets();
        } catch (Exception ex) {
            showErrorAndFinish(getString(R.string.tyn_err_invalid_request, ex.getMessage()));
            return;
        }

        AgeRequest.RawInput raw = readRawInput(intent);
        // 未授权时不能用 isDirectory 判断游戏是否存在，准备数据目录前会再次校验真实路径。
        boolean hasAccess = hasStorageAccess();
        AgeRequest.ParseResult parsed = AgeRequest.tryParse(raw, catalog,
            path -> !hasAccess || new File(path).isDirectory());
        if (!parsed.isOk()) {
            showErrorAndFinish(getString(R.string.tyn_err_invalid_request, parsed.error));
            return;
        }

        if (!hasAccess) {
            pendingRequest = parsed.request;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                    && !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
                requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_WRITE);
            } else {
                showStoragePermissionPrompt(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R);
            }
            return;
        }

        startGameProcess(parsed.request, false);
    }

    private static AgeRequest.RawInput readRawInput(Intent intent) {
        return new AgeRequest.RawInput(
            safeGetInt(intent, AgeContract.EXTRA_PROTOCOL_VERSION, -1),
            safeGetString(intent, AgeContract.EXTRA_ENGINE),
            safeGetString(intent, AgeContract.EXTRA_GAME_ID),
            safeGetString(intent, AgeContract.EXTRA_GAME_NAME),
            safeGetString(intent, AgeContract.EXTRA_GAME_KEY),
            safeGetString(intent, AgeContract.EXTRA_GAME_DIR),
            safeGetString(intent, AgeContract.EXTRA_LAUNCH_TARGET),
            safeGetString(intent, AgeContract.EXTRA_SETTINGS_JSON),
            safeGetString(intent, AgeContract.EXTRA_LOCALE)
        );
    }

    private static int safeGetInt(Intent intent, String key, int fallback) {
        try {
            return intent.getIntExtra(key, fallback);
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static String safeGetString(Intent intent, String key) {
        try {
            return intent.getStringExtra(key);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private AgeCatalog loadCatalogFromAssets() throws IOException {
        try (InputStream in = getAssets().open("tyn/profiles.json");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            return AgeCatalog.parse(out.toString(StandardCharsets.UTF_8.name()));
        }
    }

    private void startGameProcess(AgeRequest request, boolean confirmed) {
        Intent source = getIntent();
        STORAGE.execute(() -> {
            try {
                File game = new File(request.gameDir).getCanonicalFile();
                File privateDir = getDataDir().getCanonicalFile();
                if (!game.isDirectory() || AgeRequest.isPrivateForeignAppDataPath(game.getPath())
                        || game.getPath().startsWith(privateDir.getPath() + File.separator)
                        || game.equals(privateDir)) {
                    throw new IOException("Invalid game directory: " + game);
                }
                String config = request.settings.toLaunchConfigJson(request.gameDir, request.locale);
                File dataRoot = AgeDataRoot.prepare(game, getExternalFilesDir(null), request.gameKey, config, confirmed);
                runOnUiThread(() -> {
                    if (source == getIntent() && !isFinishing() && !isDestroyed()) launchGame(request, dataRoot);
                });
            } catch (AgeDataRoot.ConfirmationRequired prompt) {
                runOnUiThread(() -> {
                    if (source != getIntent() || isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this)
                        .setMessage(getString(R.string.tyn_confirm_migration, prompt.source, prompt.destination))
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            if (source == getIntent()) startGameProcess(request, true);
                        })
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                        .setOnCancelListener(dialog -> finish())
                        .show();
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    if (source == getIntent()) showErrorAndFinish(getString(R.string.tyn_err_open_failed, ex.getMessage()));
                });
            }
        });
    }

    private void launchGame(AgeRequest request, File dataRoot) {
        try {
            Intent launch = new Intent(this, TyranorAgeActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            launch.putExtra(AgeContract.INTERNAL_GAME_DIR, request.gameDir);
            launch.putExtra(AgeContract.INTERNAL_GAME_KEY, request.gameKey);
            launch.putExtra(AgeContract.INTERNAL_GAME_NAME, request.gameName);
            launch.putExtra(AgeContract.INTERNAL_DATA_ROOT, dataRoot.getAbsolutePath());
            if (request.profileId != null) {
                launch.putExtra(AgeContract.INTERNAL_PROFILE, request.profileId);
            }
            launch.putExtra(AgeContract.INTERNAL_RENDER_BACKEND, request.settings.renderBackend);
            launch.putExtra(AgeContract.INTERNAL_NO_MODS, request.settings.noMods);
            launch.putExtra(AgeContract.INTERNAL_ALLOW_BMP_AS_AGF, request.settings.allowBmpAsAgf);

            startActivity(launch);
            finish();
        } catch (Exception ex) {
            showErrorAndFinish(getString(R.string.tyn_err_open_failed, ex.getMessage()));
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != REQUEST_WRITE || pendingRequest == null || hasStorageAccess()) return;
        if (!shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            showStoragePermissionPrompt(true);
        } else {
            pendingRequest = null;
            showErrorAndFinish(getString(R.string.tyn_err_storage_permission));
        }
    }

    private void showStoragePermissionPrompt(boolean openSettings) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle(R.string.tyn_err_title)
            .setMessage(R.string.tyn_err_storage_permission)
            .setCancelable(false)
            .setPositiveButton(R.string.tyn_btn_grant_permission, (dialog, which) -> {
                if (!openSettings) {
                    requestPermissions(new String[] {Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_WRITE);
                    return;
                }
                askedStoragePermission = true;
                Intent permIntent = new Intent(
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
                        : Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())
                );
                startActivity(permIntent);
            })
            .setNegativeButton(R.string.tyn_btn_close, (dialog, which) -> finish())
            .show();
    }

    private void showErrorAndFinish(String message) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle(R.string.tyn_err_title)
            .setMessage(message)
            .setCancelable(true)
            .setOnCancelListener(dialog -> finish())
            .setPositiveButton(R.string.tyn_btn_close, (dialog, which) -> finish())
            .show();
    }
}
