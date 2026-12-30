package ru.playsoftware.j2meloader.mophun;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.fragment.app.DialogFragment;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.config.Config;

public final class MophunEngine implements AdditionalGames.Engine {
    @Override public boolean accepts(Context context, Uri uri) {
        return MophunStore.name(context, uri).toLowerCase(Locale.ROOT).endsWith(".mpn");
    }
    @Override public DialogFragment installer(Uri uri, boolean autoStart, boolean finishHost) {
        return MophunInstallerDialog.create(uri, autoStart, finishHost);
    }
    @Override public AppItem readInstalled(File directory) throws IOException { return MophunStore.read(directory); }
    @WorkerThread
    @Override public AppItem installFolderGame(Context context, Uri source, String name,
                                               @Nullable String archiveEntry) throws Exception {
        if (archiveEntry == null && (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".mpn")))
            throw new AdditionalGames.FolderReviewException("Select a Mophun game");
        return MophunStore.installFolderGame(context, new File(Config.getEmulatorDir()), source, name, archiveEntry);
    }
    @Override public AppItem installArchiveGame(Context context, File root, File game, String name,
                                               Uri archive, String entry, boolean single) throws Exception {
        return MophunStore.install(context, root, Uri.fromFile(game), name, archive, entry, single);
    }
    @Override public void launch(Context context, String title, File directory, boolean controls) {
        launch(context, title, directory, controls, false);
    }
    void launch(Context context, String title, File directory, boolean controls, boolean external) {
        if (controls) {
            context.startActivity(new Intent(context, ru.playsoftware.j2meloader.config.GameSettingsActivity.class)
                    .setData(Uri.parse(directory.getPath())).putExtra("native_settings", true)
                    .putExtra(ru.playsoftware.j2meloader.util.Constants.KEY_MIDLET_NAME, title));
            return;
        }
        context.startActivity(new Intent(context, MophunGameActivity.class)
                .putExtra("id", directory.getName()).putExtra("title", title).putExtra("controls", controls)
                .putExtra("externalLaunch", external));
    }
}
