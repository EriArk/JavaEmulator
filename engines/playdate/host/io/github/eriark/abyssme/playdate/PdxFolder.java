/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

import android.content.Context;
import androidx.documentfile.provider.DocumentFile;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class PdxFolder {
    static void pack(Context c,DocumentFile dir,String prefix,ZipOutputStream zip,Set<String> visited) throws IOException {
        if (!visited.add(dir.getUri().toString())) throw new IOException("Repeated folder in PDX");
        DocumentFile[] files=dir.listFiles();
        for (DocumentFile file:files) {
            String name=file.getName();
            if (name==null || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\"))
                throw new IOException("Invalid PDX filename");
            if (name.startsWith("._") || name.equals(".DS_Store") || name.equals("__MACOSX")) continue;
            if (file.isDirectory()) { pack(c,file,prefix+name+"/",zip,visited); continue; }
            zip.putNextEntry(new ZipEntry(prefix+name));
            try (InputStream in=c.getContentResolver().openInputStream(file.getUri())) {
                if (in==null) throw new IOException("Cannot read "+name);
                byte[] buffer=new byte[16384];
                for (int n;(n=in.read(buffer))!=-1;) zip.write(buffer,0,n);
            }
            zip.closeEntry();
        }
    }
}
