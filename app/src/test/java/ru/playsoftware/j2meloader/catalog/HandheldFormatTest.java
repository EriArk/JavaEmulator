// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;

import static org.junit.Assert.*;

public class HandheldFormatTest {
    @Test public void handheldExtensionsFollowTheirOwnBuildGates() {
        check("cart.GK", 15, BuildConfig.GAMEKING_PROBE);
        check("cart.gm", 28, BuildConfig.GAMEKING_PROBE);
        check("cart.egpc", 29, BuildConfig.GAMEKING_PROBE);
        check("cart.MV", 37, BuildConfig.GAMEKING_PROBE);
        check("cart.tgc", 43, BuildConfig.GAMEKING_PROBE);
        check("cart.vsmile", 52, BuildConfig.GAMEKING_PROBE);
        check("cart.leapster", 53, BuildConfig.GAMEKING_PROBE);
        assertEquals(BuildConfig.BADA_PROBE, HandheldFormat.candidate("wave.OAP"));
    }

    @Test public void zodiacCanInspectPalmProgramsWithoutClaimingAllPalmFiles() {
        assertEquals(BuildConfig.PALM_PROBE || BuildConfig.ZODIAC_PROBE, HandheldFormat.candidate("demo.PRC"));
        assertEquals(BuildConfig.PALM_PROBE ? 16 : 0, HandheldFormat.platform("demo.PRC"));
        assertEquals(BuildConfig.PALM_PROBE, HandheldFormat.candidate("data.pdb"));
    }

    @Test public void vSmileChipFilesReachInspectionWithoutForcingTheShelf() {
        assertEquals(BuildConfig.GAMEKING_PROBE, HandheldFormat.candidate("cart.U3"));
        assertEquals(0, HandheldFormat.platform("cart.U3"));
        assertEquals(BuildConfig.GAMEKING_PROBE, HandheldFormat.candidate("cart.u1"));
        assertEquals(BuildConfig.GAMEKING_PROBE ? 28 : 0, HandheldFormat.platform("cart.u1"));
    }

    private static void check(String name, int shelf, boolean enabled) {
        assertEquals(name, enabled, HandheldFormat.candidate(name));
        assertEquals(name, enabled ? shelf : 0, HandheldFormat.platform(name));
    }
}
