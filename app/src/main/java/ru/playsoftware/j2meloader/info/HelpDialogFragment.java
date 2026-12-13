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
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public class HelpDialogFragment extends DialogFragment {
    /** The library can provide shelf-specific actions without replacing the current dialog. */
    public static void topics(GameMenuDialog menu, java.util.function.Consumer<String> libraryActions, Runnable back) {
        menu.page(menu.text(R.string.help));
        menu.setBackAction(back);
        for (int key : InfoContent.topics()) {
            String[] topic = menu.text(key).split("\n", 2);
            menu.action(topic[0], android.R.drawable.ic_menu_info_details, () -> {
                menu.page(topic[0]);
                Runnable up = () -> topics(menu, libraryActions, back);
                menu.setBackAction(up);
                String body = topic.length == 2 ? topic[1] : topic[0];
                if (key == R.string.product_help_library) libraryActions.accept(body);
                else menu.message(body);
                menu.action(menu.text(R.string.menu_back), android.R.drawable.ic_menu_revert, up);
            });
        }
        menu.action(menu.text(R.string.product_website), android.R.drawable.ic_menu_view,
                () -> ProductLinks.open(menu.getContext(), ProductLinks.WEBSITE));
        menu.action(menu.text(R.string.product_discord), android.R.drawable.ic_dialog_email,
                () -> ProductLinks.open(menu.getContext(), ProductLinks.DISCORD));
    }

	@NonNull
	@Override
	public Dialog onCreateDialog(Bundle savedInstanceState) {
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(requireActivity());
		builder.setTitle(R.string.help)
				.setIcon(R.mipmap.ic_launcher)
				.setView(InfoContent.supportView(requireContext(),InfoContent.help(requireContext())))
				.setPositiveButton(R.string.helper_close,null);
		return builder.create();
	}
}
