package dev.adbox.toolkit.fastboot;

import java.io.*;
import java.util.function.Consumer;

/** Sends an image of any size, in parts when it is larger than the phone's download buffer. */
public final class ImageFlasher {
    private static final int FOOTER = 64;
    private ImageFlasher() {}
    private static Long size(FastbootClient client, String variable) throws IOException {
        try { return FastbootClient.byteSize(client.variable(variable)); } catch (FastbootClient.Rejected unsupported) { return null; }
    }
    /** The most one download may hold, which is also the space its temporary part needs. */
    public static long partLimit(FastbootClient client) throws IOException {
        Long limit = size(client, "max-download-size");
        return Math.min(limit == null ? 256L * 1024 * 1024 : limit, 0xffffffffL);
    }
    public static void flash(FastbootClient client, File image, String partition, File folder, Consumer<String> log, FastbootClient.Progress progress) throws IOException {
        FastbootClient.validatePartition(partition);
        SparseImage parts = new SparseImage(image); Long room = size(client, "partition-size:" + partition);
        // SparseImage counts a raw image in whole blocks; only its real length has to fit.
        if (room != null && FastbootClient.expandedSize(image) > room) throw new IOException("Image is larger than partition " + partition);
        long limit = partLimit(client);
        if (image.length() <= limit) { client.flash(partition, image, log, progress); return; }
        File part = File.createTempFile("adbox-sparse-", ".img", folder);
        try {
            long done = 0;
            for (int number = 1; parts.next(part, Math.min(limit, 1024L * 1024 * 1024)); number++) {
                if (log != null) log.accept("Sparse segment " + number + " → " + partition + "\n");
                long before = done;
                client.flash(partition, part, log, progress == null ? null : (sent, total) -> progress.transferred(before + sent, Math.max(image.length(), before + total)));
                done += part.length();
            }
        } finally { part.delete(); }
    }
    /**
     * Android looks for an image's verification footer at the end of the partition, so one made for a
     * smaller partition has its footer repeated there, as AOSP's fastboot does.
     */
    public static void placeFooter(FastbootClient client, File image, String partition) throws IOException {
        long length = image.length();
        if (length < FOOTER || FastbootClient.isSparse(image)) return;
        Long room = size(client, "partition-size:" + partition);
        if (room == null || room <= length) return;
        try (RandomAccessFile file = new RandomAccessFile(image, "rw")) {
            byte[] footer = new byte[FOOTER];
            file.seek(length - FOOTER); file.readFully(footer);
            if (footer[0] != 'A' || footer[1] != 'V' || footer[2] != 'B' || footer[3] != 'f') return;
            file.seek(room - FOOTER); file.write(footer);
        }
    }
}
