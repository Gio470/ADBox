package dev.adbox.toolkit.rom;

import java.io.*;
import java.util.*;

/** A full ROM: what it contains, which phones it is for, and access to each image. */
public final class RomPackage implements Closeable {
    public enum Kind { IMAGES, FACTORY, PAYLOAD }
    /** When an image is written. UNUSED ones are shown but stay out of an installation. */
    public enum Role { BOOTLOADER, RADIO, BOOT, SYSTEM, OTHER_SLOT, FIRMWARE, UNUSED }

    /** The ROM is fine, but recovery has to install it. */
    public static final class NeedsRecovery extends IOException { NeedsRecovery(String message) { super(message); } }

    public static final class Image {
        public final String file, partition; public final long size; public final Role role;
        /** Known to live inside super. Only payloads say so; for image ZIPs the phone is asked. */
        public final boolean logical;
        private final RomZip zip; private final RomZip.Entry entry; private final Payload.Part part;
        private Image(String file, String partition, Role role, RomZip zip, RomZip.Entry entry) { this.file = file; this.partition = partition; this.role = role; this.size = entry.size; this.zip = zip; this.entry = entry; part = null; logical = false; }
        private Image(Payload.Part part, Role role, boolean logical) { file = part.name; partition = part.name; this.role = role; size = part.size; this.part = part; this.logical = logical; zip = null; entry = null; }
        /** How many bytes checking this image reads. */
        public long checkSize() { return part != null ? part.packed() : size; }
    }

    /** One entry of AOSP's fastboot image table: file, partition, and role. The order is the flashing order. */
    private static final String[][] KNOWN = {
        {"boot.img", "boot", "BOOT"}, {"init_boot.img", "init_boot", "BOOT"}, {"boot_other.img", "boot", "OTHER_SLOT"},
        {"dtbo.img", "dtbo", "BOOT"}, {"dt.img", "dts", "BOOT"}, {"odm.img", "odm", "SYSTEM"}, {"odm_dlkm.img", "odm_dlkm", "SYSTEM"},
        {"product.img", "product", "SYSTEM"}, {"pvmfw.img", "pvmfw", "BOOT"}, {"recovery.img", "recovery", "BOOT"},
        {"system.img", "system", "SYSTEM"}, {"system_dlkm.img", "system_dlkm", "SYSTEM"}, {"system_ext.img", "system_ext", "SYSTEM"},
        {"system_other.img", "system", "OTHER_SLOT"}, {"vbmeta.img", "vbmeta", "BOOT"}, {"vbmeta_system.img", "vbmeta_system", "BOOT"},
        {"vbmeta_vendor.img", "vbmeta_vendor", "BOOT"}, {"vendor.img", "vendor", "SYSTEM"}, {"vendor_boot.img", "vendor_boot", "BOOT"},
        {"vendor_dlkm.img", "vendor_dlkm", "SYSTEM"}, {"vendor_kernel_boot.img", "vendor_kernel_boot", "BOOT"}, {"vendor_other.img", "vendor", "OTHER_SLOT"}
    };

    public final String name;
    public final Kind kind;
    public final List<Image> images;
    /** Device names the ROM was built for, or empty when it does not say. */
    public final List<String> products;
    public final String android, build, securityPatch;
    public final List<RomRequirement> requirements;
    /** The ROM's own flashing order, or null. */
    final String fastbootInfo;
    /** The empty super layout, or null. */
    final Image superEmpty;
    private final Payload payload;
    private final List<Closeable> sources = new ArrayList<>();

    private RomPackage(String name, Kind kind, List<Image> images, List<String> products, String fingerprint, String patch, List<RomRequirement> requirements, String fastbootInfo, Image superEmpty, Payload payload) {
        this.name = name; this.kind = kind; this.images = Collections.unmodifiableList(images); this.products = Collections.unmodifiableList(products);
        this.requirements = Collections.unmodifiableList(requirements); this.fastbootInfo = fastbootInfo; this.superEmpty = superEmpty; this.payload = payload;
        // brand/product/device:android/build/incremental:type/keys
        String[] pieces = fingerprint.split("[:/]");
        android = pieces.length >= 6 ? pieces[3] : ""; build = pieces.length >= 6 ? pieces[4] : ""; securityPatch = patch;
    }

