package de.exit.ytdownloader.service;

import de.exit.ytdownloader.core.DependencyManager;
import de.exit.ytdownloader.model.VideoMetadata;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MetadataServiceSearchTest {

    @Test
    void testIsUrlDetectsUrlsAndQueriesCorrectly() {
        assertTrue(MetadataService.isUrl("https://www.youtube.com/watch?v=jNQXAC9IVRw"));
        assertTrue(MetadataService.isUrl("http://youtu.be/jNQXAC9IVRw"));
        assertTrue(MetadataService.isUrl("youtube.com/watch?v=abc"));

        assertFalse(MetadataService.isUrl("Me at the zoo"));
        assertFalse(MetadataService.isUrl("lofi hip hop radio"));
        assertFalse(MetadataService.isUrl(""));
        assertFalse(MetadataService.isUrl(null));
    }

    @Test
    void testSearchVideosReturnsResults() throws Exception {
        DependencyManager dm = new DependencyManager();
        MetadataService service = new MetadataService(dm);

        List<VideoMetadata> results = service.searchVideosAsync("Me at the zoo", 3).get(30, TimeUnit.SECONDS);

        assertNotNull(results);
        assertFalse(results.isEmpty(), "Search results must not be empty");
        assertTrue(results.size() <= 3, "Search results must respect limit");

        VideoMetadata first = results.get(0);
        assertNotNull(first.getId());
        assertNotNull(first.getTitle());
        assertNotNull(first.getWebpageUrl());
        assertTrue(first.getWebpageUrl().startsWith("https://"));
    }
}
