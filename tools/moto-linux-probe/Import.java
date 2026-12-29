// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;

/** Stage a private copy exactly where the two library importers expect to find it. */
public final class Import {
    static Properties install(String machine, File source, File stage) throws IOException {
        if (!stage.mkdir()) throw new IOException("Use a fresh directory");
        Properties meta = new Properties();
        meta.setProperty("machine", machine);
        Gp2xLibrary library;
        if (machine.equals("motoezx")) library = new MotoEzxLibrary();
        else if (machine.equals("motomagx")) library = new MotoMagxLibrary();
        else throw new IOException("Choose motoezx or motomagx");
        File copy = new File(stage, library.filename(meta));
        Files.copy(source.toPath(), copy.toPath());
        String id = library.inspect(null, copy, source.getName(), meta);
        meta.setProperty("id", id);
        return meta;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IOException("Supply model, input package and fresh directory");
        File stage = new File(args[2]);
        Properties meta = install(args[0], new File(args[1]), stage);
        File program = MotoProgram.create(new File(stage, "payload.zip"),meta,stage);
        Files.move(program.toPath(),new File(stage,"game.mot").toPath());
        System.out.println(meta);
    }
}
