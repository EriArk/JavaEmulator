// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class GuestChannels {
    private GuestChannels() {}

    static LocalSocket connect(Process process, File run, String name, long deadline) throws IOException {
        File socket = new File(run, name);
        // QEMU binds relative to its working directory. An adopted volume's UUID can
        // push Android's absolute path beyond the 107 usable bytes of sun_path.
        if (socket.getPath().getBytes(StandardCharsets.UTF_8).length <= 107)
            return connect(process, socket, deadline);
        try (ParcelFileDescriptor dir = ParcelFileDescriptor.open(run, ParcelFileDescriptor.MODE_READ_ONLY)) {
            return connect(process, new File("/proc/self/fd/" + dir.getFd(), name), deadline);
        }
    }

    private static LocalSocket connect(Process process, File socket, long deadline) throws IOException {
        LocalSocketAddress address = new LocalSocketAddress(socket.getPath(), LocalSocketAddress.Namespace.FILESYSTEM);
        IOException last = null;
        while (process.isAlive() && SystemClock.elapsedRealtime() < deadline) {
            LocalSocket channel = new LocalSocket();
            try {
                channel.connect(address);
                return channel;
            } catch (IOException e) {
                last = e;
                channel.close();
                SystemClock.sleep(25);
            }
        }
        String reason = process.isAlive() ? "timed out" : "engine exited with status " + process.exitValue();
        throw new IOException("Emulator " + socket.getName() + " connection failed (" + reason + ")", last);
    }
}
