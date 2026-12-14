package dev.adbox.toolkit.rom;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * ZIP reading over a {@link RomSource}. java.util.zip.ZipFile needs a path, which a document picked on
 * Android does not have, and it cannot read a ZIP stored inside another one without copying it out.
 */
public final class RomZip {
    public static final class Entry {
        public final String name; public final long size;
        final int method; final long crc, compressed, header;
        Entry(String name, int method, long crc, long compressed, long size, long header) {
            this.name = name; this.method = method; this.crc = crc; this.compressed = compressed; this.size = size; this.header = header;
        }
        public String fileName() { return name.substring(name.lastIndexOf('/') + 1); }
    }
    private static final String DAMAGED = "The ZIP is damaged or incomplete. Download it again.";
    private final RomSource source;
    public final List<Entry> entries;

    public RomZip(RomSource source) throws IOException {
        this.source = source;
        // The end record sits before a comment of up to 64 KB; signed updates do use that comment.
        int tail = (int)Math.min(source.size(), 65557);
        ByteBuffer end = little(source.bytes(source.size() - tail, tail));
        int at = tail - 22;
        while (at >= 0 && !(end.getInt(at) == 0x06054b50 && at + 22 + (end.getShort(at + 20) & 0xffff) <= tail)) at--;
        if (at < 0) throw new IOException(DAMAGED);
        long count = end.getShort(at + 10) & 0xffff, length = end.getInt(at + 12) & 0xffffffffL, offset = end.getInt(at + 16) & 0xffffffffL;
        long endPosition = source.size() - tail + at;
        if (count == 0xffff || length == 0xffffffffL || offset == 0xffffffffL) {
            if (endPosition < 20) throw new IOException(DAMAGED);
            ByteBuffer locator = little(source.bytes(endPosition - 20, 20));
            if (locator.getInt(0) == 0x07064b50) {
                ByteBuffer wide = little(read(locator.getLong(8), 56));
                if (wide.getInt(0) != 0x06064b50) throw new IOException(DAMAGED);
                count = wide.getLong(32); length = wide.getLong(40); offset = wide.getLong(48);
            }
        }
        if (count < 0 || count > 1_000_000 || length < 0 || length > 256L * 1024 * 1024) throw new IOException(DAMAGED);
        ByteBuffer list = little(read(offset, (int)length));
        List<Entry> found = new ArrayList<>();
        try {
            for (long i = 0; i < count; i++) {
                int p = list.position();
                if (list.getInt(p) != 0x02014b50) throw new IOException(DAMAGED);
                int flags = list.getShort(p + 8) & 0xffff, method = list.getShort(p + 10) & 0xffff;
                long crc = list.getInt(p + 16) & 0xffffffffL, packed = list.getInt(p + 20) & 0xffffffffL, size = list.getInt(p + 24) & 0xffffffffL, header = list.getInt(p + 42) & 0xffffffffL;
                int nameLength = list.getShort(p + 28) & 0xffff, extra = list.getShort(p + 30) & 0xffff, comment = list.getShort(p + 32) & 0xffff;
                byte[] name = new byte[nameLength];
                list.position(p + 46); list.get(name);
                for (int x = p + 46 + nameLength, stop = x + extra; x + 4 <= stop;) {
                    int id = list.getShort(x) & 0xffff, size64 = list.getShort(x + 2) & 0xffff; int field = x + 4;
                    if (id == 1) {
                        if (size == 0xffffffffL) { size = list.getLong(field); field += 8; }
                        if (packed == 0xffffffffL) { packed = list.getLong(field); field += 8; }
                        if (header == 0xffffffffL) header = list.getLong(field);
                    }
                    x += 4 + size64;
                }
                list.position(p + 46 + nameLength + extra + comment);
                String text = new String(name, StandardCharsets.UTF_8);
                if (text.endsWith("/")) continue;
                if ((flags & 1) != 0) throw new IOException("This ZIP is password protected, so it can't be installed.");
                if (size < 0 || packed < 0 || header < 0) throw new IOException(DAMAGED);
                found.add(new Entry(text, method, crc, packed, size, header));
            }
        } catch (IndexOutOfBoundsException | BufferUnderflowException | IllegalArgumentException e) { throw new IOException(DAMAGED, e); }
        entries = Collections.unmodifiableList(found);
    }
    private static ByteBuffer little(byte[] bytes) { return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    private byte[] read(long offset, int length) throws IOException { return source.slice(offset, length).bytes(0, length); }

    /** The first file with this name in any folder. */
    public Entry find(String fileName) {
        for (Entry entry : entries) if (entry.fileName().equalsIgnoreCase(fileName)) return entry;
        return null;
    }
    private RomSource data(Entry entry) throws IOException {
        ByteBuffer local = little(read(entry.header, 30));
        if (local.getInt(0) != 0x04034b50) throw new IOException(DAMAGED);
        return source.slice(entry.header + 30 + (local.getShort(26) & 0xffff) + (local.getShort(28) & 0xffff), entry.compressed);
    }
    /** Direct access to an entry kept without compression, or null when it has to be unpacked. */
    public RomSource stored(Entry entry) throws IOException { return entry.method == 0 && entry.size == entry.compressed ? data(entry) : null; }

    /** The unpacked contents. Reading to the end also checks the length and checksum. */
    public InputStream open(Entry entry) throws IOException {
        InputStream plain;
        if (entry.method == 0) plain = data(entry).stream();
        else if (entry.method == 8) {
            // A raw deflate stream may need one spare byte at its end.
            InputStream packed = new SequenceInputStream(data(entry).stream(), new ByteArrayInputStream(new byte[1]));
            plain = new InflaterInputStream(packed, new Inflater(true), 65536) {
                @Override public void close() throws IOException { super.close(); inf.end(); }
            };
        } else throw new IOException(entry.fileName() + " uses a ZIP compression type that isn't supported.");
        return new FilterInputStream(plain) {
            private final CRC32 crc = new CRC32();
            private long total;
            @Override public int read() throws IOException { byte[] one = new byte[1]; return read(one, 0, 1) < 1 ? -1 : one[0] & 255; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                int n;
                try { n = in.read(bytes, offset, length); } catch (ZipException | EOFException e) { throw new IOException(entry.fileName() + " is damaged. Download the ROM again.", e); }
                if (n > 0) { crc.update(bytes, offset, n); total += n; if (total > entry.size) throw new IOException(entry.fileName() + " is damaged. Download the ROM again."); }
                else if (n < 0 && (total != entry.size || crc.getValue() != entry.crc)) throw new IOException(entry.fileName() + " is damaged. Download the ROM again.");
                return n;
            }
            @Override public boolean markSupported() { return false; }
        };
    }
    public String text(Entry entry) throws IOException {
        if (entry.size > 1024 * 1024) throw new IOException(entry.fileName() + " is larger than expected.");
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] bytes = new byte[8192];
        try (InputStream in = open(entry)) { for (int n; (n = in.read(bytes)) >= 0;) out.write(bytes, 0, n); }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
