package android.webkit;
public class WebView {
    public static boolean earlyInitialization;
    public static int attempts;
    public static String received;
    public static void setDataDirectorySuffix(String suffix) {
        attempts++;
        if (earlyInitialization) throw new IllegalStateException("WebView already initialized");
        received = suffix;
    }
}
