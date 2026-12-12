/*
 * Copyright 2017 Nikita Shakarun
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

package ru.playsoftware.j2meloader.settings;

import android.os.Bundle;

import androidx.annotation.Nullable;

import ru.playsoftware.j2meloader.R;

public class SettingsActivity extends CompactSettingsActivity implements
        androidx.preference.PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
        search = headerButton(getString(R.string.find_setting), R.drawable.ic_library_search, () -> {
            androidx.fragment.app.Fragment f = getSupportFragmentManager().findFragmentById(R.id.settings_content);
            if (f instanceof SettingsFragment) new SettingsSearch(this, (SettingsFragment) f).show();
        });
        refreshBackdrop();
		if (savedInstanceState == null) getSupportFragmentManager().beginTransaction()
				.replace(R.id.settings_content, new SettingsFragment()).commit();
	}

    private android.widget.ImageButton search;
    void searchVisible(boolean visible) {
        search.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    void refreshBackdrop() {
		if (!"modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(this))) return;
		ru.playsoftware.j2meloader.ui.MenuBackdrop.apply((android.view.View) screenContent.getParent());
		screenContent.setBackground(null);
		screenHeader.setBackground(null);
		screenHeader.setPadding(dp(14), 0, dp(14), 0);
		screenHeader.findViewById(R.id.settings_back).setVisibility(android.view.View.GONE);
	}

	@Override public boolean onPreferenceStartScreen(androidx.preference.PreferenceFragmentCompat caller,
			androidx.preference.PreferenceScreen screen) {
        openPage(screen,null);
        return true;
    }

    void openPage(androidx.preference.PreferenceScreen screen, String target) {
        Bundle args = new Bundle();
        if (target != null) args.putString("target",target);
        args.putString(androidx.preference.PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, screen.getKey());
		SettingsFragment fragment = new SettingsFragment(); fragment.setArguments(args);
		getSupportFragmentManager().beginTransaction().setTransition(androidx.fragment.app.FragmentTransaction.TRANSIT_FRAGMENT_FADE).replace(R.id.settings_content, fragment)
				.addToBackStack(screen.getKey()).commit();
	}

}
