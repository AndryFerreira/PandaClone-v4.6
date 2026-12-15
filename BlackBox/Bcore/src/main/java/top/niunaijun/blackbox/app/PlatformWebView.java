package top.niunaijun.blackbox.app;

import android.os.Build;
import android.webkit.WebView;
import java.io.File;
import java.io.IOException;

/** Android WebView, with the stock provider and its default security policy. */
final class PlatformWebView {
    private static String configuredSuffix;
    private PlatformWebView() {}

    static synchronized void prepare(File userDirectory, String packageName, String processName) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw new IllegalStateException("WebView profile isolation requires Android 9 or later");
        }
        final String suffix;
        try {
            suffix = WebViewStorageIdentity.suffix(userDirectory, packageName, processName);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("WebView storage could not be isolated", e);
        }
        if (suffix.equals(configuredSuffix)) return;
        if (configuredSuffix != null) {
            throw new IllegalStateException("WebView process already belongs to a different profile");
        }
        // The framework throws if this process initialized WebView before this point.
        // Do not continue with a shared default data directory in that case.
        WebView.setDataDirectorySuffix(suffix);
        configuredSuffix = suffix;
    }
}
