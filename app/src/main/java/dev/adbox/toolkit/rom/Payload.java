package dev.adbox.toolkit.rom;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/**
 * Reads payload.bin, the container used by A/B updates. Only full payloads can be unpacked: an
 * incremental one stores changes against an installed system. The layout and field numbers are those of
 * update_metadata.proto in platform/system/update_engine.
 */
public final class Payload {
    /** Opens xz data. Passed in so this code builds without the xz library. */
    public interface Unpacker { InputStream open(InputStream packed) throws IOException; }
    public interface Progress { void done(long bytes) throws IOException; }
    private static final int REPLACE = 0, REPLACE_BZ = 1, ZERO = 6, DISCARD = 7, REPLACE_XZ = 8;

    private static final class Operation { int type; long offset, length; final List<long[]> extents = new ArrayList<>(); byte[] hash; }
    public static final class Part {
        public String name = "";
        public long size = -1;
        private byte[] hash;
        private final List<Operation> operations = new ArrayList<>();
        /** Compressed size, which is how much {@link Payload#verify} reads. */
        public long packed() { long total = 0; for (Operation operation : operations) total += operation.length; return total; }
    }
    private static final String DAMAGED = "The ROM's payload.bin is damaged or incomplete. Download it again.";
    private final RomSource blobs;
    private int blockSize = 4096;
    public final List<Part> parts = new ArrayList<>();
    /** Partitions that live inside super. */
    public final Set<String> logical = new LinkedHashSet<>();
    public String securityPatch = "";

    public static boolean matches(byte[] start) { return start.length >= 4 && start[0] == 'C' && start[1] == 'r' && start[2] == 'A' && start[3] == 'U'; }

