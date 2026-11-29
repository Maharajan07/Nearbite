package com.nearbite.common.storage;

import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private static final MediaType IMAGE_WEBP = MediaType.parseMediaType("image/webp");
    private final FileStorage fileStorage;

    public MediaController(FileStorage fileStorage) {
        this.fileStorage = fileStorage;
    }

    @GetMapping("/{filename}")
    public ResponseEntity<byte[]> getMedia(@PathVariable String filename) {
        return fileStorage.loadImage(filename)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(IMAGE_WEBP)
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
