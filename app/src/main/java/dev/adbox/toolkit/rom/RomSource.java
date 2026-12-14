package dev.adbox.toolkit.rom;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Random access to a chosen file or a part of one, so a ROM is read in place and never copied whole. */
public final class RomSource implements Closeable {
    private final FileChannel channel;
    private final long start, size;
    public RomSource(FileChannel channel) throws IOException { this(channel, 0, channel.size()); }
    private RomSource(FileChannel channel, long start, long size) { this.channel = channel; this.start = start; this.size = size; }

    public long size() { return size; }
    @Override public void close() throws IOException { channel.close(); }
    public RomSource slice(long offset, long length) throws IOException {
        if (offset < 0 || length < 0 || offset > size || length > size - offset) throw new EOFException("The ROM file is incomplete. Download it again.");
        return new RomSource(channel, start + offset, length);
    }
    public int read(long position, byte[] bytes, int offset, int length) throws IOException {
        if (position >= size) return -1;
        return channel.read(ByteBuffer.wrap(bytes, offset, (int)Math.min(length, size - position)), start + position);
    }
    public byte[] bytes(long position, int length) throws IOException {
        byte[] bytes = new byte[length];
        for (int done = 0; done < length;) {
            int n = read(position + done, bytes, done, length - done);
            if (n <= 0) throw new EOFException("The ROM file is incomplete. Download it again.");
            done += n;
        }
        return bytes;
    }
    public InputStream stream() {
        return new InputStream() {
            private long position;
            @Override public int read() throws IOException { byte[] one = new byte[1]; return read(one, 0, 1) < 1 ? -1 : one[0] & 255; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                if (length == 0) return 0;
                int n = RomSource.this.read(position, bytes, offset, length);
                if (n > 0) position += n;
                return n;
            }
        };
    }
}
