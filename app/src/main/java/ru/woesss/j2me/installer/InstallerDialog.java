/*
 *  Copyright 2020-2022 Yury Kharchenko
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package ru.woesss.j2me.installer;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.view.LayoutInflater;
import android.view.View;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.applist.IconArtUtils;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.databinding.DialogInstallerBinding;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.jar.Descriptor;

public class InstallerDialog extends DialogFragment {
	private static final String ARG_URI = "InstallerDialog.uri";
	private static final String ARG_ID = "InstallerDialog.id";
	private static final String ARG_AUTO_START = "InstallerDialog.autoStart";
	private static final String ARG_FINISH_HOST = "InstallerDialog.finishHost";
	private final CompositeDisposable compositeDisposable = new CompositeDisposable();

	private AppRepository appRepository;
	private Button btnOk;
	private ImageButton btnClose;
	private Button btnRun;
	private AppInstaller installer;
	private AlertDialog mDialog;

	private DialogInstallerBinding binding;

	private final ActivityResultLauncher<String> openFileLauncher = registerForActivityResult(
			FileUtils.getFilePicker(),
			this::onPickFileResult);

	/**
	 * @param uri original uri from intent.
	 * @return A new instance of fragment InstallerDialog.
	 */
	public static InstallerDialog newInstance(Uri uri) {
		return newInstance(uri, false);
	}

	public static InstallerDialog newInstance(Uri uri, boolean autoStart) {
		return newInstance(uri, autoStart, autoStart);
	}

	public static InstallerDialog newInstance(Uri uri, boolean autoStart, boolean finishHost) {
		InstallerDialog fragment = new InstallerDialog();
		Bundle args = new Bundle();
		args.putParcelable(ARG_URI, uri);
		args.putBoolean(ARG_AUTO_START, autoStart);
		args.putBoolean(ARG_FINISH_HOST, finishHost);
		fragment.setArguments(args);
		fragment.setCancelable(false);
		return fragment;
	}

	public static InstallerDialog newInstance(int id) {
		InstallerDialog fragment = new InstallerDialog();
		Bundle args = new Bundle();
		args.putInt(ARG_ID, id);
		fragment.setArguments(args);
		fragment.setCancelable(false);
		return fragment;
	}

	@Override
	public void onAttach(@NonNull Context context) {
		super.onAttach(context);
		AppListModel appListModel = new ViewModelProvider(requireActivity()).get(AppListModel.class);
		appRepository = appListModel.getAppRepository();
	}

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (savedInstanceState != null) {
			dismissAllowingStateLoss();
		}
	}

	@NonNull
	@Override
	public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
		binding = DialogInstallerBinding.inflate(LayoutInflater.from(getContext()));
		mDialog = new ru.playsoftware.j2meloader.ui.Immersive.AlertBuilder(requireActivity(), getTheme())
				.setView(binding.getRoot())
				.setCancelable(false)
				.create();
		return mDialog;
	}

	@Override
	public void onDestroyView() {
		super.onDestroyView();
		binding = null;
	}

	@Override
	public void onDestroy() {
		compositeDisposable.dispose();
		super.onDestroy();
	}

	@Override
	public void onStart() {
		super.onStart();
		updateWindow();
		if (installer != null) {
			return;
		}
		if (mDialog.getWindow() != null) {
			mDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
		}
		btnOk = binding.buttonInstall;
		btnClose = binding.buttonClose;
		btnClose.setOnClickListener(v -> closeInstaller());
		btnRun = binding.buttonStart;
		mDialog.setOnKeyListener((dialog, key, event) -> {
			if (key == KeyEvent.KEYCODE_BUTTON_B || key == KeyEvent.KEYCODE_BACK) {
				if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled() && btnClose.isShown()) btnClose.performClick();
				return true;
			}
			if (key == KeyEvent.KEYCODE_BUTTON_A) {
				View focus = mDialog.getCurrentFocus();
				if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled() && focus != null && focus.isShown()
						&& focus.isEnabled() && focus.isClickable()) focus.performClick();
				return true;
			}
			return false;
		});
		binding.installerTitle.setText(getString(R.string.installer_midlet));
		binding.installerMessage.setText("");
		binding.installerIcon.setImageResource(R.mipmap.ic_launcher);
		hideButtons();
		Bundle args = requireArguments();
		Uri uri = args.getParcelable(ARG_URI);
		if (uri != null) {
			installApp(uri);
			return;
		}
		int id = args.getInt(ARG_ID);
		reinstallApp(id);
	}

	@Override public void onConfigurationChanged(@NonNull android.content.res.Configuration config) {
		super.onConfigurationChanged(config);
		updateWindow();
	}

	private void updateWindow() {
		if (mDialog == null || mDialog.getWindow() == null) return;
		android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
		mDialog.getWindow().setLayout(Math.min(dp(480), metrics.widthPixels - dp(24)),
				Math.min(dp(binding != null && binding.installerArchiveChoices.isShown()
						&& binding.installerArchiveChoices.getChildCount() >= 4 ? 560 : 360), metrics.heightPixels - dp(48)));
		if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) {
			androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat
					.getInsetsController(mDialog.getWindow(), mDialog.getWindow().getDecorView());
			bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
			bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
		}
	}

	private void installApp(Uri uri) {
		installer = new AppInstaller(uri, requireActivity().getApplication(), appRepository);
		Disposable disposable = Single.create(installer::loadInfo)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void reinstallApp(int id) {
		installer = new AppInstaller(id, requireActivity().getApplication(), appRepository);
		Disposable disposable = Single.create(installer::loadInfo)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	@SuppressLint("CheckResult")
	private void onPickFileResult(Uri uri) {
		if (uri == null) {
			return;
		}
		hideButtons();
		showProgress();
		Disposable disposable = installer.updateInfo(uri)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void hideProgress() {
		binding.installationProgress.setVisibility(View.GONE);
		binding.installationStatus.setVisibility(View.GONE);
	}

	private void showProgress() {
		binding.installationProgress.setVisibility(View.VISIBLE);
		binding.installationStatus.setVisibility(View.VISIBLE);
	}

	private void hideButtons() {
		btnOk.setVisibility(View.GONE);
		btnClose.setVisibility(View.INVISIBLE);
		btnRun.setVisibility(View.GONE);
		binding.installerActions.setVisibility(View.GONE);
	}

	private void showButtons() {
		btnOk.setVisibility(View.VISIBLE);
		btnClose.setVisibility(View.VISIBLE);
		binding.installerActions.setVisibility(View.VISIBLE);
		focusClose();
	}

	private void focusClose() {
		btnClose.post(() -> { if (binding != null && btnClose.isShown()) btnClose.requestFocusFromTouch(); });
	}

	private void convert() {
		Descriptor nd = installer.getNewDescriptor();
		SpannableStringBuilder info = nd.getInfo(requireActivity());
		binding.installerMessage.setText(info);
		binding.installationStatus.setText(R.string.converting_wait);
		showProgress();
		hideButtons();
		Disposable disposable = Single.create(installer::install)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void alertConfirm(SpannableStringBuilder message,
							  View.OnClickListener positive) {
		hideProgress();
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		binding.installerMessage.setText(message);
		btnOk.setOnClickListener(positive);
		showButtons();
	}

	private void alertSelectJar(View.OnClickListener positive) {
		hideProgress();
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		binding.installerMessage.setText(getString(R.string.install_jar_needed));
		btnOk.setText(getString(R.string.installer_choose_jar));
		btnOk.setOnClickListener(positive);
		showButtons();
	}

	private void onProgress(@NonNull Integer status) {
		if (!isAdded() || binding == null) {
			return;
		}
		if (status != AppInstaller.STATUS_ARCHIVE_CHOICE && status != AppInstaller.STATUS_EXISTING_CHOICES) {
			binding.installerArchiveChoices.setVisibility(View.GONE);
		}
		btnRun.setVisibility(View.GONE);
		btnOk.setText(R.string.install);
		binding.installerScroll.scrollTo(0, 0);
		if (status == AppInstaller.STATUS_SUCCESS || status == AppInstaller.STATUS_REUSED) {
			binding.installationProgress.setVisibility(View.GONE);
			binding.installationStatus.setVisibility(View.VISIBLE);
			binding.installationStatus.setText(status == AppInstaller.STATUS_REUSED ? getString(R.string.installer_using_existing) : getString(R.string.install_done));
			if(status == AppInstaller.STATUS_REUSED) binding.installerMessage.setText(getString(R.string.installer_existing_unchanged));
			AppItem app = installer.getExistsApp();
			setInstallerIcon(app.getImagePathExt());
			binding.installerTitle.setText(app.getTitle());
			if (isAutoStart()) {
				launchAndDismiss(app);
				return;
			}
			btnOk.setText(R.string.START_CMD);
			btnOk.setOnClickListener(v -> launchAndDismiss(app));
			showButtons();
			return;
		}
		Descriptor nd = installer.getNewDescriptor();
		SpannableStringBuilder message;
		switch (status) {
			case AppInstaller.STATUS_ADDITIONAL_GAME:
				binding.installerTitle.setText(getString(R.string.installer_mophun));
				binding.installerMessage.setText(installer.getSourceName());
				if (isAutoStart()) installAdditional();
				else alertConfirm(new SpannableStringBuilder(installer.getSourceName()), v -> installAdditional());
				return;
			case AppInstaller.STATUS_NEW:
				if (installer.getJar() != null) {
					convert();
					return;
				}
				message = nd.getInfo(requireActivity());
				break;
			case AppInstaller.STATUS_OLDEST:
				btnOk.setText(getString(R.string.installer_reinstall));
				if (isAutoStart()) {
					convert();
					return;
				}
				message = new SpannableStringBuilder(getString(
						R.string.reinstall_older,
						nd.getVersion(),
						installer.getCurrentVersion()));
				break;
			case AppInstaller.STATUS_EQUAL:
				btnOk.setText(getString(R.string.installer_reinstall));
				if (isAutoStart()) {
					launchAndDismiss(installer.getExistsApp());
					return;
				}
				message = new SpannableStringBuilder(getString(R.string.reinstall));
				AppItem app = installer.getExistsApp();
				btnRun.setVisibility(View.VISIBLE);
				btnRun.setOnClickListener(v -> {
					installer.clearCache();
					installer.deleteTemp();
					launchAndDismiss(app);
				});
				break;
			case AppInstaller.STATUS_NEWEST:
				btnOk.setText(getString(R.string.installer_update));
				if (isAutoStart()) {
					convert();
					return;
				}
				message = new SpannableStringBuilder(getString(
						R.string.reinstall_newest,
						nd.getVersion(),
						installer.getCurrentVersion()));
				break;
			case AppInstaller.STATUS_UNMATCHED:
				SpannableStringBuilder info = installer.getManifest().getInfo(requireActivity());
				info.append(getString(R.string.install_jar_non_matched_jad));
				alertConfirm(info, v -> {
					hideButtons();
					showProgress();
					Disposable disposable = installer.useJarManifest()
							.subscribeOn(Schedulers.computation())
							.observeOn(AndroidSchedulers.mainThread())
							.subscribe(this::onProgress, this::onError);
					compositeDisposable.add(disposable);
				});
				return;
			case AppInstaller.STATUS_NEED_JAD:
				alertSelectJar(v -> openFileLauncher.launch(null));
				return;
			case AppInstaller.STATUS_ARCHIVE_CHOICE:
				showArchiveChoices();
				return;
			case AppInstaller.STATUS_EXISTING_CHOICES:
				showExistingChoices();
				return;
			default:
				throw new IllegalStateException("Unexpected value: " + status);
		}
		if (installer.getJar() == null) {
			message.append('\n').append(getString(R.string.warn_install_from_net));
		}
		setInstallerIcon(installer.getIconPath());
		binding.installerTitle.setText(nd.getName());
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		binding.installerMessage.setText(message);
		btnOk.setOnClickListener(v -> convert());
		hideProgress();
		showButtons();
	}

	private void installAdditional() {
		binding.installationStatus.setText(getString(R.string.installer_preparing));
		showProgress();
		hideButtons();
		compositeDisposable.add(installer.installAdditional().subscribeOn(Schedulers.io())
				.observeOn(AndroidSchedulers.mainThread()).subscribe(this::onProgress, this::onError));
	}

	private Button choiceButton() {
		Button button = new Button(requireContext());
		button.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(requireContext(), R.color.text_primary));
		button.setTextSize(15);
		button.setAllCaps(false);
		if ("modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(requireContext()))) {
			ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(button, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.ROW);
		} else {
			button.setBackgroundResource(R.drawable.bg_quick_setting_button);
			button.setBackgroundTintList(null);
		}
		button.setMinHeight(dp(48));
		button.setMinimumHeight(dp(48));
		button.setPadding(dp(12), dp(8), dp(12), dp(8));
		button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
		LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
		params.bottomMargin = dp(6);
		button.setLayoutParams(params);
		return button;
	}

	private void showArchiveChoices() {
		binding.installerTitle.setText(getString(R.string.installer_choose_game));
		hideProgress();
		hideButtons();
		btnClose.setVisibility(View.VISIBLE);
		focusClose();
		binding.installerMessage.setText(R.string.archive_choose_game);
		LinearLayout choices = binding.installerArchiveChoices;
		choices.removeAllViews();
		choices.setVisibility(View.VISIBLE);
		for (String entry : installer.getArchiveEntries()) {
			Button button = choiceButton();
			int slash = Math.max(entry.lastIndexOf('/'), entry.lastIndexOf('\\'));
			String name = entry.substring(slash + 1);
			android.text.SpannableStringBuilder label = new android.text.SpannableStringBuilder(name);
			label.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
					0, name.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			if (slash >= 0) {
				label.append('\n').append(entry, 0, slash + 1);
				label.setSpan(new android.text.style.RelativeSizeSpan(0.85f),
						name.length() + 1, label.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			}
			button.setText(label);
			button.setContentDescription(entry);
			button.setOnClickListener(v -> {
				choices.setVisibility(View.GONE);
				updateWindow();
				hideButtons();
				showProgress();
				Disposable disposable = installer.selectArchiveEntry(entry)
						.subscribeOn(Schedulers.computation())
						.observeOn(AndroidSchedulers.mainThread())
						.subscribe(this::onProgress, this::onError);
				compositeDisposable.add(disposable);
			});
			choices.addView(button);
		}
		updateWindow();
	}

	private void showExistingChoices() {
		hideProgress(); hideButtons();
		binding.installerTitle.setText(getString(R.string.installer_already_present));
		binding.installerMessage.setText(getString(R.string.installer_duplicate_help));
		LinearLayout choices=binding.installerArchiveChoices;
		choices.removeAllViews(); choices.setVisibility(View.VISIBLE);
		for(AppItem app:installer.getExistingChoices()) {
			Button button = choiceButton();
			button.setText(getString(R.string.installer_use_copy, app.getTitle(), app.getVersion(), app.getPath()));
			choices.addView(button);
			button.setOnClickListener(v -> resolveExisting(installer.useExisting(app.getId())));
		}
		updateWindow();
		btnOk.setText(getString(R.string.installer_separate));
		btnOk.setOnClickListener(v -> resolveExisting(installer.installSeparately()));
		showButtons();
	}

	private void resolveExisting(Single<Integer> result) {
		binding.installerArchiveChoices.setVisibility(View.GONE);
		updateWindow();
		hideButtons(); showProgress();
		compositeDisposable.add(result.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread()).subscribe(this::onProgress,this::onError));
	}

	private boolean isAutoStart() {
		return requireArguments().getBoolean(ARG_AUTO_START, false);
	}

	private void launchAndDismiss(AppItem app) {
		if (app == null || !isAdded()) {
			return;
		}
		Config.startApp(requireActivity(), app.getTitle(), app.getPathExt(), false);
		dismissAndFinishHost();
	}

	private void closeInstaller() {
		if (installer != null) {
			installer.deleteTemp();
			installer.clearCache();
		}
		dismissAndFinishHost();
	}

	private void dismissAndFinishHost() {
		dismissAllowingStateLoss();
		if (requireArguments().getBoolean(ARG_FINISH_HOST, false)) {
			requireActivity().finish();
		}
	}

	private void setInstallerIcon(String path) {
		Bitmap icon = IconArtUtils.loadLargeIcon(path, dp(56));
		if (icon != null) {
			binding.installerIcon.setImageBitmap(icon);
			return;
		}
		Drawable drawable = Drawable.createFromPath(path);
		if (drawable != null) {
			binding.installerIcon.setImageDrawable(drawable);
		}
	}

	private int dp(int value) {
		return Math.round(value * getResources().getDisplayMetrics().density);
	}

	private void onError(Throwable e) {
		e.printStackTrace();
		installer.clearCache();
		installer.deleteTemp();
		if (!isAdded() || binding == null) return;
		hideProgress();
		hideButtons();
		binding.installerArchiveChoices.setVisibility(View.GONE);
		binding.installerTitle.setText(getString(R.string.installer_failed));
		String message = e.getMessage();
		binding.installerMessage.setText(message == null || message.trim().isEmpty()
				? getString(R.string.error) : message);
		binding.installerScroll.scrollTo(0, 0);
		btnClose.setVisibility(View.VISIBLE);
		focusClose();
	}
}
