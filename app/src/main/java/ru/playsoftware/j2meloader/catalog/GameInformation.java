package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.config.Config;

/** Read-only metadata: the installed descriptor is the installer's resolved JAD/JAR result. */
public final class GameInformation {
    private GameInformation() { }
    private enum Kind { EXTERNAL, MOPHUN, JAVA, UNREADABLE }
    private static final class Details {
        final Kind kind;final String version,vendor;
        Details(Kind kind,String version,String vendor){this.kind=kind;this.version=version;this.vendor=vendor;}
    }
    private static String platformName(AppItem item) {
        return ru.playsoftware.j2meloader.applist.LibraryQuery.PLATFORMS[
                ru.playsoftware.j2meloader.applist.LibraryQuery.platform(item)];
    }
    public static String describe(AppItem item) {
        Details data=inspect(item);
        switch(data.kind) {
            case EXTERNAL:return "Platform: "+value(data.vendor)+"\nPhone: "+value(data.version);
            case MOPHUN:return "Platform: Mophun\nVersion: "+value(data.version);
            case UNREADABLE:return "Platform: "+platformName(item)+"\nVersion: Unavailable\nInstalled game information could not be read.";
            default:return "Platform: "+platformName(item)+"\nVersion: "+value(data.version)+"\nVendor: "+value(data.vendor);
        }
    }
    public static String describe(android.content.Context context,AppItem item) {
        if (item instanceof ExternalLibrary.Item && ((ExternalLibrary.Item)item).platformId() == 5)
            return context.getString(ru.playsoftware.j2meloader.R.string.game_info_carrier, item.getAuthor(), item.getVersion());
        if (item instanceof ExternalLibrary.Item && ((ExternalLibrary.Item)item).platformId() >= 6)
            return item.getAuthor() + " (." + item.getVersion() + ")";
        Details data=inspect(item);
        String version=value(context,data.version),vendor=value(context,data.vendor);
        switch(data.kind) {
            case EXTERNAL:return context.getString(ru.playsoftware.j2meloader.R.string.game_info_external,vendor,version);
            case MOPHUN:return context.getString(ru.playsoftware.j2meloader.R.string.game_info_mophun,version);
            case UNREADABLE:return context.getString(ru.playsoftware.j2meloader.R.string.game_info_unreadable,platformName(item));
            default:return context.getString(ru.playsoftware.j2meloader.R.string.game_info_java,version,vendor,platformName(item));
        }
    }
    public static org.json.JSONObject archiveQuery(android.content.Context c, AppItem item) {
        org.json.JSONObject data = new org.json.JSONObject();
        int platform = ru.playsoftware.j2meloader.applist.LibraryQuery.platform(item);
        String title = item.getTitle();
        String vendor = "", version = "";
        if (item instanceof ExternalLibrary.Item) {
            title = ((ExternalLibrary.Item) item).archiveTitle();
            // The external slots describe the emulated phone or file format, not the publisher.
        } else {
            vendor = item.getAuthor();
            version = item.getVersion();
            if (platform == 2) {
                AdditionalGames.Engine engine = AdditionalGames.get(c);
                try {
                    if (engine != null) title = engine.readInstalled(new File(item.getPathExt())).getTitle();
                } catch (IOException ignored) { /* Older packages may have catalog metadata only. */ }
                if ("Unknown".equalsIgnoreCase(vendor)) vendor = "";
            } else if (platform == 1 || platform == EzplusPackages.SHELF || platform == JskyPackages.SHELF || platform == DojaPackages.SHELF || platform == DojaPackages.STAR_SHELF) {
                File manifest = new File(item.getPathExt(), Config.MIDLET_MANIFEST_FILE);
                try {
                    Attributes attrs = read(manifest);
                    if (attrs.getValue("MIDlet-Name") != null) title = attrs.getValue("MIDlet-Name");
                    vendor = attrs.getValue("MIDlet-Vendor");
                    version = attrs.getValue("MIDlet-Version");
                    if (platform == DojaPackages.SHELF || platform == DojaPackages.STAR_SHELF) {
                        String prefix = platform == DojaPackages.STAR_SHELF ? "Star-" : "DoJa-";
                        vendor = attrs.getValue(prefix + "Author");
                        version = attrs.getValue(prefix + "AppVer");
                    }
                } catch (IOException | RuntimeException ignored) { /* Use catalog metadata. */ }
            }
        }
        java.util.Locale locale = c.getResources().getConfiguration().getLocales().get(0);
        String language = locale.getLanguage();
        if ("pt".equals(language)) language = "pt-BR";
        if ("zh".equals(language)) language = "zh-CN";
        if (!ru.playsoftware.j2meloader.util.AppLanguage.supported(language) || language.isEmpty()) language = "en";
        try {
            data.put("title", title == null ? "" : title.trim());
            data.put("platform", ru.playsoftware.j2meloader.applist.LibraryQuery.PLATFORMS[platform]);
            data.put("vendor", vendor == null ? "" : vendor.trim());
            data.put("version", version == null ? "" : version.trim());
            data.put("language", language);
        } catch (org.json.JSONException impossible) { throw new AssertionError(impossible); }
        return data;
    }

    private static Details inspect(AppItem item) {
        if (item instanceof ExternalLibrary.Item)
            return new Details(Kind.EXTERNAL,item.getVersion(),item.getAuthor());
        if (AdditionalGames.isManaged(new File(item.getPathExt())))
            return new Details(Kind.MOPHUN,item.getVersion(),item.getAuthor());
        String version = item.getVersion(), vendor = item.getAuthor();
        File descriptor = new File(item.getPathExt(), Config.MIDLET_MANIFEST_FILE);
        if (descriptor.isFile()) {
            try {
                Attributes fields = read(descriptor);
                version = fields.getValue("MIDlet-Version");
                vendor = fields.getValue("MIDlet-Vendor");
                if (fields.getValue("DoJa-AppClass") != null || fields.getValue("Star-AppClass") != null) {
                    String prefix = fields.getValue("Star-AppClass") != null ? "Star-" : "DoJa-";
                    vendor = fields.getValue(prefix + "Author");
                    version = fields.getValue(prefix + "AppVer");
                }
            } catch (IOException | RuntimeException error) {
                return new Details(Kind.UNREADABLE,null,null);
            }
        }
        return new Details(Kind.JAVA,version,vendor);
    }
    static Attributes read(File file) throws IOException {
        if (file.length() > 1024 * 1024) throw new IOException("Descriptor is too large");
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            return new Manifest(input).getMainAttributes();
        }
    }
    private static String value(String value) { return value == null || value.trim().isEmpty() ? "Not provided" : value; }
    private static String value(android.content.Context context,String value) {
        return value==null||value.trim().isEmpty()?context.getString(ru.playsoftware.j2meloader.R.string.game_info_missing):value;
    }
}