    public Payload(RomSource source) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(source.bytes(0, 24));
        if (!matches(header.array())) throw new IOException(DAMAGED);
        long version = header.getLong(4), manifest = header.getLong(12), signature = header.getInt(20) & 0xffffffffL;
        if (version != 2) throw new IOException("This ROM uses payload version " + version + ", which ADBox can't read.");
        if (manifest <= 0 || manifest > 128L * 1024 * 1024) throw new IOException(DAMAGED);
        Fields fields = new Fields(source.bytes(24, (int)manifest));
        long data = 24 + manifest + signature;
        blobs = source.slice(data, source.size() - data);
        long minor = 0;
        while (fields.next()) switch (fields.number) {
            case 3: blockSize = (int)fields.value; break;
            case 12: minor = fields.value; break;
            case 13: parts.add(part(fields.message())); break;
            case 15: groups(fields.message()); break;
            case 18: securityPatch = fields.text(); break;
            default: break;
        }
        if (blockSize < 512 || blockSize > 1024 * 1024) throw new IOException(DAMAGED);
        for (Part part : parts) {
            if (part.name.isEmpty() || part.size <= 0) throw new IOException(DAMAGED);
            for (Operation operation : part.operations) {
                if (minor != 0 || !Arrays.asList(REPLACE, REPLACE_BZ, ZERO, DISCARD, REPLACE_XZ).contains(operation.type))
                    throw new IOException("This is an incremental update. It only changes an existing system, so it can't be installed on its own. Get the full ROM instead.");
                for (long[] extent : operation.extents) if (extent[0] < 0 || extent[1] < 0 || extent[0] > part.size / blockSize || extent[1] > (part.size + blockSize - 1) / blockSize - extent[0]) throw new IOException(DAMAGED);
            }
        }
        if (parts.isEmpty()) throw new IOException(DAMAGED);
    }

    private static Part part(Fields fields) throws IOException {
        Part part = new Part();
        while (fields.next()) switch (fields.number) {
            case 1: part.name = fields.text(); break;
            case 7: { Fields info = fields.message(); while (info.next()) { if (info.number == 1) part.size = info.value; else if (info.number == 2) part.hash = info.bytes(); } break; }
            case 8: part.operations.add(operation(fields.message())); break;
            default: break;
        }
        return part;
    }
    private static Operation operation(Fields fields) throws IOException {
        Operation operation = new Operation();
        while (fields.next()) switch (fields.number) {
            case 1: operation.type = (int)fields.value; break;
            case 2: operation.offset = fields.value; break;
            case 3: operation.length = fields.value; break;
            case 6: {
                Fields extent = fields.message(); long[] range = new long[2];
                while (extent.next()) if (extent.number == 1) range[0] = extent.value; else if (extent.number == 2) range[1] = extent.value;
                operation.extents.add(range); break;
            }
            case 8: operation.hash = fields.bytes(); break;
            default: break;
        }
        return operation;
    }
    private void groups(Fields fields) throws IOException {
        while (fields.next()) if (fields.number == 1) { Fields group = fields.message(); while (group.next()) if (group.number == 3) logical.add(group.text()); }
    }

    /** Checks the stored data of a partition without unpacking it. */
    public void verify(Part part, Progress progress) throws IOException {
        byte[] bytes = new byte[262144];
        for (Operation operation : part.operations) {
            if (operation.length == 0) continue;
            MessageDigest digest = sha256();
            try (InputStream in = blobs.slice(operation.offset, operation.length).stream()) {
                for (int n; (n = in.read(bytes, 0, bytes.length)) > 0;) { digest.update(bytes, 0, n); progress.done(n); }
            }
            if (operation.hash != null && operation.hash.length > 0 && !Arrays.equals(operation.hash, digest.digest())) throw new IOException(DAMAGED);
        }
    }

    /** Unpacks a partition and compares it with the checksum in the ROM. */
    public void extract(Part part, File destination, Unpacker xz, Progress progress) throws IOException {
        byte[] bytes = new byte[262144];
        try (RandomAccessFile file = new RandomAccessFile(destination, "rw")) {
            file.setLength(0); file.setLength(part.size);
            FileChannel out = file.getChannel();
            for (Operation operation : part.operations) {
                long blocks = 0;
                for (long[] extent : operation.extents) blocks += extent[1];
                // A new file already reads as zeros.
                if (operation.type != ZERO && operation.type != DISCARD) {
                    InputStream packed = new BufferedInputStream(blobs.slice(operation.offset, operation.length).stream(), 65536);
                    try (InputStream in = operation.type == REPLACE_BZ ? new Bzip2Stream(packed) : operation.type == REPLACE_XZ ? xz.open(packed) : packed) {
                        int available = 0, used = 0;
                        for (long[] extent : operation.extents) {
                            long position = extent[0] * blockSize, left = Math.min(extent[1] * blockSize, part.size - position);
                            while (left > 0 && available >= 0) {
                                if (used == available) { available = in.read(bytes, 0, bytes.length); used = 0; if (available <= 0) { available = -1; break; } }
                                int n = (int)Math.min(left, available - used);
                                ByteBuffer chunk = ByteBuffer.wrap(bytes, used, n);
                                while (chunk.hasRemaining()) position += out.write(chunk, position);
                                used += n; left -= n;
                            }
                        }
                        if (available >= 0 && (used < available || in.read(bytes, 0, 1) > 0)) throw new IOException(DAMAGED);
                    }
                }
                progress.done(blocks * blockSize);
            }
        }
        if (part.hash == null || part.hash.length == 0) return;
        MessageDigest digest = sha256();
        try (InputStream in = new FileInputStream(destination)) { for (int n; (n = in.read(bytes)) > 0;) digest.update(bytes, 0, n); }
        if (!Arrays.equals(part.hash, digest.digest())) throw new IOException("The " + part.name + " image doesn't match the ROM's checksum. Download the ROM again.");
    }
    private static MessageDigest sha256() throws IOException { try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IOException(e); } }

    /** Just enough protocol buffer reading for the manifest. */
    private static final class Fields {
        private final byte[] data; private int at; private final int end;
        int number; long value; private int from, to;
        Fields(byte[] data) { this(data, 0, data.length); }
        private Fields(byte[] data, int at, int end) { this.data = data; this.at = at; this.end = end; }
        private long varint() throws IOException {
            long result = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (at >= end) throw new IOException(DAMAGED);
                byte b = data[at++]; result |= (long)(b & 127) << shift;
                if (b >= 0) return result;
            }
            throw new IOException(DAMAGED);
        }
        boolean next() throws IOException {
            if (at >= end) return false;
            long key = varint(); number = (int)(key >>> 3); value = 0; from = to = at;
            long skip;
            switch ((int)(key & 7)) {
                case 0: value = varint(); return true;
                case 1: skip = 8; break;
                case 2: skip = varint(); break;
                case 5: skip = 4; break;
                default: throw new IOException(DAMAGED);
            }
            if (skip < 0 || skip > end - at) throw new IOException(DAMAGED);
            from = at; at += (int)skip; to = at;
            return true;
        }
        Fields message() { return new Fields(data, from, to); }
        byte[] bytes() { return Arrays.copyOfRange(data, from, to); }
        String text() { return new String(data, from, to - from, StandardCharsets.UTF_8); }
    }
}
