/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2018 Nikita Shakarun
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

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import androidx.activity.result.contract.ActivityResultContract;

import com.nononsenseapps.filepicker.Utils;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;

import ru.playsoftware.j2meloader.config.Config;

public class FileUtils {

	private static final String TAG = FileUtils.class.getName();
	private static final String TEMP_JAR_NAME = "tmp.jar";
	private static final String TEMP_JAD_NAME = "tmp.jad";
	private static final String TEMP_KJX_NAME = "tmp.kjx";
	private static final int BUFFER_SIZE = 1024;
	public static final String ILLEGAL_FILENAME_CHARS = "[/\\\\:*?\"<>|]";

	public static void copyFiles(File src, File dst, FilenameFilter filter) {
		if (!dst.exists() && !dst.mkdirs()) {
			Log.e(TAG, "copyFiles() failed create dir: " + dst);
			return;
		}
		File[] list = src.listFiles(filter);
		if (list == null) {
			return;
		}
		for (File file : list) {
			File to = new File(dst, file.getName());
			if (file.isDirectory()) {
				copyFiles(src, to, filter);
			} else {
				try {
					copyFileUsingChannel(file, to);
				} catch (IOException e) {
					e.printStackTrace();
				}
			}
		}
	}

	public static void copyFileUsingChannel(File source, File dest) throws IOException {
		try (FileChannel sourceChannel = new FileInputStream(source).getChannel();
			 FileChannel destChannel = new FileOutputStream(dest).getChannel()) {
			destChannel.transferFrom(sourceChannel, 0, sourceChannel.size());
		}
	}

	public static boolean deleteDirectory(File dir) {
		if (dir.isDirectory()) {
			File[] listFiles = dir.listFiles();
			if (listFiles != null && listFiles.length != 0) {
				for (File file : listFiles) {
					deleteDirectory(file);
				}
			}
		}
		if (!dir.delete() && dir.exists()) {
			Log.w(TAG, "Can't delete file: " + dir);
			return false;
		}
		return true;
	}

