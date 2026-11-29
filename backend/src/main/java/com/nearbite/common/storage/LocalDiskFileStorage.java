package com.nearbite.common.storage;

import com.nearbite.common.error.ApiException;
import jakarta.annotation.PostConstruct;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Local disk WebP image pipeline:
 * - Validates image magic bytes & max byte size (never trusts filenames or HTTP headers)
 * - Strips all EXIF/GPS/XMP metadata by re-rendering pixels into a fresh BufferedImage
 * - Outputs WebP (max 1280px), 320px thumbnail, and tiny 20px blur data URL outside executable/classpath roots
 */
@Service
@ConditionalOnProperty(name = "nearbite.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalDiskFileStorage implements FileStorage {

    private static final int MAX_DIMENSION = 1280;
    private static final int THUMB_DIMENSION = 320;
    private static final int BLUR_DIMENSION = 20;
    private static final int MAX_INPUT_PIXELS_SIDE = 8000;
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[a-f0-9-]{36}(-thumb)?\\.webp$");

    private final Path rootDir;
    private final long maxBytes;

    public LocalDiskFileStorage(StorageProperties props) {
        String configuredDir = props.localDir() != null && !props.localDir().isBlank()
                ? props.localDir()
                : "./uploads";
        this.rootDir = Paths.get(configuredDir).toAbsolutePath().normalize();
        this.maxBytes = props.maxBytes() > 0 ? props.maxBytes() : 5_242_880L;
    }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not initialize upload directory: " + rootDir, e);
        }
        ImageIO.scanForPlugins();
    }

    @Override
    public StoredImage storeImage(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_IMAGE", "Image file is required");
        }
        if (rawBytes.length > maxBytes) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "IMAGE_TOO_LARGE",
                    "Image size must not exceed " + (maxBytes / (1024 * 1024)) + " MB");
        }
        if (!hasAllowedImageMagicBytes(rawBytes)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_IMAGE_TYPE",
                    "Only JPEG, PNG, and WebP images are supported");
        }

        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(rawBytes));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_IMAGE", "Unable to read image file");
        }

        if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_IMAGE", "Invalid image content");
        }
        if (decoded.getWidth() > MAX_INPUT_PIXELS_SIDE || decoded.getHeight() > MAX_INPUT_PIXELS_SIDE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMAGE_DIMENSIONS_TOO_LARGE", "Image dimensions exceed limit");
        }

        // Re-drawing into fresh BufferedImages drops all EXIF/GPS/XMP metadata completely.
        BufferedImage mainImg = resizeToMax(decoded, MAX_DIMENSION);
        BufferedImage thumbImg = resizeToMax(decoded, THUMB_DIMENSION);
        BufferedImage blurImg = resizeToMax(decoded, BLUR_DIMENSION);

        byte[] mainWebp = encodeWebp(mainImg);
        byte[] thumbWebp = encodeWebp(thumbImg);
        byte[] blurWebp = encodeWebp(blurImg);

        String id = UUID.randomUUID().toString();
        String mainName = id + ".webp";
        String thumbName = id + "-thumb.webp";

        try {
            Files.createDirectories(rootDir);
            Files.write(resolveSafe(mainName), mainWebp);
            Files.write(resolveSafe(thumbName), thumbWebp);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "Failed to save uploaded image");
        }

        String blurDataUrl = "data:image/webp;base64," + Base64.getEncoder().encodeToString(blurWebp);
        return new StoredImage(
                "/api/v1/media/" + mainName,
                "/api/v1/media/" + thumbName,
                blurDataUrl,
                mainImg.getWidth(),
                mainImg.getHeight(),
                mainWebp.length);
    }

    @Override
    public Optional<byte[]> loadImage(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            return Optional.empty();
        }
        Path target = resolveSafe(filename);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(target));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private Path resolveSafe(String filename) {
        Path resolved = rootDir.resolve(filename).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "Invalid media path");
        }
        return resolved;
    }

    private BufferedImage resizeToMax(BufferedImage src, int maxEdge) {
        int srcW = src.getWidth();
        int srcH = src.getHeight();
        double scale = Math.min(1.0, (double) maxEdge / Math.max(srcW, srcH));
        int targetW = Math.max(1, (int) Math.round(srcW * scale));
        int targetH = Math.max(1, (int) Math.round(srcH * scale));

        boolean hasAlpha = src.getColorModel().hasAlpha();
        int imageType = hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage dest = new BufferedImage(targetW, targetH, imageType);

        Graphics2D g2d = dest.createGraphics();
        try {
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.drawImage(src, 0, 0, targetW, targetH, null);
        } finally {
            g2d.dispose();
        }
        return dest;
    }

    private byte[] encodeWebp(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            boolean written = ImageIO.write(img, "webp", out);
            if (!written || out.size() == 0) {
                throw new IllegalStateException("No ImageIO WebP writer registered");
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_ENCODE_ERROR", "Failed to encode WebP image");
        }
    }

    static boolean hasAllowedImageMagicBytes(byte[] bytes) {
        if (bytes.length < 12) {
            return false;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return true;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return true;
        }
        // WebP: RIFF....WEBP
        return bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }
}