    /**
     * Takes over the source and closes it, with the package or when the ROM can't be read.
     * @param spare where a ROM inside another archive is unpacked when it cannot be read in place
     */
    public static RomPackage open(RomSource source, String name, File spare) throws IOException {
        List<Closeable> sources = new ArrayList<>(); sources.add(source);
        try { RomPackage rom = read(source, name, spare, sources); rom.sources.addAll(sources); return rom; }
        catch (IOException | RuntimeException e) { for (Closeable open : sources) try { open.close(); } catch (IOException ignored) {} throw e; }
    }
    @Override public void close() throws IOException { for (Closeable source : sources) source.close(); }

    private static RomPackage read(RomSource source, String name, File spare, List<Closeable> sources) throws IOException {
        byte[] start = source.bytes(0, (int)Math.min(source.size(), 512));
        if (Payload.matches(start)) return payload(source, name, Collections.emptyMap());
        if (start.length > 1 && (start[0] & 255) == 0x1f && (start[1] & 255) == 0x8b)
            throw new IOException("This is a .tgz package, the format Xiaomi uses for its fastboot ROMs. ADBox can't read those. Look for the ROM's recovery or OTA ZIP.");
        if (start.length >= 262 && new String(start, 257, 5, "US-ASCII").equals("ustar"))
            throw new IOException("This is a .tar package. Samsung phones install those in Download mode, which ADBox doesn't support.");
        if (start.length < 4 || start[0] != 'P' || start[1] != 'K') throw new IOException("This file isn't a ROM ADBox can read. Choose a ROM ZIP or a payload.bin.");

        RomZip zip = new RomZip(source);
        Map<String, String> metadata = new HashMap<>();
        for (RomZip.Entry about : zip.entries) if (about.name.equals("META-INF/com/android/metadata")) for (String line : zip.text(about).split("\n")) { int at = line.indexOf('='); if (at > 0) metadata.put(line.substring(0, at).trim(), line.substring(at + 1).trim()); }
        RomZip.Entry packed = zip.find("payload.bin");
        if (packed != null) return payload(inside(zip, packed, spare, sources), name, metadata);
        for (RomZip.Entry entry : zip.entries) {
            String file = entry.fileName().toLowerCase(Locale.ROOT);
            if (file.contains(".new.dat") || file.endsWith(".transfer.list") || file.equals("updater-script")) throw new NeedsRecovery("This ROM installs from recovery. Use Sideload for it.");
        }
        for (RomZip.Entry entry : zip.entries) {
            String file = entry.fileName().toLowerCase(Locale.ROOT);
            if (file.startsWith("image-") && file.endsWith(".zip")) return images(new RomZip(inside(zip, entry, spare, sources)), zip, name);
        }
        return images(zip, null, name);
    }
    private static RomSource inside(RomZip zip, RomZip.Entry entry, File spare, List<Closeable> sources) throws IOException {
        RomSource stored = zip.stored(entry);
        if (stored != null) return stored;
        if (entry.size > spare.getAbsoluteFile().getParentFile().getUsableSpace()) throw new IOException("This phone needs " + megabytes(entry.size) + " of free space to open the ROM.");
        try (InputStream in = zip.open(entry); OutputStream out = new FileOutputStream(spare)) { byte[] bytes = new byte[262144]; for (int n; (n = in.read(bytes, 0, bytes.length)) >= 0;) out.write(bytes, 0, n); }
        RomSource unpacked = new RomSource(new RandomAccessFile(spare, "r").getChannel());
        sources.add(unpacked); return unpacked;
    }
    static String megabytes(long bytes) { return (bytes + 1048575) / 1048576 + " MB"; }

    private static RomPackage payload(RomSource source, String name, Map<String, String> metadata) throws IOException {
        Payload payload = new Payload(source);
        List<Image> images = new ArrayList<>();
        for (Payload.Part part : payload.parts) {
            Role role = Role.FIRMWARE;
            for (String[] known : KNOWN) if (known[1].equals(part.name) && !known[2].equals("OTHER_SLOT")) { role = Role.valueOf(known[2]); break; }
            if (part.name.equals("dtb")) role = Role.BOOT;
            boolean logical = payload.logical.contains(part.name);
            images.add(new Image(part, logical ? Role.SYSTEM : role, logical));
        }
        requireSystem(images);
        List<String> products = new ArrayList<>();
        for (String product : metadata.getOrDefault("pre-device", "").split("[|,]")) if (!product.trim().isEmpty()) products.add(product.trim());
        String patch = payload.securityPatch.isEmpty() ? metadata.getOrDefault("post-security-patch-level", "") : payload.securityPatch;
        return new RomPackage(name, Kind.PAYLOAD, images, products, metadata.getOrDefault("post-build", ""), patch, Collections.emptyList(), null, null, payload);
    }

