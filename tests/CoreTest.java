import java.nio.file.*;
import java.net.*;
import javax.tools.ToolProvider;

/** Runs without Gradle or an Android SDK; requires a JDK compiler module. */
class CoreTest {
    public static void main(String[] args) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("A full JDK is required");
        Path output = Files.createTempDirectory("adbox-core-checks-");
        String dir = "app/src/main/java/dev/adbox/toolkit/";
        int result = compiler.run(null, System.out, System.err, "-source", "17", "-target", "17", "-Xlint:-options", "-d", output.toString(),
            dir+"adb/AdbChannel.java", dir+"adb/AdbIdentity.java", dir+"adb/AdbWireConnection.java", dir+"usb/UsbAdbOutputStream.java", dir+"usb/QueuedUsbTransport.java", dir+"adb/SyncTransfer.java", dir+"adb/AdbResponses.java", dir+"fastboot/FastbootClient.java", dir+"fastboot/FastbootDiagnostics.java", dir+"fastboot/FastbootImageSelection.java", dir+"adb/SideloadClient.java", dir+"adb/ShellV2.java", dir+"adb/TerminalBuffer.java", dir+"fastboot/SparseImage.java", dir+"adb/TarSafety.java", dir+"fastboot/ImageFlasher.java", dir+"rom/RomSource.java", dir+"rom/RomZip.java", dir+"rom/Bzip2Stream.java", dir+"rom/Payload.java", dir+"rom/RomRequirement.java", dir+"rom/RomPackage.java", dir+"rom/RomPlan.java", dir+"rom/RomInstaller.java", "tests/CoreChecks.java", "tests/FastbootChecks.java", "tests/FastbootDiagnosticsChecks.java", "tests/AdvancedChecks.java", "tests/UsbChecks.java", "tests/QueuedUsbChecks.java", "tests/OutputChecks.java", "tests/RomChecks.java");
        if (result != 0) throw new IllegalStateException("Core compilation failed: " + result);
        try(var loader = new URLClassLoader(new URL[]{output.toUri().toURL()})) {
            loader.loadClass("CoreChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("FastbootChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("FastbootDiagnosticsChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("RomChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("dev.adbox.toolkit.adb.OutputChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("AdvancedChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("UsbChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
            loader.loadClass("QueuedUsbChecks").getMethod("main", String[].class).invoke(null, (Object)new String[0]);
        } finally {
            try(var paths=Files.walk(output)){paths.sorted(java.util.Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(Exception ignored){}});}
        }
    }
}
