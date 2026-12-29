package ru.playsoftware.j2meloader.applist;

import android.content.SharedPreferences;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.DojaPackages;
import ru.playsoftware.j2meloader.catalog.EzplusPackages;
import ru.playsoftware.j2meloader.catalog.JskyPackages;

/** Versioned library preferences. Never rewrites game identities or engine settings. */
final class LibraryNavigation {
    private final SharedPreferences prefs;
    LibraryNavigation(SharedPreferences prefs) {
        this.prefs = prefs;
        if (!prefs.getBoolean("libraryTabsMigrated", false)) {
            int platform = platform(prefs.getInt("libraryPlatform", 1));
            SharedPreferences.Editor edit = prefs.edit();
            for (int p = 1; p <= 4; p++) {
                edit.putInt(key(p, "view"), bounded(prefs.getInt("pref_library_view_mode", 0), 2));
                edit.putInt(key(p, "category"), bounded(prefs.getInt("libraryCategory", 0), 2));
            }
            edit.putString(key(platform, "selection"), prefs.getString("librarySelection", null));
            edit.putInt("libraryPlatform", platform).putBoolean("libraryTabsMigrated", true).apply();
        }
    }
    static int platform(int value) { return value >= 1 && value < LibraryQuery.PLATFORMS.length ? value : 1; }
    /** Java carrier shelves share the app repository even though their IDs follow handhelds. */
    static boolean usesExternalLibrary(int id) {
        return id > 2 && id != JskyPackages.SHELF && id != EzplusPackages.SHELF
                && id != DojaPackages.SHELF && id != DojaPackages.STAR_SHELF && available(id);
    }

    static boolean hasExternalLibrary() {
        for (int id = 3; id < LibraryQuery.PLATFORMS.length; id++) {
            if (usesExternalLibrary(id)) return true;
        }
        return false;
    }

