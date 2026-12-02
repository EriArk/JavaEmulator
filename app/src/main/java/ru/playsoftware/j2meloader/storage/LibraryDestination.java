/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.system.Os;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.UUID;

final class LibraryDestination {
    private LibraryDestination() {}

    // A mounted or canWrite() directory alone does not guarantee usable game storage.
    static boolean usable(File directory) {
        if (directory == null) return false;
        try {
            return Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(directory))
                    && probe(directory);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean probe(File directory) {
        File scratch = new File(directory, ".abyss-probe-" + UUID.randomUUID());
        File first = new File(scratch, "save"), second = new File(scratch, "renamed");
        if (!directory.isDirectory() || !scratch.mkdir()) return false;
        try {
            try (RandomAccessFile file = new RandomAccessFile(first, "rw")) {
                file.setLength(4096);
                file.seek(2048);
                file.writeInt(0x41425953);
                file.getFD().sync();
            }
            if (!first.renameTo(second)) return false;
            try (RandomAccessFile file = new RandomAccessFile(second, "r")) {
                ByteBuffer bytes = file.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, 4096);
                if (bytes.getInt(2048) != 0x41425953) return false;
            }
            return second.delete() && scratch.delete();
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            first.delete();
            second.delete();
            scratch.delete();
        }
    }

    // A provider descriptor may point at a private FUSE alias, or even a pipe.
    // Accept a directory only after the provider and ordinary file APIs see the same bytes.
    static File selected(Context context, Uri tree, File volumeRoot) throws Exception {
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        String name = "abyss-check-" + UUID.randomUUID() + ".tmp";
        Uri child = DocumentsContract.createDocument(context.getContentResolver(), parent, "application/octet-stream", name);
        if (child == null) throw new IOException("Android could not create a file in this folder.");
        try (ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(child, "rw")) {
            if (fd == null) throw new IOException("Android could not reopen the test file.");
            File file = new File(Os.readlink("/proc/self/fd/" + fd.getFd()));
            File candidate = file.getParentFile();
            String id = DocumentsContract.getTreeDocumentId(tree);
            // ExternalStorageProvider may open the same file under /mnt/user rather than
            // its public mount. The document ID supplies a candidate, never proof of access.
            if (file.getName().equals(name) && matches(context, child, candidate, name, volumeRoot))
                return candidate.getCanonicalFile();
            if ("com.android.externalstorage.documents".equals(tree.getAuthority()) && id.contains(":")) {
                candidate = new File(volumeRoot, id.substring(id.indexOf(':') + 1));
                if (matches(context, child, candidate, name, volumeRoot)) return candidate.getCanonicalFile();
            }
            throw new IOException("Android does not provide game engines with writable file access to this folder. Choose another folder or the shared AbyssME folder.");
        } finally {
            if (!DocumentsContract.deleteDocument(context.getContentResolver(), child))
                throw new IOException("Android could not remove the test file from this folder.");
        }
    }

    private static boolean candidateAvailable(File dir, File root) throws IOException {
        return dir != null && dir.getCanonicalFile().toPath().startsWith(root.getCanonicalFile().toPath());
    }

    private static boolean matches(Context context, Uri child, File dir, String name, File root) {
        try {
            if (!candidateAvailable(dir, root)) return false;
            File file = new File(dir, name);
            if (!file.isFile()) return false;
            byte[] nonce = new byte[16];
            new java.security.SecureRandom().nextBytes(nonce);
            try (java.io.OutputStream out = context.getContentResolver().openOutputStream(child, "wt")) {
                out.write(nonce);
            }
            try (RandomAccessFile direct = new RandomAccessFile(file, "rw")) {
                byte[] seen = new byte[nonce.length];
                direct.readFully(seen);
                if (!java.util.Arrays.equals(seen, nonce)) return false;
                direct.seek(0);
                direct.write(37);
                direct.getFD().sync();
            }
            try (java.io.InputStream in = context.getContentResolver().openInputStream(child)) {
                return in.read() == 37 && probe(dir);
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
