package ru.playsoftware.j2meloader.catalog;

import android.app.Activity;
import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.applist.AppItem;

/** Engine-owned entries. They must never enter the Java install/backup database. */
public final class ExternalLibrary {
    public interface Provider { List<AppItem> read(Context context) throws IOException; }
    /** The package is valid but the player must choose its starting file. */
    public static final class EntrySelection extends IOException {
        public final List<String> entries;
        public EntrySelection(List<String> entries) {
            super("Choose the starting movie");
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        }
    }
    /** A folder import is approved for one document name, shelf, package root and digest. */
    public static final class NewPackage {
        public final int platform;
        public final String displayName, sha256;
        public final File packages;
        public final BooleanSupplier isCurrent;

        public NewPackage(int platform, String displayName, File packages, String sha256, BooleanSupplier isCurrent) {
            this.platform = platform;
            this.displayName = Objects.requireNonNull(displayName);
            this.packages = Objects.requireNonNull(packages);
            this.sha256 = Objects.requireNonNull(sha256);
            this.isCurrent = Objects.requireNonNull(isCurrent);
        }
    }
    /** Optional bundle inspection. The scanner supplies a bounded descriptor and file names only. */
    public interface BundleMetadata {
        boolean isManifest(String path);
        void readManifest(String path, java.io.InputStream stream,
                          java.util.function.Predicate<String> hasFile, Properties info) throws IOException;
    }
    public interface PackageProvider extends Provider {
        /** Optional exclusion with a separate game process during a backup or restore. */
        default java.io.Closeable reserveSaveData(Context context) throws IOException { return null; }
        /** Optional blank per-game media. Both methods run off the UI thread. */
        default boolean canCreateSaveCard(Context context, String itemPath) throws IOException { return false; }
        /** Called only after confirmation. Recheck identity and refuse any existing saves. */
        default void createSaveCard(Context context, String itemPath) throws IOException {
            throw new IOException("Save card setup is unavailable");
        }
        Item install(Context context, android.net.Uri uri) throws IOException;
        /** Verify the staged package and publish only to a new directory. Return null for manual review. */
        default Item installNew(Context context, android.net.Uri uri, NewPackage expected) throws IOException {
            return null;
        }
        default Item installEntry(Context context, android.net.Uri uri, String entry) throws IOException {
            throw new IOException("This package has no selectable entry");
        }
        default void installSystemFile(Context context, android.net.Uri uri, String model) throws IOException {
            install(context, uri);
        }
    }
    /** GP32 runs in a different process. Keep card data stable during whole-library transfers. */
    static java.io.Closeable reserveGp32Saves(Context context) throws IOException {
        if (!BuildConfig.GP32_PORTABLE) return null;
        return packageProvider(9).reserveSaveData(context);
    }

