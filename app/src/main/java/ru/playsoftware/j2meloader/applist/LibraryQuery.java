package ru.playsoftware.j2meloader.applist;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.HandheldFormat;

/** Shared collection rules. Platform inspection runs on the adapter's filter worker. */
public final class LibraryQuery {
    public static final String[] PLATFORMS = {"All platforms", "Java ME", "Mophun", "Symbian", "N-Gage", "WIPI / SKVM", "Dingoo A320", "Gemei A330", "Aquaplus P/ECE", "GamePark GP32", "Watara Supervision", "Mega Duck", "Cybiko", "Flash Lite", "Gamate", "GameKing", "Palm OS", "MediaTek MRE", "Palm webOS", "Firefox OS", "KaiOS", "Atari Portfolio", "Pocket PC", "Gizmondo", "iPhone OS", "Arduboy / FX", "Gamebuino Classic", "Pokitto", "Hartung Game Master", "Epoch Game Pocket Computer", "Thumby", "Thumby Color", "ESPboy", "J-SKY", "DoJa / i-mode", "Tizen Mobile", "MakeCode Arcade", "Microvision", "Brick Game", "Tamagotchi", "Game & Watch", "Tiger LCD", "Tiger R-Zone", "Tiger Game.com", "Playdate", "PewPew / Lite", "PicoPad / picogame", "Psion", "Apple Newton", "Tapwave Zodiac", "Star i-appli", "KDDI EZplus", "V.Smile Pocket", "Leapster", "Qualcomm BREW", "Zeebo", "GP2X", "GP2X Wiz", "Caanoo", "GVM / GNEX", "BlackBerry OS", "Siemens / BenQ-Siemens", "Nokia Communicator", "Maemo 5", "MeeGo Harmattan", "Sailfish OS", "Windows Phone 7", "Samsung bada", "Danger Hiptop / Sidekick", "Pimoroni PicoSystem", "SnowFish / STEP", "Mythroad / Sky-Mobi MRP", "Coolbar / CBE", "In-Fusio ExEn", "Letcool / SPMP8000", "LavaX", "BBK A-Series", "Wenquxing NC1020", "Sharp Zaurus", "LeapFrog Didj", "Leapster Explorer", "BlackBerry 10", "Gamebuino META", "Tiny Arcade", "Adobe Flash", "Casio fx-9860G", "Casio Prizm / fx-CG", "Motorola MotoEZX", "Motorola MotoMAGX", "TI-Nspire", "Microsoft Zune HD"};
    private LibraryQuery() { }
    public static int platform(AppItem item) {
        if (item instanceof ExternalLibrary.Item) {
            return ((ExternalLibrary.Item) item).platformId();
        }
        int indexed=HandheldFormat.indexedPlatform(item.getPath());
        if(indexed!=0)return indexed;
        File dir = new File(item.getPathExt());
        if (ru.playsoftware.j2meloader.BuildConfig.EZPLUS_PROBE && ru.playsoftware.j2meloader.catalog.EzplusPackages.installed(dir, item))
            return ru.playsoftware.j2meloader.catalog.EzplusPackages.SHELF;
        if (ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE && new java.io.File(dir, ".star").isFile())
            return ru.playsoftware.j2meloader.catalog.DojaPackages.STAR_SHELF;
        if (ru.playsoftware.j2meloader.catalog.DojaPackages.installed(dir)) return ru.playsoftware.j2meloader.catalog.DojaPackages.SHELF;
        if (ru.playsoftware.j2meloader.catalog.JskyPackages.installed(dir)) return ru.playsoftware.j2meloader.catalog.JskyPackages.SHELF;
        return AdditionalGames.isManaged(dir) ? 2 : 1;
    }

    // A folder scan can outlive its engine. Keep the stored rows for builds that support them.
    static List<AppItem> availableDatabaseItems(List<AppItem> items) {
        List<AppItem> visible = new ArrayList<>(items.size());
        for (AppItem item : items) {
            if ("indexed".equals(item.getPreparationState())) {
                int shelf = HandheldFormat.indexedPlatform(item.getPath());
                if (shelf != 0 && !LibraryNavigation.available(shelf)) continue;
            }
            visible.add(item);
        }
        return visible;
    }

    static boolean countsAsGame(int platform, AppItem item) {
        if (!(item instanceof ExternalLibrary.Item)) return true;
        String format = item.getVersion();
        // GameKing and Epoch firmware cards include playable built-in games.
        switch (platform) {
            case 8: return !"PFI".equals(format);
            case 9: return !"bin".equals(format);
            case 53:
            case 52:
            case 14: return !"BIOS".equals(format);
            case 16: return !"ROM".equals(format) && !"NAND".equals(format) && !"Database".equals(format);
            case 28: return !"System BIOS".equals(format);
            default: return true;
        }
    }

    static int gameCount(List<AppItem> items) {
        int count = 0;
        for (AppItem item : items) {
            if (!(item instanceof ExternalLibrary.Item) || countsAsGame(((ExternalLibrary.Item) item).platformId(), item)) count++;
        }
        return count;
    }

    public static List<AppItem> select(List<AppItem> items, int category, int platform, String query) {
        return select(items, category, platform, 0, query);
    }
    public static int generation(AppItem item) {
        if (platform(item) != 4) return 0;
        return item.getAuthor().contains("2.0") ? 2 : 1;
    }
    public static boolean hasBothNgageGenerations(List<AppItem> items) {
        boolean classic = false, modern = false;
        for (AppItem item : items) {
            int generation = generation(item);
            classic |= generation == 1;
            modern |= generation == 2;
        }
        return classic && modern;
    }
    public static List<AppItem> select(List<AppItem> items, int category, int platform, int generation, String query) {
        return select(items, category, platform, generation, query, null, java.util.Collections.emptySet());
    }
    static List<AppItem> select(List<AppItem> items, int category, int platform, int generation, String query,
                                GameGenres genres, java.util.Set<String> selected) {
        String genreQuery = genres == null ? "" : GameGenres.fold(query);
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<AppItem> result = new ArrayList<>();
        for (AppItem item : items) {
            if (category == AppsListAdapter.CATEGORY_RECENT && item.getLastPlayedAt() <= 0) continue;
            if (category == AppsListAdapter.CATEGORY_FAVORITES && !item.isFavorite()) continue;
            if (platform != 0 && platform(item) != platform) continue;
            if (platform == 4 && generation != 0 && generation(item) != generation) continue;
            String title = item.getTitle() == null ? "" : item.getTitle();
            String author = item.getAuthor() == null ? "" : item.getAuthor();
            java.util.Set<String> tags = genres == null || (selected.isEmpty() && needle.isEmpty())
                    ? java.util.Collections.emptySet() : genres.tags(item);
            if (genres != null && !genres.matches(tags, selected)) continue;
            if (!needle.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(needle)
                    && !author.toLowerCase(Locale.ROOT).contains(needle)
                    && (genres == null || !genres.search(tags, genreQuery))) continue;
            result.add(item);
        }
        if (category == AppsListAdapter.CATEGORY_RECENT)
            result.sort(Comparator.comparingLong(AppItem::getLastPlayedAt).reversed()
                    .thenComparing(AppItem::getPath));
        return result;
    }
    public static AppItem lastPlayed(List<AppItem> items) {
        AppItem latest = null;
        for (AppItem item : items) if (item.getLastPlayedAt() > 0
                && (latest == null || item.getLastPlayedAt() > latest.getLastPlayedAt())) latest = item;
        return latest;
    }
}
