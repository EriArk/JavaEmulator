// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.info;

import android.content.res.AssetManager;
import android.content.res.Resources;
import android.os.Bundle;
import android.text.Spanned;
import android.util.Log;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.text.HtmlCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.preference.PreferenceManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.Immersive;
import ru.playsoftware.j2meloader.ui.InterfaceLayout;

/** Isolated test host. Open Licenses from the real About dialog by touch or controller. */
public final class NoticeProbe extends AppCompatActivity {
    private static final String TAG = "NoticeProbe";
    private static final String[] FILES = {
            "SDL-yuv2rgb.txt", "OpenAL-Soft-BSD-3Clause.txt", "Khronos-GL-registry.txt",
            "gl-rs-2015.txt", "gl-rs-2015-2016.txt"
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!"io.github.eriark.abyssme.notices.test".equals(getPackageName())) throw new AssertionError();
        boolean classic = getIntent().getBooleanExtra("classic", false);
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putString(InterfaceLayout.KEY, classic ? "classic" : "modern")
                .putString(AppPalette.PREFERENCE, classic ? "classic" : "amoled").apply();
        AppPalette.apply(this);
        Immersive.install(getWindow());
        FragmentManager manager = getSupportFragmentManager();
        manager.registerFragmentLifecycleCallbacks(new FragmentManager.FragmentLifecycleCallbacks() {
            @Override public void onFragmentResumed(FragmentManager fm, Fragment fragment) {
                if (fragment instanceof LicensesDialogFragment) {
                    TextView message = ((LicensesDialogFragment) fragment).requireDialog()
                            .findViewById(android.R.id.message);
                    message.post(() -> check(message));
                }
            }
        }, false);
        if (state == null) new AboutDialogFragment().show(manager, "about");
    }

    private static String read(AssetManager assets, String file) throws IOException {
        try (InputStream stream = assets.open(file)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int n;
            while ((n = stream.read(buffer)) >= 0) bytes.write(buffer, 0, n);
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void check(TextView message) {
        try {
            Spanned base = HtmlCompat.fromHtml(read(getAssets(), "licenses.html"), HtmlCompat.FROM_HTML_MODE_LEGACY);
            if (LicensesDialogFragment.withNotices(base, Resources.getSystem().getAssets()) != base)
                throw new AssertionError("Changed ordinary credits");
            String actual = message.getText().toString();
            if (!message.isShown() || !actual.startsWith(base.toString())) throw new AssertionError("Missing base");
            int end = base.length();
            for (String file : FILES) {
                String expected = read(getAssets(), "licenses/iphone/" + file);
                int position = actual.indexOf(expected);
                if (position < end || position != actual.lastIndexOf(expected)) throw new AssertionError(file);
                Log.i(TAG, file + " line " + message.getLayout().getLineForOffset(position));
                end = position + expected.length();
            }
            Log.i(TAG, "PASS " + InterfaceLayout.selected(this) + " unchanged base and five literal texts, "
                    + message.getLineCount() + " lines");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
