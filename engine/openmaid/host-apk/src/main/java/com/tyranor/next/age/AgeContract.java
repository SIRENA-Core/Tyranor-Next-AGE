package com.tyranor.next.age;

/**
 * Tyranor-Next 与 AGE (OpenMaidEngine) 外置宿主之间的 Intent 协议常量契约。
 */
public final class AgeContract {
    private AgeContract() {}

    public static final String PACKAGE_NAME = "com.tyranor.next.age";
    public static final String LAUNCH_ACTIVITY = "com.tyranor.next.age.AgeLaunchActivity";
    public static final String RUNTIME_ACTIVITY = "com.tyranor.next.age.TyranorAgeActivity";
    public static final String ACTION_LAUNCH = "com.tyranor.next.action.LAUNCH_AGE";

    public static final String ENGINE_ID = "age";
    public static final int PROTOCOL_VERSION = 1;

    public static final String EXTRA_PROTOCOL_VERSION = "com.tyranor.next.extra.PROTOCOL_VERSION";
    public static final String EXTRA_ENGINE = "com.tyranor.next.extra.ENGINE";
    public static final String EXTRA_GAME_ID = "com.tyranor.next.extra.GAME_ID";
    public static final String EXTRA_GAME_NAME = "com.tyranor.next.extra.GAME_NAME";
    public static final String EXTRA_GAME_KEY = "com.tyranor.next.extra.GAME_KEY";
    public static final String EXTRA_GAME_DIR = "com.tyranor.next.extra.GAME_DIR";
    public static final String EXTRA_LAUNCH_TARGET = "com.tyranor.next.extra.LAUNCH_TARGET";
    public static final String EXTRA_SETTINGS_JSON = "com.tyranor.next.extra.SETTINGS_JSON";
    public static final String EXTRA_LOCALE = "com.tyranor.next.extra.LOCALE";

    public static final String INTERNAL_GAME_DIR = "com.tyranor.next.age.internal.GAME_DIR";
    public static final String INTERNAL_GAME_KEY = "com.tyranor.next.age.internal.GAME_KEY";
    public static final String INTERNAL_GAME_NAME = "com.tyranor.next.age.internal.GAME_NAME";
    public static final String INTERNAL_DATA_ROOT = "com.tyranor.next.age.internal.DATA_ROOT";
    public static final String INTERNAL_PROFILE = "com.tyranor.next.age.internal.PROFILE";
    public static final String INTERNAL_RENDER_BACKEND = "com.tyranor.next.age.internal.RENDER_BACKEND";
    public static final String INTERNAL_NO_MODS = "com.tyranor.next.age.internal.NO_MODS";
    public static final String INTERNAL_ALLOW_BMP_AS_AGF = "com.tyranor.next.age.internal.ALLOW_BMP_AS_AGF";
}
