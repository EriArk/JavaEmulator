/*
 * Copyright 2018 Nikita Shakarun
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.info;

import android.app.Dialog;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.text.HtmlCompat;
import androidx.fragment.app.DialogFragment;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.util.IOUtils;

public class LicensesDialogFragment extends DialogFragment {
	private static final String IPHONE = "licenses/iphone";

	@NonNull
	@Override
	public Dialog onCreateDialog(Bundle savedInstanceState) {
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(requireActivity());
		builder.setTitle(R.string.licenses)
				.setIcon(R.mipmap.ic_launcher)
				.setMessage(licenses(requireContext().getAssets()));
		return builder.create();
	}

	static CharSequence licenses(AssetManager assets) {
		Spanned base;
		try {
			base = HtmlCompat.fromHtml(read(assets, "licenses.html"), HtmlCompat.FROM_HTML_MODE_LEGACY);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read licenses.html", e);
		}

		return withNotices(base, assets);
	}

	static CharSequence withNotices(Spanned base, AssetManager assets) {
		// The optional player may ship either the native notices alone or the complete set.
		String[] names;
		try {
			names = assets.list(IPHONE);
		} catch (IOException e) {
			Log.w("Licenses", "Cannot list iPhone notices", e);
			return base;
		}
		if (names == null || names.length == 0) return base;
		List<String> files = Arrays.asList(names);
		SpannableStringBuilder text = new SpannableStringBuilder(base);
		append(text, assets, files, "SDL-yuv2rgb.txt", "iPhone · SDL yuv2rgb");
		append(text, assets, files, "OpenAL-Soft-BSD-3Clause.txt", "iPhone · OpenAL Soft");
		append(text, assets, files, "Khronos-GL-registry.txt", "iPhone · Khronos GL registry");
		append(text, assets, files, "gl-rs-2015.txt", "iPhone · gl-rs (2015)");
		append(text, assets, files, "gl-rs-2015-2016.txt", "iPhone · gl-rs (2015–2016)");
		return text;
	}

	private static void append(SpannableStringBuilder text, AssetManager assets, List<String> files,
			String name, String title) {
		if (!files.contains(name)) return;
		try {
			// Preserve source comments, line breaks and literal angle brackets as plain text.
			String notice = read(assets, IPHONE + "/" + name);
			text.append(title, new StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			text.append("\n\n").append(notice).append("\n");
		} catch (IOException e) {
			Log.w("Licenses", "Cannot read " + name, e);
		}
	}

	private static String read(AssetManager assets, String path) throws IOException {
		try (InputStream stream = assets.open(path)) {
			return new String(IOUtils.toByteArray(stream), StandardCharsets.UTF_8);
		}
	}
}
