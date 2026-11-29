package com.nearbite.common.storage;

import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Production Cloudinary storage integration point.
 * Enable via nearbite.storage.provider=cloudinary and CLOUDINARY_URL.
 */
@Service
@ConditionalOnProperty(name = "nearbite.storage.provider", havingValue = "cloudinary")
public class CloudinaryFileStorage implements FileStorage {

    @Override
    public StoredImage storeImage(byte[] rawBytes) {
        throw new UnsupportedOperationException("Configure Cloudinary SDK credentials before enabling cloudinary storage");
    }

    @Override
    public Optional<byte[]> loadImage(String filename) {
        return Optional.empty();
    }
}
