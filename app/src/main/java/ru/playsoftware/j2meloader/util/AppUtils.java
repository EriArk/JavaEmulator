/*
 * Copyright 2018 Nikita Shakarun
 * Copyright 2022 Arman Jussupgaliyev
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

package ru.playsoftware.j2meloader.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.ListIterator;

import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.woesss.j2me.jar.Descriptor;

public class AppUtils {
	private static final String TAG = AppUtils.class.getSimpleName();

	/** Preview images and per-card art are valid even before the first conversion. */
	private static boolean isFolderArtwork(String name) {
		return ".folder-previews".equals(name) || name.startsWith("pending_");
	}

	private static ArrayList<AppItem> getAppsList(@NonNull List<String> appFolders) {
		ArrayList<AppItem> apps = new ArrayList<>();
		File appsDir = new File(Config.getAppDir());
		for (String appFolderName : appFolders) {
			File appFolder = new File(appsDir, appFolderName);
			if (!appFolder.isDirectory()) {
				if (!appFolder.delete()) {
					Log.e(TAG, "getAppsList() failed delete file: " + appFolder);
				}
				continue;
			}
			File dex = new File(appFolder, Config.MIDLET_DEX_FILE);
			if (AdditionalGames.isManaged(appFolder)) {
				AdditionalGames.Engine engine = AdditionalGames.get(javax.microedition.util.ContextHolder.getAppContext());
				if (engine != null) {
					try { apps.add(engine.readInstalled(appFolder)); }
					catch (IOException error) { Log.w(TAG, "Cannot index additional game; keeping its files", error); }
				}
				continue;
			}
			if (!dex.isFile()) {
				if (!isFolderArtwork(appFolderName)) FileUtils.deleteDirectory(appFolder);
				continue;
			}
			try {
				AppItem item = getApp(appFolder);
				apps.add(item);
			} catch (Exception e) {
				Log.w(TAG, "getAppsList: ", e);
				FileUtils.deleteDirectory(appFolder);
			}
		}
		return apps;
	}

	private static AppItem getApp(File appDir) throws IOException {
		File mf = new File(appDir, Config.MIDLET_MANIFEST_FILE);
		Descriptor params = new Descriptor(mf, false);
		AppItem item = new AppItem(appDir.getName(), params.getName(),
				params.getVendor(),
				params.getVersion());
		File icon = new File(appDir, Config.MIDLET_ICON_FILE);
		if (icon.exists()) {
			item.setImagePathExt(Config.MIDLET_ICON_FILE);
		} else {
			String iconPath = Config.MIDLET_RES_DIR + '/' + params.getIcon();
			icon = new File(appDir, iconPath);
			if (icon.exists()) {
				item.setImagePathExt(iconPath);
			}
		}
		File cover = new File(appDir, Config.MIDLET_COVER_FILE);
		if (cover.exists()) {
			item.setCoverPathExt(Config.MIDLET_COVER_FILE);
		}
		if (new File(appDir, ru.playsoftware.j2meloader.applist.GameArtwork.USER_ICON).isFile())
			item.setImagePathExt(ru.playsoftware.j2meloader.applist.GameArtwork.USER_ICON);
		if (new File(appDir, ru.playsoftware.j2meloader.applist.GameArtwork.USER_COVER).isFile())
			item.setCoverPathExt(ru.playsoftware.j2meloader.applist.GameArtwork.USER_COVER);
		return item;
	}

	public static AppItem findApp(String name, String vendor, String uid) throws IOException {
		File appsDir = new File(Config.getAppDir());
		for (String appFolderName : appsDir.list()) {
			File appDir = new File(appsDir, appFolderName);
			if (!appDir.isDirectory()) {
				continue;
			}
			File dex = new File(appDir, Config.MIDLET_DEX_FILE);
			if (AdditionalGames.isManaged(appDir)) continue;
			if (!dex.isFile()) {
				if (!isFolderArtwork(appFolderName)) FileUtils.deleteDirectory(appDir);
				continue;
			}
			try {
				File mf = new File(appDir, Config.MIDLET_MANIFEST_FILE);
				Descriptor params = new Descriptor(mf, false);
				if((uid != null && params.getNokiaUID() != null && params.getNokiaUID().equalsIgnoreCase(uid)) ||
						(name != null && params.getName().equalsIgnoreCase(name) &&
						(vendor == null || params.getVendor().equalsIgnoreCase(vendor)))
				) {
					AppItem item = new AppItem(appDir.getName(), params.getName(),
							params.getVendor(),
							params.getVersion());
					return item;
				}
			} catch (Exception e) {
			}
		}
		return null;
	}

	public static void deleteApp(AppItem item) {
		File appDir = new File(item.getPathExt());
		FileUtils.deleteDirectory(appDir);
		File appSaveDir = new File(Config.getDataDir(), item.getPath());
		FileUtils.deleteDirectory(appSaveDir);
		File appConfigsDir = new File(Config.getConfigsDir(), item.getPath());
		FileUtils.deleteDirectory(appConfigsDir);
	}

	public static void updateDb(AppRepository appRepository, List<AppItem> items) {
		File tmp = new File(Config.getAppDir(), ".tmp");
		if (tmp.exists()) {
			// TODO: 30.07.2021 incomplete installation - maybe can continue?
			FileUtils.deleteDirectory(tmp);
		}
		String[] appFolders = new File(Config.getAppDir()).list();
		// An unreadable volume is not evidence that the installed games were removed.
		if (appFolders == null) return;
		if (appFolders.length == 0) {
			ArrayList<AppItem> missingPreparedApps = new ArrayList<>();
			for (AppItem item : items) {
				if ("ready".equals(item.getPreparationState())) {
					missingPreparedApps.add(item);
				}
			}
			if (!missingPreparedApps.isEmpty()) {
				appRepository.delete(missingPreparedApps);
			}
			return;
		}
		List<String> appFoldersList = new ArrayList<>(Arrays.asList(appFolders));
		// Delete invalid app items from db
		ListIterator<AppItem> iterator = items.listIterator(items.size());
		while (iterator.hasPrevious()) {
			AppItem item = iterator.previous();
			if (!"ready".equals(item.getPreparationState())) {
				iterator.remove();
				continue;
			}
			if (appFoldersList.remove(item.getPath())) {
				ru.playsoftware.j2meloader.catalog.JskyPackages.indexExisting(new File(item.getPathExt()));
				iterator.remove();
			}
		}
		if (items.size() > 0) {
			appRepository.delete(items);
		}
		if (appFoldersList.size() > 0) {
			appRepository.insert(getAppsList(appFoldersList));
		}
	}

	public static Bitmap getIconBitmap(AppItem appItem) {
		String file = appItem.getImagePathExt();
		if (file == null) {
			return null;
		}
		return BitmapFactory.decodeFile(file);
	}
}
