package dev.adbox.toolkit.rom;

import dev.adbox.toolkit.fastboot.*;
import dev.adbox.toolkit.rom.RomPackage.Image;
import dev.adbox.toolkit.rom.RomPlan.*;
import java.io.*;
import java.util.*;

/** Carries out a {@link RomPlan}. Every phone restart goes through {@link Link}, which waits for it to return. */
public final class RomInstaller {
    public interface Link {
        FastbootClient client() throws IOException;
        /** Waits for the phone to come back after a restart and connects to it again. */
        FastbootClient reconnect(boolean userspace) throws IOException;
    }
    public interface Listener {
        void step(int index);
        /** @param fraction 0 to 1, or below 0 when it is unknown */
        void progress(double fraction, String detail);
        void log(String message);
    }
    public static final class Stopped extends IOException { public Stopped() { super("Installation stopped"); } }

    private final RomPlan plan;
    private final Link link;
    private final File folder;
    private final Payload.Unpacker xz;
    private final Listener listener;
    private FastbootClient client;
    private String slot = "", serial = "";
    private int slots;
    private volatile boolean stop, changed, restarted;

    public RomInstaller(RomPlan plan, Link link, File folder, Payload.Unpacker xz, Listener listener) { this.plan = plan; this.link = link; this.folder = folder; this.xz = xz; this.listener = listener; }

    /** Stops before the next write. A write that has started is always finished. */
    public void stop() { stop = true; }
    public boolean stopping() { return stop; }
    /** True once anything on the phone may have changed. */
    public boolean changed() { return changed; }
    /** False when the ROM is installed but the phone has to be restarted by hand. */
    public boolean restarted() { return restarted; }
    private void check() throws IOException { if (stop) throw new Stopped(); }

    /** Reads what {@link RomPlan} needs from a connected phone. */
    public static Target inspect(FastbootClient client) throws IOException {
        return new Target(yes(read(client, "is-userspace")), count(read(client, "slot-count")) > 1,
            !read(client, "super-partition-name").isEmpty() || FastbootClient.byteSize(read(client, "partition-size:super")) != null);
    }
    private static String read(FastbootClient client, String variable) throws IOException { try { return client.variable(variable).trim(); } catch (FastbootClient.Rejected unsupported) { return ""; } }
    private static boolean yes(String value) { return value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("true"); }
    private static int count(String value) { try { return Integer.decode(value); } catch (NumberFormatException e) { return 0; } }
    private String read(String variable) throws IOException { return read(client, variable); }
    private void send(String command) throws IOException { client.execute(command, listener::log); }
    private boolean logical(String partition) throws IOException { return read("is-logical:" + partition).equals("yes"); }

    public void run() throws IOException {
        client = link.client();
        String unlocked = read("unlocked");
        if (unlocked.equalsIgnoreCase("no") || unlocked.equalsIgnoreCase("false")) throw new IOException("The phone's bootloader is locked. Unlock it before installing a ROM.");
        serial = read("serialno"); readSlots();
        for (int i = 0; i < plan.steps.size(); i++) {
            check();
            Step step = plan.steps.get(i);
            listener.step(i); listener.progress(-1, "");
            switch (step.action) {
                case VERIFY: verify(); break;
                case RESTART_BOOTLOADER: restart(false); break;
                case RESTART_FASTBOOTD: restart(true); break;
                case CHECK: requirements(); prepare(); break;
                case UPDATE_SUPER: updateSuper(); break;
                case MAKE_ROOM: if (plan.rom.kind == RomPackage.Kind.PAYLOAD) resizeAll(); else emptyAll(); break;
                case FLASH: flash(step); break;
                case ERASE: erase(step.partition); break;
                case FINISH: finish(); break;
            }
        }
    }
    private void finish() throws IOException {
        restarted = true;
        try { send("reboot"); }
        catch (FastbootClient.Rejected refused) { restarted = false; listener.log("The phone refused to restart: " + refused.getMessage() + "\n"); }
        catch (IOException gone) { listener.log("The connection closed while restarting\n"); }
    }
    private void readSlots() throws IOException {
        slots = count(read("slot-count"));
        slot = read("current-slot"); if (slot.startsWith("_")) slot = slot.substring(1);
    }

