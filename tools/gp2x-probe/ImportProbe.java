// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Runs the actual library selection code. Android storage and artwork are external to the probe. */
final class ImportProbe {
    public static void main(String[] args) throws IOException {
        String machine=args[0];
        Gp2xLibrary library;
        switch (machine) {
            case "wiz": library=new WizLibrary(); break;
            case "caanoo": library=new CaanooLibrary(); break;
            case "gp2x": library=new Gp2xLibrary(); break;
            default: throw new IllegalArgumentException(machine);
        }
        File card=new File(args[1]);
        Properties meta=new Properties();
        String id=library.inspect(null,card,card.getName(),meta);
        meta.setProperty("machine",machine);
        Path output=Path.of(args[2]).toAbsolutePath();
        File tmp=Gp2xProgram.create(card,meta,output.getParent().toFile());
        try { Files.move(tmp.toPath(),output); }
        finally { Files.deleteIfExists(tmp.toPath()); }
        System.out.println(machine+" "+id+" "+meta.getProperty("entry"));
    }
}
