package lt_web.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class CloudinaryServiceTest {

    @Test
    void parsesCloudinaryUrlIntoCredentials() {
        String[] parsed = CloudinaryService.parseCloudinaryUrl("cloudinary://123456789:my_secret_key@mycloud");
        assertEquals("mycloud", parsed[0]);
        assertEquals("123456789", parsed[1]);
        assertEquals("my_secret_key", parsed[2]);
    }

    @Test
    void generatesSignedUploadFieldsAndDeterministicSha1Signature() {
        CloudinaryService service = new CloudinaryService("mycloud", "12345", "abcd", "", "shopmvc/avatars");
        assertTrue(service.isConfigured());
        assertTrue(service.isSignedConfigured());

        Map<String, String> fields = service.buildUploadFields(1700000000L);
        assertEquals("shopmvc/avatars", fields.get("folder"));
        assertEquals("1700000000", fields.get("timestamp"));
        assertEquals("12345", fields.get("api_key"));
        assertTrue(fields.get("signature").matches("^[a-f0-9]{40}$"));

        Map<String, String> categoryFields = service.buildUploadFields(1700000000L, "shopmvc/categories");
        assertEquals("shopmvc/categories", categoryFields.get("folder"));
        assertTrue(categoryFields.get("signature").matches("^[a-f0-9]{40}$"));
    }

    @Test
    void validatesAllowedImageAndVideoExtensions() {
        assertTrue(FileStorage.isAllowedImage("photo.png"));
        assertTrue(FileStorage.isAllowedImage("banner.WEBP"));
        assertFalse(FileStorage.isAllowedImage("script.exe"));
        assertTrue(FileStorage.isAllowedVideo("clip.mp4"));
        assertTrue(FileStorage.isAllowedVideo("demo.MOV"));
        assertFalse(FileStorage.isAllowedVideo("archive.zip"));
    }

    @Test
    void buildsValidMultipartBodyWithFileAndFields() {
        byte[] body = CloudinaryService.buildMultipartBody(
                "BoundaryTest123",
                Map.of("folder", "shopmvc/avatars", "upload_preset", "unsigned_demo"),
                "avatar.png",
                "image/png",
                "PNGDATA".getBytes(StandardCharsets.UTF_8)
        );
        String text = new String(body, StandardCharsets.UTF_8);
        assertTrue(text.contains("--BoundaryTest123"));
        assertTrue(text.contains("name=\"folder\""));
        assertTrue(text.contains("shopmvc/avatars"));
        assertTrue(text.contains("name=\"file\"; filename=\"avatar.png\""));
        assertTrue(text.contains("Content-Type: image/png"));
        assertTrue(text.contains("PNGDATA"));
        assertTrue(text.contains("--BoundaryTest123--"));
    }

    @Test
    void unconfiguredServiceReturnsClearFailure() {
        CloudinaryService service = new CloudinaryService("", "", "", "", "");
        assertFalse(service.isConfigured());
        CloudinaryService.UploadResult result = service.uploadImage(new byte[]{1, 2, 3}, "a.png", "image/png");
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("Cloudinary"));
    }

    @Test
    void extractsSecureUrlFromCloudinaryJson() {
        String json = "{\"public_id\":\"shopmvc/avatars/u1\",\"secure_url\":\"https:\\/\\/res.cloudinary.com\\/demo\\/image\\/upload\\/v1\\/avatar.png\"}";
        String url = CloudinaryService.extractJsonString(Pattern.compile("\"secure_url\"\\s*:\\s*\"([^\"]+)\""), json);
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/avatar.png", url);
    }

    @Test
    void fallsBackToLocalStorageOnNetworkTimeoutButPropagatesApiErrors() throws Exception {
        Path tempUploadDir = Files.createTempDirectory("cloud-fallback-test");
        String prevProp = System.getProperty("bt.lt.upload.dir");
        System.setProperty("bt.lt.upload.dir", tempUploadDir.toString());
        try {
            MockMultipartFile file = new MockMultipartFile("image", "photo.png", "image/png", new byte[]{1, 2, 3, 4});

            CloudinaryService timeoutService = new CloudinaryService("mycloud", "12345", "abcd", "", "shopmvc/avatars") {
                @Override
                public UploadResult uploadImage(byte[] fileBytes, String fileName, String contentType, String targetFolder) {
                    return UploadResult.networkFailure("Không thể kết nối tới Cloudinary: request timed out");
                }
            };
            String storedLocal = timeoutService.saveImageWithCloudFallback(file, "shopmvc/categories", 255);
            assertNotNull(storedLocal);
            assertTrue(storedLocal.endsWith(".png"));
            assertTrue(Files.exists(tempUploadDir.resolve(storedLocal)));

            CloudinaryService authErrorService = new CloudinaryService("mycloud", "12345", "abcd", "", "shopmvc/avatars") {
                @Override
                public UploadResult uploadImage(byte[] fileBytes, String fileName, String contentType, String targetFolder) {
                    return UploadResult.failure("Cloudinary lỗi (401): Invalid Signature");
                }
            };
            IOException ex = assertThrows(IOException.class,
                    () -> authErrorService.saveImageWithCloudFallback(file, "shopmvc/categories", 255));
            assertTrue(ex.getMessage().contains("401"));
        } finally {
            if (prevProp == null) {
                System.clearProperty("bt.lt.upload.dir");
            } else {
                System.setProperty("bt.lt.upload.dir", prevProp);
            }
            try (var walk = Files.walk(tempUploadDir)) {
                walk.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }
        }
    }
}