    public static PackageProvider packageProvider(int platform) throws IOException {
        String provider;
        switch (platform) {
            case 5: provider = "io.github.eriark.abyssme.wipi.WipiLibrary"; break;
            case 6: case 7: provider = "io.github.eriark.abyssme.dingoo.DingooLibrary"; break;
            case 8: provider = "io.github.eriark.abyssme.piece.PieceLibrary"; break;
            case 10: provider = "io.github.eriark.abyssme.supervision.SupervisionLibrary"; break;
            case 11: provider = "io.github.eriark.abyssme.megaduck.MegaDuckLibrary"; break;
            case 12: provider = "io.github.eriark.abyssme.cybiko.CybikoLibrary"; break;
            case 84: provider = "io.github.eriark.abyssme.flash.FlashLibrary$Desktop"; break;
            case 13: provider = "io.github.eriark.abyssme.flash.FlashLibrary"; break;
            case 14: provider = "io.github.eriark.abyssme.gamate.GamateLibrary"; break;
            case 15: provider = "io.github.eriark.abyssme.gameking.GameKingLibrary"; break;
            case 25: provider = "io.github.eriark.abyssme.arduboy.ArduboyLibrary"; break;
            case 26: provider = "io.github.eriark.abyssme.gamebuino.GamebuinoLibrary"; break;
            case 27: provider = "io.github.eriark.abyssme.pokitto.PokittoLibrary"; break;
            case 30: provider = "io.github.eriark.abyssme.thumby.ThumbyLibrary"; break;
            case 49: provider = "io.github.eriark.abyssme.palm.ZodiacLibrary"; break;
            case 48: provider = "io.github.eriark.abyssme.newton.NewtonLibrary"; break;
            case 47: provider = "io.github.eriark.abyssme.psion.PsionLibrary"; break;
            case 46: provider = "io.github.eriark.abyssme.picopad.PicoLibrary"; break;
            case 45: provider = "io.github.eriark.abyssme.pewpew.PewLibrary"; break;
            case 44: provider = "io.github.eriark.abyssme.playdate.PlaydateLibrary"; break;
            case 57: provider = "io.github.eriark.abyssme.gp2x.WizLibrary"; break;
            case LinuxPhoneDeb.MAEMO: provider = "io.github.eriark.abyssme.gp2x.LinuxPhoneLibrary"; break;
            case MotoMagxPackage.SHELF: provider = "io.github.eriark.abyssme.gp2x.MotoMagxLibrary"; break;
            case MotoEzxPackage.SHELF: provider = "io.github.eriark.abyssme.gp2x.MotoEzxLibrary"; break;
            case 86: provider = "io.github.eriark.abyssme.casio.CasioLibrary$Prizm"; break;
            case 85: provider = "io.github.eriark.abyssme.casio.CasioLibrary"; break;
            case 83: provider = "io.github.eriark.abyssme.tinyarcade.TinyLibrary"; break;
            case 82: provider = "io.github.eriark.abyssme.gamebuinometa.MetaLibrary"; break;
            case 81: provider = "io.github.eriark.abyssme.bb10.Bb10Library"; break;
            case 80: provider = "io.github.eriark.abyssme.flash.ExplorerLibrary"; break;
            case 79: provider = "io.github.eriark.abyssme.didj.DidjLibrary"; break;
            case 78: provider = "io.github.eriark.abyssme.zaurus.ZaurusLibrary"; break;
            case 90: provider = "io.github.eriark.abyssme.zune.ZuneLibrary"; break;
            case 89: provider = "io.github.eriark.abyssme.nspire.NspireLibrary"; break;
            case 77: provider = "io.github.eriark.abyssme.wqx.WqxLibrary"; break;
            case 76: provider = "io.github.eriark.abyssme.bbk.BbkLibrary"; break;
            case 75: provider = "io.github.eriark.abyssme.lavax.LavaLibrary"; break;
            case 74: provider = "io.github.eriark.abyssme.spmp8000.SpmpLibrary"; break;
            case 73: provider = "io.github.eriark.abyssme.exen.ExenLibrary"; break;
            case 72: provider = "io.github.eriark.abyssme.coolbar.CoolbarLibrary"; break;
            case 71: provider = "io.github.eriark.abyssme.mythroad.MythroadLibrary"; break;
            case 70: provider = "io.github.eriark.abyssme.snowfish.SnowFishLibrary"; break;
            case 69: provider = "io.github.eriark.abyssme.picosystem.PicoLibrary"; break;
            case 68: provider = "io.github.eriark.abyssme.hiptop.HiptopLibrary"; break;
            case 67: provider = "io.github.eriark.abyssme.bada.BadaLibrary"; break;
            case 66: provider = "io.github.eriark.abyssme.wp7.Wp7Library"; break;
            case SailfishRpm.SHELF: provider = "io.github.eriark.abyssme.gp2x.SailfishLibrary"; break;
            case LinuxPhoneDeb.HARMATTAN: provider = "io.github.eriark.abyssme.gp2x.LinuxPhoneLibrary$Harmattan"; break;
            case 62: provider = "io.github.eriark.abyssme.nokiageos.GeosLibrary"; break;
            case SiemensFlash.SHELF: provider = "io.github.eriark.abyssme.pmb887x.PmbLibrary"; break;
            case 60: provider = "io.github.eriark.abyssme.blackberry.BlackBerryLibrary"; break;
            case 59: provider = "io.github.eriark.abyssme.gnex.GnexLibrary"; break;
            case 58: provider = "io.github.eriark.abyssme.gp2x.CaanooLibrary"; break;
            case 56: provider = "io.github.eriark.abyssme.gp2x.Gp2xLibrary"; break;
            case 55: provider = "io.github.eriark.abyssme.brew.ZeeboLibrary"; break;
            case 54: provider = "io.github.eriark.abyssme.brew.BrewLibrary"; break;
            case 53: provider = "io.github.eriark.abyssme.gameking.LeapsterLibrary"; break;
            case 52: provider = "io.github.eriark.abyssme.gameking.VSmileLibrary"; break;
            case 43: provider = "io.github.eriark.abyssme.gameking.GameComLibrary"; break;
            case 42: provider = "io.github.eriark.abyssme.gameking.RZoneLibrary"; break;
            case 41: provider = "io.github.eriark.abyssme.gameking.TigerLibrary"; break;
            case 40: provider = "io.github.eriark.abyssme.gamewatch.WatchLibrary"; break;
            case 39: provider = "io.github.eriark.abyssme.gameking.TamaLibrary"; break;
            case 38: provider = "io.github.eriark.abyssme.gameking.BrickLibrary"; break;
            case 37: provider = "io.github.eriark.abyssme.gameking.MicrovisionLibrary"; break;
            case 36: provider = "io.github.eriark.abyssme.makecode.ArcadeLibrary"; break;
            case 35: provider = "io.github.eriark.abyssme.tizen.TizenLibrary"; break;
            case 32: provider = "io.github.eriark.abyssme.espboy.EspboyLibrary"; break;
            case 31: provider = "io.github.eriark.abyssme.thumby.ThumbyColorLibrary"; break;
            case 28: provider = "io.github.eriark.abyssme.gameking.HartungLibrary"; break;
            case 29: provider = "io.github.eriark.abyssme.gameking.EpochLibrary"; break;
            case 24: provider = "io.github.eriark.abyssme.iphone.IphoneLibrary"; break;
            case 23: provider = "io.github.eriark.abyssme.pocketpc.GizmondoLibrary"; break;
            case 22: provider = "io.github.eriark.abyssme.pocketpc.PocketPcLibrary"; break;
            case 21: provider = "io.github.eriark.abyssme.portfolio.PortfolioLibrary"; break;
            case 19: provider = "io.github.eriark.abyssme.b2g.B2gLibrary$Firefox"; break;
            case 20: provider = "io.github.eriark.abyssme.b2g.B2gLibrary$Kai"; break;
            case 18: provider = "io.github.eriark.abyssme.webos.WebOsLibrary"; break;
            case 17: provider = "io.github.eriark.abyssme.mre.MreLibrary"; break;
            case 16: provider = "io.github.eriark.abyssme.palm.PalmLibrary"; break;
            case 9: provider = "io.github.eriark.abyssme.gp32.Gp32Library"; break;
            default: throw new IOException("Unknown handheld platform");
        }
        try {
            return Class.forName(provider)
                    .asSubclass(PackageProvider.class).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) { throw new IOException("Cannot load handheld library", e); }
    }
    public abstract static class Item extends AppItem {
        private final String importedTitle;
        protected Item(String path, String title, String platform, String phone) {
            super(path, title, platform, phone);
            importedTitle = title;
        }
        public String archiveTitle() { return importedTitle; }
        public int platformId() { return getAuthor() != null && getAuthor().toLowerCase(Locale.ROOT).contains("n-gage") ? 4 : 3; }
        /** Only report an absent, mandatory system file that the shelf can install. */
        public String missingSystemFile(Context context) { return null; }
        public abstract void launch(Activity activity, boolean systemSettings);
        /** Explicit handoff after SettingsTrial stages a draft. Ordinary Play must not opt in. */
        public void launchTrial(Activity activity) { launch(activity, false); }
        public android.content.Intent platformLauncher(Context context) { return null; }
        public void removePackage() throws IOException { throw new IOException("Use the system uninstall screen"); }
        public abstract void favorite();
        public abstract void rename(String title) throws java.io.IOException;
        public void uninstall(Activity activity) { }
        public boolean supportsUninstallReview() { return false; }
        public boolean supportsGameSettings() { return false; }
        /** Engine-owned identity and storage; never derive these from the launcher path. */
        public ru.playsoftware.j2meloader.config.ProfileModel loadGameSettings() throws IOException { return null; }
        public void displaySettings(ru.playsoftware.j2meloader.config.GameSettingsPages pages) { pages.display(); }
        /** Optional host-owned artwork overrides, separate from engine-generated images. */
        public java.io.File getArtworkDirectory() { return null; }
        @Override public String getPathExt() { return getPath(); }
        @Override public String getCoverPathExt() { return null; }
    }
    private ExternalLibrary() { }
    public static List<AppItem> read(Context context) throws IOException {
        List<AppItem> games = new ArrayList<>();
        if (BuildConfig.WIPI_PROBE) games.addAll(packageProvider(5).read(context));
        if (BuildConfig.DINGOO_PROBE) games.addAll(packageProvider(6).read(context));
        if (BuildConfig.PIECE_PROBE) games.addAll(packageProvider(8).read(context));
        if (BuildConfig.SUPERVISION_PROBE) games.addAll(packageProvider(10).read(context));
        if (BuildConfig.MEGADUCK_PROBE) games.addAll(packageProvider(11).read(context));
        if (BuildConfig.CYBIKO_PROBE) games.addAll(packageProvider(12).read(context));
        if (BuildConfig.FLASH_PROBE) games.addAll(packageProvider(13).read(context));
        if (BuildConfig.GAMATE_PROBE) games.addAll(packageProvider(14).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(15).read(context));
        if (BuildConfig.ARDUBOY_PROBE) games.addAll(packageProvider(25).read(context));
        if (BuildConfig.GAMEBUINO_PROBE) games.addAll(packageProvider(26).read(context));
        if (BuildConfig.POKITTO_PROBE) games.addAll(packageProvider(27).read(context));
        if (BuildConfig.THUMBY_PROBE) games.addAll(packageProvider(30).read(context));
        if (BuildConfig.ZODIAC_PROBE) games.addAll(packageProvider(49).read(context));
        if (BuildConfig.NEWTON_PROBE) games.addAll(packageProvider(48).read(context));
        if (BuildConfig.PSION_PROBE) games.addAll(packageProvider(47).read(context));
        if (BuildConfig.PICOPAD_PROBE) games.addAll(packageProvider(46).read(context));
        if (BuildConfig.PEWPEW_PROBE) games.addAll(packageProvider(45).read(context));
        if (BuildConfig.PLAYDATE_PROBE) games.addAll(packageProvider(44).read(context));
        if (BuildConfig.BLACKBERRY_PROBE) games.addAll(packageProvider(60).read(context));
        if (BuildConfig.CASIO_PROBE) {
            games.addAll(packageProvider(85).read(context));
            games.addAll(packageProvider(86).read(context));
        }
        if (BuildConfig.TINYARCADE_PROBE) games.addAll(packageProvider(83).read(context));
        if (BuildConfig.GAMEBUINOMETA_PROBE) games.addAll(packageProvider(82).read(context));
        if (BuildConfig.BB10_PROBE) games.addAll(packageProvider(81).read(context));
        if (BuildConfig.EXPLORER_PROBE) games.addAll(packageProvider(80).read(context));
        if (BuildConfig.DIDJ_PROBE) games.addAll(packageProvider(79).read(context));
        if (BuildConfig.ZAURUS_PROBE) games.addAll(packageProvider(78).read(context));
        if (BuildConfig.ZUNE_PROBE) games.addAll(packageProvider(90).read(context));
        if (BuildConfig.NSPIRE_PROBE) games.addAll(packageProvider(89).read(context));
        if (BuildConfig.WQX_PROBE) games.addAll(packageProvider(77).read(context));
        if (BuildConfig.BBK_PROBE) games.addAll(packageProvider(76).read(context));
        if (BuildConfig.LAVAX_PROBE) games.addAll(packageProvider(75).read(context));
        if (BuildConfig.SPMP8000_PROBE) games.addAll(packageProvider(74).read(context));
        if (BuildConfig.EXEN_PROBE) games.addAll(packageProvider(73).read(context));
        if (BuildConfig.COOLBAR_PROBE) games.addAll(packageProvider(72).read(context));
        if (BuildConfig.MYTHROAD_PROBE) games.addAll(packageProvider(71).read(context));
        if (BuildConfig.SNOWFISH_PROBE) games.addAll(packageProvider(70).read(context));
        if (BuildConfig.PICOSYSTEM_PROBE) games.addAll(packageProvider(69).read(context));
        if (BuildConfig.HIPTOP_PROBE) games.addAll(packageProvider(68).read(context));
        if (BuildConfig.BADA_PROBE) games.addAll(packageProvider(67).read(context));
        if (BuildConfig.WP7_PROBE) games.addAll(packageProvider(66).read(context));
        if (BuildConfig.MOTOMAGX_PROBE) games.addAll(packageProvider(MotoMagxPackage.SHELF).read(context));
        if (BuildConfig.MOTOEZX_PROBE) games.addAll(packageProvider(MotoEzxPackage.SHELF).read(context));
        if (BuildConfig.SAILFISH_PROBE) games.addAll(packageProvider(SailfishRpm.SHELF).read(context));
        if (BuildConfig.LINUX_PHONE_PROBE) {
            games.addAll(packageProvider(LinuxPhoneDeb.MAEMO).read(context));
            games.addAll(packageProvider(LinuxPhoneDeb.HARMATTAN).read(context));
        }
        if (BuildConfig.NOKIAGEOS_PROBE) games.addAll(packageProvider(62).read(context));
        if (BuildConfig.PMB887X_PROBE) games.addAll(packageProvider(SiemensFlash.SHELF).read(context));
        if (BuildConfig.GNEX_PROBE) games.addAll(packageProvider(59).read(context));
        if (BuildConfig.GP2X_PROBE) {
            games.addAll(packageProvider(56).read(context));
            if (BuildConfig.WIZ_PROBE) games.addAll(packageProvider(57).read(context));
            if (BuildConfig.CAANOO_PROBE) games.addAll(packageProvider(58).read(context));
        }
        if (BuildConfig.BREW_PROBE) {
            games.addAll(packageProvider(54).read(context));
            games.addAll(packageProvider(55).read(context));
        }
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(53).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(52).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(43).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(42).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(41).read(context));
        if (BuildConfig.GAMEWATCH_PROBE) games.addAll(packageProvider(40).read(context));
        if (BuildConfig.TAMAGOTCHI_PROBE) games.addAll(packageProvider(39).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(38).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(37).read(context));
        if (BuildConfig.MAKECODE_PROBE) games.addAll(packageProvider(36).read(context));
        if (BuildConfig.TIZEN_PROBE) games.addAll(packageProvider(35).read(context));
        if (BuildConfig.ESPBOY_PROBE) games.addAll(packageProvider(32).read(context));
        if (BuildConfig.THUMBY_COLOR_PROBE) games.addAll(packageProvider(31).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(28).read(context));
        if (BuildConfig.GAMEKING_PROBE) games.addAll(packageProvider(29).read(context));
        if (BuildConfig.IPHONE_PROBE) games.addAll(packageProvider(24).read(context));
        if (BuildConfig.GIZMONDO_PROBE) games.addAll(packageProvider(23).read(context));
        if (BuildConfig.POCKETPC_PROBE) games.addAll(packageProvider(22).read(context));
        if (BuildConfig.PORTFOLIO_PROBE) games.addAll(packageProvider(21).read(context));
        if (BuildConfig.B2G_PROBE) {
            games.addAll(packageProvider(19).read(context));
            games.addAll(packageProvider(20).read(context));
        }
        if (BuildConfig.WEBOS_PROBE) games.addAll(packageProvider(18).read(context));
        if (BuildConfig.MRE_PROBE) games.addAll(packageProvider(17).read(context));
        if (BuildConfig.PALM_PROBE) games.addAll(packageProvider(16).read(context));
        if (BuildConfig.GP32_PROBE) games.addAll(packageProvider(9).read(context));
        if (!BuildConfig.SYMBIAN_EXPERIMENT) return games;
        games.addAll(readPlatform(context, 3));
        return games;
    }

    public static List<AppItem> readPlatform(Context context, int platform) throws IOException {
        if (platform != 3 && platform != 4) return packageProvider(platform).read(context);
        try {
            return Class.forName("io.github.eriark.abyssme.symbian.SymbianLauncherLibrary")
                    .asSubclass(Provider.class).getDeclaredConstructor().newInstance().read(context);
        } catch (ReflectiveOperationException error) { throw new IOException("Cannot read Symbian library", error); }
    }
}
