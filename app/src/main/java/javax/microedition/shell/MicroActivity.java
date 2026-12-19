/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2018 Nikita Shakarun
 * Copyright 2019-2022 Yury Kharchenko
 * Copyright 2022-2024 Arman Jussupgaliyev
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

package javax.microedition.shell;

import javax.microedition.lcdui.overlay.FpsCounter;
import static ru.playsoftware.j2meloader.util.Constants.*;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView.AdapterContextMenuInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.AppCompatCheckBox;
import androidx.preference.PreferenceManager;

import org.acra.ACRA;
import org.acra.ErrorReporter;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Objects;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.KeyboardViewport;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.ViewHandler;
import javax.microedition.lcdui.event.SimpleEvent;
import javax.microedition.lcdui.keyboard.KeyMapper;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.location.LocationProviderImpl;
import javax.microedition.util.ContextHolder;

import io.reactivex.SingleObserver;
import io.reactivex.disposables.Disposable;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.config.GameSettingsPages;
import ru.playsoftware.j2meloader.input.MapperDialog;
import ru.playsoftware.j2meloader.input.SettingsPreviewBar;
import ru.playsoftware.j2meloader.databinding.ActivityMicroBinding;
import ru.playsoftware.j2meloader.diagnostics.LaunchDiagnostics;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.ControllerZones;
import ru.playsoftware.j2meloader.input.ControllerMapperView;
import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.LogUtils;
import ru.playsoftware.j2meloader.util.Screenshots;

public class MicroActivity extends AppCompatActivity {
    private FpsCounter fpsHud;
	private static final int ORIENTATION_DEFAULT = 0;
	private static final int ORIENTATION_AUTO = 1;
	private static final int ORIENTATION_PORTRAIT = 2;
	private static final int ORIENTATION_LANDSCAPE = 3;
	private static final int QUICK_MAP_HOLD_MS = 350;
	private static final int QUICK_SETTINGS_HIDE_MS = 5000;

	private Displayable current;
	private boolean visible;
	private boolean screenshotPending;
	private boolean restarting;
	private boolean actionBarEnabled;
	private MicroLoader microLoader;
	private String appName;
	private InputMethodManager inputMethodManager;
	private int menuKey;
	private String appPath;
    private final ru.playsoftware.j2meloader.util.RecentSession recentSession = new ru.playsoftware.j2meloader.util.RecentSession();
	private ControllerMapperView controllerMapper;
	private ru.playsoftware.j2meloader.input.GameMenuDialog gameMenu;
	private MapperDialog settingsMapper;
	private SettingsPreviewBar settingsPreview;
	private ru.playsoftware.j2meloader.input.GameChrome gameChrome;
	private ru.playsoftware.j2meloader.input.FastForwardControl fastForward;
	private final HashSet<Integer> overlayHeldKeys = new HashSet<>();
	private ru.playsoftware.j2meloader.input.DeviceControls devices;
	private final ControllerInput controllerInput = new ControllerInput(KeyMapper::getInputMapping,
			new ControllerInput.Sink() {
				public void press(int key) { if (current instanceof Canvas) ((Canvas) current).postKeyPressed(key); }
				public void release(int key) { if (current instanceof Canvas) ((Canvas) current).postKeyReleased(key); }
				public void repeat(int key) { if (current instanceof Canvas) ((Canvas) current).postKeyRepeated(key); }
			});
	private void releaseControllerState() {
		if (fastForward != null) fastForward.cancel();
		cancelQuickMapTrigger();
		controllerInput.clear();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
	}
	private volatile boolean nokiaKeypadCommandHidden;
	private KeyboardViewport keyboardViewport;

	public KeyboardViewport getKeyboardViewport() { return keyboardViewport; }

	public void hideNokiaKeypadCommand(boolean hidden) {
		nokiaKeypadCommandHidden = hidden;
	}

	private boolean nokiaBack() {
		return BuildConfig.ASHA_PROBE && "OnekeyBack".equals(System.getProperty("com.nokia.keyboard.type"))
				&& current != null && current.fireBackCommand();
	}

	private void updateControllerMode() {
		if (microLoader == null) return;
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.setControlsEnabled(ru.playsoftware.j2meloader.input.DeviceControls.showTouch(
				microLoader.getTouchSettings(), devices != null && devices.connected()));
	}
	private void controllerDisconnected() {
		if (networkClient == null) MidletThread.pauseApp();
		if (visible && !isFinishing()) openOptionsMenu();
	}
	private boolean selectQuickMapTracking;
	private boolean selectQuickMapOpened;
	private final Handler quickSettingsHandler = new Handler(Looper.getMainLooper());
	private final Runnable hideQuickSettingsRunnable = new Runnable() {
		@Override
		public void run() {
			hideQuickSettingsOverlay();
		}
	};
	private final Runnable openQuickMapRunnable = new Runnable() {
		@Override
		public void run() {
			selectQuickMapOpened = true;
			showQuickMapOverlay();
		}
	};

	public ActivityMicroBinding binding;

