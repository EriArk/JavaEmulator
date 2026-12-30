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

import android.app.Application;
import android.net.Uri;
import android.util.Log;

import com.android.dx.command.dexer.Main;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.io.inputstream.ZipInputStream;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;

import io.reactivex.Single;
import io.reactivex.SingleEmitter;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.LibraryImporter;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.SourceHints;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.ConverterException;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.jar.Descriptor;

public class AppInstaller {
	private static final String TAG = AppInstaller.class.getSimpleName();
	static final int STATUS_OLDEST = -1;
	static final int STATUS_EQUAL = 0;
	static final int STATUS_NEWEST = 1;
	static final int STATUS_NEW = 2;
	static final int STATUS_UNMATCHED = 3;
	static final int STATUS_NEED_JAD = 4;
	static final int STATUS_SUCCESS = 5;
	static final int STATUS_ARCHIVE_CHOICE = 6;
	static final int STATUS_EXISTING_CHOICES = 7;
	static final int STATUS_REUSED = 8;
	static final int STATUS_ADDITIONAL_GAME = 9;
	static final int STATUS_CONFLICT = 10;
	static final int STATUS_UNSUPPORTED = 11;

	private final int id;
	private final Application context;
	private final AppRepository appRepository;
	private final File cacheDir;
	private final boolean folderInstall;

	private Uri uri;
	private Descriptor manifest;
    private Descriptor dojaJam;
    private File dojaSeed;
	private Descriptor newDesc;
	private String appDirName;
	private File targetDir;
	private File srcJar;
	private File tmpDir;
	private AppItem currentApp;
	private File srcFile;
	private File archiveSource;
	private List<String> archiveEntries;
	private String selectedArchiveEntry;
	private String sourceName;
	private List<AppItem> existingChoices = java.util.Collections.emptyList();
	private String incomingHash, incomingFingerprint;
	private boolean separateCopy;
	private FolderInstaller.Duplicate approvedDuplicate;

	AppInstaller(Uri uri, Application context, AppRepository appRepository) {
		this(uri, context, appRepository, null);
	}

	AppInstaller(Uri uri, Application context, AppRepository appRepository, File folderCache) {
		id = -1;
		this.appRepository = appRepository;
		this.uri = uri;
		this.context = context;
		folderInstall = folderCache != null;
		cacheDir = folderInstall ? folderCache : new File(context.getCacheDir(), "installer");
	}

	public AppInstaller(int id, Application context, AppRepository appRepository) {
		this.id = id;
		folderInstall = false;
		this.context = context;
		this.appRepository = appRepository;
		this.cacheDir = new File(context.getCacheDir(), "installer");
	}

	Descriptor getNewDescriptor() {
		return newDesc;
	}

	String getCurrentVersion() {
		return currentApp.getVersion();
	}

	Descriptor getManifest() {
		return manifest;
	}

	/** Load and check app info from source */
	void loadInfo(SingleEmitter<Integer> emitter) throws IOException, ConverterException {
		if (id != -1) {
			currentApp = appRepository.get(id);
			sourceName = SourceHints.read(new File(currentApp.getPathExt()));
			srcJar = new File(currentApp.getPathExt(), Config.MIDLET_RES_FILE);
			newDesc = new Descriptor(new File(currentApp.getPathExt(), Config.MIDLET_MANIFEST_FILE), false);
			appDirName = currentApp.getPath();
			targetDir = new File(Config.getAppDir(), appDirName);
			emitter.onSuccess(STATUS_EQUAL);
			return;
		}
		sourceName = SourceHints.fromUri(context, uri);
		boolean isLocal;
		boolean isContentUri = uri.getScheme().equals("content");
		if ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) {
			downloadJad();
			isLocal = false;
		} else {
			srcFile = FileUtils.getFileForUri(context, uri);
			isLocal = true;
		}

		String name = srcFile.getName();
		String lowerName = name.toLowerCase(Locale.US);
		if (lowerName.endsWith(".zip") || lowerName.endsWith(".7z")) {
			int status = openArchive();
			if (status != STATUS_NEW) {
				emitter.onSuccess(status);
				return;
			}
			name = srcFile.getName();
		}

