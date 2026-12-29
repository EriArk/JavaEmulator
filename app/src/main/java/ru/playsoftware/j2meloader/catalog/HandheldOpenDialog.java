/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import ru.playsoftware.j2meloader.R;
import android.app.Dialog;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.applist.LibraryQuery;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class HandheldOpenDialog extends DialogFragment {
    private Disposable work;
    static HandheldOpenDialog create(Uri uri, boolean play, boolean finish, int preferred) {
        Bundle args=new Bundle(); args.putParcelable("uri",uri); args.putInt("preferred",preferred); args.putBoolean("play",play); args.putBoolean("finish",finish);
        HandheldOpenDialog fragment=new HandheldOpenDialog();fragment.setArguments(args);return fragment;
    }
    @Override public Dialog onCreateDialog(Bundle state) { return new GameMenuDialog(requireContext(),getString(R.string.setup_open_file)); }
    @Override public void onStart() {
        super.onStart();
        GameMenuDialog dialog=(GameMenuDialog)requireDialog();
        Context context=requireContext().getApplicationContext();
        Uri uri=requireArguments().getParcelable("uri");
        dialog.page(getString(R.string.setup_read_file));
        java.util.Set<Integer> suggestions = new java.util.LinkedHashSet<>();
        work=Single.fromCallable(()->HandheldFormat.detect(context,uri,HandheldFormat.name(context,uri), suggestions))
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe(ids->{
                    int selected = requireArguments().getInt("preferred", -1);
                    if (ids.isEmpty() && !suggestions.isEmpty()) {
                        if (suggestions.contains(selected)) { open(uri, selected); return; }
                        dialog.page(getString(R.string.setup_choose_target));
                        for (int id : suggestions) dialog.action(LibraryQuery.PLATFORMS[id], 0, () -> open(uri, id));
                        dialog.setBackAction(this::dismiss);
                        return;
                    }
                    if (((selected == 45 && ru.playsoftware.j2meloader.BuildConfig.PEWPEW_PROBE)
                            || (selected == 46 && ru.playsoftware.j2meloader.BuildConfig.PICOPAD_PROBE)) && (ids.isEmpty() || ids.equals(java.util.Collections.singleton(30)))) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (file.endsWith(".py") || file.endsWith(".zip")) { open(uri,selected); return; }
                    }
                    if ((selected == 56 || (selected == 58 && ru.playsoftware.j2meloader.BuildConfig.CAANOO_PROBE) || (selected == 57 && ru.playsoftware.j2meloader.BuildConfig.WIZ_PROBE)) && ru.playsoftware.j2meloader.BuildConfig.GP2X_PROBE && ids.isEmpty()) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (file.endsWith(".zip") || file.endsWith(".gpe")) { open(uri, selected); return; }
                    }
                    if ((selected == 54 || selected == 55) && ru.playsoftware.j2meloader.BuildConfig.BREW_PROBE) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (file.endsWith(".zip") || file.endsWith(".rar")) { open(uri, selected); return; }
                    }
                    if (selected == LeapsterMedia.SHELF && ru.playsoftware.j2meloader.BuildConfig.MAME_HANDHELDS_PROBE) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (LeapsterMedia.image(file) || file.endsWith(".zip")) { open(uri,selected); return; }
                    }
                    if (selected == VSmileMedia.SHELF && ru.playsoftware.j2meloader.BuildConfig.MAME_HANDHELDS_PROBE) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (VSmileMedia.image(file) || file.endsWith(".zip")) { open(uri,selected); return; }
                    }
                    if (selected == 32 && ru.playsoftware.j2meloader.BuildConfig.ESPBOY_PROBE) {
                        String file=HandheldFormat.name(context,uri).toLowerCase(java.util.Locale.ROOT);
                        if (file.endsWith(".bin") || (file.endsWith(".zip") && ids.isEmpty())) {
                            open(uri,32); return;
                        }
                    }
                    if (selected == 31 && ru.playsoftware.j2meloader.BuildConfig.THUMBY_COLOR_PROBE
                            && ids.isEmpty()) {
                        String file = HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT);
                        if (file.endsWith(".zip") || file.endsWith(".uf2")) { open(uri, 31); return; }
                    }
                    if (ids.isEmpty() && ru.playsoftware.j2meloader.BuildConfig.THUMBY_PROBE
                            && requireArguments().getInt("preferred", -1) == 30
                            && HandheldFormat.name(context, uri).toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
                        open(uri, 30);
                        return;
                    }
                    if(ids.isEmpty()){legacy(uri);return;}
                    if (ru.playsoftware.j2meloader.BuildConfig.GIZMONDO_PROBE
                            && requireArguments().getInt("preferred", -1) == 23 && ids.contains(22)
                            && HandheldFormat.name(context,uri).toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
                        open(uri, 23);
                        return;
                    }
                    if(ids.size()==1){open(uri,ids.iterator().next());return;}
                    if ((ids.contains(13) && ids.contains(84)) || (ids.contains(LinuxPhoneDeb.MAEMO) && ids.contains(LinuxPhoneDeb.HARMATTAN)) || (ids.contains(56) && (ids.contains(57) || ids.contains(58))) || (ids.contains(25) && ids.contains(26)) ||
                            (ids.contains(B2gManifest.FIREFOX) && ids.contains(B2gManifest.KAIOS))) {
                        int preferred = requireArguments().getInt("preferred", -1);
                        if (!ids.contains(preferred)) preferred = HandheldFormat.remembered(context, uri);
                        if (ids.contains(preferred)) { open(uri, preferred); return; }
                    }
                    dialog.page(getString(R.string.setup_choose_target));
                    for(int id:ids)dialog.action(id==0?getString(R.string.setup_legacy_targets):LibraryQuery.PLATFORMS[id],0,()->open(uri,id));
                }, error->legacy(uri));
    }
    private void legacy(Uri uri) {
        FragmentManager fm=getParentFragmentManager();Context c=requireContext();
        Bundle args=requireArguments();dismiss();
        AdditionalGames.installLegacy(c,fm,uri,args.getBoolean("play"),args.getBoolean("finish"));
    }
    private void open(Uri uri,int platform) {
        install(uri, platform, null, null);
    }
    private void install(Uri uri, int platform, ExternalLibrary.EntrySelection choice, String entry) {
        if(platform==0){legacy(uri);return;}
        GameMenuDialog dialog=(GameMenuDialog)requireDialog();dialog.page(getString(R.string.setup_installing));
        Context c=requireContext().getApplicationContext();
        work=Single.fromCallable(()->choice == null ? ExternalLibrary.packageProvider(platform).install(c,uri) : ExternalLibrary.packageProvider(platform).installEntry(c, uri, entry))
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(item->{
                    if (platform == 13 || platform == 84 || platform == LinuxPhoneDeb.MAEMO || platform == LinuxPhoneDeb.HARMATTAN || platform == 25 || platform == 26 || platform == B2gManifest.FIREFOX || platform == B2gManifest.KAIOS)
                        HandheldFormat.remember(c, uri, platform);
                    Bundle result=new Bundle();result.putInt("platform",item.platformId());
                    getParentFragmentManager().setFragmentResult("handheld-installed",result);
                    if(requireArguments().getBoolean("play")) item.launch(requireActivity(),false);
                    dismiss();
                },error->{
                    if (error instanceof ExternalLibrary.EntrySelection) {
                        ExternalLibrary.EntrySelection movies = (ExternalLibrary.EntrySelection)error;
                        dialog.page(movies.getMessage());
                        for (String movie : movies.entries) dialog.action(movie, 0, () -> install(uri, platform, movies, movie));
                        return;
                    }
                    dialog.page(getString(R.string.setup_install_error));
                    if (error.getMessage() != null) dialog.message(error.getMessage());
                    dialog.action(getString(R.string.system_retry), android.R.drawable.ic_popup_sync,
                            () -> install(uri, platform, choice, entry));
                    ru.playsoftware.j2meloader.applist.SetupReport.add(dialog, platform, error);
                    dialog.setBackAction(this::dismiss);
                });
    }
    @Override public void onStop(){if(work!=null)work.dispose();super.onStop();}
}