	public static File getFileForUri(Context context, Uri uri) throws IOException {
		if ("file".equals(uri.getScheme())) {
			String path = uri.getPath();
			if (path != null) {
				File file = new File(path);
				if (file.exists()) {
					return file;
				}
			}
		}
		if ((context.getPackageName() + ".provider").equals(uri.getAuthority())) {
			try {
				File file = Utils.getFileForUri(uri);
				if (file.isFile()) {
					return file;
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		File tmpDir = new File(context.getCacheDir(), "installer");
		if (!tmpDir.exists() && !tmpDir.mkdirs()) {
			throw new IOException("Can't create directory: " + tmpDir);
		}
		File file;
		InputStream source = context.getContentResolver().openInputStream(uri);
		if (source == null) throw new IOException("Can't read data from uri: " + uri);
		try (java.io.BufferedInputStream in = new java.io.BufferedInputStream(source)) {
			byte[] buf = new byte[BUFFER_SIZE];
			in.mark(6);
			int prefix = 0, next;
			while (prefix < 6 && (next = in.read()) != -1) buf[prefix++] = (byte) next;
			in.reset();
			if (prefix == 0)
				throw new IOException("Can't read data from uri: " + uri);
			if (prefix >= 2 && buf[0] == 0x50 && buf[1] == 0x4B) {
				file = new File(tmpDir, TEMP_JAR_NAME);
			} else if (prefix == 6 && buf[0] == 0x37 && buf[1] == 0x7A && buf[2] == (byte) 0xBC
					&& buf[3] == (byte) 0xAF && buf[4] == 0x27 && buf[5] == 0x1C) {
				file = new File(tmpDir, "tmp.7z");
			} else if (prefix >= 3 && buf[0] == 'K' && buf[1] == 'J' && buf[2] == 'X') {
				file = new File(tmpDir, TEMP_KJX_NAME);
			} else {
				String hint = ru.playsoftware.j2meloader.catalog.SourceHints.fromUri(context, uri);
                file = new File(tmpDir, ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE && hint != null
                        && hint.toLowerCase(java.util.Locale.ROOT).endsWith(".jam") ? "tmp.jam" : TEMP_JAD_NAME);
			}
			try (OutputStream out = new FileOutputStream(file)) {
				int len;
				long total = 0;
				while ((len = in.read(buf)) > 0) {
					if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Import cancelled");
					total += len;
					if (total > 512L * 1024 * 1024) throw new IOException("Installer input exceeds 512 MB");
					out.write(buf, 0, len);
				}
			} catch (IOException failure) {
				java.nio.file.Files.deleteIfExists(file.toPath());
				throw failure;
			}
		}
		// JAR and ZIP share a signature. Inspect the copied container before naming it.
		if (TEMP_JAR_NAME.equals(file.getName())) {
			boolean midletJar;
			try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
				midletJar = zip.getEntry("META-INF/MANIFEST.MF") != null
                        || ru.playsoftware.j2meloader.BuildConfig.DOJA_PROBE && zip.stream().anyMatch(e -> e.getName().endsWith(".class"));
			}
			if (!midletJar) file = java.nio.file.Files.move(file.toPath(), new File(tmpDir, "tmp.zip").toPath(),
					java.nio.file.StandardCopyOption.REPLACE_EXISTING).toFile();
		}
		return file;
	}

	public static byte[] getBytes(File file) throws IOException {
		try (DataInputStream dis = new DataInputStream(new FileInputStream(file))) {
			byte[] b = new byte[(int) file.length()];
			dis.readFully(b);
			return b;
		}
	}

	public static void clearDirectory(File dir) {
		final File[] files = dir.listFiles();
		if (files == null) {
			return;
		}
		for (File file : files) {
			if (file.isDirectory()) {
				deleteDirectory(file);
			} else {
				//noinspection ResultOfMethodCallIgnored
				file.delete();
			}
		}
	}

	static void moveFiles(File src, File dst) {
		if (src.renameTo(dst)) return;
		File[] files = src.listFiles();
		if (files == null) {
			return;
		}
		if (!dst.mkdirs()) {
			Log.e(TAG, "moveFiles() can't create directory: " + dst);
		}
		for (File file : files) {
			File to = new File(dst, file.getName());
			if (file.isDirectory()) {
				moveFiles(file, to);
			} else if (!file.renameTo(to)) {
				try {
					copyFileUsingChannel(file, to);
					if (!file.delete()) {
						Log.e(TAG, "moveFiles() can't delete: " + file);
					}
				} catch (IOException e) {
					Log.e(TAG, "moveFiles() can't move [" + file + "] to [" + to + "]", e);
				}
			}
		}
		if (!src.delete()) {
			Log.e(TAG, "moveFiles() can't delete: " + src);
		}
	}

	public static String getText(String path) {
		try (DataInputStream dis = new DataInputStream(new FileInputStream(path))) {
			byte[] buf = new byte[dis.available()];
			dis.readFully(buf);
			return new String(buf);
		} catch (IOException e) {
			Log.e(TAG, "getText: " + path, e);
		}
		return "";
	}

	public static boolean initWorkDir(File dir) {
		if ((dir.isDirectory() || dir.mkdirs()) && dir.canWrite()) {
			//noinspection ResultOfMethodCallIgnored
			new File(dir, Config.SHADERS_DIR).mkdir();
			try {
				File nomedia = new File(dir, ".nomedia");
				//noinspection ResultOfMethodCallIgnored
				nomedia.createNewFile();
			} catch (Exception e) {
				e.printStackTrace();
			}
			return true;
		}
		return false;
	}

	public static boolean isExternalStorageLegacy() {
		return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Environment.isExternalStorageLegacy();
	}

	public static ActivityResultContract<String,Uri> getFilePicker() {
		if (isExternalStorageLegacy()) {
			return new PickFileResultContract();
		} else {
			return new SAFFileResultContract();
		}
	}
}