    private void verify() throws IOException {
        List<Image> images = plan.images(); if (plan.rom.superEmpty != null) images.add(plan.rom.superEmpty);
        long total = 0; for (Image image : images) total += image.checkSize();
        long all = Math.max(1, total); long[] done = {0};
        for (Image image : images) {
            listener.log("Checking " + image.file + "\n");
            plan.rom.verify(image, bytes -> { check(); done[0] += bytes; listener.progress((double)done[0] / all, image.file); });
        }
    }

    private void restart(boolean userspace) throws IOException {
        String command = userspace ? "reboot-fastboot" : "reboot-bootloader";
        listener.log(userspace ? "Restarting into fastbootd\n" : "Restarting the bootloader\n");
        try { send(command); }
        catch (FastbootClient.Rejected refused) { throw new IOException(userspace ? "This phone can't start fastbootd (" + refused.getMessage() + "), which this ROM needs." : "The phone refused to restart its bootloader: " + refused.getMessage(), refused); }
        // Some bootloaders drop the connection before they answer.
        catch (IOException gone) { listener.log("The connection closed while restarting\n"); }
        client = link.reconnect(userspace);
        if (yes(read("is-userspace")) != userspace) throw new IOException(userspace ? "The phone came back in its bootloader instead of fastbootd. Its recovery may be damaged or missing." : "The phone came back in fastbootd instead of its bootloader.");
        String now = read("serialno");
        if (!serial.isEmpty() && !now.isEmpty() && !serial.equalsIgnoreCase(now)) throw new IOException("A different phone connected after the restart (" + now + "). Nothing was written to it.");
        readSlots();
    }

    private void requirements() throws IOException {
        String product = read("product");
        for (RomRequirement requirement : plan.rom.requirements) {
            // The device name was compared and confirmed before the installation started.
            if (requirement.name.equals("product") || !requirement.product.isEmpty() && !requirement.product.equals(product)) continue;
            if (requirement.name.equals("partition-exists")) {
                String partition = requirement.options.get(0), answer = read("has-slot:" + partition);
                if (!answer.equals("yes") && !answer.equals("no")) throw new IOException("This ROM needs a " + partition + " partition, which the phone doesn't have.");
                continue;
            }
            String value = read(requirement.name);
            if (value.isEmpty() || !requirement.accepts(value)) throw new IOException("This ROM " + (requirement.reject ? "doesn't work with " : "needs ") + requirement.name + " " + String.join(" or ", requirement.options) + ", and the phone has " + (value.isEmpty() ? "no such value" : value) + "."
                + (requirement.name.equals("version-bootloader") || requirement.name.equals("version-baseband") ? " Install the bootloader and radio too, or update them first." : ""));
        }
    }
    private void prepare() throws IOException {
        String update = read("snapshot-update-status");
        if (!update.isEmpty() && !update.equals("none")) { changed = true; listener.log("Cancelling an unfinished Android update\n"); send("snapshot-update:cancel"); }
        if (slots < 2) return;
        if (slot.isEmpty()) throw new IOException("The phone didn't say which slot it uses, so the ROM can't be placed safely.");
        // The slot is already in use. Selecting it again clears a mark that it can't start.
        changed = true;
        try { send("set_active:" + slot); } catch (FastbootClient.Rejected refused) { listener.log("Couldn't refresh slot " + slot + ": " + refused.getMessage() + "\n"); }
    }

    private File unpack(Image image) throws IOException {
        File file = File.createTempFile("image-", ".img", folder); boolean ready = false;
        try {
            long[] done = {0};
            plan.rom.extract(image, file, xz, bytes -> { check(); done[0] += bytes; listener.progress((double)done[0] / Math.max(1, image.size), "Unpacking " + image.file); });
            ready = true; return file;
        } finally { if (!ready) file.delete(); }
    }

