package at.technikum.genaiworker.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads key/value pairs from a {@code .env} file in the genai-worker project root.
 *
 * <p>{@link System#getenv(String)} reads the process environment, which does not
 * automatically contain a {@code .env} file. This helper loads
 * {@code genai-worker/.env} (e.g. {@code GEMINI_API_KEY=...},
 * {@code GEMINI_MODEL=...}) so those values can be used. Real environment
 * variables still take precedence when present (see callers); this only provides
 * the file-based values.
 *
 * Supported format: one {@code KEY=VALUE} per line, {@code #} comments, blank
 * lines, optional leading {@code export}, and single/double quoted values.
 */
public final class DotEnv {

    private static volatile Map<String, String> cache;

    private DotEnv() {
    }

    /** Returns the value for {@code key} from the {@code .env} file, or {@code null}. */
    public static String get(String key) {
        if (key == null) {
            return null;
        }
        return load().get(key);
    }

    /** Project-root {@code .env} file (genai-worker), or {@code null} if none exists. */
    public static Path envFile() {
        String userDir = System.getProperty("user.dir", ".");
        List<Path> candidates = List.of(
                Path.of(userDir, ".env"),
                Path.of(userDir, "genai-worker", ".env"),
                Path.of("genai-worker", ".env"),
                Path.of(".env"));
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static Map<String, String> load() {
        Map<String, String> local = cache;
        if (local != null) {
            return local;
        }
        synchronized (DotEnv.class) {
            if (cache == null) {
                cache = read();
            }
            return cache;
        }
    }

    private static Map<String, String> read() {
        Map<String, String> map = new HashMap<>();
        Path file = envFile();
        if (file == null) {
            return map;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (trimmed.startsWith("export ")) {
                    trimmed = trimmed.substring("export ".length()).trim();
                }
                int eq = trimmed.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                value = unquote(value);
                map.put(key, value);
            }
        } catch (IOException ignored) {
            // .env is optional; fall back to process environment / defaults.
        }
        return map;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