    static boolean available(int id) {
        return id == 1 || id == 2 || ((id == 3 || id == 4) && BuildConfig.SYMBIAN_EXPERIMENT)
                || (id == 5 && BuildConfig.WIPI_PROBE) || ((id == 6 || id == 7) && BuildConfig.DINGOO_PROBE)
                || (id == 8 && BuildConfig.PIECE_PROBE) || (id == 9 && BuildConfig.GP32_PROBE)
                || (id == 10 && BuildConfig.SUPERVISION_PROBE)
                || (id == 11 && BuildConfig.MEGADUCK_PROBE)
                || (id == 12 && BuildConfig.CYBIKO_PROBE)
                || ((id == 13 || id == 84) && BuildConfig.FLASH_PROBE)
                || (id == 14 && BuildConfig.GAMATE_PROBE)
                || (id == 15 && BuildConfig.GAMEKING_PROBE)
                || (id == 16 && BuildConfig.PALM_PROBE)
                || (id == 17 && BuildConfig.MRE_PROBE)
                || (id == 18 && BuildConfig.WEBOS_PROBE)
                || ((id == 19 || id == 20) && BuildConfig.B2G_PROBE)
                || (id == 21 && BuildConfig.PORTFOLIO_PROBE)
                || (id == 22 && BuildConfig.POCKETPC_PROBE)
                || (id == 25 && BuildConfig.ARDUBOY_PROBE)
                || (id == 26 && BuildConfig.GAMEBUINO_PROBE)
                || (id == 27 && BuildConfig.POKITTO_PROBE)
                || (id == 30 && BuildConfig.THUMBY_PROBE)
                || (id == ru.playsoftware.j2meloader.catalog.JskyPackages.SHELF && BuildConfig.JSKY_PROBE)
                || (id == 90 && BuildConfig.ZUNE_PROBE) || (id == 89 && BuildConfig.NSPIRE_PROBE) || (id == 88 && BuildConfig.MOTOMAGX_PROBE) || (id == 87 && BuildConfig.MOTOEZX_PROBE) || (id == 56 && BuildConfig.GP2X_PROBE) || (id == 57 && BuildConfig.WIZ_PROBE) || (id == 58 && BuildConfig.CAANOO_PROBE) || (id == 59 && BuildConfig.GNEX_PROBE) || (id == 60 && BuildConfig.BLACKBERRY_PROBE) || (id == 61 && BuildConfig.PMB887X_PROBE) || (id == 62 && BuildConfig.NOKIAGEOS_PROBE) || (id == 75 && BuildConfig.LAVAX_PROBE) || (id == 76 && BuildConfig.BBK_PROBE) || (id == 77 && BuildConfig.WQX_PROBE) || (id == 78 && BuildConfig.ZAURUS_PROBE) || (id == 79 && BuildConfig.DIDJ_PROBE) || (id == 80 && BuildConfig.EXPLORER_PROBE) || (id == 81 && BuildConfig.BB10_PROBE) || (id == 82 && BuildConfig.GAMEBUINOMETA_PROBE) || ((id == 85 || id == 86) && BuildConfig.CASIO_PROBE) || (id == 83 && BuildConfig.TINYARCADE_PROBE) || (id == 74 && BuildConfig.SPMP8000_PROBE) || (id == 73 && BuildConfig.EXEN_PROBE) || (id == 72 && BuildConfig.COOLBAR_PROBE) || (id == 71 && BuildConfig.MYTHROAD_PROBE) || (id == 70 && BuildConfig.SNOWFISH_PROBE) || (id == 69 && BuildConfig.PICOSYSTEM_PROBE) || (id == 68 && BuildConfig.HIPTOP_PROBE) || (id == 67 && BuildConfig.BADA_PROBE) || (id == 66 && BuildConfig.WP7_PROBE) || (id == 65 && BuildConfig.SAILFISH_PROBE) || ((id == 63 || id == 64) && BuildConfig.LINUX_PHONE_PROBE)
                || ((id == 54 || id == 55) && BuildConfig.BREW_PROBE)
                || (id == 49 && BuildConfig.ZODIAC_PROBE)
                || (id == 48 && BuildConfig.NEWTON_PROBE)
                || (id == 47 && BuildConfig.PSION_PROBE)
                || (id == 46 && BuildConfig.PICOPAD_PROBE)
                || (id == 45 && BuildConfig.PEWPEW_PROBE)
                || (id == 44 && BuildConfig.PLAYDATE_PROBE)
                || (id == 52 && BuildConfig.GAMEKING_PROBE)
                || (id == 53 && BuildConfig.MAME_HANDHELDS_PROBE)
                || (id == 40 && BuildConfig.GAMEWATCH_PROBE)
                || ((id == 37 || id == 38 || id == 41 || id == 42 || id == 43) && BuildConfig.GAMEKING_PROBE)
                || (id == 39 && BuildConfig.TAMAGOTCHI_PROBE)
                || (id == 36 && BuildConfig.MAKECODE_PROBE)
                || (id == 35 && BuildConfig.TIZEN_PROBE)
                || (id == ru.playsoftware.j2meloader.catalog.EzplusPackages.SHELF && BuildConfig.EZPLUS_PROBE)
                || ((id == 34 || id == 50) && BuildConfig.DOJA_PROBE)
                || (id == 32 && BuildConfig.ESPBOY_PROBE)
                || (id == 31 && BuildConfig.THUMBY_COLOR_PROBE)
                || (id == 28 && BuildConfig.GAMEKING_PROBE)
                || (id == 29 && BuildConfig.GAMEKING_PROBE)
                || (id == 24 && BuildConfig.IPHONE_PROBE)
                || (id == 23 && BuildConfig.GIZMONDO_PROBE);
    }

    static int next(int value, int direction) {
        int id = platform(value);
        int step = direction < 0 ? -1 : 1;
        do {
            id = 1 + Math.floorMod(id - 1 + step, LibraryQuery.PLATFORMS.length - 1);
        } while (!available(id));
        return id;
    }
    private static int bounded(int value, int max) { return Math.max(0, Math.min(max, value)); }
    private static String key(int platform, String field) { return "libraryTab." + platform + "." + field; }
    int active() { return platform(prefs.getInt("libraryPlatform", 1)); }
    int view(int p) { return bounded(prefs.getInt(key(p, "view"), 0), 2); }
    int category(int p) { return bounded(prefs.getInt(key(p, "category"), 0), 2); }
    int generation(int p) { return bounded(prefs.getInt(key(p, "generation"), 0), 2); }
    String query(int p) { return prefs.getString(key(p, "query"), ""); }
    String selection(int p) { return prefs.getString(key(p, "selection"), null); }
    void save(int p, int view, int category, int generation, String query, String selection) {
        SharedPreferences.Editor editor = prefs.edit();
        if (p != 0) editor.putInt("libraryPlatform", p);
        editor.putInt(key(p, "view"), view)
                .putInt(key(p, "category"), category).putInt(key(p, "generation"), generation)
                .putString(key(p, "query"), query).putString(key(p, "selection"), selection).apply();
    }
}
