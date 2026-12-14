import dev.adbox.toolkit.fastboot.*;
import dev.adbox.toolkit.rom.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Whole installations against a simulated phone that enforces what its bootloader and fastbootd allow. */
public class RomChecks {
    static int checks;
    static void check(boolean test, String message) { if (!test) throw new AssertionError(message); checks++; }
    static void fails(String expected, Job job) throws Exception {
        try { job.run(); } catch (IOException e) { check(e.getMessage().contains(expected), "expected \"" + expected + "\" but got: " + e.getMessage()); return; }
        throw new AssertionError("should have failed with: " + expected);
    }
    interface Job { void run() throws Exception; }

    /** One phone. Each restart gives it a new connection, as USB does. */
    static class Phone {
        boolean userspace, unlocked = true, open, slotted = true, hasSuper = true, startsFastbootd = true;
        String slot = "a", product = "shiba", serial = "PHONE1", bootloader = "old", snapshot = "none", nextBootloader;
        int capacity = 400000, buffer = 60000, restarts, dropAfterFlashes = -1; boolean booted;
        final Map<String, Integer> physical = new LinkedHashMap<>(), logical = new LinkedHashMap<>();
        final Map<String, byte[]> contents = new LinkedHashMap<>(); final List<String> commands = new ArrayList<>(); final Set<String> erased = new LinkedHashSet<>();
        private byte[] staged; private int expecting; private ByteArrayOutputStream incoming; private final Deque<String> replies = new ArrayDeque<>();
        Phone() {
            for (String p : Arrays.asList("boot", "init_boot", "dtbo", "vbmeta", "vendor_boot", "bootloader", "radio", "modem"))
                for (String s : Arrays.asList("_a", "_b")) physical.put(p + s, p.equals("modem") || p.equals("bootloader") ? 70000 : 50000);
            physical.put("userdata", 1000000); physical.put("metadata", 65536); physical.put("super", 400000);
        }
        int used() { int total = 0; for (int size : logical.values()) total += size; return total; }
        FastbootClient connect() {
            open = true; replies.clear(); incoming = null; int id = ++restarts;
            return new FastbootClient(new FastbootClient.Transport() {
                boolean live() { return open && id == restarts; }
                public void command(byte[] bytes) throws IOException { if (!live()) throw new IOException("gone"); String c = new String(bytes, StandardCharsets.US_ASCII); commands.add(c); run(c); }
                public void data(byte[] bytes, int offset, int length) throws IOException {
                    if (!live()) throw new IOException("gone");
                    incoming.write(bytes, offset, length);
                    if (incoming.size() == expecting) { staged = incoming.toByteArray(); incoming = null; replies.add("OKAY"); }
                }
                public byte[] response(int timeout) throws IOException { if (replies.isEmpty()) throw new IOException("no reply"); return replies.remove().getBytes(StandardCharsets.US_ASCII); }
                public boolean isOpen() { return live(); }
                public void close() { if (id == restarts) open = false; }
            });
        }
        private void okay(String value) { replies.add("OKAY" + value); }
        private void fail(String why) { replies.add("FAIL" + why); }
        private void run(String c) {
            if (c.startsWith("getvar:")) { String v = variable(c.substring(7)); if (v == null) fail("unknown variable"); else okay(v); return; }
            if (c.startsWith("download:")) {
                expecting = Integer.parseInt(c.substring(9), 16);
                if (expecting > buffer) { fail("data too large"); return; }
                incoming = new ByteArrayOutputStream(); replies.add("DATA" + c.substring(9)); return;
            }
            if (c.equals("reboot")) { okay(""); booted = true; return; }
            if (c.equals("reboot-bootloader")) { okay(""); userspace = false; if (nextBootloader != null) bootloader = nextBootloader; return; }
            if (c.equals("reboot-fastboot")) { if (!startsFastbootd) { fail("unknown command"); return; } okay(""); userspace = true; return; }
            if (!unlocked) { fail("locked"); return; }
            if (c.startsWith("set_active:")) { if (snapshot.equals("merging")) fail("merging"); else { slot = c.substring(11); okay(""); } return; }
            String[] a = c.split(":");
            if (!userspace && !Arrays.asList("flash", "erase").contains(a[0])) { fail("unknown command"); return; }
            switch (a[0]) {
                case "snapshot-update": snapshot = "none"; okay(""); return;
                case "update-super":
                    if (a.length > 2 && a[2].equals("wipe")) logical.clear();
                    for (String name : new String(staged, StandardCharsets.US_ASCII).trim().split(",")) logical.put(name, 0);
                    okay(""); return;
                case "create-logical-partition": if (logical.containsKey(a[1])) fail("Partition already exists"); else { logical.put(a[1], 0); okay(""); } return;
                case "delete-logical-partition": logical.remove(a[1]); contents.remove(a[1]); okay(""); return;
                case "resize-logical-partition": {
                    Integer old = logical.get(a[1]); int size = (Integer.parseInt(a[2]) + 4095) / 4096 * 4096;
                    if (old == null) fail("Partition does not exist");
                    else if (used() - old + size > capacity) fail("Not enough space to resize partition");
                    else { logical.put(a[1], size); contents.remove(a[1]); okay(""); }
                    return;
                }
                case "erase": if (physical.containsKey(a[1])) { erased.add(a[1]); okay(""); } else fail("no such partition"); return;
                case "flash": {
                    Integer size = userspace && logical.containsKey(a[1]) ? logical.get(a[1]) : physical.get(a[1]);
                    if (size == null) { fail("no such partition"); return; }
                    if (dropAfterFlashes-- == 0) { open = false; return; }
                    try { write(a[1], size); okay(""); } catch (RuntimeException e) { fail("bad image " + e.getMessage()); }
                    return;
                }
                default: fail("unknown command");
            }
        }
        /** Writes a raw or sparse image the way a bootloader does. */
        private void write(String name, int size) {
            byte[] into = contents.computeIfAbsent(name, k -> new byte[0]);
            if (into.length != size) into = Arrays.copyOf(into, size);
            ByteBuffer b = ByteBuffer.wrap(staged).order(ByteOrder.LITTLE_ENDIAN);
            if (staged.length < 28 || b.getInt(0) != 0xed26ff3a) {
                if (staged.length > size) throw new IllegalArgumentException("too large");
                System.arraycopy(staged, 0, into, 0, staged.length); contents.put(name, into); return;
            }
            int block = b.getInt(12), chunks = b.getInt(20), at = 28, position = 0;
            for (int i = 0; i < chunks; i++) {
                int type = b.getShort(at) & 0xffff, count = b.getInt(at + 4), total = b.getInt(at + 8);
                for (int n = 0; type != SparseImage.SKIP && n < count * block; n++) {
                    byte v = staged[at + 12 + (type == SparseImage.FILL ? n % 4 : n)];
                    if (position + n < size) into[position + n] = v; else if (v != 0) throw new IllegalArgumentException("past the end");
                }
                position += count * block; at += total;
            }
            contents.put(name, into);
        }
        private String variable(String v) {
            String[] a = v.split(":"); String p = a.length > 1 ? a[1] : ""; boolean inSuper = userspace && logical.containsKey(p);
            switch (a[0]) {
                case "product": return product;
                case "serialno": return serial;
                case "unlocked": return unlocked ? "yes" : "no";
                case "version-bootloader": return bootloader;
                case "is-userspace": return userspace ? "yes" : "no";
                case "slot-count": return slotted ? "2" : "0";
                case "current-slot": return slotted ? slot : null;
                case "max-download-size": return "0x" + Integer.toHexString(buffer);
                case "super-partition-name": return userspace && hasSuper ? "super" : null;
                case "snapshot-update-status": return userspace ? snapshot : null;
                case "has-slot": return physical.containsKey(p + "_" + slot) || userspace && logical.containsKey(p + "_" + slot) ? "yes" : "no";
                case "is-logical": return userspace ? inSuper ? "yes" : "no" : null;
                case "partition-type": return physical.containsKey(p) ? "raw" : null;
                case "partition-size": { Integer size = inSuper ? logical.get(p) : physical.get(p); return size == null || !hasSuper && p.equals("super") ? null : "0x" + Integer.toHexString(size); }
                default: return null;
            }
        }
        boolean holds(String partition, byte[] image) {
            byte[] now = contents.get(partition);
            if (now == null || now.length < image.length) return false;
            for (int i = 0; i < now.length; i++) if (now[i] != (i < image.length ? image[i] : 0)) return false;
            return true;
        }
        int order(String command) { return commands.indexOf(command); }
    }

