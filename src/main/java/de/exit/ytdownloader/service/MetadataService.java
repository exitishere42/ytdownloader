package de.exit.ytdownloader.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.exit.ytdownloader.core.DependencyManager;
import de.exit.ytdownloader.model.VideoMetadata;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class MetadataService {

    private final DependencyManager dependencyManager;
    private final ObjectMapper objectMapper;

    public MetadataService(DependencyManager dependencyManager) {
        this.dependencyManager = dependencyManager;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Ruft asynchron die Metadaten eines YouTube-Videos ab.
     */
    public CompletableFuture<VideoMetadata> fetchMetadataAsync(String url) {
        return CompletableFuture.supplyAsync(() -> {
            Path ytDlp = dependencyManager.findYtDlp();
            if (!dependencyManager.isYtDlpInstalled()) {
                try {
                    ytDlp = dependencyManager.ensureYtDlpAsync(null).get(60, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException("yt-dlp ist noch nicht bereitgestellt: " + e.getMessage());
                }
            }

            try {
                ProcessBuilder pb = new ProcessBuilder(
                        ytDlp.toAbsolutePath().toString(),
                        "--dump-json",
                        "--no-playlist",
                        "--no-warnings",
                        "--skip-download",
                        url
                );
                pb.redirectErrorStream(true);

                Process process = pb.start();

                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output.append(line);
                    }
                }

                boolean finished = process.waitFor(20, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new RuntimeException("Zeitüberschreitung beim Laden der Video-Informationen.");
                }

                if (process.exitValue() != 0) {
                    throw new RuntimeException("Video konnte nicht geladen werden (ungültige URL oder geschütztes Video).");
                }

                VideoMetadata metadata = objectMapper.readValue(output.toString(), VideoMetadata.class);
                if (metadata.getWebpageUrl() == null || metadata.getWebpageUrl().isBlank()) {
                    metadata.setWebpageUrl(url);
                }
                return metadata;
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        });
    }

    /**
     * Prüft, ob eine Eingabe eine URL ist oder ein Suchbegriff.
     */
    public static boolean isUrl(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String trimmed = input.trim().toLowerCase();
        return trimmed.startsWith("http://")
                || trimmed.startsWith("https://")
                || trimmed.contains("youtube.com/")
                || trimmed.contains("youtu.be/");
    }

    /**
     * Sucht asynchron nach YouTube-Videos über yt-dlp (ytsearch).
     */
    public CompletableFuture<List<VideoMetadata>> searchVideosAsync(String query, int limit) {
        return CompletableFuture.supplyAsync(() -> {
            if (query == null || query.isBlank()) {
                return List.of();
            }

            Path ytDlp = dependencyManager.findYtDlp();
            if (!dependencyManager.isYtDlpInstalled()) {
                try {
                    ytDlp = dependencyManager.ensureYtDlpAsync(null).get(60, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException("yt-dlp ist noch nicht bereitgestellt: " + e.getMessage());
                }
            }

            int safeLimit = Math.max(1, Math.min(limit, 15));
            String searchTarget = "ytsearch" + safeLimit + ":" + query.trim();

            try {
                ProcessBuilder pb = new ProcessBuilder(
                        ytDlp.toAbsolutePath().toString(),
                        "--dump-json",
                        "--flat-playlist",
                        "--no-warnings",
                        "--skip-download",
                        searchTarget
                );
                pb.redirectErrorStream(true);

                Process process = pb.start();
                List<VideoMetadata> results = new ArrayList<>();

                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String trimmed = line.trim();
                        if (!trimmed.startsWith("{")) {
                            continue;
                        }
                        try {
                            VideoMetadata meta = objectMapper.readValue(trimmed, VideoMetadata.class);
                            if ((meta.getWebpageUrl() == null || meta.getWebpageUrl().isBlank())
                                    && meta.getId() != null && !meta.getId().isBlank()) {
                                meta.setWebpageUrl("https://www.youtube.com/watch?v=" + meta.getId());
                            }
                            if ((meta.getThumbnailUrl() == null || meta.getThumbnailUrl().isBlank())
                                    && meta.getId() != null && !meta.getId().isBlank()) {
                                meta.setThumbnailUrl("https://i.ytimg.com/vi/" + meta.getId() + "/hqdefault.jpg");
                            }
                            results.add(meta);
                        } catch (Exception ignored) {
                        }
                    }
                }

                boolean finished = process.waitFor(25, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new RuntimeException("Zeitüberschreitung bei der YouTube-Suche.");
                }

                return results;
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        });
    }
}
