package dev.adbox.toolkit.rom;

import java.io.*;

/** Decodes one bzip2 stream. Update payloads use bzip2 and Android has no public decoder for it. */
public final class Bzip2Stream extends InputStream {
    private static final int[] CRC = new int[256];
    static { for (int i = 0; i < 256; i++) { int c = i << 24; for (int k = 0; k < 8; k++) c = (c << 1) ^ ((c >> 31) & 0x04c11db7); CRC[i] = c; } }
    private final InputStream in;
    private final byte[] input = new byte[65536];
    private int inputAt, inputEnd, bitCount;
    private long bitBuffer;
    private final int[] links;
    private int remaining, cursor, last = -1, repeats, pending;
    private int blockCrc, expectedCrc, streamCrc;
    private boolean finished;

    public Bzip2Stream(InputStream in) throws IOException {
        this.in = in;
        if (bits(8) != 'B' || bits(8) != 'Z' || bits(8) != 'h') throw damaged();
        int level = bits(8) - '0';
        if (level < 1 || level > 9) throw damaged();
        links = new int[level * 100000];
        nextBlock();
    }
    private static IOException damaged() { return new IOException("The ROM contains damaged bzip2 data. Download it again."); }

    private void fill(int wanted) throws IOException {
        while (bitCount < wanted) {
            if (inputAt == inputEnd) { inputEnd = in.read(input); inputAt = 0; if (inputEnd <= 0) { inputEnd = 0; throw damaged(); } }
            bitBuffer = bitBuffer << 8 | input[inputAt++] & 255; bitCount += 8;
        }
    }
    private int bits(int count) throws IOException {
        fill(count);
        bitCount -= count;
        return (int)(bitBuffer >>> bitCount) & (int)((1L << count) - 1);
    }

    private void nextBlock() throws IOException {
        int high = bits(24), low = bits(24);
        if (high == 0x177245 && low == 0x385090) {
            if ((bits(16) << 16 | bits(16)) != streamCrc) throw damaged();
            finished = true; return;
        }
        if (high != 0x314159 || low != 0x265359) throw damaged();
        expectedCrc = bits(16) << 16 | bits(16);
        if (bits(1) != 0) throw damaged(); // Randomised blocks have not been written since bzip2 0.9.5.
        int origin = bits(24);

        int ranges = bits(16), symbols = 0;
        int[] order = new int[256];
        for (int i = 0; i < 16; i++) if ((ranges & 0x8000 >> i) != 0) { int used = bits(16); for (int j = 0; j < 16; j++) if ((used & 0x8000 >> j) != 0) order[symbols++] = i * 16 + j; }
        if (symbols == 0) throw damaged();
        int alphabet = symbols + 2, tables = bits(3), selectorCount = bits(15);
        if (tables < 2 || tables > 6 || selectorCount < 1) throw damaged();
        int[] recent = {0, 1, 2, 3, 4, 5};
        byte[] selectors = new byte[selectorCount];
        for (int i = 0; i < selectorCount; i++) {
            int j = 0;
            while (bits(1) == 1) if (++j >= tables) throw damaged();
            int table = recent[j];
            System.arraycopy(recent, 0, recent, 1, j);
            recent[0] = table; selectors[i] = (byte)table;
        }
        int[][] limits = new int[tables][22], bases = new int[tables][22], sorted = new int[tables][alphabet];
        int[] shortest = new int[tables];
        for (int t = 0; t < tables; t++) {
            int[] lengths = new int[alphabet], counts = new int[21];
            int length = bits(5);
            for (int s = 0; s < alphabet; s++) {
                while (true) {
                    if (length < 1 || length > 20) throw damaged();
                    if (bits(1) == 0) break;
                    length += bits(1) == 0 ? 1 : -1;
                }
                lengths[s] = length; counts[length]++;
            }
            int code = 0, index = 0;
            for (int l = 1; l <= 20; l++) {
                for (int s = 0; s < alphabet; s++) if (lengths[s] == l) sorted[t][index++] = s;
                if (counts[l] > 0 && shortest[t] == 0) shortest[t] = l;
                // Codes of this length run from code to limit; base turns one into its place in the sorted list.
                bases[t][l] = code - (index - counts[l]);
                limits[t][l] = code + counts[l] - 1;
                code = code + counts[l] << 1;
            }
        }

        int[] starts = new int[257];
        int size = 0, group = -1, left = 0, run = 0, weight = 1;
        int[] limit = null, base = null, symbolsByCode = null; int minimum = 0;
        while (true) {
            if (left == 0) {
                if (++group >= selectorCount) throw damaged();
                int t = selectors[group]; limit = limits[t]; base = bases[t]; symbolsByCode = sorted[t]; minimum = shortest[t]; left = 50;
            }
            left--;
            int length = minimum, code = bits(length);
            while (code > limit[length]) { if (++length > 20) throw damaged(); code = code << 1 | bits(1); }
            int place = code - base[length];
            if (place < 0 || place >= alphabet) throw damaged();
            int symbol = symbolsByCode[place];
            if (symbol <= 1) { run += weight << symbol; weight <<= 1; if (run > links.length) throw damaged(); continue; }
            if (run > 0) {
                if (size + run > links.length) throw damaged();
                int value = order[0]; starts[value + 1] += run;
                while (run > 0) { links[size++] = value; run--; }
                weight = 1;
            }
            if (symbol == alphabet - 1) break;
            if (size >= links.length) throw damaged();
            int value = order[symbol - 1];
            System.arraycopy(order, 0, order, 1, symbol - 1);
            order[0] = value; starts[value + 1]++; links[size++] = value;
        }
        if (origin >= size) throw damaged();
        for (int i = 1; i <= 256; i++) starts[i] += starts[i - 1];
        // The low byte keeps the value at each place; the rest becomes the link to the next one.
        for (int i = 0; i < size; i++) links[starts[links[i] & 255]++] |= i << 8;
        cursor = links[origin] >>> 8; remaining = size; blockCrc = -1; last = -1; repeats = 0;
    }

    @Override public int read() throws IOException { byte[] one = new byte[1]; return read(one, 0, 1) < 1 ? -1 : one[0] & 255; }
    @Override public int read(byte[] bytes, int offset, int length) throws IOException {
        int done = 0;
        while (done < length) {
            if (pending > 0) {
                int n = Math.min(pending, length - done);
                for (int i = 0; i < n; i++) { bytes[offset + done++] = (byte)last; blockCrc = blockCrc << 8 ^ CRC[blockCrc >>> 24 ^ last]; }
                pending -= n; continue;
            }
            if (finished) break;
            if (remaining == 0) {
                if (~blockCrc != expectedCrc) throw damaged();
                streamCrc = (streamCrc << 1 | streamCrc >>> 31) ^ expectedCrc;
                nextBlock(); continue;
            }
            int link = links[cursor], value = link & 255;
            cursor = link >>> 8; remaining--;
            // Four equal bytes are followed by how many more of them there are.
            if (repeats == 4) { pending = value; repeats = 0; if (value == 0) last = -1; continue; }
            if (value == last) repeats++; else { last = value; repeats = 1; }
            bytes[offset + done++] = (byte)value; blockCrc = blockCrc << 8 ^ CRC[blockCrc >>> 24 ^ value];
        }
        return done == 0 && length > 0 ? -1 : done;
    }
    @Override public void close() throws IOException { in.close(); }
}