    // Building ROMs.
    static final Random random = new Random(11);
    static byte[] image(int size) { byte[] b = new byte[size]; random.nextBytes(b); Arrays.fill(b, size / 3, size / 2, (byte)0); return b; }
    static byte[] zip(boolean store, Object... files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < files.length; i += 2) {
                byte[] data = files[i + 1] instanceof String ? ((String)files[i + 1]).getBytes(StandardCharsets.UTF_8) : (byte[])files[i + 1];
                ZipEntry entry = new ZipEntry((String)files[i]);
                if (store) { CRC32 crc = new CRC32(); crc.update(data); entry.setMethod(ZipEntry.STORED); entry.setSize(data.length); entry.setCrc(crc.getValue()); }
                zip.putNextEntry(entry); zip.write(data); zip.closeEntry();
            }
            zip.setComment("signed by the maker");
        }
        return out.toByteArray();
    }
    static byte[] proto(Object... fields) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < fields.length; i += 2) {
            int number = (Integer)fields[i]; Object value = fields[i + 1];
            if (value instanceof Number) { varint(out, number << 3); varint(out, ((Number)value).longValue()); continue; }
            byte[] b = value instanceof String ? ((String)value).getBytes(StandardCharsets.UTF_8) : (byte[])value;
            varint(out, number << 3 | 2); varint(out, b.length); out.write(b);
        }
        return out.toByteArray();
    }
    static void varint(OutputStream out, long v) throws IOException { while ((v & ~127L) != 0) { out.write((int)(v & 127 | 128)); v >>>= 7; } out.write((int)v); }
    static byte[] join(byte[]... parts) { int n = 0; for (byte[] p : parts) n += p.length; ByteBuffer b = ByteBuffer.allocate(n); for (byte[] p : parts) b.put(p); return b.array(); }
    static byte[] sha(byte[] b) throws Exception { return MessageDigest.getInstance("SHA-256").digest(b); }

    /** {@link #bzipped} compressed by the bzip2 library. It has runs longer than the format's 259 byte limit. */
    static final String BZIP2 = "QlpoMTFBWSZTWV0jYAwAAFl/+ZAFJABBCgCAPwAQAUEAAhACCgAgAEAFABAEAAgwALgMYACYAAmGMABMAATBqeTRCp5R6mgyepifqm23BPHBaYtaNSOZXSgIpWZXs4a5pgZFnnryxifWBjbJiFH4k6PchRczATvYdGrD45vfaqLUYcWBH6mwVqJgGiLSPcjxm8gEgUV3xADDXbzec1e53kMjZZxQkD+0haKQHpao1DGt/GEbzQbQ3etamwFSlucEsNRmQYmf8XckU4UJBdI2AMA=";
    static byte[] bzipped() {
        byte[] out = new byte[4096]; int x = 7;
        for (int n = 0; n < out.length;) {
            x = (int)(x * 1103515245L + 12345 & 0x7fffffff);
            int count = (x & 192) == 64 ? 1 + (x >> 8) % 300 : 1; byte v = (byte)(65 + (x >> 20) % 6);
            while (count-- > 0 && n < out.length) out[n++] = v;
        }
        return out;
    }
    static byte[] flip(byte[] b) { byte[] r = b.clone(); for (int i = 0; i < r.length; i++) r[i] ^= 0x5a; return r; }

    /** A payload whose partitions use every storage type; flipped bytes stand in for xz data. */
    static byte[] payload(int minor, int badType, Map<String, byte[]> images, String... logical) throws Exception {
        ByteArrayOutputStream blobs = new ByteArrayOutputStream(), parts = new ByteArrayOutputStream();
        for (Map.Entry<String, byte[]> e : images.entrySet()) {
            byte[] image = e.getValue(); int blocks = image.length / 4096; ByteArrayOutputStream operations = new ByteArrayOutputStream();
            for (int block = 0, index = 0; block < blocks; index++) {
                byte[] here = Arrays.copyOfRange(image, block * 4096, block * 4096 + 4096), packed = null; int type, count = 1;
                if (Arrays.equals(here, new byte[4096])) type = index % 2 == 0 ? 6 : 7;
                else if (Arrays.equals(here, bzipped())) { type = 1; packed = Base64.getDecoder().decode(BZIP2); }
                else if (index % 2 == 0) { type = 8; count = Math.min(3, blocks - block); packed = flip(Arrays.copyOfRange(image, block * 4096, (block + count) * 4096)); }
                else { type = 0; packed = here; }
                // Split a longer run over two extents.
                byte[] extents = count == 1 ? proto(6, proto(1, block, 2, 1)) : proto(6, proto(1, block, 2, 1), 6, proto(1, block + 1, 2, count - 1));
                byte[] operation = proto(1, badType >= 0 ? badType : type);
                if (packed != null) { operation = join(operation, proto(2, blobs.size(), 3, packed.length, 8, sha(packed))); blobs.write(packed); }
                operations.write(proto(8, join(operation, extents))); block += count;
            }
            parts.write(proto(13, join(proto(1, e.getKey(), 7, proto(1, image.length, 2, sha(image))), operations.toByteArray())));
        }
        ByteArrayOutputStream group = new ByteArrayOutputStream();
        group.write(proto(1, "main", 2, 1 << 20)); for (String name : logical) group.write(proto(3, name));
        byte[] manifest = join(proto(3, 4096, 12, minor), parts.toByteArray(), logical.length == 0 ? new byte[0] : proto(15, proto(1, group.toByteArray())), proto(18, "2026-11-05"));
        return join("CrAU".getBytes(StandardCharsets.US_ASCII), ByteBuffer.allocate(20).putLong(2).putLong(manifest.length).putInt(5).array(), manifest, new byte[5], blobs.toByteArray());
    }

    // Running an installation.
    static Path folder;
    static RomPackage open(byte[] file) throws IOException {
        Path path = Files.createTempFile(folder, "rom-", ".zip"); Files.write(path, file);
        return RomPackage.open(new RomSource(FileChannel.open(path, StandardOpenOption.READ)), "rom.zip", folder.resolve("inner-" + path.getFileName()).toFile());
    }
    static class Run implements RomInstaller.Listener {
        final Phone phone; final RomInstaller installer; final RomPlan plan; final File work; int stopAt = -1; Runnable onRestart = () -> {};
        Run(Phone phone, RomPackage rom, boolean firmware, boolean erase) throws IOException {
            this.phone = phone; FastbootClient first = phone.connect();
            plan = new RomPlan(rom, firmware, erase, RomInstaller.inspect(first));
            work = Files.createTempDirectory(folder, "work").toFile();
            installer = new RomInstaller(plan, new RomInstaller.Link() {
                public FastbootClient client() { return first; }
                public FastbootClient reconnect(boolean userspace) { onRestart.run(); return phone.connect(); }
            }, work, in -> new ByteArrayInputStream(flip(all(in))), this);
        }
        public void step(int index) { if (index == stopAt) installer.stop(); }
        public void progress(double fraction, String detail) { check(fraction <= 1, "progress stays within its range"); }
        public void log(String message) {}
        void go() throws IOException { try { installer.run(); } finally { check(work.list().length == 0, "no temporary images are left behind"); } }
        String order() {
            StringBuilder s = new StringBuilder();
            for (RomPlan.Step step : plan.steps) s.append(step.action).append(step.partition.isEmpty() ? "" : ":" + step.partition + (step.otherSlot ? "!" : "")).append(' ');
            return s.toString().trim();
        }
    }
    static byte[] all(InputStream in) throws IOException { ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[999]; for (int n; (n = in.read(b)) > 0;) out.write(b, 0, n); return out.toByteArray(); }

    public static void main(String[] args) throws Exception {
        folder = Files.createTempDirectory("adbox-rom-checks-");
        try { reading(); images(); factory(); payloads(); trouble(); }
        finally { try (java.util.stream.Stream<Path> paths = Files.walk(folder)) { paths.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} }); } }
        System.out.println("PASS: " + checks + " ROM reading, planning, installation, restart, and failure checks.");
    }

    static void reading() throws Exception {
        byte[] packed = Base64.getDecoder().decode(BZIP2);
        check(Arrays.equals(all(new Bzip2Stream(new ByteArrayInputStream(packed))), bzipped()), "bzip2 decoding");
        for (int at : new int[]{4, 12, 40, packed.length / 2, packed.length - 3}) {
            byte[] bad = packed.clone(); bad[at] ^= 16;
            fails("damaged bzip2", () -> all(new Bzip2Stream(new ByteArrayInputStream(bad))));
        }
        fails("damaged bzip2", () -> all(new Bzip2Stream(new ByteArrayInputStream(packed, 0, packed.length / 2))));

        byte[] zip = zip(false, "folder/one.txt", "hello", "two.bin", image(90000));
        Path path = folder.resolve("plain.zip"); Files.write(path, zip);
        try (FileChannel channel = FileChannel.open(path)) {
            RomZip read = new RomZip(new RomSource(channel));
            check(read.entries.size() == 2 && read.text(read.find("ONE.txt")).equals("hello"), "ZIP entries and text");
            check(read.stored(read.find("two.bin")) == null && all(read.open(read.find("two.bin"))).length == 90000, "compressed entry");
        }
        fails("damaged or incomplete", () -> open(Arrays.copyOf(zip, zip.length - 200)));
        fails(".tgz", () -> open(new byte[]{0x1f, (byte)0x8b, 8, 0, 0}));
        byte[] tar = new byte[600]; System.arraycopy("ustar".getBytes(), 0, tar, 257, 5);
        fails("Samsung", () -> open(tar));
        fails("isn't a ROM", () -> open(new byte[700]));
        fails("recovery", () -> open(zip(false, "system.new.dat.br", new byte[9], "boot.img", new byte[9], "META-INF/com/google/android/updater-script", "x")));
        fails("only part of a ROM", () -> open(zip(false, "boot.img", new byte[9])));
        fails("super.img", () -> open(zip(false, "boot.img", new byte[9], "super.img", new byte[9])));

        List<RomRequirement> lines = RomRequirement.parse("require board=shiba|husky\nrequire version-bootloader=new*\nreject version-baseband=bad\nrequire-for-product:husky version-cdma=7\nrequire partition-exists=vendor\n\n");
        check(lines.size() == 5 && lines.get(0).name.equals("product") && lines.get(0).options.equals(Arrays.asList("shiba", "husky")), "android-info device line");
        check(lines.get(1).accepts("new-5") && !lines.get(1).accepts("old") && !lines.get(2).accepts("bad") && lines.get(2).accepts("good") && lines.get(3).product.equals("husky"), "android-info rules");
    }

    static final byte[] BOOT = image(40000), INIT = image(8192), VBMETA = image(4096), SYSTEM = image(131072), VENDOR = image(61440), PRODUCT = image(20480), OTHER = image(8192);
    static final byte[] LAYOUT = "system_a,system_b,vendor_a,vendor_b,product_a,product_b".getBytes();

    static void images() throws Exception {
        String info = "version 1\n# made by the build\nflash boot\nflash init_boot\nflash --apply-vbmeta vbmeta\nreboot fastboot\nupdate-super\nflash product\nflash system\nflash --slot-other system system_other.img\nflash vendor\nif-wipe erase userdata\nif-wipe erase metadata\n";
        Object[] files = {"android-info.txt", "require board=shiba|husky\n", "boot.img", BOOT, "init_boot.img", INIT, "vbmeta.img", VBMETA, "system.img", SYSTEM, "vendor.img", VENDOR, "product.img", PRODUCT, "system_other.img", OTHER, "super_empty.img", LAYOUT, "userdata.img", new byte[50]};
        Object[] guided = Arrays.copyOf(files, files.length + 2); guided[files.length] = "fastboot-info.txt"; guided[files.length + 1] = info;

        Phone phone = new Phone(); phone.contents.put("boot_b", new byte[]{1}); phone.logical.put("stale_a", 300000);
        Run run = new Run(phone, open(zip(false, guided)), true, true); run.go();
        check(run.plan.rom.products.equals(Arrays.asList("shiba", "husky")) && run.plan.rom.kind == RomPackage.Kind.IMAGES, "image ZIP details");
        check(run.order().equals("VERIFY CHECK FLASH:boot FLASH:init_boot FLASH:vbmeta RESTART_FASTBOOTD UPDATE_SUPER MAKE_ROOM FLASH:product FLASH:system FLASH:system! FLASH:vendor ERASE:userdata ERASE:metadata ERASE:cache FINISH"), "fastboot-info order: " + run.order());
        check(phone.holds("boot_a", BOOT) && phone.holds("init_boot_a", INIT) && phone.holds("vbmeta_a", VBMETA), "boot images reach the active slot");
        check(phone.holds("system_a", SYSTEM) && phone.holds("vendor_a", VENDOR) && phone.holds("product_a", PRODUCT) && phone.holds("system_b", OTHER), "system images reach super, split to fit the buffer");
        check(!phone.logical.containsKey("stale_a") && phone.order("update-super:super:wipe") > 0 && phone.contents.get("boot_b").length == 1, "super is rebuilt and the other slot's boot is untouched");
        check(phone.erased.equals(new LinkedHashSet<>(Arrays.asList("userdata", "metadata"))) && phone.booted && run.installer.restarted() && run.installer.changed(), "data erased once, missing cache skipped, phone restarted");
        check(phone.order("set_active:a") >= 0 && phone.order("set_active:a") < phone.order("flash:boot_a"), "slot prepared before writing");

        phone = new Phone(); run = new Run(phone, open(zip(true, files)), true, false); run.go();
        check(run.order().equals("VERIFY CHECK FLASH:boot FLASH:init_boot FLASH:vbmeta RESTART_FASTBOOTD UPDATE_SUPER MAKE_ROOM FLASH:product FLASH:system FLASH:system! FLASH:vendor FINISH"), "built-in order: " + run.order());
        check(phone.holds("system_a", SYSTEM) && phone.erased.isEmpty() && phone.order("update-super:super") > 0, "keeping data neither erases nor wipes super");

        // An older phone: no slots, no super, everything from the bootloader.
        phone = new Phone(); phone.slotted = false; phone.hasSuper = false; phone.physical.clear();
        for (String p : Arrays.asList("boot", "recovery", "system", "vendor", "userdata", "cache")) phone.physical.put(p, 200000);
        run = new Run(phone, open(zip(false, "boot.img", BOOT, "recovery.img", INIT, "system.img", SYSTEM, "vendor.img", VENDOR, "system_other.img", OTHER)), false, true); run.go();
        check(run.order().equals("VERIFY CHECK FLASH:boot FLASH:recovery FLASH:system FLASH:vendor ERASE:userdata ERASE:cache ERASE:metadata FINISH") && phone.restarts == 1, "phone without slots: " + run.order());
        check(phone.holds("system", SYSTEM) && phone.holds("recovery", INIT) && phone.erased.contains("cache") && run.plan.rom.products.isEmpty(), "phone without slots is installed in place");

        // A verification footer is repeated at the end of a larger partition.
        byte[] signed = image(8192); System.arraycopy("AVBf".getBytes(), 0, signed, 8192 - 64, 4);
        phone = new Phone(); run = new Run(phone, open(zip(false, "boot.img", signed, "system.img", PRODUCT, "super_empty.img", LAYOUT)), false, false); run.go();
        byte[] boot = phone.contents.get("boot_a");
        check(Arrays.equals(Arrays.copyOf(boot, 8192), signed) && Arrays.equals(Arrays.copyOfRange(boot, boot.length - 64, boot.length), Arrays.copyOfRange(signed, 8192 - 64, 8192)), "verification footer placed at the partition end");

        fails("fastboot-info.txt has a line", () -> new Run(new Phone(), open(zip(false, "boot.img", BOOT, "system.img", SYSTEM, "fastboot-info.txt", "version 1\nflash boot\noem format\n")), false, false));
        fails("fastboot-info.txt has a line", () -> new Run(new Phone(), open(zip(false, "boot.img", BOOT, "system.img", SYSTEM, "fastboot-info.txt", "version 2\nflash system\n")), false, false));
        fails("missing dtbo.img", () -> new Run(new Phone(), open(zip(false, "boot.img", BOOT, "system.img", SYSTEM, "fastboot-info.txt", "version 1\nflash dtbo\nflash system\n")), false, false));
    }

    static void factory() throws Exception {
        byte[] bootloader = image(60000), radio = image(45000);
        byte[] inner = zip(false, "android-info.txt", "require board=shiba\nrequire version-bootloader=new\n", "boot.img", BOOT, "system.img", SYSTEM, "super_empty.img", LAYOUT);
        for (boolean store : new boolean[]{true, false}) {
            byte[] file = zip(store, "shiba-1/flash-all.sh", "#!/bin/sh", "shiba-1/bootloader-shiba-new.img", bootloader, "shiba-1/radio-shiba-5.img", radio, "shiba-1/image-shiba-1.zip", inner);
            Phone phone = new Phone(); phone.nextBootloader = "new"; phone.userspace = true;
            Run run = new Run(phone, open(file), true, true); run.go();
            check(run.plan.rom.kind == RomPackage.Kind.FACTORY, "factory ZIP details");
            check(run.order().startsWith("VERIFY RESTART_BOOTLOADER FLASH:bootloader RESTART_BOOTLOADER FLASH:radio RESTART_BOOTLOADER CHECK FLASH:boot RESTART_FASTBOOTD"), "factory order: " + run.order());
            check(phone.holds("bootloader_a", bootloader) && phone.holds("radio_a", radio) && phone.holds("system_a", SYSTEM) && phone.restarts == 5, "factory ROM installed through every restart");
        }
        Phone phone = new Phone(); Run run = new Run(phone, open(zip(true, "bootloader-x.img", bootloader, "image-x.zip", inner)), false, true);
        fails("needs version-bootloader new", run::go); check(!run.installer.changed() && phone.contents.isEmpty(), "an unmet version stops before any write");
    }

    static void payloads() throws Exception {
        byte[] system = join(image(24576), bzipped(), new byte[8192], image(40960)), vendor = image(61440), boot = image(16384), modem = image(65536);
        Map<String, byte[]> images = new LinkedHashMap<>(); images.put("boot", boot); images.put("modem", modem); images.put("my_product", vendor); images.put("system", system);
        byte[] payload = payload(0, -1, images, "system", "my_product");
        String metadata = "ota-type=AB\npost-build=brand/shiba/shiba:16/BP4A.1/77:user/release-keys\npre-device=shiba|husky\n";
        byte[] file = zip(true, "META-INF/com/android/metadata", metadata, "payload.bin", payload, "payload_properties.txt", "x");

        Phone phone = new Phone(); phone.logical.put("system_a", 4096); phone.snapshot = "merging";
        Run run = new Run(phone, open(file), false, true); run.go(); RomPackage rom = run.plan.rom;
        check(rom.kind == RomPackage.Kind.PAYLOAD && rom.android.equals("16") && rom.build.equals("BP4A.1") && rom.securityPatch.equals("2026-11-05") && rom.products.contains("husky"), "payload details");
        check(run.order().equals("VERIFY RESTART_FASTBOOTD CHECK MAKE_ROOM FLASH:my_product FLASH:system FLASH:boot ERASE:userdata ERASE:cache ERASE:metadata FINISH"), "payload order: " + run.order());
        check(phone.holds("system_a", system) && phone.holds("my_product_a", vendor) && phone.holds("boot_a", boot) && !phone.contents.containsKey("modem_a"), "every storage type unpacks, and firmware stays out unless chosen");
        check(phone.snapshot.equals("none") && phone.order("snapshot-update:cancel") < phone.order("set_active:a") && phone.order("create-logical-partition:my_product_a:0") > 0, "an unfinished update is cancelled and missing partitions are created");

        phone = new Phone(); phone.slot = "b"; run = new Run(phone, open(payload), true, false); run.go();
        check(phone.holds("modem_b", modem) && phone.holds("system_b", system) && phone.erased.isEmpty() && run.plan.rom.products.isEmpty(), "bare payload.bin with firmware, slot B");

        // Super is full of the other slot's system and leftover update data.
        phone = new Phone(); phone.logical.put("system_a", 4096); phone.logical.put("system_b", 200000); phone.logical.put("system_a-cow", 150000); phone.logical.put("unrelated", 4096);
        run = new Run(phone, open(file), false, false); run.go();
        check(phone.holds("system_a", system) && !phone.logical.containsKey("system_b") && !phone.logical.containsKey("system_a-cow") && phone.logical.containsKey("unrelated"), "room is made from known leftovers only");
        phone = new Phone(); phone.capacity = 90000; run = new Run(phone, open(file), false, false);
        fails("doesn't fit", run::go); check(phone.contents.isEmpty(), "a ROM that can't fit fails before any image is written");

        // Slots without super: all from the bootloader.
        phone = new Phone(); phone.hasSuper = false;
        for (String s : Arrays.asList("_a", "_b")) { phone.physical.put("system" + s, 100000); phone.physical.put("my_product" + s, 70000); }
        run = new Run(phone, open(payload(0, -1, images)), false, false); run.go();
        check(phone.restarts == 1 && phone.holds("system_a", system) && run.order().equals("VERIFY CHECK FLASH:system FLASH:boot FINISH"), "payload without super: " + run.order());

        fails("incremental update", () -> open(payload(3, -1, images)));
        fails("incremental update", () -> open(payload(0, 5, images)));
        fails("only part of a ROM", () -> open(payload(0, -1, Collections.singletonMap("boot", boot))));
        fails("incomplete", () -> open(Arrays.copyOf(payload, 300)));
    }

    static void trouble() throws Exception {
        Map<String, byte[]> images = new LinkedHashMap<>(); images.put("boot", image(16384)); images.put("system", image(81920));
        byte[] payload = payload(0, -1, images, "system"), damaged = payload.clone(); damaged[damaged.length - 10] ^= 1;
        Phone phone = new Phone(); Run run = new Run(phone, open(damaged), false, true);
        fails("damaged or incomplete", run::go); check(!run.installer.changed() && !phone.userspace && phone.contents.isEmpty(), "damaged payload found before the phone is touched");
        byte[] zip = zip(true, "boot.img", BOOT, "system.img", SYSTEM); for (int i = zip.length - 70000; i < zip.length - 69990; i++) zip[i] ^= 1;
        phone = new Phone(); run = new Run(phone, open(zip), false, true);
        fails("damaged", run::go); check(phone.contents.isEmpty(), "damaged image found by its checksum");

        phone = new Phone(); phone.unlocked = false; run = new Run(phone, open(payload), false, true);
        fails("bootloader is locked", run::go); check(!run.installer.changed(), "locked phone is left alone");
        phone = new Phone(); phone.startsFastbootd = false; run = new Run(phone, open(payload), false, true);
        fails("can't start fastbootd", run::go); check(!run.installer.changed(), "missing fastbootd stops before any write");
        Phone swapped = new Phone(); run = new Run(swapped, open(payload), false, true); run.onRestart = () -> swapped.serial = "PHONE2";
        fails("different phone", run::go); check(swapped.contents.isEmpty() && !run.installer.changed(), "a swapped phone is never written to");
        Phone back = new Phone(); run = new Run(back, open(payload), false, true); run.onRestart = () -> back.userspace = false;
        fails("instead of fastbootd", run::go);

        phone = new Phone(); phone.dropAfterFlashes = 1; run = new Run(phone, open(payload), false, true);
        try { run.go(); throw new AssertionError("lost cable ignored"); } catch (IOException expected) { check(run.installer.changed() && !phone.booted, "a pulled cable reports a partly installed phone"); }
        phone.dropAfterFlashes = -1; run = new Run(phone, open(payload), false, true); run.go();
        check(run.plan.steps.get(1).action == RomPlan.Action.CHECK && phone.holds("system_a", images.get("system")) && phone.booted, "trying again from fastbootd completes the installation");

        phone = new Phone(); run = new Run(phone, open(payload), false, true); run.stopAt = 4;
        try { run.go(); throw new AssertionError("stop ignored"); } catch (RomInstaller.Stopped expected) { check(phone.contents.isEmpty() && run.installer.changed(), "stopping takes effect before the next write"); }
    }
}
