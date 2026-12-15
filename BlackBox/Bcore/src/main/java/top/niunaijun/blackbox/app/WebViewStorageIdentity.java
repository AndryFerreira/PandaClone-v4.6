package top.niunaijun.blackbox.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * Gives platform WebView a process-stable storage namespace.
 * The generation belongs to the lifetime of the virtual user directory, not its recyclable ID.
 * Never selects or patches the platform WebView implementation.
 */
final class WebViewStorageIdentity {
    private WebViewStorageIdentity() {}

    static synchronized String suffix(File userDirectory, String packageName, String processName)
            throws IOException {
        if (packageName == null || packageName.isEmpty()
                || processName == null || processName.isEmpty()
                || packageName.indexOf(0) >= 0 || processName.indexOf(0) >= 0) {
            throw new IllegalArgumentException("WebView storage requires a package and process");
        }
        Path directory = userDirectory.toPath();
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Virtual user data directory is unavailable");
        }
        Path lockPath = directory.resolve(".panda-webview-generation.lock");
        Path valuePath = directory.resolve(".panda-webview-generation-v1");
        if (Files.isSymbolicLink(lockPath)) {
            throw new IOException("Invalid WebView storage lock");
        }
        String generation;
        try (RandomAccessFile lockFile = new RandomAccessFile(lockPath.toFile(), "rw");
             FileLock ignored = lockFile.getChannel().lock()) {
            if (Files.exists(valuePath, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(valuePath, LinkOption.NOFOLLOW_LINKS)
                        || Files.size(valuePath) != 36) {
                    throw new IOException("Invalid WebView storage generation");
                }
                generation = new String(Files.readAllBytes(valuePath), StandardCharsets.US_ASCII);
                try {
                    if (!UUID.fromString(generation).toString().equals(generation)) {
                        throw new IllegalArgumentException();
                    }
                } catch (IllegalArgumentException invalidGeneration) {
                    throw new IOException("Invalid WebView storage generation", invalidGeneration);
                }
            } else {
                generation = UUID.randomUUID().toString();
                Path temporary = Files.createTempFile(directory, ".panda-wv-", ".tmp");
                try {
                    try (FileOutputStream out = new FileOutputStream(temporary.toFile())) {
                        out.write(generation.getBytes(StandardCharsets.US_ASCII));
                        out.getFD().sync();
                    }
                    Files.move(temporary, valuePath, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // Android package and process names have no NULs. Separate tuple elements unambiguously.
            byte[] bytes = digest.digest((generation + "\0" + packageName + "\0" + processName)
                    .getBytes(StandardCharsets.UTF_8));
            final char[] hex = "0123456789abcdef".toCharArray();
            StringBuilder result = new StringBuilder("panda_v1_");
            for (byte b : bytes) {
                result.append(hex[(b & 255) >>> 4]).append(hex[b & 15]);
            }
            return result.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError("SHA-256 unavailable", impossible);
        }
    }
}