		if (ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE && name.toLowerCase(Locale.ROOT).endsWith(".jam")) {
            dojaJam = ru.playsoftware.j2meloader.catalog.DojaPackages.readJam(srcFile);
            newDesc = dojaJam;
            String leaf = Uri.parse(newDesc.getJarUrl()).getLastPathSegment();
            if (leaf == null || leaf.contains("/") || leaf.contains("\\") || !leaf.toLowerCase(Locale.ROOT).endsWith(".jar"))
                throw new IOException("Select the matching DoJa JAR");
            File sibling = new File(srcFile.getParentFile(), leaf);
            String seedName = leaf.substring(0,leaf.length()-4) + ".sp";
            if (isContentUri) {
                Uri seed = ru.playsoftware.j2meloader.catalog.DojaPackages.sibling(context,uri,seedName);
                if (seed != null) {
                    dojaSeed = new File(cacheDir,"doja-seed.sp");
                    try (InputStream in = context.getContentResolver().openInputStream(seed)) {
                        if (in != null) java.nio.file.Files.copy(in,dojaSeed.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                Uri jar = ru.playsoftware.j2meloader.catalog.DojaPackages.sibling(context,uri,leaf);
                if (jar != null) {
                    srcJar = FileUtils.getFileForUri(context,jar);
                    manifest = loadManifest(srcJar);
                }
            } else dojaSeed = new File(srcFile.getParentFile(),seedName);
            if (!isContentUri && sibling.isFile()) {
                srcJar = sibling;
                manifest = loadManifest(sibling);
            } else if (srcJar == null) {
                emitter.onSuccess(STATUS_NEED_JAD);
                return;
            }
        } else if (name.toLowerCase().endsWith(".jad")) {
			newDesc = new Descriptor(srcFile, true);
			String url = newDesc.getJarUrl();
			if (url == null) {
				throw new ConverterException("Jad not have " + Descriptor.MIDLET_JAR_URL);
			}
			Uri uri = Uri.parse(url);
			String scheme = uri.getScheme();
			String host = uri.getHost();
			if (isLocal && scheme == null && host == null) {
				if (isContentUri && !FileUtils.isExternalStorageLegacy()) {
					emitter.onSuccess(STATUS_NEED_JAD);
					return;
				} else if (!checkJarFile(srcFile)) {
					emitter.onSuccess(STATUS_UNMATCHED);
					return;
				}
			}
		} else if (name.toLowerCase().endsWith(".kjx")) {
			// Load kjx file
			parseKjx();
		} else {
			srcJar = srcFile;
			newDesc = loadManifest(srcFile);
		}
		int result = checkDescriptor();
		emitter.onSuccess(result);
	}

	Single<Integer> updateInfo(Uri jarUri) {
		return Single.create(emitter -> {
			srcJar = FileUtils.getFileForUri(context, jarUri);
			sourceName = SourceHints.fromUri(context, jarUri);
			manifest = loadManifest(srcJar);
			if (!manifest.equals(newDesc)) {
				emitter.onSuccess(STATUS_UNMATCHED);
				return;
			}
			int result = checkDescriptor();
			emitter.onSuccess(result);
		});
	}

	Single<Integer> useJarManifest() {
		return Single.create(emitter -> {
			if (srcJar == null || manifest == null) {
				throw new IOException("No JAR selected");
			}
			// Keep the original source identity and staged JAR; only discard the mismatched JAD.
			newDesc = manifest;
			emitter.onSuccess(checkDescriptor());
		});
	}

	List<String> getArchiveEntries() {
		return archiveEntries == null ? java.util.Collections.emptyList() : archiveEntries;
	}

	Single<Integer> selectArchiveEntry(String entryName) {
		return Single.create(emitter -> {
			resolveArchive(archiveSource, entryName);
			if (GameArchive.mophun(entryName)) {
				emitter.onSuccess(STATUS_ADDITIONAL_GAME);
				return;
			}
			if (isKjx(entryName)) parseKjx();
			else newDesc = loadManifest(srcJar);
			emitter.onSuccess(checkDescriptor());
		});
	}

	private int openArchive() throws IOException {
		archiveSource = srcFile;
		archiveEntries = GameArchive.list(srcFile);
		if (archiveEntries.size() > 1) return STATUS_ARCHIVE_CHOICE;
		String entry = archiveEntries.get(0);
		if (folderInstall && GameArchive.mophun(entry)) return STATUS_ADDITIONAL_GAME;
		resolveArchive(srcFile, entry);
		return GameArchive.mophun(srcFile.getName()) ? STATUS_ADDITIONAL_GAME : STATUS_NEW;
	}

	/** Only the worker's private snapshot can supply bytes. Never resolve a descriptor URL here. */
	int loadFolder(File source, String name, Descriptor jad) throws IOException {
		srcFile = source;
		sourceName = SourceHints.fileName(name);
		if (source.getName().endsWith(".zip") || source.getName().endsWith(".7z")) {
			int status = openArchive();
			if (status != STATUS_NEW) return status;
		}
		if (isKjx(srcFile.getName())) {
			if (!ru.playsoftware.j2meloader.BuildConfig.EZPLUS_PROBE) return STATUS_UNSUPPORTED;
			parseKjx();
		} else {
			srcJar = srcFile;
			newDesc = loadManifest(srcJar);
			if (jad != null) {
				manifest = newDesc;
				newDesc = jad;
			}
		}
		return newDesc == null ? STATUS_NEED_JAD : STATUS_NEW;
	}

	private void resolveArchive(File archive, String entryName) throws IOException {
		if (!cacheDir.exists() && !cacheDir.mkdirs()) throw new IOException("Can't create installer cache");
		boolean mophun = GameArchive.mophun(entryName);
		File output = new File(cacheDir, mophun ? "archive-game.mpn" : isKjx(entryName) ? "archive-game.kjx" : "archive-game.jar");
		GameArchive.extract(archive, entryName, output);
		dojaJam = null;
        dojaSeed = null;
        if (!mophun && ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE
                && entryName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            String stem = entryName.substring(0,entryName.length()-4);
            File jam = new File(cacheDir,"archive-descriptor.jam");
            if (GameArchive.companion(archive,stem+".jam",jam,1024*1024)) {
                dojaJam = ru.playsoftware.j2meloader.catalog.DojaPackages.readJam(jam);
                File seed = new File(cacheDir,"archive-seed.sp");
                if (GameArchive.companion(archive,stem+".sp",seed,64L*1024*1024)) dojaSeed = seed;
            }
        }
        selectedArchiveEntry = entryName;
		srcFile = output;
		srcJar = mophun ? null : output;
		sourceName = mophun ? GameArchive.leaf(entryName) : SourceHints.fileName(entryName);
	}

	String getSourceName() { return sourceName; }

	Single<Integer> installAdditional() {
		return Single.fromCallable(() -> {
			try {
				ru.playsoftware.j2meloader.catalog.AdditionalGames.Engine engine =
						ru.playsoftware.j2meloader.catalog.AdditionalGames.get(context);
				if (engine == null) throw new IOException("Mophun is not available in this build");
				currentApp = engine.installArchiveGame(context, new File(Config.getEmulatorDir()),
						srcFile, sourceName, uri, selectedArchiveEntry, archiveEntries.size() == 1);
				return STATUS_SUCCESS;
			} finally {
				clearCache();
				deleteTemp();
			}
		});
	}

    private static boolean isKjx(String name) {
        return ru.playsoftware.j2meloader.catalog.EzplusPackages.isKjx(name);
    }

    private void parseKjx() throws IOException {
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) throw new IOException("Cannot create installer cache");
        File payload = new File(cacheDir, "carrier-game.jar");
        newDesc = KjxPackage.extract(srcFile, payload);
        srcJar = payload;
        manifest = null;
    }

	private void downloadJad() throws ConverterException {
		if (!cacheDir.exists() && !cacheDir.mkdirs()) {
			throw new ConverterException("Can't create cache dir");
		}
		srcFile = new File(cacheDir, "tmp.jad");
		String url = uri.toString();
		Log.d(TAG, "Downloading " + url);
		Exception exception;
		HttpURLConnection connection = null;
		try {
			connection = (HttpURLConnection) new URL(url).openConnection();
			connection.setInstanceFollowRedirects(true);
			connection.setReadTimeout(3 * 60 * 1000);
			connection.setConnectTimeout(15000);
			int code = connection.getResponseCode();
			if (code == HttpURLConnection.HTTP_MOVED_PERM
					|| code == HttpURLConnection.HTTP_MOVED_TEMP) {
				String urlStr = connection.getHeaderField("Location");
				connection.disconnect();
				connection = (HttpURLConnection) new URL(urlStr).openConnection();
				connection.setInstanceFollowRedirects(true);
				connection.setReadTimeout(3 * 60 * 1000);
				connection.setConnectTimeout(15000);
			}
			try (InputStream inputStream = connection.getInputStream();
				 OutputStream outputStream = new FileOutputStream(srcFile)) {
				byte[] buffer = new byte[2048];
				int length;
				while ((length = inputStream.read(buffer)) > 0) {
					outputStream.write(buffer, 0, length);
				}
			}
			connection.disconnect();
			Log.d(TAG, "Download complete");
			return;
		} catch (MalformedURLException e) {
			exception = e;
		} catch (FileNotFoundException e) {
			exception = e;
		} catch (IOException e) {
			exception = e;
		} finally {
			if (connection != null) {
				connection.disconnect();
			}
		}
		deleteTemp();
		throw new ConverterException("Can't download jad", exception);
	}

	/** Install app */
	void install(SingleEmitter<Integer> emitter) throws ConverterException, IOException {
		if(!existingChoices.isEmpty() && !separateCopy)
			throw new IOException("Choose an existing game or install separately first.");
		if (!cacheDir.exists() && !cacheDir.mkdirs()) {
			throw new ConverterException("Can't create cache dir");
		}
		if (srcJar == null) {
			srcJar = new File(cacheDir, "tmp.jar");
			sourceName = SourceHints.fromUri(context, Uri.parse(newDesc.getJarUrl()));
			downloadJar();
			manifest = loadManifest(srcJar);
			if (!manifest.equals(newDesc)) {
				emitter.onSuccess(STATUS_UNMATCHED);
				return;
			}
			int resolved=checkDescriptor();
			if(resolved==STATUS_EXISTING_CHOICES || resolved==STATUS_REUSED) {
				emitter.onSuccess(resolved);
				return;
			}
		}
		int status = installPrepared();
		clearCache();
		deleteTemp();
		emitter.onSuccess(status);
	}

	/** Synchronous conversion of a resolved local JAR. No picker or network fallback. */
	int installPrepared() throws IOException, ConverterException {
		if (srcJar == null || targetDir == null || (!existingChoices.isEmpty() && !separateCopy))
			throw new IOException("Unresolved installation");
		// Startup reconciles everything in converted/. Keep in-flight output beside that directory.
		File apps = targetDir.getParentFile();
		Files.createDirectories(apps.toPath());
		tmpDir = Files.createTempDirectory(apps.getParentFile().toPath(), ".install-").toFile();
		try {
			Main.main(new String[]{"--no-optimize", "--core-library",
					"--output=" + tmpDir + Config.MIDLET_DEX_FILE,
					srcJar.getAbsolutePath()});
		} catch (Throwable e) {
			throw new ConverterException("Dexing error", e);
		}
		if (new File(tmpDir, Config.MIDLET_DEX_FILE).length() == 0)
			throw new ConverterException("No converted classes");
		if (manifest != null) {
			manifest.merge(newDesc);
			newDesc = manifest;
		}
		File resJar = new File(tmpDir, Config.MIDLET_RES_FILE);
		Files.copy(srcJar.toPath(), resJar.toPath());
		try {
			GameArtwork.refresh(tmpDir, newDesc.getIcon());
		} catch (IOException | RuntimeException e) {
			Log.w(TAG, "Can't extract artwork", e);
		}
		File seedTarget = new File(tmpDir,"doja-seed.sp");
        if (dojaSeed != null && dojaSeed.isFile()) FileUtils.copyFileUsingChannel(dojaSeed,seedTarget);
        else java.nio.file.Files.deleteIfExists(seedTarget.toPath());
        ru.playsoftware.j2meloader.catalog.DojaPackages.mark(tmpDir, newDesc);
        ru.playsoftware.j2meloader.catalog.EzplusPackages.mark(tmpDir, newDesc);
		ru.playsoftware.j2meloader.catalog.JskyPackages.index(tmpDir, newDesc);
		newDesc.writeTo(new File(tmpDir, Config.MIDLET_MANIFEST_FILE));
		SourceHints.write(tmpDir, sourceName);
		String hash = SourceIdentity.sha256(resJar);
		synchronized (LibraryImporter.class) {
			if (folderInstall) {
				// A second import, a rescan or removal may have completed while dx was running.
				if (!hash.equals(incomingHash) || !apps.equals(new File(Config.getAppDir()))) return STATUS_CONFLICT;
				AppItem before = currentApp;
				File destination = targetDir;
				int status = checkFolder(approvedDuplicate);
				if (status != STATUS_NEW) return status;
				if (!destination.equals(targetDir) || (before == null ? currentApp != null
						: currentApp == null || before.getId() != currentApp.getId())) return STATUS_CONFLICT;
			} else if (currentApp == null ? targetDir.exists()
					: "indexed".equals(currentApp.getPreparationState()) && hasPreparedFiles(currentApp)) {
				throw new IOException("The library changed. Open the game file again.");
			}
			return publish(hash);
		}
	}

	private int publish(String hash) throws IOException, ConverterException {
		if (currentApp != null) GameArtwork.preserveUserArt(new File(currentApp.getPathExt()), tmpDir);
		String name = newDesc.getName();
		AppItem app = new AppItem(appDirName, name, newDesc.getVendor(), newDesc.getVersion());
		if (uri != null) {
			app.setSourceUri(uri.toString());
			app.setSourceKey(sourceKey());
		}
		app.setSourceHash(hash);
		GameArtwork.applyPaths(app, tmpDir);
		if (!folderInstall) {
			FileUtils.deleteDirectory(targetDir);
			if (!tmpDir.renameTo(targetDir)) {
				throw new ConverterException("Can't move '" + tmpDir + "' to '" + targetDir + "'");
			}
			tmpDir = null;
		}
		if (currentApp != null) {
			app.setId(currentApp.getId());
			if (!"indexed".equals(currentApp.getPreparationState())
					|| folderInstall && appRepository.isFolderTitleCustom(currentApp)) {
				app.setTitle(currentApp.getTitle());
			}
			app.setFavorite(currentApp.isFavorite());
			app.setLastPlayedAt(currentApp.getLastPlayedAt());
			app.setPlayCount(currentApp.getPlayCount());
			if (app.getSourceUri() == null) {
				app.setSourceUri(currentApp.getSourceUri());
				app.setSourceKey(currentApp.getSourceKey());
			}
			String path = currentApp.getPath();
			if (!folderInstall && !path.equals(appDirName)) {
				File rms = new File(Config.getDataDir(), path);
				if (rms.exists()) {
					File newRms = new File(Config.getDataDir(), appDirName);
					FileUtils.deleteDirectory(newRms);
					rms.renameTo(newRms);
				}
				File config = new File(Config.getConfigsDir(), path);
				if (config.exists()) {
					File newConfig = new File(Config.getConfigsDir(), appDirName);
					FileUtils.deleteDirectory(newConfig);
					config.renameTo(newConfig);
				}
				File appDir = new File(Config.getAppDir(), path);
				FileUtils.deleteDirectory(appDir);
			}
		}
		if (folderInstall) {
			FolderInstaller.publish(appRepository, app, tmpDir, targetDir);
			tmpDir = null;
		} else {
			appRepository.saveInstalled(app);
		}
		currentApp = app;
		return STATUS_SUCCESS;
	}


	private Descriptor loadManifest(File jar) throws IOException {
		if (ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE && dojaJam != null)
            return ru.playsoftware.j2meloader.catalog.DojaPackages.fromJar(jar, dojaJam);
		try (ZipFile zip = new ZipFile(jar)) {
			FileHeader manifest = zip.getFileHeader(JarFile.MANIFEST_NAME);
			if (manifest == null) {
				if (ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE) {
					Descriptor carrier = ru.playsoftware.j2meloader.catalog.DojaPackages.fromJar(jar, null);
					if (carrier != null) return carrier;
				}
				throw new IOException("JAR lacks " + JarFile.MANIFEST_NAME);
			}
			try (ZipInputStream is = zip.getInputStream(manifest)) {
				ByteArrayOutputStream baos = new ByteArrayOutputStream(20480);
				byte[] buf = new byte[4096];
				int read;
				while ((read = is.read(buf)) != -1) {
					if (folderInstall && baos.size() + read > 1024 * 1024)
						throw new IOException("JAR manifest exceeds 1 MiB");
					baos.write(buf, 0, read);
				}
				try {
					return new Descriptor(baos.toString(), false);
				} catch (IOException invalid) {
					if (ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE) {
						Descriptor carrier = ru.playsoftware.j2meloader.catalog.DojaPackages.fromJar(jar, null);
						if (carrier != null) return carrier;
					}
					throw invalid;
				}
			}
		}
	}

	/** return true if JAR exists and matches JAD **/
	private boolean checkJarFile(File jad) throws IOException, ConverterException {
		File dir = jad.getParentFile();
		String jarUrl = newDesc.getJarUrl();
		File jar = new File(dir, jarUrl);
		if (!jar.exists()) {
			String name = jad.getName();
			jar = new File(dir, name.substring(0, name.length() - 4) + ".jar");
			if (!jar.exists()) {
				throw new ConverterException("Jar-file not found for url: " + jarUrl);
			}
		}
		srcJar = jar;
		sourceName = SourceHints.fileName(jar.getName());
		manifest = loadManifest(jar);
		return manifest.equals(newDesc);
	}

	int checkDescriptor() throws IOException {
		String name = newDesc.getName();
		String sourceKey = sourceKey();
		currentApp = sourceKey == null ? null : appRepository.getBySourceKey(sourceKey);
		if (folderInstall && selectedArchiveEntry != null) {
			// The scanner knows only the outer document. Installed archives also identify the entry.
			AppItem outer = appRepository.getBySourceKey(SourceIdentity.key(uri));
			if (outer != null && currentApp != null && outer.getId() != currentApp.getId())
				return STATUS_CONFLICT;
			if (currentApp == null) currentApp = outer;
		}
		existingChoices = java.util.Collections.emptyList();
		separateCopy = false;
		if ((currentApp == null || folderInstall) && srcJar != null && sourceKey != null) {
			if (!folderInstall || incomingHash == null) incomingHash = SourceIdentity.sha256(srcJar);
			incomingFingerprint = ImportFingerprint.of(incomingHash, manifest, newDesc);
			if (currentApp != null && !"indexed".equals(currentApp.getPreparationState())) {
				// Interactive repair may return STATUS_NEW. A folder must never replace an installation.
				if (!"ready".equals(currentApp.getPreparationState()) || !matchesInstalled(currentApp))
					return STATUS_CONFLICT;
				return sameDescriptor(currentApp) ? STATUS_EQUAL : STATUS_CONFLICT;
			}
			AppItem remembered = appRepository.getSourceAlias(sourceKey, incomingFingerprint);
			if (folderInstall && remembered != null && !"ready".equals(remembered.getPreparationState()))
				return STATUS_CONFLICT;
			if (matchesInstalled(remembered)) {
				if (currentApp != null) return STATUS_EXISTING_CHOICES;
				currentApp = remembered;
				if (!folderInstall) {
					clearCache();
					deleteTemp();
				}
				return STATUS_REUSED;
			}
			if (folderInstall && remembered != null) return STATUS_CONFLICT;
			existingChoices = new ArrayList<>();
			for (AppItem item : appRepository.getBySourceHash(incomingHash)) {
				if (folderInstall && "detached".equals(item.getPreparationState())) continue;
				if (matchesInstalled(item)) existingChoices.add(item);
				else if (folderInstall && !"indexed".equals(item.getPreparationState())) return STATUS_CONFLICT;
			}
			if (!existingChoices.isEmpty()) return STATUS_EXISTING_CHOICES;
			if (folderInstall) {
				AppItem named = appRepository.get(name, newDesc.getVendor());
				if (named != null && "ready".equals(named.getPreparationState())) return STATUS_CONFLICT;
			}
		}
		if (currentApp == null) {
			generatePathName(name.replaceAll(FileUtils.ILLEGAL_FILENAME_CHARS, "").trim());
			if (folderInstall && (appRepository.getByPath(appDirName) != null
					|| new File(Config.getDataDir(), appDirName).exists()
					|| new File(Config.getConfigsDir(), appDirName).exists())) return STATUS_CONFLICT;
			return STATUS_NEW;
		}
		appDirName = currentApp.getPath();
		targetDir = new File(Config.getAppDir(), appDirName);
		if (folderInstall) {
			return FolderInstaller.canPromote(targetDir) ? STATUS_NEW : STATUS_CONFLICT;
		}
		int versionStatus = newDesc.compareVersion(currentApp.getVersion());
		// A completed catalog row can survive an interrupted write of its prepared files.
		// Reimport the supplied source in place; conversion preserves RMS and settings.
		if (srcJar != null && !hasPreparedFiles(currentApp)) {
			return STATUS_NEW;
		}
		if (versionStatus == STATUS_EQUAL && srcJar != null && currentApp.getSourceHash() != null) {
			try {
				String sourceHash = SourceIdentity.sha256(srcJar);
				if (!currentApp.getSourceHash().equals(sourceHash)) {
					return STATUS_NEWEST;
				}
				if (!sourceHash.equals(SourceIdentity.sha256(
						new File(targetDir, Config.MIDLET_RES_FILE)))) {
					return STATUS_NEW;
				}
			} catch (IOException e) {
				Log.w(TAG, "Unable to compare source hash", e);
			}
		}
		return versionStatus;
	}

	List<AppItem> getExistingChoices() { return existingChoices; }

	String folderFingerprint() { return incomingFingerprint; }

	private boolean sameDescriptor(AppItem item) throws IOException {
		if (!newDesc.getVersion().equals(item.getVersion())) return false;
		Descriptor stored = new Descriptor(new File(item.getPathExt(), Config.MIDLET_MANIFEST_FILE), false);
		return incomingFingerprint.equals(ImportFingerprint.of(incomingHash, null, stored));
	}

	/** checkDescriptor already verified the installed JARs. An alias alone cannot authorize a copy. */
	boolean canSeparateFolderCopy() throws IOException {
		if (!folderInstall || currentApp == null || currentApp.getId() <= 0 || existingChoices.isEmpty()
				|| !"indexed".equals(currentApp.getPreparationState())
				|| !uri.toString().equals(currentApp.getSourceUri())
				|| !SourceIdentity.key(uri).equals(currentApp.getSourceKey())) return false;
		for (AppItem item : existingChoices) {
			if (!"ready".equals(item.getPreparationState()) || !sameDescriptor(item)) return false;
		}
		AppItem named = appRepository.get(newDesc.getName(), newDesc.getVendor());
		if (named != null && "ready".equals(named.getPreparationState())
				&& !incomingHash.equals(named.getSourceHash())) return false;
		return FolderInstaller.canPromote(new File(currentApp.getPathExt()));
	}

	/** Resolve again under the indexing lock after conversion, with the same one-item decision. */
	int checkFolder(FolderInstaller.Duplicate approved) throws IOException {
		int status = checkDescriptor();
		if (approved == null) return status;
		if (status != STATUS_EXISTING_CHOICES || !canSeparateFolderCopy()
				|| approved.id != currentApp.getId() || !approved.path.equals(currentApp.getPathExt())
				|| !approved.key.equals(currentApp.getSourceKey())
				|| !approved.fingerprint.equals(incomingFingerprint)) return STATUS_CONFLICT;
		// Another pending copy with a lower ID may have been approved first.
		if (existingChoices.stream().noneMatch(item -> approved.installedId == item.getId()
				&& approved.installedPath.equals(item.getPathExt()))) return STATUS_CONFLICT;
		approvedDuplicate = approved;
		separateCopy = true;
		appDirName = currentApp.getPath();
		targetDir = new File(Config.getAppDir(), appDirName);
		return STATUS_NEW;
	}

	private boolean hasPreparedFiles(AppItem item) {
		File directory = new File(item.getPathExt());
		File dex = new File(directory, Config.MIDLET_DEX_FILE);
		File jar = new File(directory, Config.MIDLET_RES_FILE);
		File descriptor = new File(directory, Config.MIDLET_MANIFEST_FILE);
		if (!dex.isFile() || dex.length() == 0 || !jar.isFile() || jar.length() == 0
				|| !descriptor.isFile() || descriptor.length() == 0) return false;
		try {
			Descriptor stored = new Descriptor(descriptor, false);
			return stored.getName() != null && stored.getAttrs().containsKey("MIDlet-1");
		} catch (IOException e) {
			Log.w(TAG, "Prepared descriptor needs reimport", e);
			return false;
		}
	}

	private boolean matchesInstalled(AppItem item) throws IOException {
		if (item == null || !incomingHash.equals(item.getSourceHash())
				|| "indexed".equals(item.getPreparationState()) || !hasPreparedFiles(item)) return false;
		File jar = new File(item.getPathExt(), Config.MIDLET_RES_FILE);
		return jar.isFile() && incomingHash.equals(SourceIdentity.sha256(jar));
	}

	Single<Integer> useExisting(int appId) {
		return Single.create(emitter -> {
			boolean offered = false;
			for (AppItem item : existingChoices) if (item.getId() == appId) offered = true;
			AppItem chosen = appRepository.get(appId);
			if (!offered || !matchesInstalled(chosen) || !incomingHash.equals(SourceIdentity.sha256(srcJar)))
				throw new IOException("The game file or library changed. Open the file again.");
			appRepository.rememberSourceAlias(sourceKey(), incomingFingerprint, chosen);
			currentApp = chosen;
			clearCache();
			deleteTemp();
			emitter.onSuccess(STATUS_REUSED);
		});
	}

	Single<Integer> installSeparately() {
		return Single.create(emitter -> {
			if (existingChoices.isEmpty() || appRepository.getBySourceKey(sourceKey()) != null)
				throw new IOException("The library changed. Open the file again.");
			currentApp = null;
			separateCopy = true;
			generatePathName(newDesc.getName().replaceAll(FileUtils.ILLEGAL_FILENAME_CHARS, "").trim());
			emitter.onSuccess(STATUS_NEW);
		});
	}

	private String sourceKey() {
		String key = SourceIdentity.key(uri);
		if (key != null && selectedArchiveEntry != null) {
			key += "#" + selectedArchiveEntry;
		}
		return key;
	}

	private void generatePathName(String name) {
		String appsDir = Config.getAppDir();
		File dir = new File(appsDir, name);
		for (int i = 1; dir.exists(); i++) {
			dir = new File(appsDir, name + "_" + i);
		}
		appDirName = dir.getName();
		targetDir = dir;
	}

	private void downloadJar() throws ConverterException {
		Uri jarUri = Uri.parse(newDesc.getJarUrl());
		if (jarUri.getScheme() == null) {
			String schemeOfJadSource = this.uri.getScheme();
			if ("http".equals(schemeOfJadSource) || "https".equals(schemeOfJadSource)) {
				List<String> pathSegments = uri.getPathSegments();
				StringBuilder path = new StringBuilder(pathSegments.get(0));
				for (int i = 1; i < pathSegments.size() - 1; i++) {
					path.append('/').append(pathSegments.get(i));
				}
				path.append('/').append(jarUri.getPath());
				jarUri = uri.buildUpon().path(path.toString()).build();
			} else {
				jarUri = jarUri.buildUpon().scheme("http").build();
			}
		}
		String url = jarUri.toString();
		Log.d(TAG, "Downloading " + url);
		Exception exception;
		HttpURLConnection connection = null;
		try {
			connection = (HttpURLConnection) new URL(url).openConnection();
			connection.setInstanceFollowRedirects(true);
			connection.setReadTimeout(3 * 60 * 1000);
			connection.setConnectTimeout(15000);
			int code = connection.getResponseCode();
			if (code == HttpURLConnection.HTTP_MOVED_PERM
					|| code == HttpURLConnection.HTTP_MOVED_TEMP) {
				String urlStr = connection.getHeaderField("Location");
				connection.disconnect();
				connection = (HttpURLConnection) new URL(urlStr).openConnection();
				connection.setInstanceFollowRedirects(true);
				connection.setReadTimeout(3 * 60 * 1000);
				connection.setConnectTimeout(15000);
			}
			try (InputStream inputStream = connection.getInputStream();
				 OutputStream outputStream = new FileOutputStream(srcJar)) {
				byte[] buffer = new byte[2048];
				int length;
				while ((length = inputStream.read(buffer)) > 0) {
					outputStream.write(buffer, 0, length);
				}
			}
			connection.disconnect();
			Log.d(TAG, "Download complete");
			return;
		} catch (MalformedURLException e) {
			exception = e;
		} catch (FileNotFoundException e) {
			exception = e;
		} catch (IOException e) {
			exception = e;
		} finally {
			if (connection != null) {
				connection.disconnect();
			}
		}
		deleteTemp();
		throw new ConverterException("Can't download jar", exception);
	}

	void deleteTemp() {
		if (tmpDir != null) {
			FileUtils.deleteDirectory(tmpDir);
		}
	}

	public String getJar() {
		return srcJar == null ? null : srcJar.getAbsolutePath();
	}

	void clearCache() {
		FileUtils.deleteDirectory(cacheDir);
	}

	String getIconPath() {
		return targetDir.getAbsolutePath() + Config.MIDLET_ICON_FILE;
	}

	public AppItem getExistsApp() {
		return currentApp;
	}
}