	@Override
	public void onCreate(Bundle savedInstanceState) {
		lockNightMode();
		super.onCreate(savedInstanceState);
        if (ru.playsoftware.j2meloader.storage.StorageActivity.guard(this)) return;
		ru.playsoftware.j2meloader.ui.AppPalette.apply(this);
		ContextHolder.setCurrentActivity(this);

		binding = ActivityMicroBinding.inflate(getLayoutInflater());
		setContentView(ru.playsoftware.j2meloader.input.GameChrome.wrapSession(binding.midletFrame));
		if (BuildConfig.ASHA_PROBE) keyboardViewport = new KeyboardViewport(this);
		setSupportActionBar(binding.toolbar);

		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
		actionBarEnabled = sp.getBoolean(PREF_TOOLBAR, false);
		if (sp.getBoolean(PREF_KEEP_SCREEN, false)) {
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}
		ContextHolder.setVibration(sp.getBoolean(PREF_VIBRATION, true));
		Canvas.setScreenshotRawMode(sp.getBoolean(PREF_SCREENSHOT_SWITCH, false));
		Intent intent = getIntent();
		if (BuildConfig.FULL_EMULATOR) {
			appName = intent.getStringExtra(KEY_MIDLET_NAME);
			Uri data = io.github.eriark.abyssme.storage.StoragePaths.resolve(this, intent.getData());
			if (data == null) {
				showErrorDialog("Invalid intent: app path is null");
				return;
			}
			appPath = data.toString();
			LaunchDiagnostics.record(this, "process_started", appName, appPath);
		} else {
			appName = getTitle().toString();
			appPath = getApplicationInfo().dataDir + "/files/converted/midlet";
			File dir = new File(appPath);
			if (!dir.exists() && !dir.mkdirs()) {
				throw new RuntimeException("Can't access file system");
			}
		}
		String arguments = intent.getStringExtra(KEY_START_ARGUMENTS);
		if (arguments != null) {
			MidletSystem.setProperty("com.nokia.mid.cmdline", arguments);
			String[] arr = arguments.split(";");
			for (String s: arr) {
				if (s.length() == 0) {
					continue;
				}
				if (s.contains("=")) {
					int i = s.indexOf('=');
					String k = s.substring(0, i);
					String v = s.substring(i + 1);
					MidletSystem.setProperty(k, v);
				} else {
					MidletSystem.setProperty(s, "");
				}
			}
		}
		MidletSystem.setProperty("com.nokia.mid.cmdline.instance", "1");
		microLoader = new MicroLoader(this, appPath);
		if (!microLoader.init()) {
			if (intent.hasExtra(ru.playsoftware.j2meloader.multiplayer.GameNetworkService.EXTRA_TICKET)) {
				Toast.makeText(this, getString(ru.playsoftware.j2meloader.R.string.helper_network_setup), Toast.LENGTH_LONG).show();
				finish();
				MidletThread.notifyDestroyed();
				return;
			}
			Config.startApp(this, appName, appPath, true, arguments);
			finish();
			return;
		}
		microLoader.applyConfiguration();
		VirtualKeyboard vk = ContextHolder.getVk();
		int orientation = microLoader.getOrientation();
		if (vk != null) {
			vk.setView(binding.overlayView);
			binding.overlayView.addLayer(vk);
			if (vk.isPhone() && orientation == ORIENTATION_DEFAULT) {
				orientation = ORIENTATION_PORTRAIT;
			}
		}
		setOrientation(BuildConfig.HANDHELD_MODE ? ORIENTATION_LANDSCAPE : orientation);
		menuKey = microLoader.getMenuKeyCode();
		setupQuickSettingsOverlay();
		settingsPreview = new SettingsPreviewBar(this, this::keepSettingsPreview, this::undoSettingsPreview);
		settingsPreview.attachTo(binding.midletFrame);
		if (ProfilesManager.isPreview(microLoader.getTouchSettings())) settingsPreview.test(microLoader.getTouchSettings(), this::returnToEditor);
		binding.gameScreenshotButton.setOnClickListener(v -> takeScreenshot());
		binding.gameMenuButton.setVisibility(BuildConfig.HANDHELD_MODE ? View.GONE : View.VISIBLE);
		binding.gameMenuButton.setOnClickListener(v -> openOptionsMenu());
		binding.gameDisplayButton.setVisibility(!BuildConfig.HANDHELD_MODE
				&& ru.playsoftware.j2meloader.util.GameShortcuts.isDisplayVisible(this) ? View.VISIBLE : View.GONE);
		binding.gameDisplayButton.setOnClickListener(v -> { openOptionsMenu(); showDisplayPage(); });
		fastForward = new ru.playsoftware.j2meloader.input.FastForwardControl(binding.midletFrame,
				microLoader.getTouchSettings(), GuestTime::available, GuestTime::speed, Canvas::setLimitFps, true);
        controllerInput.touchZones(new ControllerZones(
                () -> current instanceof Canvas && ((Canvas) current).hasPointerEvents() && microLoader != null
                        ? microLoader.getTouchSettings().controllerTouchZones : null, new ControllerZones.Surface() {
            public int width() { return ((Canvas) current).getWidth(); }
            public int height() { return ((Canvas) current).getHeight(); }
            public int contacts() { return ((Canvas) current).controllerContacts(); }
            public void pointer(int slot,int action,int x,int y) { ((Canvas) current).controllerPointer(slot,action,x,y); }
        }));
		controllerInput.shortcut(fastForward::binding, fastForward::button);
		fpsHud = new FpsCounter(binding.midletFrame, () -> current instanceof Canvas ? ((Canvas) current).presentedFrames() : 0);
		if (!BuildConfig.HANDHELD_MODE) {
            gameChrome = new ru.playsoftware.j2meloader.input.GameChrome(binding.midletFrame, microLoader.getTouchSettings());
            if (vk != null) gameChrome.bindKeypad(vk.getTouchDeck(), () -> {
                updateControllerMode();
                vk.refreshTouchLayout();
            });
        }
		fastForward.changed(() -> { if (gameChrome != null) gameChrome.render(); });
		devices = new ru.playsoftware.j2meloader.input.DeviceControls(this, this::releaseControllerState,
				this::updateControllerMode, this::controllerDisconnected);
		updateControllerMode();
		inputMethodManager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);

