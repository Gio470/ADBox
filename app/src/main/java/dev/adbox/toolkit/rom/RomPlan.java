package dev.adbox.toolkit.rom;

import dev.adbox.toolkit.rom.RomPackage.*;
import java.io.IOException;
import java.util.*;

/**
 * The steps of an installation, decided before anything is written. Image ZIPs follow what
 * `fastboot update` does, including the order a ROM gives in fastboot-info.txt. Payloads were made for
 * an update running inside Android, so they go through fastbootd, which can write every partition.
 */
public final class RomPlan {
    public enum Action { VERIFY, RESTART_BOOTLOADER, RESTART_FASTBOOTD, CHECK, UPDATE_SUPER, MAKE_ROOM, FLASH, ERASE, FINISH }
    public static final class Step {
        public final Action action; public final Image image; public final String partition; public final boolean otherSlot;
        private Step(Action action, Image image, String partition, boolean otherSlot) { this.action = action; this.image = image; this.partition = partition; this.otherSlot = otherSlot; }
    }
    /** What the plan needs to know about the phone. */
    public static final class Target {
        public final boolean userspace, slots, usesSuper;
        public Target(boolean userspace, boolean slots, boolean usesSuper) { this.userspace = userspace; this.slots = slots; this.usesSuper = usesSuper; }
    }
    public final RomPackage rom;
    public final boolean erase;
    public final List<Step> steps;
    private final List<Step> list = new ArrayList<>();
    private boolean userspace;

    public RomPlan(RomPackage rom, boolean firmware, boolean erase, Target target) throws IOException {
        this.rom = rom; this.erase = erase; userspace = target.userspace;
        add(Action.VERIFY);
        if (rom.kind == Kind.PAYLOAD) payload(firmware); else images(firmware, target);
        if (erase) for (String partition : Arrays.asList("userdata", "cache", "metadata")) erase(partition);
        add(Action.FINISH);
        steps = Collections.unmodifiableList(list);
    }
    private void add(Action action) { list.add(new Step(action, null, "", false)); }
    private void flash(Image image) { flash(image, image.partition, image.role == Role.OTHER_SLOT); }
    private void flash(Image image, String partition, boolean otherSlot) { list.add(new Step(Action.FLASH, image, partition, otherSlot)); }
    private void erase(String partition) {
        for (Step step : list) if (step.action == Action.ERASE && step.partition.equals(partition)) return;
        list.add(new Step(Action.ERASE, null, partition, false));
    }
    private void fastbootd() { if (!userspace) add(Action.RESTART_FASTBOOTD); userspace = true; }
    private void bootloader() { add(Action.RESTART_BOOTLOADER); userspace = false; }

    private void payload(boolean firmware) {
        boolean logical = false;
        for (Image image : rom.images) logical |= image.logical;
        if (logical) fastbootd();
        add(Action.CHECK);
        if (logical) add(Action.MAKE_ROOM);
        // Boot images go last, so the fastbootd doing the work stays available for another try.
        for (Role role : Arrays.asList(Role.SYSTEM, Role.BOOT, Role.FIRMWARE))
            for (Image image : rom.images) if (image.role == role && (firmware || role != Role.FIRMWARE)) flash(image);
    }

    private void images(boolean firmware, Target target) throws IOException {
        if (firmware) for (Role role : Arrays.asList(Role.BOOTLOADER, Role.RADIO)) for (Image image : rom.images) if (image.role == role) {
            if (userspace) bootloader();
            flash(image); bootloader();
        }
        add(Action.CHECK);
        if (rom.fastbootInfo != null) { fastbootInfo(target); return; }
        if (rom.image("boot.img") == null) throw new IOException("This ROM has no boot.img, so it can't be installed as a whole. Flash single images from Fastboot > Flash instead.");
        for (Image image : rom.images) if (image.role == Role.BOOT) flash(image);
        if (rom.superEmpty != null || target.usesSuper) {
            fastbootd();
            if (rom.superEmpty != null) add(Action.UPDATE_SUPER);
            add(Action.MAKE_ROOM);
        }
        for (Image image : rom.images) if (image.role == Role.SYSTEM || image.role == Role.OTHER_SLOT && target.slots) flash(image);
    }

    private void fastbootInfo(Target target) throws IOException {
        boolean room = false;
        for (String line : rom.fastbootInfo.split("\n")) {
            List<String> words = new ArrayList<>(Arrays.asList(line.trim().split("\\s+")));
            if (words.get(0).isEmpty() || words.get(0).startsWith("#")) continue;
            if (words.get(0).equals("version")) {
                if (words.size() != 2 || !words.get(1).matches("[01]")) throw unsupported(line);
                continue;
            }
            if (words.get(0).equals("if-wipe")) { if (!erase) continue; words.remove(0); if (words.isEmpty()) throw unsupported(line); }
            String command = words.remove(0);
            if (command.equals("flash")) {
                boolean other = words.remove("--slot-other"); words.remove("--apply-vbmeta");
                if (words.isEmpty() || words.size() > 2) throw unsupported(line);
                String partition = words.get(0), file = words.size() == 2 ? words.get(1) : partition + ".img";
                Image image = rom.image(file);
                if (image == null) throw new IOException("This ROM is missing " + file + ", which its own instructions need.");
                if (other && !target.slots) continue;
                // Space is cleared once, before the first partition that lives in super.
                if (userspace && !room && (image.role == Role.SYSTEM || image.role == Role.OTHER_SLOT)) { add(Action.MAKE_ROOM); room = true; }
                flash(image, partition, other);
            } else if (command.equals("reboot") && words.equals(Collections.singletonList("fastboot"))) fastbootd();
            else if (command.equals("reboot") && words.equals(Collections.singletonList("bootloader"))) bootloader();
            else if (command.equals("update-super") && words.isEmpty()) { if (rom.superEmpty != null) { fastbootd(); add(Action.UPDATE_SUPER); } }
            else if (command.equals("erase") && words.size() == 1) erase(words.get(0));
            else throw unsupported(line);
        }
        boolean flashes = false;
        for (Step step : list) flashes |= step.action == Action.FLASH && step.image.role == Role.SYSTEM;
        if (!flashes) throw new IOException("This ROM's instructions don't install a system, so ADBox can't use them.");
    }
    private static IOException unsupported(String line) { return new IOException("This ROM's fastboot-info.txt has a line ADBox doesn't know: " + line.trim()); }

    public List<Image> images() {
        Set<Image> images = new LinkedHashSet<>();
        for (Step step : steps) if (step.image != null) images.add(step.image);
        return new ArrayList<>(images);
    }
}
