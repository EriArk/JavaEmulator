/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.util.zip.ZipFile;

/** Each R-Zone cartridge has its own MCU and LCD segment mask. */
public enum RZoneCartridge {
    TOSHINDEN("rztoshden", "Battle Arena Toshinden", 464, "ml4"),
    BATMAN("rzbatfor", "Batman Forever", 456, "12_02.program", "12_02.melody"),
    INDY("rzindy500", "Indy 500", 475, "10_22");

    public final String machine, title;
    public final int width;
    public final LcdMachineSet regions;

    RZoneCartridge(String machine, String title, int width, String... roms) {
        this.machine = machine;
        this.title = title;
        this.width = width;
        String[] names = java.util.Arrays.copyOf(roms, roms.length + 1);
        names[roms.length] = machine + ".svg";
        int[] sizes = roms.length == 1 ? new int[]{4096, 2 * 1024 * 1024} : new int[]{4096, 256, 2 * 1024 * 1024};
        regions = new LcdMachineSet(title, names, sizes);
    }

    public static RZoneCartridge identify(ZipFile archive) {
        for (RZoneCartridge cartridge : values())
            if (cartridge.regions.recognizes(archive)) return cartridge;
        return null;
    }

    public static RZoneCartridge named(String machine) {
        for (RZoneCartridge cartridge : values())
            if (cartridge.machine.equals(machine)) return cartridge;
        return null;
    }
}
