package top.niunaijun.blackbox.app;

import android.os.Build;
import android.webkit.WebView;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class WebViewRegression {
    private static int checks;
    private static final String APP = "com.example.myapplication";
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("child")) {
            System.out.println(WebViewStorageIdentity.suffix(new File(args[1]), APP, APP));
            return;
        }
        Path root = Files.createTempDirectory("panda-webview-tests");
        try {
            doChecks(root);
            System.out.println("PASS: " + checks + " checks (JVM; real filesystem + simulated Android WebView interface)");
        } finally {
            try (var stream = Files.walk(root)) {
                for (Path p : stream.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(p);
            }
        }
    }
    private static void doChecks(Path root) throws Exception {
        File first = Files.createDirectory(root.resolve("7")).toFile();
        File second = Files.createDirectory(root.resolve("8")).toFile();
        String key = WebViewStorageIdentity.suffix(first, APP, APP);
        check(key.matches("panda_v1_[a-f0-9]{64}"), "safe format");
        check(key.equals(WebViewStorageIdentity.suffix(first, APP, APP)), "stable across requests");
        check(key.equals(read(child(first))), "stable across JVM PID");
        check(!key.equals(WebViewStorageIdentity.suffix(first, APP, APP+":service")), "process separation");
        check(!key.equals(WebViewStorageIdentity.suffix(first, APP+".different", APP)), "package separation");
        check(!key.equals(WebViewStorageIdentity.suffix(second, APP, APP)), "instance separation");
        Path race = Files.createDirectory(root.resolve("race"));
        List<Process> ps = new ArrayList<>();
        for (int i = 0; i < 8; i++) ps.add(child(race.toFile()));
        Set<String> all = new HashSet<>();
        for (Process p : ps) all.add(read(p));
        check(all.size() == 1, "concurrent first start from 8 processes");
        check(all.iterator().next().matches("panda_v1_[a-f0-9]{64}"), "concurrent result format");

        WebView.earlyInitialization = true;
        expect(IllegalStateException.class, () -> PlatformWebView.prepare(first, APP, APP));
        check(WebView.received == null, "late startup was not accepted");
        WebView.earlyInitialization = false;
        PlatformWebView.prepare(first, APP, APP);
        check(key.equals(WebView.received), "passes key through official SDK surface");
        int calls = WebView.attempts;
        PlatformWebView.prepare(first, APP, APP);
        check(calls == WebView.attempts, "repeating same preparation is idempotent");
        expect(IllegalStateException.class, () -> PlatformWebView.prepare(second, APP, APP));
        check(calls == WebView.attempts, "never reassigns initialized process");
        Build.VERSION.SDK_INT = 27;
        expect(IllegalStateException.class, () -> PlatformWebView.prepare(first, APP, APP));
        Build.VERSION.SDK_INT = 37;
        expect(IllegalArgumentException.class, () -> WebViewStorageIdentity.suffix(first, "", APP));
        expect(IOException.class, () -> WebViewStorageIdentity.suffix(root.resolve("missing").toFile(), APP, APP));
        Path before = Files.move(first.toPath(), root.resolve("deleted"));
        check(Files.isDirectory(before), "old generation still identifiable");
        Files.createDirectory(first.toPath());
        String newKey = WebViewStorageIdentity.suffix(first, APP, APP);
        check(!key.equals(newKey), "reused numeric user gets fresh storage");
        Path broken = root.resolve("broken");
        Files.createDirectory(broken);
        Files.writeString(broken.resolve(".panda-webview-generation-v1"), "malformed");
        expect(IOException.class, () -> WebViewStorageIdentity.suffix(broken.toFile(), APP, APP));
        check(Files.readString(broken.resolve(".panda-webview-generation-v1")).equals("malformed"),
                "corrupt data rejected rather than silently regenerated");
    }
    private static Process child(File path) throws IOException {
        return new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").toString(),
                "-XX:-UsePerfData", "-cp", System.getProperty("java.class.path"), WebViewRegression.class.getName(), "child",
                path.toString()).redirectErrorStream(true).start();
    }
    private static String read(Process p) throws Exception {
        if (!p.waitFor(12, TimeUnit.SECONDS)) { p.destroyForcibly(); throw new AssertionError("Timed out"); }
        String out = new String(p.getInputStream().readAllBytes()).trim();
        if (p.exitValue() != 0) throw new AssertionError(out);
        return out;
    }
    private static void check(boolean yes, String what) {
        if (!yes) throw new AssertionError(what);
        ++checks; System.out.println("PASS: " + what);
    }
    interface Operation { void call() throws Exception; }
    private static void expect(Class<? extends Exception> type, Operation f) throws Exception {
        try { f.call(); }
        catch (Exception e) { check(type.isInstance(e), "rejects " + type.getSimpleName()); return; }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
}
