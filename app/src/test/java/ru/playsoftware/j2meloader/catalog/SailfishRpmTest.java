// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import org.apache.commons.compress.archivers.cpio.CpioArchiveEntry;
import org.apache.commons.compress.archivers.cpio.CpioArchiveOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Properties;

import static org.junit.Assert.*;

public class SailfishRpmTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static void entry(CpioArchiveOutputStream out, String name, byte[] data) throws IOException {
        CpioArchiveEntry entry = new CpioArchiveEntry(name, data.length);
        out.putArchiveEntry(entry);
        out.write(data);
        out.closeArchiveEntry();
    }

    private File createPackage(int machine) throws IOException {
        File rpm = folder.newFile();
        try (DataOutputStream data = new DataOutputStream(new FileOutputStream(rpm))) {
            data.writeInt(0xedabeedb);
            data.write(new byte[92]);
            data.writeInt(0x8eade801);
            data.write(new byte[12]);
            data.writeInt(0x8eade801);
            data.writeInt(0);
            data.writeInt(1);
            data.writeInt(8);
            for (int field : new int[]{1022, 6, 0, 1}) data.writeInt(field);
            data.writeBytes("armv7hl\0");
            try (CpioArchiveOutputStream out = new CpioArchiveOutputStream(data)) {
                byte[] elf = Arrays.copyOf(new byte[]{127, 'E', 'L', 'F', 1, 1}, 52);
                elf[16] = 3;
                elf[18] = (byte)machine;
                entry(out, "usr/bin/orbit", elf);
                entry(out, "usr/share/applications/orbit.desktop",
                        "[Desktop Entry]\nName=Orbit\nExec=orbit --offline\n".getBytes(StandardCharsets.UTF_8));
                entry(out, "usr/share/orbit/qml/game.qml", ("import QtQuick 2.0\nWindow {\n" +
                        "contentOrientation: Qt.LandscapeOrientation\nItem { rotation: 90 }\n}").getBytes(StandardCharsets.UTF_8));
            }
        }
        return rpm;
    }

    @Test public void selectsNativeQtAndPreservesArguments() throws IOException {
        Properties info = new Properties();
        new SailfishRpm(createPackage(40)).install(folder.getRoot(), info, true);
        assertEquals("qt", info.getProperty("runtime"));
        assertEquals("/usr/bin/orbit\n--offline", info.getProperty("entry"));
        assertEquals("portrait-rotated", info.getProperty("qtDisplay"));
    }

    @Test public void requiresBothArmExecutableAndInstalledRuntime() throws IOException {
        reject(createPackage(3), true);
        reject(createPackage(40), false);
    }

    @Test public void rejectsTruncatedPayloadThenAcceptsValidFile() throws IOException {
        File rpm = createPackage(40);
        try (RandomAccessFile out = new RandomAccessFile(rpm, "rw")) { out.setLength(200); }
        reject(rpm, true);
        new SailfishRpm(createPackage(40)).install(folder.getRoot(), new Properties(), true);
    }

    private void reject(File rpm, boolean hasRuntime) {
        try {
            new SailfishRpm(rpm).install(folder.getRoot(), new Properties(), hasRuntime);
            fail("Expected import to fail");
        } catch (IOException expected) {
            // The install caller rolls back on IOException.
        }
    }
}
