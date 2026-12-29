/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import ru.playsoftware.j2meloader.BuildConfig;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class HandheldFormat {
    private static final java.util.regex.Pattern GIZMONDO_DIRECTORY =
            java.util.regex.Pattern.compile("(?:^|/)gz[a-z]{2}[0-9]{6}/");

    static int remembered(android.content.Context c, Uri uri) {
        return c.getSharedPreferences("web-package-platforms", 0).getInt(SourceIdentity.libraryKey(SourceIdentity.key(uri)), -1);
    }
    public static void remember(android.content.Context c, Uri uri, int platform) {
        c.getSharedPreferences("web-package-platforms", 0).edit()
                .putInt(SourceIdentity.libraryKey(SourceIdentity.key(uri)), platform).apply();
    }

    public static boolean arduboyBundle(ZipFile zip) {
        ZipEntry manifest = zip.getEntry("info.json");
        if (manifest == null || manifest.getSize() > 1024 * 1024) return false;
        try (Reader reader = new InputStreamReader(zip.getInputStream(manifest), StandardCharsets.UTF_8)) {
            com.google.gson.JsonObject object = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
            String program = object.getAsJsonArray("binaries").get(0).getAsJsonObject().get("filename").getAsString();
            return zip.getEntry(program) != null;
        } catch (IOException | RuntimeException invalid) { return false; }
    }

    // A console dump pairs mif/<id>.mif with mod/<id>/<program>.mod.
    // Handset packages may also contain both extensions.
    private static boolean zeeboPackage(ZipFile zip) {
        Set<String> names = new HashSet<>();
        zip.stream().filter(e -> !e.isDirectory()).forEach(e ->
                names.add("/" + e.getName().replace('\\','/').toLowerCase(Locale.ROOT)));
        for (String name : names) {
            int mod = name.lastIndexOf("/mod/");
            if (mod < 0 || !name.endsWith(".mod")) continue;
            int end = name.indexOf('/', mod + 5);
            if (end < 0) continue;
            String id = name.substring(mod + 5, end);
            if (id.matches("[0-9]+") && names.contains(name.substring(0, mod) + "/mif/" + id + ".mif"))
                return true;
        }
        return false;
    }

    private HandheldFormat() {}
    public static String name(Context c, Uri uri) {
        if ("content".equals(uri.getScheme())) try (Cursor cursor=c.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (cursor!=null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        } catch (RuntimeException unavailable) {
            // Some document providers only expose the filename in the URI.
        }
        return uri.getLastPathSegment()==null ? "" : uri.getLastPathSegment();
    }
    static int platform(String name) {
        String s=name.toLowerCase(Locale.ROOT);
        if (BuildConfig.LAVAX_PROBE && LavaPackage.extension(s)) return 75;
        if (BuildConfig.CASIO_PROBE && s.endsWith(".g3a")) return 86;
        if (BuildConfig.CASIO_PROBE && s.endsWith(".g1a")) return 85;
        if (s.endsWith(".uf2")) {
            if (BuildConfig.PICOSYSTEM_PROBE) return 69;
            if (BuildConfig.THUMBY_COLOR_PROBE) return 31;
        }
        if (BuildConfig.HIPTOP_PROBE && s.endsWith(".bndl")) return 68;
        if (BuildConfig.BLACKBERRY_PROBE && s.endsWith(".cod")) return 60;
        if (BuildConfig.GNEX_PROBE && s.endsWith(".sgs")) return 59;
        if (BuildConfig.GP2X_PROBE && s.endsWith(".gpe")) return 56;
        if (BuildConfig.MOTOMAGX_PROBE && MotoMagxPackage.extension(s)) return MotoMagxPackage.SHELF;
        if (BuildConfig.MOTOEZX_PROBE && s.endsWith(".mpkg")) return MotoEzxPackage.SHELF;
        if (BuildConfig.NEWTON_PROBE && s.endsWith(".pkg")) return 48;
        if (BuildConfig.PSION_SIBO && SiboPackage.executable(s)) return 47;
        if (BuildConfig.ARDUBOY_PROBE && (s.endsWith(".hex") || s.endsWith(".arduboy"))) return 25;
        if (BuildConfig.GAMEBUINO_PROBE && s.endsWith(".hex")) return 26;
        if (BuildConfig.ESPBOY_PROBE && s.endsWith(".lge")) return 32;
        if (BuildConfig.THUMBY_PROBE && s.endsWith(".py")) return 30;
        if (BuildConfig.POKITTO_PROBE && s.endsWith(".pop")) return 27;
        if (BuildConfig.IPHONE_PROBE && s.endsWith(".ipa")) return 24;
        if (BuildConfig.POCKETPC_PROBE && s.endsWith(".cab")) return 22;
        if (BuildConfig.PORTFOLIO_PROBE && s.endsWith(".com")) return 21;
        if (BuildConfig.GAMEWATCH_PROBE && s.endsWith(".mgw")) return 40;
        if (BuildConfig.TAMAGOTCHI_PROBE && TamaSet.generation(s,0)!=0) return 39;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".mv")) return 37;
        if (BuildConfig.MAKECODE_PROBE && (s.endsWith(".mkcd") || s.endsWith(".mkcd-arcade"))) return 36;
        if (BuildConfig.WP7_PROBE && s.endsWith(".xap")) return 66;
        if (BuildConfig.SAILFISH_PROBE && s.endsWith(".rpm")) return SailfishRpm.SHELF;
        if (BuildConfig.TIZEN_PROBE && s.endsWith(".wgt")) return TizenWidget.SHELF;
        if (BuildConfig.BB10_PROBE && s.endsWith(".bar")) return 81;
        if (BuildConfig.EXPLORER_PROBE && s.endsWith(".lf2")) return 80;
        if (BuildConfig.DIDJ_PROBE && s.endsWith(".didj")) return 79;
        if ((BuildConfig.WEBOS_PROBE || BuildConfig.ZAURUS_PROBE) && s.endsWith(".ipk")) return BuildConfig.WEBOS_PROBE ? 18 : 78;
        if (BuildConfig.MRE_PROBE && s.endsWith(".vxp")) return 17;
        if (BuildConfig.PALM_PROBE && (s.endsWith(".prc") || s.endsWith(".pdb"))) return 16;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".leapster")) return LeapsterMedia.SHELF;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".vsmile")) return VSmileMedia.SHELF;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".tgc")) return GameComMedia.SHELF;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".egpc")) return 29;
        if (BuildConfig.GAMEKING_PROBE && (s.endsWith(".gm") || s.endsWith(".u1"))) return 28;
        if (BuildConfig.GAMEKING_PROBE && s.endsWith(".gk")) return 15;
        if (BuildConfig.NOKIAGEOS_PROBE && s.endsWith(".geo")) return 62;
        if (BuildConfig.ZUNE_PROBE && (s.endsWith(".ccgame") || s.endsWith(".zcp"))) return 90;
        if (BuildConfig.NSPIRE_PROBE && NspireDocument.filename(s)) return 89;
        if (BuildConfig.WQX_PROBE && s.endsWith(".fls")) return 77;
        if (s.endsWith(".gam")) {
            if (BuildConfig.GAMATE_PROBE) return 14;
            if (BuildConfig.BBK_PROBE) return 76;
        }
        if (BuildConfig.FLASH_PROBE && s.endsWith(".swf")) return 13;
        if (s.endsWith(".exn")) return BuildConfig.EXEN_PROBE ? 73 : 0;
        if (s.endsWith(".cbe")) return BuildConfig.COOLBAR_PROBE ? 72 : 0;
        if (s.endsWith(".mrp")) return BuildConfig.MYTHROAD_PROBE ? 71 : 0;
        if (s.endsWith(".app")) return BuildConfig.DINGOO_PROBE ? 6 : BuildConfig.CYBIKO_PROBE ? 12 : BuildConfig.SNOWFISH_PROBE ? 70 : 0;
        if (BuildConfig.DINGOO_PROBE && (s.endsWith(".cc") || s.endsWith(".c2s") || s.endsWith(".c3s"))) return 7;
        if (BuildConfig.PIECE_PROBE && (s.endsWith(".pfi") || s.endsWith(".pex"))) return 8;
        if (BuildConfig.MEGADUCK_PROBE && (s.endsWith(".md1") || s.endsWith(".md2") || s.endsWith(".duck"))) return 11;
        if (BuildConfig.SUPERVISION_PROBE && s.endsWith(".sv")) return 10;
        if (BuildConfig.GP32_PROBE && (s.endsWith(".smc") || s.endsWith(".fxe")
                || s.endsWith(BuildConfig.GP32_PORTABLE ? ".gxb" : ".fpk"))) return 9;
        return 0;
    }
    private static boolean binaryFile(String name) {
        return name.endsWith(".bin") || ((BuildConfig.GAMATE_PROBE || BuildConfig.GAMEKING_PROBE || BuildConfig.PALM_PROBE) && name.endsWith(".rom"));
    }
    static boolean enabled() { return BuildConfig.ZUNE_PROBE || BuildConfig.NSPIRE_PROBE || BuildConfig.CASIO_PROBE || BuildConfig.TINYARCADE_PROBE || BuildConfig.GAMEBUINOMETA_PROBE || BuildConfig.BB10_PROBE || BuildConfig.EXPLORER_PROBE || BuildConfig.DIDJ_PROBE || BuildConfig.ZAURUS_PROBE || BuildConfig.WQX_PROBE || BuildConfig.BBK_PROBE || BuildConfig.LAVAX_PROBE || BuildConfig.SPMP8000_PROBE || BuildConfig.EXEN_PROBE || BuildConfig.COOLBAR_PROBE || BuildConfig.MYTHROAD_PROBE || BuildConfig.SNOWFISH_PROBE || BuildConfig.PICOSYSTEM_PROBE || BuildConfig.HIPTOP_PROBE || BuildConfig.BADA_PROBE || BuildConfig.NOKIAGEOS_PROBE || BuildConfig.PMB887X_PROBE || BuildConfig.BLACKBERRY_PROBE || BuildConfig.GNEX_PROBE || BuildConfig.GP2X_PROBE || BuildConfig.LINUX_PHONE_PROBE || BuildConfig.MOTOEZX_PROBE || BuildConfig.MOTOMAGX_PROBE || BuildConfig.BREW_PROBE || BuildConfig.NEWTON_PROBE || BuildConfig.PSION_PROBE || BuildConfig.GAMEWATCH_PROBE || BuildConfig.MAKECODE_PROBE || BuildConfig.TIZEN_PROBE || BuildConfig.ESPBOY_PROBE || BuildConfig.THUMBY_PROBE || BuildConfig.POKITTO_PROBE || BuildConfig.GAMEBUINO_PROBE || BuildConfig.ARDUBOY_PROBE || BuildConfig.IPHONE_PROBE || BuildConfig.WIPI_PROBE || BuildConfig.DINGOO_PROBE || BuildConfig.PIECE_PROBE || BuildConfig.GP32_PROBE || BuildConfig.SUPERVISION_PROBE || BuildConfig.MEGADUCK_PROBE || BuildConfig.CYBIKO_PROBE || BuildConfig.FLASH_PROBE || BuildConfig.GAMATE_PROBE || BuildConfig.GAMEKING_PROBE || BuildConfig.PALM_PROBE || BuildConfig.ZODIAC_PROBE || BuildConfig.MRE_PROBE || BuildConfig.WEBOS_PROBE || BuildConfig.B2G_PROBE || BuildConfig.PORTFOLIO_PROBE || BuildConfig.POCKETPC_PROBE; }
    static boolean candidate(String name) {
        String s=name.toLowerCase(Locale.ROOT);
        // Inspect the resource directory before claiming a Palm application for Zodiac.
        if (BuildConfig.ZODIAC_PROBE && s.endsWith(".prc")) return true;
        if (BuildConfig.GAMEKING_PROBE && VSmileMedia.image(s)) return true;
        return enabled() && (BuildConfig.EXPLORER_PROBE && s.endsWith(".lfp") || BuildConfig.DIDJ_PROBE && (s.endsWith(".lfp") || DidjPackage.imageName(s)) || BuildConfig.BADA_PROBE && s.endsWith(".oap") || BuildConfig.HIPTOP_PROBE && s.endsWith(".jar") || BuildConfig.LINUX_PHONE_PROBE && s.endsWith(".deb")
                || BuildConfig.MOTOEZX_PROBE && MotoEzxPackage.extension(s)
                || (BuildConfig.BADA_PROBE || BuildConfig.BREW_PROBE || BuildConfig.BLACKBERRY_PROBE) && s.endsWith(".rar") || platform(s)!=0 || BuildConfig.PSION_PROBE && s.endsWith(".sis") || BuildConfig.MAKECODE_PROBE && s.endsWith(".png") || s.endsWith(".zip") || binaryFile(s) || s.endsWith(".exe"));
    }
    private static String picoFile(Context c, Uri uri) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            return in == null ? null : ThumbyPackage.picoVariant(in);
        }
    }
    private static boolean pewFile(Context c, Uri uri) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            return in != null && ThumbyPackage.pewScript(in);
        }
    }
    static int detectCartridge(Context context, InputStream in) throws IOException {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        byte[] bytes = new byte[16384];
        int total = 0;
        for (int n; (n = in.read(bytes)) != -1;) {
            total += n;
            if (total > VSmileMedia.MAX_CART) return 0;
            crc.update(bytes,0,n);
        }
        long sum = crc.getValue();
        if (BuildConfig.GAMEKING_PROBE && VSmileMedia.recognized(context, total, sum)) return VSmileMedia.SHELF;
        return BuildConfig.GAMEKING_PROBE && LeapsterMedia.recognized(context, total, sum)
                ? LeapsterMedia.SHELF : 0;
    }

    private static Set<Integer> gphPlatforms(String name, ZipFile zip) {
        if (BuildConfig.CAANOO_PROBE && modelName(name, zip, "caanoo")) return Collections.singleton(58);
        if (BuildConfig.WIZ_PROBE && modelName(name, zip, "wiz")) return Collections.singleton(57);
        if (modelName(name, zip, "gp2x")) return Collections.singleton(56);
        Set<Integer> candidates = new java.util.LinkedHashSet<>();
        candidates.add(56);
        if (BuildConfig.WIZ_PROBE) candidates.add(57);
        if (BuildConfig.CAANOO_PROBE) candidates.add(58);
        return candidates;
    }

    private static boolean modelName(String name, ZipFile zip, String model) {
        return name.contains(model) || (zip != null && zip.stream().anyMatch(entry ->
                entry.getName().toLowerCase(Locale.ROOT).matches("(?:.*[/_. -])?" + model + "(?:[./_ -].*)?")));
    }

    static Set<Integer> detect(Context c, Uri uri, String name) throws IOException {
        return detect(c, uri, name, new LinkedHashSet<>());
    }

    static Set<Integer> detect(Context c, Uri uri, String name, Set<Integer> suggestions) throws IOException {
        Set<Integer> result=new LinkedHashSet<>();
        String s=name.toLowerCase(Locale.ROOT);
        if ((BuildConfig.THUMBY_COLOR_PROBE && s.endsWith(".uf2"))
                || (BuildConfig.ESPBOY_PROBE && s.endsWith(".bin"))) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    byte[] header = prefix(in, 32);
                    if (s.endsWith(".uf2") && BoardFirmware.colorHeader(header)) return Collections.singleton(31);
                    if (s.endsWith(".bin") && BoardFirmware.espHeader(header)) return Collections.singleton(32);
                }
            }
        }
        int platform=platform(s);
        if (s.endsWith(".uf2") && platform == 31) return Collections.emptySet();
        if (BuildConfig.MOTOEZX_PROBE && MotoEzxPackage.extension(s)) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (MotoEzxPackage.matches(in)) return Collections.singleton(MotoEzxPackage.SHELF);
            }
            if (s.endsWith(".mpkg")) return Collections.emptySet();
        }
        if (BuildConfig.DIDJ_PROBE && DidjPackage.imageName(s)) {
            try (android.content.res.AssetFileDescriptor fd=c.getContentResolver().openAssetFileDescriptor(uri,"r")) {
                if (fd!=null) try (FileInputStream in=fd.createInputStream()) {
                    if (DidjFat.game(in.getChannel())) return Collections.singleton(79);
                }
            } catch (IOException ignored) { /* Other supported binary formats use this route too. */ }
        }
        if (BuildConfig.EXPLORER_PROBE && (s.endsWith(".lf2") || s.endsWith(".lfp"))) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && ExplorerMedia.matches(in)) return Collections.singleton(80);
            }
            if (s.endsWith(".lf2")) return Collections.emptySet();
        }
        if (BuildConfig.DIDJ_PROBE && s.endsWith(".lfp")) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                return DidjPackage.gameStream(in) ? Collections.singleton(79) : Collections.emptySet();
            }
        }
        if (BuildConfig.ZAURUS_PROBE && s.endsWith(".ipk")) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (ZaurusMedia.matches(in)) return Collections.singleton(78);
            }
            return BuildConfig.WEBOS_PROBE ? Collections.singleton(18) : Collections.emptySet();
        }
        if (BuildConfig.HIPTOP_PROBE && s.endsWith(".jar")) {
            try (InputStream stream = c.getContentResolver().openInputStream(uri)) {
                if (stream != null && HiptopPackage.simulator(stream)) result.add(68);
            }
            return result;
        }
        if (BuildConfig.LINUX_PHONE_PROBE && s.endsWith(".deb")) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot read Debian game package");
                return LinuxPhoneDeb.read(in,false).platforms;
            }
        }
        if (BuildConfig.PMB887X_PROBE && s.endsWith(".bin")) {
            try (android.content.res.AssetFileDescriptor fd = c.getContentResolver().openAssetFileDescriptor(uri,"r")) {
                if (fd != null && (fd.getLength() < 0 || fd.getLength() >= 8L << 20)) {
                    try (InputStream in = fd.createInputStream()) {
                        if (SiemensFlash.model(in, fd.getLength()) != null) return Collections.singleton(SiemensFlash.SHELF);
                    }
                }
            }
        }
        if (BuildConfig.GAMEKING_PROBE && (VSmileMedia.image(s) || LeapsterMedia.image(s))) {
            if (s.endsWith(".leapster")) return Collections.singleton(LeapsterMedia.SHELF);
            if (s.endsWith(".vsmile")) return Collections.singleton(VSmileMedia.SHELF);
            try (android.content.res.AssetFileDescriptor fd = c.getContentResolver().openAssetFileDescriptor(uri,"r")) {
                long size = fd == null ? -1 : fd.getLength();
                if (size == -1 || size >= 1024 * 1024 && size <= VSmileMedia.MAX_CART) {
                    try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                        if (in != null) {
                            int detected = detectCartridge(c, in);
                            if (detected != 0) return Collections.singleton(detected);
                        }
                    }
                }
            }
        }
        if (BuildConfig.ZODIAC_PROBE && s.endsWith(".prc")) {
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                if (in != null && ZodiacMedia.title(in) != null) return Collections.singleton(49);
            }
        }
        if (platform == 56 && s.endsWith(".gpe")) {
            return gphPlatforms(s, null);
        }
        if (platform==48) {
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                return in!=null && NewtonPackage.signature(in) ? Collections.singleton(48) : Collections.emptySet();
            }
        }
        if (BuildConfig.PSION_PROBE && s.endsWith(".sis")) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && SiboPackage.epocInstaller(in)) return Collections.singleton(47);
            }
            return Collections.emptySet();
        }
        if (s.endsWith(".rar")) {
            if (BuildConfig.BADA_PROBE && BadaPackage.recognizesRar(c, uri)) return Collections.singleton(67);
            if (BuildConfig.BLACKBERRY_PROBE && BadaPackage.hasRarDecoder() && BadaPackage.containsCod(c, uri)) return Collections.singleton(60);
        }
        boolean badaOap = BuildConfig.BADA_PROBE && s.endsWith(".oap");
        if (s.endsWith(".zip") || badaOap) {
            File tmp=null;
            try {
                File f;
                if ("file".equals(uri.getScheme())) f=new File(uri.getPath());
                else {
                    tmp=File.createTempFile("inspect-", ".zip",c.getCacheDir()); f=tmp;
                    try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                        if (in==null) throw new IOException("Could not open archive");
                        Files.copy(in,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                if (badaOap) {
                    try (ZipFile zip = new ZipFile(f, StandardCharsets.ISO_8859_1)) {
                        return BadaPackage.inspect(zip) != null ? Collections.singleton(67) : Collections.emptySet();
                    }
                }
                if (BuildConfig.PSION_SIBO && SiboPackage.archive(f)) return Collections.singleton(47);
                ZipFile archive;
                try {
                    archive = new ZipFile(f, StandardCharsets.ISO_8859_1);
                } catch (ZipException | EOFException invalid) {
                    if (BuildConfig.GAMEKING_PROBE && GameComMedia.recognizesPartial(f))
                        return Collections.singleton(GameComMedia.SHELF);
                    throw invalid;
                }
                try (ZipFile zip = archive) {
                    if (BuildConfig.GAMEKING_PROBE && GameComMedia.recognizes(zip))
                        return Collections.singleton(GameComMedia.SHELF);
                    if (BuildConfig.ZUNE_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".ccgame"))) return Collections.singleton(90);
                    if (BuildConfig.NSPIRE_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && NspireDocument.filename(e.getName()))) return Collections.singleton(89);
                    if (BuildConfig.MOTOMAGX_PROBE && MotoMagxPackage.wrapped(zip) != null) return Collections.singleton(MotoMagxPackage.SHELF);
                    if (BuildConfig.MOTOEZX_PROBE && MotoEzxPackage.wrapped(zip) != null) return Collections.singleton(MotoEzxPackage.SHELF);
                    if (BuildConfig.EXPLORER_PROBE && ExplorerMedia.find(zip) != null) return Collections.singleton(80);
                    if (BuildConfig.DIDJ_PROBE) {
                        if (DidjPackage.containsGame(zip)) return Collections.singleton(79);
                        java.nio.file.Path image=DidjPackage.wrappedCartridge(zip,c.getCacheDir().toPath());
                        if (image!=null) {
                            java.nio.file.Files.delete(image);
                            return Collections.singleton(79);
                        }
                    }
                    if (BuildConfig.HIPTOP_PROBE && (HiptopPackage.simulator(zip) || HiptopPackage.wrapped(zip) != null))
                        return Collections.singleton(68);
                    if (BuildConfig.BADA_PROBE && BadaPackage.inspect(zip) != null) return Collections.singleton(67);
                    if (BuildConfig.NOKIAGEOS_PROBE && GeosPackage.inZip(zip)) return Collections.singleton(62);
                    if (BuildConfig.PMB887X_PROBE) {
                        for (ZipEntry entry : Collections.list(zip.entries())) {
                            if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".bin")) continue;
                            try (InputStream in = zip.getInputStream(entry)) {
                                if (SiemensFlash.model(in, entry.getSize()) != null) return Collections.singleton(SiemensFlash.SHELF);
                            }
                        }
                    }
                    if (BuildConfig.BLACKBERRY_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".cod"))) return Collections.singleton(60);
                    if (BuildConfig.GNEX_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".sgs"))) return Collections.singleton(59);
                    if (BuildConfig.GP2X_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".gpe"))) {
                        return gphPlatforms(s, zip);
                    }
                    if (BuildConfig.BREW_PROBE && zeeboPackage(zip)) return Collections.singleton(55);
                    if (BuildConfig.BREW_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".mif"))
                            && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".mod"))) return Collections.singleton(54);
                    if (BuildConfig.GAMEKING_PROBE && LeapsterMedia.archive(c,zip)) return Collections.singleton(LeapsterMedia.SHELF);
                    if (BuildConfig.GAMEKING_PROBE && VSmileMedia.archive(c,zip)) return Collections.singleton(VSmileMedia.SHELF);
                    if (BuildConfig.ZODIAC_PROBE && !ZodiacMedia.games(zip).isEmpty()) return Collections.singleton(49);
                    if (BuildConfig.PLAYDATE_PROBE && PlaydatePackage.read(zip)!=null) return Collections.singleton(44);
                    if (BuildConfig.GAMEWATCH_PROBE && BuildConfig.MAME_HANDHELDS_PROBE
                            && zip.stream().anyMatch(e -> !e.isDirectory() && BallSet.region(e.getName()))) return Collections.singleton(40);
                    if (BuildConfig.GAMEWATCH_PROBE && zip.stream().anyMatch(e -> !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".mgw"))) return Collections.singleton(40);
                    if (BuildConfig.TAMAGOTCHI_PROBE && TamaSet.program(zip,0) != null) return Collections.singleton(39);
                    if (BuildConfig.GAMEKING_PROBE && RZoneCartridge.identify(zip) != null) return Collections.singleton(42);
                    if (BuildConfig.GAMEKING_PROBE && LcdMachineSet.TIGER_BATMAN.recognizes(zip)) return Collections.singleton(41);
                    if (BuildConfig.GAMEKING_PROBE && BrickSet.recognizes(zip)) return Collections.singleton(38);
                    if (BuildConfig.MAKECODE_PROBE && MakeCodeProject.manifest(zip)!=null) return Collections.singleton(36);
                    if (BuildConfig.TIZEN_PROBE && zip.getEntry("config.xml") != null) {
                        try {
                            if (TizenWidget.read(zip) != null) return Collections.singleton(TizenWidget.SHELF);
                        } catch (IOException ignored) { /* Other platforms can use config.xml too. */ }
                    }
                    if (BuildConfig.B2G_PROBE) {
                        B2gManifest web = B2gManifest.read(zip);
                        if (web != null) return web.platforms;
                    }
                    String pico = BuildConfig.PICOPAD_PROBE ? ThumbyPackage.picoArchive(zip) : null;
                    if (pico != null && !ThumbyPackage.STAGE_VARIANT.equals(pico)) return Collections.singleton(46);
                    if (BuildConfig.PEWPEW_PROBE && ThumbyPackage.pewArchive(zip)) return Collections.singleton(45);
                    if (BuildConfig.THUMBY_COLOR_PROBE && ThumbyPackage.colorArchive(zip)) return Collections.singleton(31);
                    if (BuildConfig.THUMBY_PROBE && ThumbyPackage.recognizes(zip)) return Collections.singleton(30);
                    if (ThumbyPackage.STAGE_VARIANT.equals(pico)) {
                        suggestions.add(46);
                        return Collections.emptySet();
                    }
                    boolean arduboyBundle = BuildConfig.ARDUBOY_PROBE && arduboyBundle(zip);
                    Set<String> paths=new HashSet<>(); boolean legacy=false, jar=false, ceProgram=false, gizmondoCard=false;
                    for (Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
                        ZipEntry e=it.nextElement();
                        String p=e.getName().replace('\\','/').toLowerCase(Locale.ROOT); paths.add(p);
                        if (BuildConfig.GIZMONDO_PROBE && !gizmondoCard) {
                            gizmondoCard = GIZMONDO_DIRECTORY.matcher(p).find();
                        }
                        if (e.isDirectory()) continue;
                        int id=platform(p);
                        if (BuildConfig.ZAURUS_PROBE && p.endsWith(".ipk")) {
                            try (InputStream in = zip.getInputStream(e)) {
                                id = ZaurusMedia.matches(in) ? 78 : BuildConfig.WEBOS_PROBE ? 18 : 0;
                            }
                        }
                        if (BuildConfig.BBK_PROBE && p.endsWith(".gam")) {
                            try (InputStream in = zip.getInputStream(e)) {
                                if (BbkPackage.matches(in)) id = 76;
                                else if (id == 76) continue;
                            }
                        }
                        if (id==48) {
                            try (InputStream in=zip.getInputStream(e)) { if (!NewtonPackage.signature(in)) continue; }
                        }
                        if (BuildConfig.GAMEKING_PROBE && MicrovisionCatalog.size(e.getSize()) && MicrovisionCatalog.find(c, e.getCrc()) != null) id = 37;
                        if ((BuildConfig.TINYARCADE_PROBE || BuildConfig.GAMEBUINOMETA_PROBE) && p.endsWith(".bin")) {
                            try (InputStream in = zip.getInputStream(e)) {
                                int shelf = samdShelf(in, prefix(in,96), e.getSize());
                                if (shelf != 0) id = shelf;
                            }
                        }
                        if (BuildConfig.THUMBY_COLOR_PROBE && p.endsWith(".uf2")) {
                            try (InputStream in = zip.getInputStream(e)) {
                                if (BoardFirmware.colorHeader(prefix(in, 32))) id = 31;
                                else if (id == 31) continue;
                            }
                        }
                        if (id == 69) try (InputStream in = zip.getInputStream(e)) {
                            if (!PicoSystemUf2.matches(in, e.getSize())) continue;
                        }
                        if (id == 30) continue; // Python helpers alone do not identify a Thumby archive.
                        if (BuildConfig.POKITTO_PROBE && p.endsWith(".bin") && e.getSize() <= 262144) {
                            try (InputStream in = zip.getInputStream(e)) {
                                if (pokittoVector(prefix(in, 8), e.getSize())) id = 27;
                            }
                        }
                        if (BuildConfig.PORTFOLIO_PROBE && p.endsWith(".exe")) {
                            try (InputStream in=zip.getInputStream(e)) { if (dosProgram(in, e.getSize())) id=21; }
                        }
                        if (BuildConfig.POCKETPC_PROBE && p.endsWith(".exe")) {
                            try (InputStream in=zip.getInputStream(e)) { if (PocketPcFormat.armExecutable(in)) ceProgram=true; }
                        }
                        if (id == 75) try (InputStream in = zip.getInputStream(e)) {
                            if (!LavaPackage.playable(in, p)) continue;
                        }
                        if (id == 73) try (InputStream in = zip.getInputStream(e)) {
                            if (ExenPackage.name(in, e.getSize()) == null) continue;
                        }
                        if (id == 72) try (InputStream in = zip.getInputStream(e)) {
                            if (!CoolbarPackage.matches(in, e.getSize())) id = 0;
                        }
                        if (id == 71) try (InputStream in = zip.getInputStream(e)) {
                            if (!MythroadPackage.matches(prefix(in, 16), e.getSize())) id = 0;
                        }
                        if (id==22 && p.endsWith(".cab")) {
                            try (InputStream in=zip.getInputStream(e)) { if (!cabinet(prefix(in,4))) id=0; }
                        }
                        if (id==6 || id==7 || id==12 || id==70) try(InputStream in=zip.getInputStream(e)) {
                            byte[] h = prefix(in, 36);
                            if (BuildConfig.SNOWFISH_PROBE && p.endsWith(".app") && SnowFishPackage.matches(h, e.getSize())) id=70;
                            else if (p.endsWith(".app") && cybiko(h)) id=12;
                            else if (!ccdl(h) || id==12 || id==70) id=0;
                        }
                        if (BuildConfig.GAMEBUINO_PROBE && p.endsWith(".hex") && !arduboyBundle) result.add(26);
                        if (id!=0) result.add(id);
                        if (p.endsWith(".pfs") && BuildConfig.PIECE_PROBE) result.add(8);
                        if (p.endsWith(".jar")) jar=true;
                        if (p.endsWith(".mpn")||p.endsWith(".sis")||p.endsWith(".sisx")||p.endsWith(".n-gage")) legacy=true;
                    }
                    if (ceProgram) {
                        boolean alienCard = paths.stream().anyMatch(p -> p.endsWith("/alien hominid.exe") || p.equals("alien hominid.exe"))
                                && paths.stream().anyMatch(p -> p.endsWith("/sky.bmp") || p.equals("sky.bmp"));
                        result.add(BuildConfig.GIZMONDO_PROBE && (gizmondoCard || alienCard) ? 23 : 22);
                    }
                    boolean carrier=false;
                    if (jar && BuildConfig.WIPI_PROBE) for (String p:paths) {
                        if (!p.endsWith(".jar")) continue;
                        String dir=p.substring(0,p.lastIndexOf('/')+1);
                        if(paths.contains(dir+"__adf__")||paths.contains(dir+"app_info")||paths.contains(p.substring(0,p.length()-4)+".msd")) carrier=true;
                    }
                    if (carrier) result.add(5);
                    if (result.isEmpty()) for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
                        ZipEntry e=it.nextElement();
                        if (binaryFile(e.getName().toLowerCase(Locale.ROOT))) try(InputStream in=zip.getInputStream(e)) {
                            byte[] header = prefix(in, 128);
                            int id = cartridgeOrFirmware(in, header, e.getSize());
                            if (id != 0) result.add(id);
                        }
                    }
                    if (!result.isEmpty() && (legacy || jar&&!carrier)) result.add(0);
                }
            } finally { if(tmp!=null)tmp.delete(); }
        } else if (BuildConfig.MAKECODE_PROBE && s.endsWith(".png")) {
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                if (MakeCodeProject.cartridge(in)) result.add(36);
            }
        } else if (platform == 69) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (PicoSystemUf2.matches(in, -1)) result.add(69);
            }
        } else if (BuildConfig.BBK_PROBE && s.endsWith(".gam")) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && BbkPackage.matches(in)) result.add(76);
                else if (BuildConfig.GAMATE_PROBE) result.add(14);
            }
        } else if (platform == 75) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && LavaPackage.playable(in, s)) result.add(75);
            }
        } else if (platform == 73) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && ExenPackage.name(in, -1) != null) result.add(73);
            }
        } else if (platform == 72) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && CoolbarPackage.matches(in, -1)) result.add(72);
            }
        } else if (platform == 71) {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in != null && MythroadPackage.matches(prefix(in, 16), -1)) result.add(71);
            }
        } else if (platform == 39) {
            result.add(39);
        } else if (platform == 30) {
            String pico = BuildConfig.PICOPAD_PROBE ? picoFile(c, uri) : null;
            if (ThumbyPackage.STAGE_VARIANT.equals(pico)) suggestions.add(46);
            else if (pico != null) result.add(46);
            else if (BuildConfig.PEWPEW_PROBE && pewFile(c, uri)) result.add(45);
            else if (BuildConfig.THUMBY_COLOR_PROBE) {
                try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                    result.add(in != null && ThumbyPackage.colorScript(in) ? 31 : 30);
                }
            } else result.add(30);
        } else if (platform==6 || platform==12 || platform==70 || platform==22 || binaryFile(s) || s.endsWith(".exe")) {
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                if(in==null)throw new IOException("Could not open "+name);
                byte[] h=prefix(in,128);
                if (platform==22 && cabinet(h)) result.add(22);
                if (platform==6 && ccdl(h)) result.add(6);
                if (s.endsWith(".app") && cybiko(h)) result.add(12);
                if (BuildConfig.SNOWFISH_PROBE && s.endsWith(".app") && SnowFishPackage.matches(h, -1)) result.add(70);
                if (binaryFile(s)) {
                    long length;
                    try (android.content.res.AssetFileDescriptor fd = c.getContentResolver().openAssetFileDescriptor(uri,"r")) {
                        length = fd == null ? -1 : fd.getLength();
                    }
                    if (BuildConfig.GAMEKING_PROBE && (GameComMedia.firmware(GameComMedia.basename(s),length) != null
                            || gameComImage(c,uri,h,length))) {
                        result.add(GameComMedia.SHELF);
                        return result;
                    }
                    InputStream remaining = in;
                    int id = 0;
                    if (BuildConfig.GAMEKING_PROBE && (MicrovisionCatalog.size(length) || length < 0)) {
                        byte[] tail = prefix(in, 2049 - h.length);
                        if (MicrovisionCatalog.size(h.length + tail.length)) {
                            CRC32 crc = new CRC32();
                            crc.update(h);
                            crc.update(tail);
                            if (MicrovisionCatalog.find(c, crc.getValue()) != null) id = 37;
                        }
                        remaining = new SequenceInputStream(new ByteArrayInputStream(tail), in);
                    }
                    if (id == 0) id = cartridgeOrFirmware(remaining, h, length);
                    if (id != 0) result.add(id);
                }
                if (s.endsWith(".exe") && BuildConfig.POCKETPC_PROBE) {
                    try (InputStream program=c.getContentResolver().openInputStream(uri)) {
                        if (program!=null && PocketPcFormat.armExecutable(program)) result.add(22);
                    }
                }
                if (s.endsWith(".exe") && BuildConfig.PORTFOLIO_PROBE) {
                    try (InputStream program=c.getContentResolver().openInputStream(uri)) {
                        if(program!=null && dosProgram(program,-1))result.add(21);
                    }
                }
                if (s.endsWith(".exe") && BuildConfig.PIECE_PROBE && new String(h,StandardCharsets.ISO_8859_1).contains("LHA's SFX")) result.add(8);
            }
        } else if (platform!=0) result.add(platform);
        if (BuildConfig.GAMEBUINO_PROBE && s.endsWith(".hex")) result.add(26);
        if (result.contains(13)) result.add(84);
        return result;
    }
    private static boolean cabinet(byte[] header) {
        return header.length>=4 && header[0]=='M' && header[1]=='S' && header[2]=='C' && header[3]=='F';
    }
    private static boolean dosProgram(InputStream in, long size) throws IOException {
        byte[] h=prefix(in,64);
        if (h.length<28 || h[0]!='M' || h[1]!='Z') return false;
        if(new String(h,StandardCharsets.ISO_8859_1).contains("LHA's SFX"))return false;
        int pages=(h[4]&255)|((h[5]&255)<<8), last=(h[2]&255)|((h[3]&255)<<8);
        if(pages==0 || last>511 || size>=0 && (pages-1)*512L+(last==0?512:last)>size)return false;
        if(h.length==64) {
            int offset=java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(60);
            if(offset>=64 && offset<=1048576) {
                long skip=offset-64;
                while(skip>0){long n=in.skip(skip);if(n==0)break;skip-=n;}
                if(skip==0){byte[] sig=prefix(in,2);if(sig.length==2 && (sig[0]=='P' && sig[1]=='E' ||
                        sig[0]=='N' && sig[1]=='E' || sig[0]=='L' && (sig[1]=='E'||sig[1]=='X')))return false;}
            }
        }
        return true;
    }
    private static boolean ccdl(byte[] h) {return h.length>=4 && h[0]=='C' && h[1]=='C' && h[2]=='D' && h[3]=='L';}
    private static boolean gameComImage(Context c, android.net.Uri uri, byte[] h, long length) throws IOException {
        if (length >= 0 && !GameComMedia.cartridgeSize(length)) return false;
        if (h.length < 14 || (h[5] != 'T' && h[0] != 0 && h[0] != -1)) return false;
        try (InputStream stream = c.getContentResolver().openInputStream(uri)) {
            return stream != null && GameComMedia.cartridge(stream,length);
        }
    }
    private static int binary(byte[] h,long length) {
        if (h.length>=28 && BuildConfig.PIECE_PROBE && new String(h,8,20,StandardCharsets.US_ASCII).equals("Piece Kernel Program")) return 8;
        if (h.length>=32 && BuildConfig.GP32_PROBE && length<=524288) {
            int vector=java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
            if ((vector&0x0e000000)==0x0a000000 || (vector&0x0f7ff000)==0x051ff000) return 9;
        }
        return 0;
    }
    private static int cartridgeOrFirmware(InputStream in, byte[] header, long length) throws IOException {
        if (BuildConfig.SPMP8000_PROBE && SpmpPackage.matches(header, length)) return 74;
        if (BuildConfig.ESPBOY_PROBE && BoardFirmware.espHeader(header)) return 32;
        if (BuildConfig.ESPBOY_PROBE && header.length >= 5 && header[0]=='l' && header[1]=='g' && header[2]=='e') return 32;
        if (BuildConfig.GAMEKING_PROBE && (length == 4096 || length < 0) && hartungBootVector(header)) return 28;
        if (BuildConfig.GAMEKING_PROBE && (epochBootRom(header, length) || epochCartridge(header, length))) return 29;
        if (BuildConfig.GAMEBUINOMETA_PROBE || BuildConfig.TINYARCADE_PROBE) {
            int shelf = samdShelf(in, header, length);
            if (shelf != 0) return shelf;
        }
        if (BuildConfig.POKITTO_PROBE && pokittoVector(header, length)) return 27;
        if (BuildConfig.PALM_PROBE && header.length >= 12) {
            java.nio.ByteBuffer words = java.nio.ByteBuffer.wrap(header);
            int card = words.getInt(8);
            boolean armCard = header.length >= 120 && words.getInt(104) == 0xefbeedfe
                    && new String(header, 112, 8, StandardCharsets.US_ASCII).equals("PalmCard");
            boolean palmNand = words.getInt(0) == 0xcefaadba && words.getInt(4) == 0x07000000;
            if (card == 0xfeedbeef || card == 0xefbeedfe || armCard || palmNand) return 16;
        }
        if (BuildConfig.GAMATE_PROBE) {
            if (header.length >= 30 && new String(header, 5, 25, StandardCharsets.US_ASCII)
                    .equals("COPYRIGHT BIT CORPORATION")) return 14;
            // Identify the boot jump table before trying the other handhelds' binary formats.
            if ((length == 4096 || length < 0) && header.length >= 9 && header[0] == 0x4c
                    && header[3] == 0x4c && header[6] == 0x4c
                    && (header[2] & 255) >= 0xe0 && (header[5] & 255) >= 0xe0) return 14;
        }
        if (BuildConfig.GAMEKING_PROBE && header.length >= 64 &&
                new String(header, 26, 37, StandardCharsets.US_ASCII).equals("GZ Daidaixing Tec.Electronics Co.,ltd")) return 15;
        if (BuildConfig.GAMEKING_PROBE && (length == 524288 || length < 0) && header.length >= 8
                && header[0] == (byte)0xea && header[1] == (byte)0xea && header[2] == (byte)0xea && header[3] == 0x78
                && header[4] == (byte)0xd8 && header[5] == (byte)0xa2 && header[6] == (byte)0xff && header[7] == (byte)0x9a) return 15;
        // The GM-218 begins with this little-endian firmware jump table.
        if (BuildConfig.GAMEKING_PROBE && (length == 524288 || length < 0) && header.length >= 8
                && header[0] == 7 && header[1] == 0x43 && header[2] == (byte)0xd6 && header[3] == 0x43
                && header[4] == (byte)0xe4 && header[5] == 0x43 && header[6] == (byte)0xfd && header[7] == 0x43) return 15;
        int firmware = binary(header, length);
        if (firmware != 0) return firmware;
        // Retail Mega Duck cartridges commonly disable interrupts and jump into the first ROM window.
        if (BuildConfig.MEGADUCK_PROBE && header.length >= 4 && (length < 0 || length >= 16384 && length % 16384 == 0)
                && header[0] == (byte) 0xf3 && header[1] == (byte) 0xc3) {
            int entry = (header[2] & 255) | (header[3] & 255) << 8;
            if (entry >= 4 && entry < 0x8000) return 11;
        }
        // Game Master cartridges carry a marker at 0x8000. Check stronger headers first.
        if (BuildConfig.GAMEKING_PROBE && header.length > 1 && header[0] == (byte) 0xaa
                && (length < 0 || length <= 32768)) return 28;
        if (!BuildConfig.SUPERVISION_PROBE) return 0;
        if (length < 16384 || length % 16384 != 0) return 0;
        // A headerless cartridge places the 65C02 reset vector in its last bank.
        long distance = length - 4 - header.length;
        while (distance > 0) {
            long skipped = in.skip(distance);
            if (skipped == 0) {
                if (in.read() < 0) return 0;
                skipped = 1;
            }
            distance -= skipped;
        }
        int low = in.read(), high = in.read();
        return low >= 0 && high >= 0x80 ? 10 : 0;
    }
    public static boolean epochBootRom(byte[] h, long length) {
        return (length == 4096 || length < 0) && h.length >= 7
                && h[0] == 0 && h[1] == 0x48 && h[2] == 0x24 && h[3] == (byte) 0xcf
                && h[4] == 0x54 && h[5] == 0x0c && h[6] == 0x40;
    }

    private static boolean epochCartridge(byte[] h, long length) {
        if (h.length < 5 || h[0] != 0x55 || length > 32768) return false;
        // The BIOS reads two little-endian entry addresses after the cartridge identifier.
        int start = (h[1] & 255) | ((h[2] & 255) << 8);
        return start >= 0x4000 && start < 0x4000 + (length < 0 ? 32768 : length);
    }

    public static boolean hartungBootVector(byte[] h) {
        return h.length >= 8 && h[0] == 0x54 && h[1] == (byte) 0xc0 && h[2] == 0 && h[3] == 0
                && h[4] == 0x54 && h[5] == (byte) 0xc0 && h[6] == 0 && h[7] == 0;
    }
    /** SAMD21 SRAM, Thumb handlers and application flash following the 16 KiB META bootloader. */
    public static boolean metaVector(byte[] header, long length) {
        return samdVector(header,length,0x4000);
    }

    public static boolean tinyVector(byte[] header, long length) {
        return samdVector(header,length,0x10000);
    }

    private static int samdShelf(InputStream in, byte[] header, long length) throws IOException {
        boolean meta = metaVector(header,length), tiny = tinyVector(header,length);
        if (meta && tiny) {
            // Stock Arduino games share a looping default exception handler. Resolve its
            // file offset against both linker origins before routing a generic BIN.
            int address = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(8) & ~1;
            if (address >= 0x10000) {
                int end = address - 0x4000 + 2;
                byte[] rest = prefix(in,Math.max(0,end-header.length));
                byte[] file = java.util.Arrays.copyOf(header,header.length+rest.length);
                System.arraycopy(rest,0,file,header.length,rest.length);
                int a = address-0x4000, b = address-0x10000;
                if (a+1 < file.length && file[a] == (byte)0xfe && file[a+1] == (byte)0xe7) tiny=false;
                else if (b+1 < file.length && file[b] == (byte)0xfe && file[b+1] == (byte)0xe7) meta=false;
            }
        }
        if (meta && BuildConfig.GAMEBUINOMETA_PROBE) return 82;
        return tiny && BuildConfig.TINYARCADE_PROBE ? 83 : 0;
    }

    private static boolean samdVector(byte[] header,long length,int origin) {
        if (header.length < 96 || length > 0x40000-origin || (length >= 0 && length < 96)) return false;
        java.nio.ByteBuffer words = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int sp = words.getInt(), limit = length < 0 ? 0x40000 : origin + (int)length;
        if (sp <= 0x20000000 || sp > 0x20008000 || (sp & 3) != 0) return false;
        for (int i = 1; i <= 15; i++) {
            int pc = words.getInt();
            if (pc == 0 && i != 1) continue;
            if ((pc & 1) == 0 || pc <= origin || (pc & ~1) >= limit) return false;
        }
        return true;
    }

    public static boolean pokittoVector(byte[] header, long length) {
        if (header.length < 8 || (length >= 0 && (length < 8 || length > 262144))) return false;
        java.nio.ByteBuffer words = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int stack = words.getInt(), reset = words.getInt();
        boolean ram = (stack > 0x10000000 && stack <= 0x10008000)
                || (stack > 0x20000000 && stack <= 0x20000800) || (stack > 0x20004000 && stack <= 0x20004800);
        return ram && (stack & 3) == 0 && (reset & 1) == 1 && reset >= 9 && reset < (length < 0 ? 262144 : length);
    }
    private static boolean cybiko(byte[] h) { return BuildConfig.CYBIKO_PROBE && h.length >= 4 && h[0]=='C' && h[1]=='y'; }
    private static byte[] prefix(InputStream in,int size) throws IOException {
        byte[] bytes=new byte[size];int n=0;
        while(n<size){int read=in.read(bytes,n,size-n);if(read<0)break;n+=read;}
        return Arrays.copyOf(bytes,n);
    }
    private static final java.util.regex.Pattern INDEXED_PATH =
            java.util.regex.Pattern.compile("pending_[0-9]{1,3}_[a-f0-9]+");

    public static int indexedPlatform(String path) {
        if (path != null && INDEXED_PATH.matcher(path).matches()) {
            int platform = Integer.parseInt(path.substring(8, path.indexOf('_', 8)));
            if (platform >= 5 && platform < ru.playsoftware.j2meloader.applist.LibraryQuery.PLATFORMS.length) return platform;
        }
        return 0;
    }
}
