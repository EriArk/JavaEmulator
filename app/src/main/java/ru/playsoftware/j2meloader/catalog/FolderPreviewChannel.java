// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;

/** Bound the ZIP reader itself, including directory work before it hands out the first entry. */
final class FolderPreviewChannel implements SeekableByteChannel {
    private final SeekableByteChannel file;
    private final long size;
    private int bytes, reads;

    FolderPreviewChannel(SeekableByteChannel file, int bytes, int reads) throws IOException {
        this.file = file;
        this.size = file.size();
        this.bytes = bytes;
        this.reads = reads;
    }

    @Override public int read(ByteBuffer dst) throws IOException {
        GameFolderIndexer.checkCancelled();
        if (--reads < 0 || dst.remaining() > bytes) throw new IOException("Folder preview read limit");
        int n = file.read(dst);
        if (n > 0) bytes -= n;
        return n;
    }

    @Override public long size() { return size; }
    @Override public long position() throws IOException { return file.position(); }
    @Override public SeekableByteChannel position(long pos) throws IOException {
        if (pos < 0 || pos > size) throw new IOException("Invalid ZIP offset");
        file.position(pos);
        return this;
    }
    @Override public boolean isOpen() { return file.isOpen(); }
    @Override public void close() throws IOException { file.close(); }
    @Override public int write(ByteBuffer src) { throw new NonWritableChannelException(); }
    @Override public SeekableByteChannel truncate(long size) { throw new NonWritableChannelException(); }
}