    private static RomPackage images(RomZip zip, RomZip factory, String name) throws IOException {
        List<Image> images = new ArrayList<>();
        if (factory != null) for (RomZip.Entry entry : factory.entries) {
            String file = entry.fileName().toLowerCase(Locale.ROOT);
            if (!file.endsWith(".img")) continue;
            if (file.startsWith("bootloader")) images.add(new Image(entry.fileName(), "bootloader", Role.BOOTLOADER, factory, entry));
            else if (file.startsWith("radio")) images.add(new Image(entry.fileName(), "radio", Role.RADIO, factory, entry));
        }
        Map<String, RomZip.Entry> files = new LinkedHashMap<>();
        for (RomZip.Entry entry : zip.entries) {
            String file = entry.fileName().toLowerCase(Locale.ROOT);
            if (file.endsWith(".img") && files.put(file, entry) != null) throw new IOException("This ZIP has more than one " + file + ", so it isn't clear which to install.");
        }
        for (String[] known : KNOWN) { RomZip.Entry entry = files.remove(known[0]); if (entry != null) images.add(new Image(entry.fileName(), known[1], Role.valueOf(known[2]), zip, entry)); }
        RomZip.Entry layout = files.remove("super_empty.img");
        Image superEmpty = layout == null ? null : new Image(layout.fileName(), "super", Role.UNUSED, zip, layout);
        boolean wholeSuper = files.containsKey("super.img");
        for (RomZip.Entry entry : files.values()) images.add(new Image(entry.fileName(), entry.fileName().substring(0, entry.fileName().length() - 4), Role.UNUSED, zip, entry));
        if (images.isEmpty()) throw new IOException("There are no system images in this ZIP, so it isn't a ROM ADBox can install.");
        boolean system = false;
        for (Image image : images) system |= image.role == Role.SYSTEM;
        if (!system && wholeSuper) throw new IOException("This ROM keeps its system in one super.img, which the ROM installer can't check. Flash its images from Fastboot > Flash instead.");
        requireSystem(images);

        RomZip.Entry info = zip.find("android-info.txt"), order = zip.find("fastboot-info.txt");
        List<RomRequirement> requirements = info == null ? new ArrayList<>() : RomRequirement.parse(zip.text(info));
        List<String> products = new ArrayList<>();
        for (RomRequirement requirement : requirements) if (requirement.name.equals("product") && !requirement.reject && requirement.product.isEmpty()) products.addAll(requirement.options);
        return new RomPackage(name, factory == null ? Kind.IMAGES : Kind.FACTORY, images, products, "", "", requirements, order == null ? null : zip.text(order), superEmpty, null);
    }
    private static void requireSystem(List<Image> images) throws IOException {
        for (Image image : images) if (image.partition.equals("system") && image.role == Role.SYSTEM) return;
        throw new IOException("This file has no system image, so it's only part of a ROM. Flash single images from Fastboot > Flash instead.");
    }

    public Image image(String file) { for (Image image : images) if (image.file.equalsIgnoreCase(file)) return image; return null; }
    /** Images are unpacked one at a time, and a large one is also cut into parts of up to 1 GB. */
    public long spaceNeeded() {
        long most = 0;
        for (Image image : images) if (image.role != Role.UNUSED) most = Math.max(most, image.size);
        return most + Math.min(most, 1024L * 1024 * 1024);
    }

    /** Checks an image against the ROM's own checksums without unpacking it to storage. */
    public void verify(Image image, Payload.Progress progress) throws IOException {
        if (image.part != null) { payload.verify(image.part, progress); return; }
        byte[] bytes = new byte[262144];
        try (InputStream in = image.zip.open(image.entry)) { for (int n; (n = in.read(bytes, 0, bytes.length)) >= 0;) progress.done(n); }
    }
    public void extract(Image image, File destination, Payload.Unpacker xz, Payload.Progress progress) throws IOException {
        if (image.part != null) { payload.extract(image.part, destination, xz, progress); return; }
        byte[] bytes = new byte[262144];
        try (InputStream in = image.zip.open(image.entry); OutputStream out = new FileOutputStream(destination)) { for (int n; (n = in.read(bytes, 0, bytes.length)) >= 0;) { out.write(bytes, 0, n); progress.done(n); } }
    }
}