		if (intent.hasExtra(ru.playsoftware.j2meloader.multiplayer.GameNetworkService.EXTRA_TICKET)) {
			networkClient = new ru.playsoftware.j2meloader.multiplayer.MidletNetworkClient(this, intent, appPath,
					this::startLoadedMidlet, this::returnToNetworkRoom);
			networkClient.start();
		} else startLoadedMidlet();
	}

	private ru.playsoftware.j2meloader.multiplayer.MidletNetworkClient networkClient;
	private boolean socialNavigation;
	private boolean keepNetworkRunningInUi() {
		return ru.playsoftware.j2meloader.input.GameUiPolicy.keepNetworkRunning(networkClient != null, visible,
				gameMenu != null && gameMenu.isShowing() || isQuickMapVisible()
						|| settingsMapper != null && settingsMapper.isShowing(), socialNavigation);
	}
	private void returnToNetworkRoom(String reason) {
		if (isFinishing() || isDestroyed()) return;
		MidletThread.pauseApp();
		if (networkClient != null) networkClient.close();
		Toast.makeText(this, reason, Toast.LENGTH_LONG).show();
		finish();
		MidletThread.destroyApp();
	}
	private void startLoadedMidlet() {
		if (isFinishing() || isDestroyed()) return;
		try {
			loadMIDlet();
			if (visible && hasWindowFocus() && !isQuickMapVisible()
					&& (gameMenu == null || !gameMenu.isShowing())
					&& (settingsMapper == null || !settingsMapper.isShowing())
					&& (devices == null || !devices.resumeRequired())) MidletThread.resumeApp();
			LaunchDiagnostics.record(this, "midlet_loaded", appName, null);
		} catch (Exception e) {
			e.printStackTrace();
			if (networkClient != null) returnToNetworkRoom("Could not load the network game. Prepare it again in the room.");
			else showErrorDialog(LaunchDiagnostics.describeFailure(e));
		}
	}

	public void lockNightMode() {
		int current = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
		if (current == Configuration.UI_MODE_NIGHT_YES) {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
		} else {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
		}
	}

	@Override
	public void onResume() {
		super.onResume();
		visible = true;
		socialNavigation = false;
		if (keepNetworkRunningInUi()) MidletThread.resumeApp();
		if (devices != null && devices.resumeRequired()) openOptionsMenu();
		updateScreenshotButton();
		updateQuickSettingsLabels();
		if (!isQuickMapVisible() && (gameMenu == null || !gameMenu.isShowing())
				&& (settingsMapper == null || !settingsMapper.isShowing())
				&& (devices == null || !devices.resumeRequired())) {
			MidletThread.resumeApp();
			if (settingsPreview != null) settingsPreview.resume();
		}
	}

	@Override
	public void onPause() {
        recentSession.active(this, null, false, () -> current instanceof Canvas ? ((Canvas)current).controllerZoneFrame() : null);
		if (keyboardViewport != null) keyboardViewport.keypad().dismiss();
		if (fastForward != null) fastForward.cancel();
		if (settingsPreview != null) settingsPreview.suspend();
		controllerInput.clear();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
		visible = false;
		if (fpsHud != null) fpsHud.active(false);
		if (gameMenu != null) gameMenu.cancelPreviewPage();
		hideSoftInput();
		cancelQuickMapTrigger();
		hideQuickSettingsOverlay();
		if (!keepNetworkRunningInUi()) MidletThread.pauseApp();
		super.onPause();
	}

	private void hideSoftInput() {
		if (inputMethodManager != null) {
			IBinder windowToken = binding.displayableContainer.getWindowToken();
			inputMethodManager.hideSoftInputFromWindow(windowToken, 0);
		}
	}

	@Override
	public void onWindowFocusChanged(boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		updateScreenshotButton();
		if (!hasFocus) {
			if (fastForward != null) fastForward.cancel();
			cancelQuickMapTrigger();
			// A focusable MIDP command popup belongs to the running game. Pausing here
			// would call startApp() on selection and discard the screen it just opened.
			if ((current == null || !current.isCommandMenuShowing()) && !keepNetworkRunningInUi())
				MidletThread.pauseApp();
			controllerInput.clear();
			VirtualKeyboard vk = ContextHolder.getVk();
			if (vk != null) vk.cancel();
		}
		if (hasFocus && visible && !isQuickMapVisible()
				&& (gameMenu == null || !gameMenu.isShowing())
				&& (settingsMapper == null || !settingsMapper.isShowing())) {
			if (fastForward != null) fastForward.configure();
			if (devices != null && devices.resumeRequired()) openOptionsMenu();
			else MidletThread.resumeApp();
		}
		if (hasFocus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT &&
				current instanceof Canvas && !isQuickMapVisible()) {
			hideSystemUI();
		}
	}

	@SuppressLint("SourceLockedOrientationActivity")
	private void setOrientation(int orientation) {
		if (BuildConfig.HANDHELD_MODE) {
			setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
			return;
		}
		switch (orientation) {
			case ORIENTATION_AUTO:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
				break;
			case ORIENTATION_PORTRAIT:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
				break;
			case ORIENTATION_LANDSCAPE:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
				break;
			case ORIENTATION_DEFAULT:
			default:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
				break;
		}
	}

	private void loadMIDlet() throws Exception {
		LinkedHashMap<String, String> midlets = microLoader.loadMIDletList();
		int size = midlets.size();
		String[] midletsNameArray = midlets.values().toArray(new String[0]);
		String[] midletsClassArray = midlets.keySet().toArray(new String[0]);
		if (size == 0) {
			throw new Exception("No MIDlets found");
		} else if (size == 1) {
			MidletThread.create(microLoader, midletsClassArray[0]);
		} else {
			showMidletDialog(midletsNameArray, midletsClassArray);
		}
	}

	private void showMidletDialog(String[] names, final String[] classes) {
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.Immersive.AlertBuilder(this)
				.setTitle(R.string.select_dialog_title)
				.setItems(names, (d, n) -> {
					String clazz = classes[n];
					ErrorReporter errorReporter = ACRA.getErrorReporter();
					String report = errorReporter.getCustomData(Constants.KEY_APPCENTER_ATTACHMENT);
					StringBuilder sb = new StringBuilder();
					if (report != null) {
						sb.append(report).append("\n");
					}
					sb.append("Begin app: ").append(names[n]).append(", ").append(clazz);
					errorReporter.putCustomData(Constants.KEY_APPCENTER_ATTACHMENT, sb.toString());
					MidletThread.create(microLoader, clazz);
					MidletThread.resumeApp();
				})
				.setOnCancelListener(d -> {
					d.dismiss();
					MidletThread.notifyDestroyed();
				});
		builder.show();
	}

	private boolean launchFailed;
	private ru.playsoftware.j2meloader.input.GameMenuDialog launchFailureDialog;
	void showErrorDialog(String message) {
		runOnUiThread(() -> {
			if (isFinishing() || isDestroyed() || launchFailed) return;
			launchFailed = true;
			if (getSupportActionBar() != null) getSupportActionBar().hide();
			binding.toolbar.setVisibility(View.GONE);
			hideSystemUI();
			LaunchDiagnostics.record(this, "launch_failed", appName, message);
			MidletThread.pauseApp();
			cancelQuickMapTrigger();
			hideQuickSettingsOverlay();
			if (fastForward != null) fastForward.stop();
			if (gameMenu != null) { gameMenu.setOnDismissListener(null); gameMenu.dismiss(); }
			if (settingsMapper != null) { settingsMapper.setOnDismissListener(null); settingsMapper.dismiss(); }
			controllerInput.clear();
			if (settingsPreview != null) settingsPreview.stop();
			if (networkClient != null) { returnToNetworkRoom(message); return; }
			showLaunchFailure(message);
		});
	}
	private void showLaunchFailure(String message) {
		ProfileModel profile = appPath == null || microLoader == null ? null : microLoader.getTouchSettings();
		launchFailureDialog = ru.playsoftware.j2meloader.input.GameFailureDialog.show(this, appName, message,
				profile == null ? null : () -> retryFailedGame(profile, null), MidletThread::notifyDestroyed,
				profile, trial -> retryFailedGame(profile, trial));
	}

	private void retryFailedGame(ProfileModel profile, ProfileModel trial) {
		try {
			ru.playsoftware.j2meloader.config.SettingsTrial.prepareRestart(profile, trial,
					() -> ru.playsoftware.j2meloader.config.GameRestartActivity.prepare(this, appName, appPath,
							getIntent().getStringExtra(KEY_START_ARGUMENTS), profile.dir));
			if (trial == null) ru.playsoftware.j2meloader.config.SettingsTrial.discard(profile.dir);
			MidletThread.destroyApp();
		} catch (java.io.IOException | RuntimeException error) {
			android.util.Log.e("MicroActivity", "Failed launch retry", error);
			showLaunchFailure(getString(R.string.game_restart_failed));
		}
	}

	private int getToolBarHeight() {
		int[] attrs = new int[]{androidx.appcompat.R.attr.actionBarSize};
		TypedArray ta = obtainStyledAttributes(attrs);
		int toolBarHeight = ta.getDimensionPixelSize(0, -1);
		ta.recycle();
		return toolBarHeight;
	}

	private void hideSystemUI() {
		ru.playsoftware.j2meloader.ui.Immersive.hide(getWindow());
	}

	public void setCurrent(Displayable displayable) {
		synchronized (controllerInput) {
			controllerInput.clear();
			Displayable previous = current;
			current = displayable;
			ViewHandler.postEvent(new SetCurrentEvent(previous, displayable));
		}
	}

	public Displayable getCurrent() {
		return current;
	}

	public boolean isVisible() {
		return visible && !launchFailed;
	}

	public void showExitConfirmation() {
		openOptionsMenu();
		if (gameMenu != null && gameMenu.isShowing()) menuPages().confirmExit();
	}

	@Override
	public boolean dispatchKeyEvent(KeyEvent event) {
		if (gameMenu != null && gameMenu.isShowing() || settingsMapper != null && settingsMapper.isShowing()) return true;
		int key = event.getKeyCode();
		if (key == KeyEvent.KEYCODE_BACK && keyboardViewport != null && keyboardViewport.keypad().requested()) {
			if (event.getAction() == KeyEvent.ACTION_UP) keyboardViewport.keypad().dismiss();
			return true;
		}
		if (!isQuickMapVisible() && overlayHeldKeys.contains(key)) {
			if (event.getAction() == KeyEvent.ACTION_UP) overlayHeldKeys.remove(key);
			return true;
		}
		if (isQuickMapVisible()) {
			if (event.getAction() == KeyEvent.ACTION_DOWN) overlayHeldKeys.add(key);
			else if (event.getAction() == KeyEvent.ACTION_UP) overlayHeldKeys.remove(key);
			if (event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_SELECT && selectQuickMapOpened) {
				if (event.getAction() == KeyEvent.ACTION_UP) {
					selectQuickMapOpened = false;
					cancelQuickMapTrigger();
				}
				return true;
			}
			if (!controllerMapper.handleKey(event)) super.dispatchKeyEvent(event);
			return true;
		}
		if (!controllerInput.hasTouchButton(key) && handleQuickMapKeyEvent(event)) {
			return true;
		}
		if (key == KeyEvent.KEYCODE_BACK && microLoader != null && !microLoader.getTouchSettings().gameHandleVisible) {
			if (event.getAction() == KeyEvent.ACTION_DOWN) {
				if (event.getRepeatCount() == 0) event.startTracking();
				else if (event.isLongPress()) onKeyLongPress(key, event);
			} else if (event.getAction() == KeyEvent.ACTION_UP
					&& (event.getFlags() & (KeyEvent.FLAG_LONG_PRESS | KeyEvent.FLAG_CANCELED)) == 0) openOptionsMenu();
			return true;
		}
		if (current instanceof Canvas && getCurrentFocus() instanceof android.widget.EditText
				&& ControllerInput.direction(key) != 0) return super.dispatchKeyEvent(event);
		if ((current instanceof Canvas || fastForward != null && fastForward.binding() == key) && event.getKeyCode() != menuKey
				&& (KeyEvent.isGamepadButton(event.getKeyCode()) || ControllerInput.direction(event.getKeyCode()) != 0)) {
			controllerInput.key(event.getDeviceId(), event.getKeyCode(),
					event.getAction() == KeyEvent.ACTION_DOWN, event.getRepeatCount() != 0);
			return true;
		}
		if (event.getKeyCode() == KeyEvent.KEYCODE_MENU)
			if (current instanceof Canvas && binding.displayableContainer.dispatchKeyEvent(event)) {
				return true;
			} else if (event.getAction() == KeyEvent.ACTION_DOWN) {
				if (event.getRepeatCount() == 0) {
					event.startTracking();
					return true;
				} else if (event.isLongPress()) {
					return onKeyLongPress(event.getKeyCode(), event);
				}
			} else if (event.getAction() == KeyEvent.ACTION_UP) {
				return onKeyUp(event.getKeyCode(), event);
			}
		return super.dispatchKeyEvent(event);
	}

	@Override
	public boolean dispatchGenericMotionEvent(MotionEvent event) {
		if (gameMenu != null && gameMenu.isShowing() || settingsMapper != null && settingsMapper.isShowing()) return true;
		if (isQuickMapVisible()) {
			if (event.getAction() == MotionEvent.ACTION_MOVE) controllerMapper.captureAxes(event);
			return true;
		}
		if ((current instanceof Canvas || fastForward != null && (fastForward.binding() == KeyEvent.KEYCODE_BUTTON_L2
				|| fastForward.binding() == KeyEvent.KEYCODE_BUTTON_R2)) && event.getAction() == MotionEvent.ACTION_MOVE
				&& isFromSource(event, InputDevice.SOURCE_JOYSTICK)) {
			ru.playsoftware.j2meloader.input.ControllerMotion.update(controllerInput, event);
			return true;
		}
		return super.dispatchGenericMotionEvent(event);
	}

	private boolean handleQuickMapKeyEvent(KeyEvent event) {
		if (binding == null || microLoader == null) {
			return false;
		}
		int keyCode = event.getKeyCode();
		if (keyCode != KeyEvent.KEYCODE_BUTTON_SELECT || binding.displayableContainer.getChildCount() == 0) {
			return false;
		}
		if (event.getAction() == KeyEvent.ACTION_DOWN) {
			if (event.getRepeatCount() == 0) {
				selectQuickMapTracking = true;
				selectQuickMapOpened = false;
				binding.midletFrame.postDelayed(openQuickMapRunnable, QUICK_MAP_HOLD_MS);
			}
			return true;
		}
		if (event.getAction() == KeyEvent.ACTION_UP && selectQuickMapTracking) {
			cancelQuickMapTrigger();
			if (!selectQuickMapOpened) {
				sendDeferredSelectPress();
			}
			return true;
		}
		return false;
	}

	private void setupQuickSettingsOverlay() {
		binding.quickSettingsOverlay.setOnClickListener(v -> hideQuickSettingsOverlay());
		binding.quickSettingsQuality.setOnClickListener(v -> {
			ProfilesManager.beginPreview(microLoader.getTouchSettings());
			microLoader.cycleDisplayPreset();
			applyRuntimeDisplaySettings(false);
		});
		binding.quickSettingsScreen.setOnClickListener(v -> {
			boolean show = binding.quickScreenOptions.getVisibility() != View.VISIBLE;
			binding.quickScreenOptions.setVisibility(show ? View.VISIBLE : View.GONE);
			scheduleQuickSettingsHide();
		});
		binding.quickSettingsControls.setOnClickListener(v -> {
			hideQuickSettingsOverlay();
			if (BuildConfig.HANDHELD_MODE) showQuickMapOverlay();
			else openOptionsMenu();
		});
		binding.quickScreenAuto.setOnClickListener(v -> applyQuickScreen(0, 0));
		binding.quickScreen176.setOnClickListener(v -> applyQuickScreen(176, 220));
		binding.quickScreen240.setOnClickListener(v -> applyQuickScreen(240, 320));
		binding.quickScreenLand.setOnClickListener(v -> applyQuickScreen(320, 240));
		binding.quickScreen480.setOnClickListener(v -> applyQuickScreen(480, 800));
		binding.quickScreenSwap.setOnClickListener(v -> applyQuickScreen(-1, -1));
		binding.quickScreenRotate.setOnClickListener(v -> applyImageRotation(microLoader.getScreenRotation() + 90));
		updateQuickSettingsLabels();
	}

	private void applyQuickScreen(int width, int height) {
		ProfilesManager.beginPreview(microLoader.getTouchSettings());
		if (width == 0) {
			microLoader.restoreDetectedScreenSize();
		} else if (width < 0) {
			microLoader.rotateScreen();
		} else {
			microLoader.setScreenSize(width, height);
		}
		binding.quickScreenOptions.setVisibility(View.GONE);
		applyRuntimeDisplaySettings(false);
	}

	private void applyImageRotation(int degrees) {
		if (!(current instanceof Canvas)) return;
		ProfilesManager.beginPreview(microLoader.getTouchSettings());
		if (!microLoader.setScreenRotation(degrees)) {
			Toast.makeText(this, R.string.display_save_failed, Toast.LENGTH_LONG).show();
			return;
		}
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
		applyRuntimeDisplaySettings(false);
	}

	public void showQuickSettingsOverlay() {
		if (binding == null || microLoader == null || isQuickMapVisible()
				|| binding.displayableContainer.getChildCount() == 0) {
			return;
		}
		updateQuickSettingsLabels();
		binding.quickSettingsOverlay.setVisibility(View.VISIBLE);
		binding.gameDisplayButton.setVisibility(View.GONE);
		binding.gameMenuButton.setVisibility(View.GONE);
		updateScreenshotButton();
		scheduleQuickSettingsHide();
	}

	private void hideQuickSettingsOverlay() {
		if (binding == null) {
			return;
		}
		quickSettingsHandler.removeCallbacks(hideQuickSettingsRunnable);
		binding.quickScreenOptions.setVisibility(View.GONE);
		binding.quickSettingsOverlay.setVisibility(View.GONE);
		updateScreenshotButton();
	}

	private void updateScreenshotButton() {
		if (binding == null) return;
		if (microLoader != null) ru.playsoftware.j2meloader.input.TouchAppearance.shortcuts(binding.getRoot(), microLoader.getTouchSettings());
		boolean unobscured = binding.quickSettingsOverlay.getVisibility() != View.VISIBLE && !isQuickMapVisible();
		binding.gameDisplayButton.setVisibility(unobscured && !BuildConfig.HANDHELD_MODE
				&& ru.playsoftware.j2meloader.util.GameShortcuts.isDisplayVisible(this) ? View.VISIBLE : View.GONE);
		binding.gameMenuButton.setVisibility(unobscured && !BuildConfig.HANDHELD_MODE ? View.VISIBLE : View.GONE);
		if (fpsHud != null) fpsHud.active(microLoader.getTouchSettings().showFps && current instanceof Canvas
				&& visible && hasWindowFocus() && unobscured && (gameMenu == null || !gameMenu.isShowing())
				&& (settingsMapper == null || !settingsMapper.isShowing()), microLoader.getTouchSettings().frameInterpolation);
		if (appPath != null) recentSession.active(this, new java.io.File(appPath).getName(),
                current instanceof Canvas && visible && hasWindowFocus() && unobscured
                    && (gameMenu == null || !gameMenu.isShowing()) && (settingsMapper == null || !settingsMapper.isShowing()),
                () -> current instanceof Canvas ? ((Canvas)current).controllerZoneFrame() : null);
        boolean show = current instanceof Canvas && (Screenshots.isButtonVisible(this) || microLoader != null && microLoader.getTouchSettings().compactGameBar) && unobscured;
		binding.gameScreenshotButton.setVisibility(show ? View.VISIBLE : View.GONE);
		binding.gameScreenshotButton.setEnabled(!screenshotPending);
		if (gameChrome != null) gameChrome.update(visible && hasWindowFocus() && unobscured
				&& (gameMenu == null || !gameMenu.isShowing())
				&& (settingsMapper == null || !settingsMapper.isShowing()),
				ru.playsoftware.j2meloader.util.GameShortcuts.isDisplayVisible(this), show);
	}

	private void scheduleQuickSettingsHide() {
		quickSettingsHandler.removeCallbacks(hideQuickSettingsRunnable);
		quickSettingsHandler.postDelayed(hideQuickSettingsRunnable, QUICK_SETTINGS_HIDE_MS);
	}

	private void applyRuntimeDisplaySettings(boolean updateOrientation) {
		updateControllerMode();
		updateScreenshotButton();
		if (updateOrientation) {
			setOrientation(microLoader.getOrientation());
		}
		if (current instanceof Canvas) {
			Canvas canvas = (Canvas) current;
			canvas.updateSize();
			canvas.updateRenderingSettings();
		}
		updateQuickSettingsLabels();
		scheduleQuickSettingsHide();
		if (settingsPreview != null && ProfilesManager.isPreview(microLoader.getTouchSettings())) settingsPreview.test(microLoader.getTouchSettings(), this::returnToEditor);
	}

	private void returnToEditor() {
        ProfileModel trial = microLoader.getTouchSettings();
        boolean controls = ru.playsoftware.j2meloader.config.GameEdits.testingControls(trial);
        ProfileModel pending = ProfilesManager.copy(trial);
        undoSettingsPreview();
        openOptionsMenu();
        if (gameMenu == null || !gameMenu.isShowing()) return;
        GameSettingsPages pages = settingsPages();
        ProfilesManager.copyInto(pending, pages.draft());
        if (controls) pages.controls(); else pages.display();
    }

    private void keepSettingsPreview() {
		if (!ProfilesManager.keepPreview(microLoader.getTouchSettings())) {
			Toast.makeText(this, R.string.display_save_failed, Toast.LENGTH_LONG).show(); return;
		}
		settingsPreview.stop();
		if (gameMenu != null && gameMenu.isShowing()) showGameMenuPage();
	}

	private void undoSettingsPreview() {
		if (microLoader == null || !ProfilesManager.isPreview(microLoader.getTouchSettings())) return;
		controllerInput.clear();
		boolean restart = ProfilesManager.previewNeedsRestart(microLoader.getTouchSettings());
		if (restart) {
			restartGame(null);
			return;
		}
		ProfilesManager.undoPreview(microLoader.getTouchSettings());
		microLoader.applyPreviewSettings();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.refreshTouchLayout();
		applyRuntimeDisplaySettings(true);
		menuKey = microLoader.getMenuKeyCode();
		settingsPreview.stop();
		if (gameMenu != null && gameMenu.isShowing()) showGameMenuPage();
	}

	private void previewSettings(ProfileModel draft) {
		if (fastForward != null) fastForward.stop();
		controllerInput.clear();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
		settingsPreview.stop();
		microLoader.previewSettings(draft);
		if (vk != null) vk.refreshTouchLayout();
		applyRuntimeDisplaySettings(true);
		menuKey = microLoader.getMenuKeyCode();
		if (gameMenu != null) gameMenu.dismiss();
	}

	private void updateQuickSettingsLabels() {
		if (binding == null || microLoader == null) {
			return;
		}
		String[] presetLabels = getResources().getStringArray(R.array.quick_display_preset_entries);
		int preset = clampIndex(microLoader.getDisplayPreset(), presetLabels.length);
		binding.quickSettingsQuality.setText(getString(R.string.quick_settings_view)
				+ "\n" + presetLabels[preset]);
		binding.quickSettingsScreen.setText(getString(R.string.quick_settings_screen)
				+ "\n" + microLoader.getScreenWidth() + "x" + microLoader.getScreenHeight());
		binding.quickSettingsControls.setText(R.string.quick_settings_controls);
		binding.quickScreenAuto.setText(R.string.pref_orientation_auto);
		binding.quickScreenSwap.setText(R.string.SWAP_SIZES);
		binding.quickScreenRotate.setText(getString(R.string.quick_rotation_value, microLoader.getScreenRotation()));
		binding.quickScreenRotate.setEnabled(current instanceof Canvas);
	}

	private int clampIndex(int index, int size) {
		if (index < 0 || index >= size) {
			return 0;
		}
		return index;
	}

	private void showQuickMapOverlay() {
		if (binding == null || microLoader == null || isQuickMapVisible()
				|| binding.displayableContainer.getChildCount() == 0) {
			return;
		}
		if (fastForward != null) fastForward.stop();
		controllerInput.clear();
		if (settingsPreview != null) settingsPreview.suspend();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
		hideQuickSettingsOverlay();
		if (networkClient == null) MidletThread.pauseApp();
		controllerMapper = new ControllerMapperView(this, appName,
				microLoader.getKeyMappingProfiles(), microLoader.getActiveKeyMappingProfile(),
				new ControllerMapperView.Listener() {
					public void save(ArrayList<ProfileModel.KeyMappingProfile> profiles, int active) {
						controllerInput.clear();
						ProfileModel draft = ProfilesManager.copy(microLoader.getTouchSettings());
						draft.keyMappingProfiles = profiles;
						draft.setActiveKeyMappingProfile(active);
						hideQuickMapOverlay();
						previewSettings(draft);
					}
					public void cancel() { hideQuickMapOverlay(); }
				});
		controllerMapper.setSaveLabel(getString(R.string.game_try_changes));
		binding.quickMapOverlay.removeAllViews();
		binding.quickMapOverlay.addView(controllerMapper, new ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		binding.quickMapOverlay.setVisibility(View.VISIBLE);
		updateScreenshotButton();
		hideSystemUI();
	}

	private void hideQuickMapOverlay() {
		cancelQuickMapTrigger();
		controllerInput.clear();
		binding.quickMapOverlay.setVisibility(View.GONE);
		binding.quickMapOverlay.removeAllViews();
		controllerMapper = null;
		updateScreenshotButton();
		if (visible && (devices == null || !devices.resumeRequired())) {
			MidletThread.resumeApp();
			if (settingsPreview != null) settingsPreview.resume();
		}
		if (current instanceof Canvas) {
			hideSystemUI();
		}
		if (visible && devices != null && devices.resumeRequired()) openOptionsMenu();
	}

	private void cancelQuickMapTrigger() {
		if (binding != null) {
			binding.midletFrame.removeCallbacks(openQuickMapRunnable);
		}
		selectQuickMapTracking = false;
	}

	private void sendDeferredSelectPress() {
		long now = SystemClock.uptimeMillis();
		binding.displayableContainer.dispatchKeyEvent(new KeyEvent(now, now,
				KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_SELECT, 0));
		binding.displayableContainer.dispatchKeyEvent(new KeyEvent(now, SystemClock.uptimeMillis(),
				KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_SELECT, 0));
	}

	private boolean isQuickMapVisible() {
		return binding != null && controllerMapper != null && binding.quickMapOverlay.getVisibility() == View.VISIBLE;
	}

	private boolean isFromSource(MotionEvent event, int source) {
		return (event.getSource() & source) == source;
	}

	private float getCenteredAxis(MotionEvent event, int axis) {
		InputDevice device = event.getDevice();
		if (device == null) {
			return 0;
		}
		InputDevice.MotionRange range = device.getMotionRange(axis, event.getSource());
		if (range == null) {
			return 0;
		}
		float value = event.getAxisValue(axis);
		return Math.abs(value) > Math.max(range.getFlat(), 0.15f) ? value : 0;
	}

	@Override
	public void openOptionsMenu() {
		if (launchFailed || microLoader == null || isQuickMapVisible() || (gameMenu != null && gameMenu.isShowing())
				|| (settingsMapper != null && settingsMapper.isShowing())) return;
		cancelQuickMapTrigger();
		if (settingsPreview != null) settingsPreview.suspend();
		if (fastForward != null) fastForward.stop();
		controllerInput.clear();
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.cancel();
		hideQuickSettingsOverlay();
		if (networkClient == null) MidletThread.pauseApp();
		gameMenu = new ru.playsoftware.j2meloader.input.GameMenuDialog(this, appName);
		gameMenu.useEdgePanel();
		gameMenu.setOnDismissListener(d -> {
			if (devices != null) devices.resume();
			updateScreenshotButton();
			if (visible && !isQuickMapVisible()) {
				MidletThread.resumeApp();
				if (settingsPreview != null) settingsPreview.resume();
			}
			hideSystemUI();
		});
		gameMenu.show();
		updateScreenshotButton();
		showGameMenuPage();
	}

	private void showGameMenuPage() {
		menuPages().home();
	}

	private ru.playsoftware.j2meloader.input.GameMenuPages menuPages() {
		return new ru.playsoftware.j2meloader.input.GameMenuPages(gameMenu,
				new ru.playsoftware.j2meloader.input.GameMenuPages.Host() {
			public void display() { showDisplayPage(); }
			public ru.playsoftware.j2meloader.config.GameSettingsPages settingsPage() { return settingsPages(); }
			public void controls() { showTouchPage(); }
			public void more() { populateMorePage(); }
			public boolean hasSocial() { return true; }
			public void social() {
				ru.playsoftware.j2meloader.input.SocialMenuPages.show(gameMenu, MicroActivity.this,
						MicroActivity.this::showGameMenuPage, intent -> {
					// Keep the panel alive: returning from Social restores blocked game input.
					socialNavigation = true;
					try { startActivity(intent); }
					catch (RuntimeException failure) { socialNavigation = false; gameMenu.message(getString(R.string.social_open_failed)); }
				});
			}
			public boolean hasPreview() { return ProfilesManager.isPreview(microLoader.getTouchSettings()); }
			public void keep() { keepSettingsPreview(); }
			public void undo() { undoSettingsPreview(); }
			public void restart() {
				restartGame(null);
			}
			public void exit() {
				hideSoftInput();
				gameMenu.setOnDismissListener(null);
				gameMenu.dismiss();
				MidletThread.destroyApp();
			}
		}, current instanceof Canvas ? this::takeScreenshot : null, fastForward);
	}

	private void showDisplayPage() {
		ProfileModel profile = microLoader.getTouchSettings();
		new ru.playsoftware.j2meloader.config.DisplayPanel(gameMenu, profile,
				profile.graphicsMode == 1 && profile.shader == null, false, () -> {
			microLoader.applyPreviewSettings();
            setOrientation(profile.orientation);
			if (current instanceof Canvas) {
				((Canvas) current).updateSize();
				((Canvas) current).updateRenderingSettings();
			}
		}, this::showGameMenuPage, () -> settingsPages().display())
				.withGuestScreen().show();
	}
	public void picturePreviewFailed() {
		if (gameMenu != null) gameMenu.cancelPreviewPage();
	}

	private GameSettingsPages settingsPages() {
		return new GameSettingsPages(gameMenu, microLoader.getTouchSettings(), true, new GameSettingsPages.Host() {
			public boolean touchZonesAvailable() { return current instanceof Canvas && ((Canvas) current).hasPointerEvents(); }
            public android.graphics.Bitmap touchZoneFrame() { return current instanceof Canvas ? ((Canvas) current).controllerZoneFrame() : null; }
            public void preview(ProfileModel draft) { previewSettings(draft); }
            public void saved() {
                if (fastForward != null) fastForward.stop();
                controllerInput.clear();
                VirtualKeyboard keyboard = ContextHolder.getVk();
                if (keyboard != null) keyboard.cancel();
                microLoader.applyPreviewSettings();
                if (keyboard != null) keyboard.refreshTouchLayout();
                applyRuntimeDisplaySettings(true);
                menuKey = microLoader.getMenuKeyCode();
            }
			public void mapping(ProfileModel draft, Runnable back) {
				gameMenu.hide();
				settingsMapper = new MapperDialog(MicroActivity.this, appName, draft, () -> {
					if (!isFinishing()) { gameMenu.show(); back.run(); }
				});
				settingsMapper.show();
			}
			public void advanced() { }
			public void legacyControls() { showLegacyTouchPage(); }
			public void back() { showGameMenuPage(); }
		});
	}

	private void showMorePage() {
		menuPages().more();
	}

	private void populateMorePage() {
		gameMenu.action(getString(R.string.game_fast_forward_settings), android.R.drawable.ic_media_ff,
				() -> settingsPages().fastForward(this::showMorePage));
		gameMenu.setBackAction(this::showGameMenuPage);
		gameMenu.action(getString(R.string.game_screen_presets), R.drawable.ic_quick_size,
				() -> settingsPages().screenPresets(this::showMorePage));
		gameMenu.action(getString(R.string.game_phone_profile), R.drawable.ic_baseline_tune_24,
				() -> settingsPages().phonePresets(this::showMorePage, this::restartGame));
		gameMenu.action(getString(R.string.on_screen_shortcuts), R.drawable.ic_baseline_tune_24,
				() -> ru.playsoftware.j2meloader.util.GameShortcuts.page(this, gameMenu, true,
						this::updateScreenshotButton, this::showMorePage));
		if (!BuildConfig.HANDHELD_MODE) gameMenu.action(getString(R.string.game_shortcut_appearance), R.drawable.ic_baseline_tune_24,
				() -> settingsPages().gameShortcuts(this::showMorePage));
		if (BuildConfig.ASHA_PROBE && current instanceof Canvas && ContextHolder.getVk() != null) {
			String keyboard = System.getProperty("com.nokia.keyboard.type");
			boolean offerKeypad = !nokiaKeypadCommandHidden && ("None".equals(keyboard) || "OnekeyBack".equals(keyboard))
					&& !ContextHolder.getVk().isControlsEnabled();
			boolean opened = keyboardViewport.keypad().requested();
			if (opened || offerKeypad && keyboardViewport.canOpenCustom()) {
				gameMenu.action(getString(opened ? R.string.nokia_close_keypad : R.string.nokia_open_keypad),
						R.drawable.ic_action_keyboard, () -> {
							gameMenu.dismiss();
							if (opened) keyboardViewport.keypad().dismiss();
							else if (keyboardViewport.canOpenCustom() && current instanceof Canvas)
								keyboardViewport.keypad().launch(1, 0);
						});
			}
		}
		gameMenu.action(getString(R.string.game_system_keyboard), R.drawable.ic_action_keyboard, () -> {
			gameMenu.dismiss();
			inputMethodManager.toggleSoftInputFromWindow(binding.displayableContainer.getWindowToken(),
					InputMethodManager.SHOW_FORCED, 0);
		});
		gameMenu.action(getString(R.string.game_fps_limit_value, GameSettingsPages.frameRateLabel(this, microLoader.getTouchSettings().fpsLimit)),
				R.drawable.ic_quick_quality, this::showLimitFpsDialog);
		gameMenu.action(getString(R.string.game_save_log), android.R.drawable.ic_menu_save, this::saveLog);
		gameMenu.action(getString(R.string.game_speed_value, microLoader.getTouchSettings().getEmulationSpeed()),
				R.drawable.ic_quick_quality, () -> settingsPages().speed(this::showMorePage));
		gameMenu.action(getString(R.string.menu_back), android.R.drawable.ic_media_previous, this::showGameMenuPage);
	}

	private void restartGame(ProfileModel draft) {
		if (restarting || isFinishing()) return;
		if (networkClient != null) {
			Toast.makeText(this, getString(R.string.game_restart_network), Toast.LENGTH_LONG).show();
			return;
		}
		try {
			ru.playsoftware.j2meloader.config.SettingsTrial.prepareRestart(microLoader.getTouchSettings(), draft,
					() -> ru.playsoftware.j2meloader.config.GameRestartActivity.prepare(this, appName, appPath,
							getIntent().getStringExtra(KEY_START_ARGUMENTS), microLoader.getTouchSettings().dir));
		} catch (Exception e) {
			Toast.makeText(this, getString(R.string.game_restart_failed), Toast.LENGTH_LONG).show();
			return;
		}
		restarting = true;
		hideSoftInput();
		if (settingsPreview != null) settingsPreview.stop();
		controllerInput.clear();
		if (gameMenu != null) { gameMenu.setOnDismissListener(null); gameMenu.dismiss(); }
		MidletThread.destroyApp();
	}

	private void showTouchPage() {
		settingsPages().controls();
	}

	private void applyTouchSettings() {
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk != null) vk.refreshTouchLayout();
		if (!microLoader.saveTouchSettings()) Toast.makeText(this, R.string.mapper_save_failed, Toast.LENGTH_LONG).show();
	}

	private void showLegacyTouchPage() {
		gameMenu.page(getString(R.string.game_legacy_controls));
		VirtualKeyboard vk = ContextHolder.getVk();
		if (vk.getLayoutEditMode() != VirtualKeyboard.LAYOUT_EOF) {
			gameMenu.action(getString(R.string.game_finish_editing), android.R.drawable.ic_menu_save, () -> {
				gameMenu.dismiss(); handleVkOptions(R.id.action_layout_edit_finish);
			});
		} else {
			gameMenu.action(getString(R.string.game_move_buttons), R.drawable.ic_baseline_tune_24, () -> {
				gameMenu.dismiss(); handleVkOptions(R.id.action_layout_edit_mode);
			});
			gameMenu.action(getString(R.string.game_resize_buttons), R.drawable.ic_quick_size, () -> {
				gameMenu.dismiss(); handleVkOptions(R.id.action_layout_scale_mode);
			});
		}
		gameMenu.action(getString(R.string.game_choose_layout), R.drawable.ic_action_keyboard, () -> { gameMenu.dismiss(); showSetLayoutDialog(); });
		gameMenu.action(getString(R.string.game_visible_buttons), R.drawable.ic_list, () -> { gameMenu.dismiss(); showHideButtonDialog(); });
		gameMenu.action(getString(R.string.menu_back), android.R.drawable.ic_media_previous, this::showTouchPage);
	}

	@Override
	public boolean onKeyLongPress(int keyCode, KeyEvent event) {
		if (keyCode == menuKey || keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU) {
			showExitConfirmation();
			return true;
		}
		return super.onKeyLongPress(keyCode, event);
	}

	@Override
	public boolean onKeyDown(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_MENU) {
			return false;
		}
		return super.onKeyDown(keyCode, event);
	}

	@Override
	public boolean onKeyUp(int keyCode, KeyEvent event) {
		if ((keyCode == menuKey || keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU)
				&& (event.getFlags() & (KeyEvent.FLAG_LONG_PRESS | KeyEvent.FLAG_CANCELED)) == 0) {
			if (keyCode != KeyEvent.KEYCODE_BACK || !nokiaBack()) openOptionsMenu();
			return true;
		}
		return super.onKeyUp(keyCode, event);
	}

	@Override
	public void onBackPressed() {
		if (keyboardViewport != null && keyboardViewport.keypad().requested()) {
			keyboardViewport.keypad().dismiss();
			return;
		}
		if (microLoader != null && !microLoader.getTouchSettings().gameHandleVisible) openOptionsMenu();
		else nokiaBack();
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		MenuInflater inflater = getMenuInflater();
		inflater.inflate(R.menu.midlet_displayable, menu);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
			menu.findItem(R.id.action_lock_orientation).setVisible(true);
		}
		if (actionBarEnabled) {
			menu.findItem(R.id.action_ime_keyboard).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
			menu.findItem(R.id.action_take_screenshot).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
		}
		if (inputMethodManager == null) {
			menu.findItem(R.id.action_ime_keyboard).setVisible(false);
		}
		if (ContextHolder.getVk() == null) {
			menu.findItem(R.id.action_submenu_vk).setVisible(false);
		}
		return true;
	}

	@Override
	public boolean onPrepareOptionsMenu(Menu menu) {
		if (current instanceof Canvas) {
			menu.setGroupVisible(R.id.action_group_canvas, true);
			VirtualKeyboard vk = ContextHolder.getVk();
			if (vk != null) {
				boolean visible = vk.getLayoutEditMode() != VirtualKeyboard.LAYOUT_EOF;
				menu.findItem(R.id.action_layout_edit_finish).setVisible(visible);
			}
		} else {
			menu.setGroupVisible(R.id.action_group_canvas, false);
		}
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(@NonNull MenuItem item) {
		int id = item.getItemId();
		if (id == R.id.action_exit_midlet) {
			showExitConfirmation();
		} else if (id == R.id.action_save_log) {
			saveLog();
		} else if (id == R.id.action_lock_orientation) {
			if (item.isChecked()) {
				VirtualKeyboard vk = ContextHolder.getVk();
				int orientation = microLoader.getOrientation();
				if (orientation == ORIENTATION_DEFAULT && vk != null && vk.isPhone()) orientation = ORIENTATION_PORTRAIT;
				setOrientation(orientation);
				item.setChecked(false);
			} else {
				item.setChecked(true);
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
			}
		} else if (id == R.id.action_ime_keyboard) {
			inputMethodManager.toggleSoftInputFromWindow(binding.displayableContainer.getWindowToken(),
					InputMethodManager.SHOW_FORCED, 0);
		} else if (id == R.id.action_take_screenshot) {
			takeScreenshot();
		} else if (id == R.id.action_limit_fps) {
			showLimitFpsDialog();
		} else if (ContextHolder.getVk() != null) {
			// Handled only when virtual keyboard is enabled
			handleVkOptions(id);
		}
		return true;
	}

	private void handleVkOptions(int id) {
		VirtualKeyboard vk = ContextHolder.getVk();
		if (id == R.id.action_layout_edit_mode) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_KEYS);
			Toast.makeText(this, R.string.layout_edit_mode, Toast.LENGTH_SHORT).show();
		} else if (id == R.id.action_layout_scale_mode) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_SCALES);
			Toast.makeText(this, R.string.layout_scale_mode, Toast.LENGTH_SHORT).show();
		} else if (id == R.id.action_layout_edit_finish) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_EOF);
			Toast.makeText(this, R.string.layout_edit_finished, Toast.LENGTH_SHORT).show();
			showSaveVkAlert(false);
		} else if (id == R.id.action_layout_switch) {
			showSetLayoutDialog();
		} else if (id == R.id.action_hide_buttons) {
			showHideButtonDialog();
		}
	}

	@SuppressLint("CheckResult")
	private void takeScreenshot() {
		if (!(current instanceof Canvas) || screenshotPending || !visible) return;
		screenshotPending = true;
		updateScreenshotButton();
		microLoader.takeScreenshot((Canvas) current, new SingleObserver<String>() {
			@Override
			public void onSubscribe(@NonNull Disposable d) {
			}

			@Override
			public void onSuccess(@NonNull String s) {
				screenshotPending = false;
				updateScreenshotButton();
				Toast.makeText(getApplicationContext(), R.string.screenshot_gallery_saved, Toast.LENGTH_SHORT).show();
			}

			@Override
			public void onError(@NonNull Throwable e) {
				screenshotPending = false;
				updateScreenshotButton();
				e.printStackTrace();
				Toast.makeText(getApplicationContext(), R.string.screenshot_failed, Toast.LENGTH_SHORT).show();
			}
		});
	}

	private void saveLog() {
		try {
			LogUtils.writeLog();
			Toast.makeText(this, R.string.log_saved, Toast.LENGTH_SHORT).show();
		} catch (IOException e) {
			e.printStackTrace();
			Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
		}
	}

	private void showHideButtonDialog() {
		final VirtualKeyboard vk = ContextHolder.getVk();
		boolean[] states = vk.getKeysVisibility();
		boolean[] changed = states.clone();
		new ru.playsoftware.j2meloader.ui.Immersive.AlertBuilder(this)
				.setTitle(R.string.hide_buttons)
				.setMultiChoiceItems(vk.getKeyNames(), changed, (dialog, which, isChecked) -> {})
				.setPositiveButton(android.R.string.ok, (dialog, which) -> {
					if (!Arrays.equals(states, changed)) {
						vk.setKeysVisibility(changed);
						showSaveVkAlert(true);
					}
				}).show();
	}

	private void showSaveVkAlert(boolean keepScreenPreferred) {
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.Immersive.AlertBuilder(this);
		builder.setTitle(R.string.CONFIRMATION_REQUIRED);
		builder.setMessage(R.string.pref_vk_save_alert);
		builder.setNegativeButton(android.R.string.no, null);
		AlertDialog dialog = builder.create();

		final VirtualKeyboard vk = ContextHolder.getVk();
		if (vk.isPhone()) {
			AppCompatCheckBox cb = new AppCompatCheckBox(this);
			cb.setText(R.string.opt_save_screen_params);
			cb.setChecked(keepScreenPreferred);

			TypedValue out = new TypedValue();
			getTheme().resolveAttribute(androidx.appcompat.R.attr.dialogPreferredPadding, out, true);
			int paddingH = getResources().getDimensionPixelOffset(out.resourceId);
			int paddingT = getResources().getDimensionPixelOffset(androidx.appcompat.R.dimen.abc_dialog_padding_top_material);
			dialog.setView(cb, paddingH, paddingT, paddingH, 0);

			dialog.setButton(dialog.BUTTON_POSITIVE, getText(android.R.string.yes), (d, w) -> {
				if (cb.isChecked()) {
					vk.saveScreenParams();
				}
				vk.onLayoutChanged(VirtualKeyboard.TYPE_CUSTOM);
			});
		} else {
			dialog.setButton(dialog.BUTTON_POSITIVE, getText(android.R.string.yes), (d, w) ->
					ContextHolder.getVk().onLayoutChanged(VirtualKeyboard.TYPE_CUSTOM));
		}
		dialog.show();
	}

	private void showSetLayoutDialog() {
		final VirtualKeyboard vk = ContextHolder.getVk();
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.Immersive.AlertBuilder(this)
				.setTitle(R.string.layout_switch)
				.setSingleChoiceItems(R.array.PREF_VK_TYPE_ENTRIES, vk.getLayout(), null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					vk.setLayout(((AlertDialog) d).getListView().getCheckedItemPosition());
					if (vk.isPhone()) {
						setOrientation(ORIENTATION_PORTRAIT);
					} else {
						setOrientation(microLoader.getOrientation());
					}
				});
		builder.show();
	}

	private void showLimitFpsDialog() {
		if (gameMenu == null || !gameMenu.isShowing()) openOptionsMenu();
		if (gameMenu != null && gameMenu.isShowing()) settingsPages().frameRate(this::showMorePage);
	}

	@Override
	public boolean onContextItemSelected(@NonNull MenuItem item) {
		if (current instanceof Form) {
			((Form) current).contextMenuItemSelected(item);
		} else if (current instanceof List) {
			AdapterContextMenuInfo info = (AdapterContextMenuInfo) item.getMenuInfo();
			((List) current).contextMenuItemSelected(item, info.position);
		}

		return super.onContextItemSelected(item);
	}

	public void onActivityResult(int requestCode, int resultCode, Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		ContextHolder.notifyOnActivityResult(requestCode, resultCode, data);
	}

	public String getAppName() {
		return appName;
	}

	private class SetCurrentEvent extends SimpleEvent {
		private final Displayable current;
		private final Displayable next;

		private SetCurrentEvent(Displayable current, Displayable next) {
			this.current = current;
			this.next = next;
		}

		@Override
		public void process() {
			if (keyboardViewport != null) keyboardViewport.keypad().screenChanged(next);
			closeOptionsMenu();
			updateScreenshotButton();
			if (current != null) {
				current.clearDisplayableView();
			}
			if (next instanceof Alert) {
				return;
			}
			binding.displayableContainer.removeAllViews();
			ActionBar actionBar = Objects.requireNonNull(getSupportActionBar());
			LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) binding.toolbar.getLayoutParams();
			hideSystemUI();
			actionBar.hide();
			layoutParams.height = 0;
			binding.toolbar.setVisibility(View.GONE);
			binding.overlayView.setLocation(0, 0);
			binding.toolbar.setLayoutParams(layoutParams);
			invalidateOptionsMenu();
			if (next != null) {
				binding.displayableContainer.addView(next.getDisplayableView());
			}
		}
	}

	@Override
	protected void onDestroy() {
		if (keyboardViewport != null) keyboardViewport.close();
		if (launchFailureDialog != null) launchFailureDialog.dismiss();
		if (networkClient != null) networkClient.close();
		if (fastForward != null) fastForward.cancel();
		if (settingsPreview != null) settingsPreview.stop();
		if (settingsMapper != null) { settingsMapper.setOnDismissListener(null); settingsMapper.dismiss(); }
		cancelQuickMapTrigger();
		if (gameMenu != null) {
			gameMenu.setOnDismissListener(null);
			gameMenu.dismiss();
		}
		quickSettingsHandler.removeCallbacksAndMessages(null);
		if (devices != null) devices.close();
		controllerInput.clear();
		if (isFinishing()) {
			LaunchDiagnostics.record(this, "clean_exit", appName, null);
		}
		binding = null;
		super.onDestroy();
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == 1) {
			synchronized (LocationProviderImpl.permissionLock) {
				LocationProviderImpl.permissionLock.notify();
			}
			LocationProviderImpl.permissionResult = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
		}
	}
}
