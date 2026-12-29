#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Compile the checkout importers. No Android classes or RAR implementation required.
set -euo pipefail
: "${MOTO_JARS:?Set MOTO_JARS to the folder of verified host jars}"
classes=${1:?Supply a directory for the test classes}
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
host="$root/engines/gp2x/host/io/github/eriark/abyssme/gp2x"
catalog="$root/app/src/main/java/ru/playsoftware/j2meloader/catalog"
stubs=$(mktemp -d)
trap 'rm -rf -- "$stubs"' EXIT
cat >"$stubs/Context.java" <<'JAVA'
package android.content;
public class Context {}
JAVA
cat >"$stubs/Gp2xLibrary.java" <<'JAVA'
package io.github.eriark.abyssme.gp2x;
import android.content.Context;
import java.util.Properties;
import java.io.*;
abstract class Gp2xLibrary {
    Gp2xLibrary(String name) {}
    protected abstract int platformId(Properties info);
    protected abstract String platformName(Properties info);
    protected abstract String variant(Properties info);
    protected abstract String filename(Properties info);
    protected abstract int firstCardId();
    protected abstract String inspect(Context c, File input, String name, Properties info) throws IOException;
    protected void mergePackage(File stage, File target) throws IOException {}
    protected void updateImport(Properties existing, Properties info) {}
}
JAVA
cat >"$stubs/BadaPackage.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
public class BadaPackage {
    public static void unpack(java.io.File in, java.io.File out) { throw new UnsatisfiedLinkError(); }
}
JAVA
cat >"$stubs/SourceIdentity.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
import java.io.*;
import java.nio.file.Files;
import java.security.*;
public class SourceIdentity {
    public static String sha256(File file) throws IOException {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(Files.newInputStream(file.toPath()),hash)) {
                in.transferTo(OutputStream.nullOutputStream());
            }
            return String.format("%064x",new java.math.BigInteger(1,hash.digest()));
        } catch (NoSuchAlgorithmException failure) { throw new AssertionError(failure); }
    }
}
JAVA
cat >"$stubs/Canvas.java" <<'JAVA'
package javax.microedition.lcdui;
public class Canvas {
    public static final int KEY_UP=-1, KEY_DOWN=-2, KEY_LEFT=-3, KEY_RIGHT=-4,
        KEY_FIRE=-5, KEY_SOFT_LEFT=-6, KEY_SOFT_RIGHT=-7;
}
JAVA
cat >"$stubs/PlatformControls.java" <<'JAVA'
package ru.playsoftware.j2meloader.input;
public class PlatformControls { public static final int APP1=0x1201; }
JAVA
cat >"$stubs/ControllerInput.java" <<'JAVA'
package ru.playsoftware.j2meloader.input;
public class ControllerInput {
    public interface Sink { void press(int key); void release(int key); void repeat(int key); }
}
JAVA
cat >"$stubs/InputDevice.java" <<'JAVA'
package android.view;
public class InputDevice {
    public static final int KEYBOARD_TYPE_ALPHABETIC=2, SOURCE_GAMEPAD=0x401;
    public int getKeyboardType() { throw new AssertionError(); }
}
JAVA
cat >"$stubs/KeyEvent.java" <<'JAVA'
package android.view;
public class KeyEvent {
    public static final int ACTION_DOWN=0, ACTION_MULTIPLE=2, KEYCODE_DEL=67, KEYCODE_ENTER=66,
        KEYCODE_NUMPAD_ENTER=160, KEYCODE_ESCAPE=111, KEYCODE_SHIFT_LEFT=59, KEYCODE_CTRL_LEFT=113,
        KEYCODE_ALT_LEFT=57, KEYCODE_F1=131, KEYCODE_F12=142;
    public InputDevice getDevice() { throw new AssertionError(); }
    public int getAction() { throw new AssertionError(); }
    public int getKeyCode() { throw new AssertionError(); }
    public int getUnicodeChar(int meta) { throw new AssertionError(); }
    public boolean isFromSource(int source) { throw new AssertionError(); }
}
JAVA
mkdir -p "$classes"
javac --release 11 -classpath "$MOTO_JARS/*" -d "$classes" "$stubs"/*.java \
    "$catalog"/Moto{Ezx,Magx}Package.java "$host"/Moto{Ezx,Magx}Library.java \
    "$host"/Gp2x{LegacyCard,LegacyExt4,PhoneSaves,PhoneProgram}.java \
    "$host"/{Gp2xPlayer,Gp2xPhones,LinuxPhoneKeys}.java "$root"/engines/gp2x/motorola-portable/java/*.java "$here"/*.java
