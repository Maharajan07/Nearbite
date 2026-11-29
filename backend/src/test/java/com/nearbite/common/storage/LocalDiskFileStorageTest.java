package com.nearbite.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nearbite.common.error.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalDiskFileStorageTest {

    @TempDir
    Path tempDir;

    private LocalDiskFileStorage storage;

    @BeforeEach
    void setUp() {
        storage = new LocalDiskFileStorage(new StorageProperties("local", tempDir.toString(), 2_000_000L));
        storage.init();
    }

    @Test
    void convertsLargePngToWebpResizedWithThumbAndBlurAndStripsMetadata() throws Exception {
        BufferedImage large = new BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = large.createGraphics();
        g.setColor(Color.ORANGE);
        g.fillRect(0, 0, 1600, 900);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(large, "png", out);

        StoredImage stored = storage.storeImage(out.toByteArray());
        assertThat(stored.width()).isEqualTo(1280);
        assertThat(stored.height()).isEqualTo(720);
        assertThat(stored.url()).startsWith("/api/v1/media/").endsWith(".webp");
        assertThat(stored.thumbUrl()).startsWith("/api/v1/media/").endsWith("-thumb.webp");
        assertThat(stored.blurDataUrl()).startsWith("data:image/webp;base64,");

        String mainFile = stored.url().replace("/api/v1/media/", "");
        byte[] savedBytes = storage.loadImage(mainFile).orElseThrow();
        assertThat(new String(savedBytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("RIFF");
        assertThat(new String(savedBytes, 8, 4, StandardCharsets.US_ASCII)).isEqualTo("WEBP");
        assertThat(new String(savedBytes, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
    }

    @Test
    void stripsExifSegmentFromJpegOnWebpConversion() throws Exception {
        BufferedImage img = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream rawJpg = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", rawJpg);
        byte[] jpgBytes = rawJpg.toByteArray();

        // Inject synthetic APP1 EXIF GPS segment right after SOI (FF D8)
        byte[] exifPayload = "Exif\0\0GPSLatitude=13.0418".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream withExif = new ByteArrayOutputStream();
        withExif.write(jpgBytes, 0, 2);
        withExif.write(0xFF);
        withExif.write(0xE1);
        int segLen = exifPayload.length + 2;
        withExif.write((segLen >> 8) & 0xFF);
        withExif.write(segLen & 0xFF);
        withExif.write(exifPayload);
        withExif.write(jpgBytes, 2, jpgBytes.length - 2);

        StoredImage stored = storage.storeImage(withExif.toByteArray());
        String mainFile = stored.url().replace("/api/v1/media/", "");
        byte[] savedBytes = storage.loadImage(mainFile).orElseThrow();
        String ascii = new String(savedBytes, StandardCharsets.ISO_8859_1);
        assertThat(ascii).doesNotContain("Exif").doesNotContain("GPSLatitude");
    }

    @Test
    void rejectsNonImagePayloadsAndPathTraversal() {
        byte[] htmlPayload = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> storage.storeImage(htmlPayload))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("UNSUPPORTED_IMAGE_TYPE"));

        assertThat(storage.loadImage("../application.yml")).isEmpty();
        assertThat(storage.loadImage("not-a-uuid.webp")).isEmpty();
    }

    @Test
    void rejectsOversizedImages() {
        byte[] oversized = new byte[2_000_001];
        oversized[0] = (byte) 0x89;
        oversized[1] = 'P';
        oversized[2] = 'N';
        oversized[3] = 'G';
        assertThatThrownBy(() -> storage.storeImage(oversized))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("IMAGE_TOO_LARGE"));
    }
}
