/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** The three regions of the E-23 Plus Mark II are installed together as one machine. */
public final class BrickSet {
    public static final String MACHINE = "brke23p2";
    private static final String[] NAMES = {"brke23p2.bin", "e23plusmarkii96in1.srom", "brke23p2.svg"};
    private static final int[] MAX_BYTES = {4096, 640, 2 * 1024 * 1024};

    private BrickSet() {}

    private static final LcdMachineSet REGIONS = new LcdMachineSet("Brick Game", NAMES, MAX_BYTES);
    public static boolean recognizes(ZipFile zip) { return REGIONS.recognizes(zip); }
    public static String normalize(File source) throws IOException { return REGIONS.normalize(source); }
}