    private void updateSuper() throws IOException {
        String name = read("super-partition-name"); if (name.isEmpty()) name = "super";
        File file = unpack(plan.rom.superEmpty);
        try (InputStream in = new FileInputStream(file)) {
            check(); changed = true;
            client.download(in, file.length(), listener::log, null);
            send("update-super:" + name + (plan.erase ? ":wipe" : ""));
        } finally { file.delete(); }
    }
    private String resolve(String partition, boolean other) throws IOException {
        if (!read("has-slot:" + partition).equals("yes")) return partition;
        if (slot.isEmpty()) throw new IOException("The phone didn't say which slot it uses, so " + partition + " can't be placed safely.");
        return partition + "_" + (other ? other(slot) : slot);
    }
    private static String other(String slot) { return slot.equals("a") ? "b" : "a"; }

    /** Image ZIPs: start every partition in super at zero, so the new sizes are laid out together. */
    private void emptyAll() throws IOException {
        for (Step step : plan.steps) if (step.action == Action.FLASH) {
            String partition = resolve(step.partition, step.otherSlot);
            if (logical(partition)) { changed = true; send("resize-logical-partition:" + partition + ":0"); }
        }
    }
    /** Payloads: set every final size before writing, so a ROM that doesn't fit fails here. */
    private void resizeAll() throws IOException {
        Map<String, Long> sizes = new LinkedHashMap<>(); List<String> spare = new ArrayList<>();
        for (Image image : plan.images()) if (image.logical) {
            String suffix = slots > 1 ? "_" + slot : "";
            sizes.put(image.partition + suffix, image.size);
            spare.add(image.partition + suffix + "-cow");
            if (slots > 1) { spare.add(image.partition + "_" + other(slot) + "-cow"); spare.add(image.partition + "_" + other(slot)); }
        }
        changed = true;
        for (String partition : sizes.keySet()) send(logical(partition) ? "resize-logical-partition:" + partition + ":0" : "create-logical-partition:" + partition + ":0");
        boolean freed = false;
        for (Map.Entry<String, Long> entry : sizes.entrySet()) {
            String command = "resize-logical-partition:" + entry.getKey() + ":" + entry.getValue();
            try { send(command); }
            catch (FastbootClient.Rejected full) {
                if (freed) throw new IOException("The ROM doesn't fit in the phone's system space: " + full.getMessage(), full);
                freed = true; listener.log("Making room by removing leftover update data and the other slot's system\n");
                for (String partition : spare) if (logical(partition)) send("delete-logical-partition:" + partition);
                try { send(command); } catch (FastbootClient.Rejected still) { throw new IOException("The ROM doesn't fit in the phone's system space: " + still.getMessage(), still); }
            }
        }
    }

    private void flash(Step step) throws IOException {
        String partition = resolve(step.partition, step.otherSlot);
        File file = unpack(step.image);
        try {
            check();
            boolean logical = logical(partition);
            if (logical) { changed = true; send("resize-logical-partition:" + partition + ":" + FastbootClient.expandedSize(file)); }
            else ImageFlasher.placeFooter(client, file, partition);
            listener.log(step.image.file + " → " + partition + "\n"); changed = true;
            ImageFlasher.flash(client, file, partition, folder, listener::log, (sent, total) -> listener.progress(sent >= total ? -1 : (double)sent / total, sent >= total ? "Writing " + partition : "Sending " + partition));
        } catch (FastbootClient.Rejected refused) { throw new IOException("The phone refused " + partition + ": " + refused.getMessage(), refused); }
        finally { file.delete(); }
    }
    private void erase(String partition) throws IOException {
        // Not every phone has cache or metadata; AOSP's fastboot skips what isn't there too.
        if (read("partition-type:" + partition).isEmpty()) { listener.log("No " + partition + " partition to erase\n"); return; }
        changed = true;
        try { send("erase:" + partition); }
        catch (FastbootClient.Rejected refused) { if (partition.equals("userdata")) throw new IOException("The phone refused to erase its data: " + refused.getMessage(), refused); listener.log("Couldn't erase " + partition + ": " + refused.getMessage() + "\n"); }
    }
}
