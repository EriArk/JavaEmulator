// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Properties;

/** Optional phone players. The shared host is also built without either Java source set. */
final class Gp2xPhones {
    private Gp2xPhones() {}

    static boolean supports(String machine, boolean nokia, boolean ezx, boolean magx) {
        if ("maemo".equals(machine) || "meego".equals(machine)) return nokia;
        if ("motoezx".equals(machine)) return ezx;
        return "motomagx".equals(machine) && magx;
    }

    static Gp2xPlayer open(File cache, File card, Properties metadata, File saves) throws IOException {
        try {
            // Only the two fixed classes may be instantiated. No class name from imported metadata.
            switch (metadata.getProperty("machine", "")) {
                case "maemo":
                case "meego":
                    return Class.forName("io.github.eriark.abyssme.gp2x.NokiaPlayer")
                            .asSubclass(Gp2xPlayer.class)
                            .getDeclaredConstructor(File.class, Properties.class, File.class)
                            .newInstance(card, metadata, saves);
                case "motoezx":
                case "motomagx":
                    return Class.forName("io.github.eriark.abyssme.gp2x.MotoPortable")
                            .asSubclass(Gp2xPlayer.class)
                            .getDeclaredConstructor(File.class, File.class, Properties.class, File.class)
                            .newInstance(cache, card, metadata, saves);
                default:
                    throw new IOException("Choose a supported Nokia or Motorola phone");
            }
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof IOException) throw (IOException) cause;
            if (cause instanceof VirtualMachineError) throw (VirtualMachineError) cause;
            throw new IOException("Could not open the phone game", cause);
        } catch (ReflectiveOperationException | LinkageError error) {
            throw new IOException("The selected phone component is missing from this build", error);
        }
    }
}
