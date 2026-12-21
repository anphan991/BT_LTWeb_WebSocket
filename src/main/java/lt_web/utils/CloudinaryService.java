package lt_web.utils;

import com.cloudinary.Cloudinary;
import jakarta.servlet.http.Part;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tích hợp upload ảnh và video lên Cloudinary thông qua API multipart/form-data (Spring Bean).
 */
@Service
public class CloudinaryService {
    private static final Logger LOGGER = LoggerFactory.getLogger(CloudinaryService.class);
    private static final String DEFAULT_FOLDER = "shopmvc/avatars";
    private static final int IMAGE_TIMEOUT_SECONDS = 180;
    private static final int VIDEO_TIMEOUT_SECONDS = 300;
    private static final int CONNECT_TIMEOUT_MS = 20_000;
    private static final int STREAM_CHUNK_BYTES = 16 * 1024;
    private static final int MAX_UPLOAD_ATTEMPTS = 2;
    private static final Pattern SECURE_URL_PATTERN = Pattern.compile("\"secure_url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern URL_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PUBLIC_ID_PATTERN = Pattern.compile("\"public_id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ERROR_MESSAGE_PATTERN = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String uploadPreset;
    private final String folder;
    private Cloudinary cloudinary;

    @Autowired(required = false)
    public void setCloudinary(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    public CloudinaryService() {
        Properties props = loadProperties();
        String urlConfig = resolve(props, "cloudinary.url", "CLOUDINARY_URL", "");
        String[] parsedUrl = parseCloudinaryUrl(urlConfig);

        this.cloudName = firstNonBlank(resolve(props, "cloudinary.cloud_name", "CLOUDINARY_CLOUD_NAME", ""), parsedUrl[0]);
        this.apiKey = firstNonBlank(resolve(props, "cloudinary.api_key", "CLOUDINARY_API_KEY", ""), parsedUrl[1]);
        this.apiSecret = firstNonBlank(resolve(props, "cloudinary.api_secret", "CLOUDINARY_API_SECRET", ""), parsedUrl[2]);
        this.uploadPreset = resolve(props, "cloudinary.upload_preset", "CLOUDINARY_UPLOAD_PRESET", "");
        String configuredFolder = resolve(props, "cloudinary.folder", "CLOUDINARY_FOLDER", DEFAULT_FOLDER);
        this.folder = configuredFolder.isBlank() ? DEFAULT_FOLDER : configuredFolder;
    }

    @Autowired
    public CloudinaryService(
            @Value("${cloudinary.url:}") String cloudinaryUrl,
            @Value("${cloudinary.cloud_name:}") String cloudName,
            @Value("${cloudinary.api_key:}") String apiKey,
            @Value("${cloudinary.api_secret:}") String apiSecret,
            @Value("${cloudinary.upload_preset:}") String uploadPreset,
            @Value("${cloudinary.folder:shopmvc/avatars}") String folder) {
        Properties props = loadProperties();
        String effectiveUrl = firstNonBlank(cloudinaryUrl, resolve(props, "cloudinary.url", "CLOUDINARY_URL", ""));
        String[] parsedUrl = parseCloudinaryUrl(effectiveUrl);

        this.cloudName = firstNonBlank(
                firstNonBlank(cloudName, resolve(props, "cloudinary.cloud_name", "CLOUDINARY_CLOUD_NAME", "")),
                parsedUrl[0]);
        this.apiKey = firstNonBlank(
                firstNonBlank(apiKey, resolve(props, "cloudinary.api_key", "CLOUDINARY_API_KEY", "")),
                parsedUrl[1]);
        this.apiSecret = firstNonBlank(
                firstNonBlank(apiSecret, resolve(props, "cloudinary.api_secret", "CLOUDINARY_API_SECRET", "")),
                parsedUrl[2]);
        this.uploadPreset = firstNonBlank(
                uploadPreset,
                resolve(props, "cloudinary.upload_preset", "CLOUDINARY_UPLOAD_PRESET", ""));
        String configuredFolder = firstNonBlank(
                folder,
                resolve(props, "cloudinary.folder", "CLOUDINARY_FOLDER", DEFAULT_FOLDER));
        this.folder = configuredFolder.isBlank() ? DEFAULT_FOLDER : configuredFolder;
    }

    public CloudinaryService(String cloudName, String apiKey, String apiSecret, String uploadPreset, String folder) {
        this.cloudName = safeTrim(cloudName);
        this.apiKey = safeTrim(apiKey);
        this.apiSecret = safeTrim(apiSecret);
        this.uploadPreset = safeTrim(uploadPreset);
        String cleanFolder = safeTrim(folder);
        this.folder = cleanFolder.isEmpty() ? DEFAULT_FOLDER : cleanFolder;
    }

    public boolean isConfigured() {
        return !cloudName.isEmpty() && (isSignedConfigured() || !uploadPreset.isEmpty());
    }

    public boolean isSignedConfigured() {
        return !cloudName.isEmpty() && !apiKey.isEmpty() && !apiSecret.isEmpty();
    }

    public String getCloudName() {
        return cloudName;
    }

    public String getFolder() {
        return folder;
    }

    public UploadResult uploadImage(Part filePart) throws IOException {
        return uploadImage(filePart, null);
    }

    public UploadResult uploadImage(Part filePart, String targetFolder) throws IOException {
        return uploadMediaPart(filePart, "image", targetFolder, "avatar.png", "Không có tệp ảnh nào được chọn.", IMAGE_TIMEOUT_SECONDS);
    }

    public UploadResult uploadVideo(Part filePart, String targetFolder) throws IOException {
        return uploadMediaPart(filePart, "video", targetFolder, "video.mp4", "Không có tệp video nào được chọn.", VIDEO_TIMEOUT_SECONDS);
    }

    public UploadResult uploadImage(MultipartFile file) throws IOException {
        return uploadImage(file, null);
    }

    public UploadResult uploadImage(MultipartFile file, String targetFolder) throws IOException {
        return uploadMultipartFile(file, "image", targetFolder, "avatar.png", "Không có tệp ảnh nào được chọn.", IMAGE_TIMEOUT_SECONDS);
    }

    public UploadResult uploadVideo(MultipartFile file, String targetFolder) throws IOException {
        return uploadMultipartFile(file, "video", targetFolder, "video.mp4", "Không có tệp video nào được chọn.", VIDEO_TIMEOUT_SECONDS);
    }

    public String saveImageWithCloudFallback(Part part, String targetFolder, int maxLength) throws IOException {
        if (part == null || part.getSize() == 0) {
            return null;
        }
        try (InputStream in = part.getInputStream()) {
            return saveMediaWithFallback(in.readAllBytes(), FileStorage.getFileName(part),
                    part.getContentType(), false, targetFolder, maxLength);
        }
    }

    public String saveImageWithCloudFallback(MultipartFile file, String targetFolder, int maxLength) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        return saveMediaWithFallback(file.getBytes(), FileStorage.getFileName(file),
                file.getContentType(), false, targetFolder, maxLength);
    }

    public String saveVideoWithCloudFallback(Part part, String targetFolder, int maxLength) throws IOException {
        if (part == null || part.getSize() == 0) {
            return null;
        }
        try (InputStream in = part.getInputStream()) {
            return saveMediaWithFallback(in.readAllBytes(), FileStorage.getFileName(part),
                    part.getContentType(), true, targetFolder, maxLength);
        }
    }

    public String saveVideoWithCloudFallback(MultipartFile file, String targetFolder, int maxLength) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        return saveMediaWithFallback(file.getBytes(), FileStorage.getFileName(file),
                file.getContentType(), true, targetFolder, maxLength);
    }

    private String saveMediaWithFallback(byte[] bytes, String fileName, String contentType,
                                         boolean isVideo, String targetFolder, int maxLength)
            throws IOException {
        if (isVideo) {
            if (!FileStorage.isAllowedVideo(fileName)) {
                throw new IOException("Định dạng video không được hỗ trợ (hỗ trợ MP4, WEBM, OGG, MOV, MKV).");
            }
        } else if (!FileStorage.isAllowedImage(fileName)) {
            throw new IOException("Định dạng ảnh không được hỗ trợ.");
        }
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        if (!isConfigured()) {
            return saveLocalBytes(bytes, fileName, isVideo);
        }
        UploadResult result = isVideo
                ? uploadMedia(bytes, fileName, contentType, "video", targetFolder, VIDEO_TIMEOUT_SECONDS)
                : uploadImage(bytes, fileName, contentType, targetFolder);
        if (result.isSuccess()) {
            if (result.getSecureUrl().length() > maxLength) {
                throw new IOException((isVideo ? "URL video Cloudinary vượt quá " : "URL ảnh Cloudinary vượt quá ")
                        + maxLength + " ký tự.");
            }
            return result.getSecureUrl();
        }
        if (result.isNetworkFailure()) {
            LOGGER.warn("Upload Cloudinary gặp lỗi kết nối/timeout ({}), chuyển sang lưu cục bộ.", result.getErrorMessage());
            String localName = saveLocalBytes(bytes, fileName, isVideo);
            if (localName != null && localName.length() > maxLength) {
                FileStorage.deleteQuietly(localName);
                throw new IOException("Tên tệp lưu cục bộ vượt quá " + maxLength + " ký tự.");
            }
            return localName;
        }
        throw new IOException(result.getErrorMessage());
    }

    /**
     * Upload ảnh lên Cloudinary (hoặc fallback cục bộ) và trả về cặp URL cùng {@code publicId}.
     */
    public CloudinaryUploadResult upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Chưa chọn ảnh");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Chỉ cho phép file hình ảnh");
        }
        try {
            UploadResult res = uploadImage(file, "shopmvc/products");
            if (res.isSuccess()) {
                return new CloudinaryUploadResult(res.getSecureUrl(), res.getPublicId());
            }
            if (res.isNetworkFailure() || !isConfigured()) {
                String local = saveImageWithCloudFallback(file, "shopmvc/products", 500);
                return new CloudinaryUploadResult(local, local);
            }
            throw new IllegalStateException(res.getErrorMessage() != null ? res.getErrorMessage() : "Upload Cloudinary thất bại");
        } catch (IOException e) {
            throw new IllegalStateException("Upload Cloudinary thất bại", e);
        }
    }

    /**
     * Xóa ảnh theo {@code publicId} trên Cloudinary hoặc tệp cục bộ nếu không phải tài nguyên cloud.
     */
    public boolean delete(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return false;
        }
        String cleanId = publicId.trim();
        if (!isConfigured()) {
            FileStorage.deleteQuietly(cleanId);
            return false;
        }
        try {
            Cloudinary client = this.cloudinary != null
                    ? this.cloudinary
                    : new Cloudinary(Map.of("cloud_name", cloudName, "api_key", apiKey, "api_secret", apiSecret, "secure", true));
            client.uploader().destroy(cleanId, Map.of("resource_type", "image"));
            return true;
        } catch (Exception e) {
            LOGGER.warn("Không thể xóa ảnh Cloudinary publicId={}: {}", cleanId, e.getMessage());
            return false;
        }
    }

    /**
     * Tách {@code publicId} từ URL Cloudinary chuẩn ({@code .../upload/v.../folder/file.ext}).
     */
    public String extractPublicIdFromUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        String url = imageUrl.trim();
        int sep = url.indexOf('|');
        if (sep >= 0 && sep + 1 < url.length()) {
            return url.substring(sep + 1);
        }
        int marker = url.indexOf("/upload/");
        if (marker < 0) {
            return null;
        }
        String afterUpload = url.substring(marker + "/upload/".length());
        if (afterUpload.matches("^v\\d+/.*")) {
            afterUpload = afterUpload.substring(afterUpload.indexOf('/') + 1);
        }
        int dot = afterUpload.lastIndexOf('.');
        return dot > 0 ? afterUpload.substring(0, dot) : afterUpload;
    }

    private String saveLocalBytes(byte[] bytes, String fileName, boolean isVideo) throws IOException {
        return isVideo ? FileStorage.saveVideoBytes(bytes, fileName) : FileStorage.saveImageBytes(bytes, fileName);
    }

    private UploadResult uploadMediaPart(Part filePart, String resourceType, String targetFolder,
                                         String fallbackName, String emptyMessage, int timeoutSeconds)
            throws IOException {
        if (filePart == null || filePart.getSize() == 0) {
            return UploadResult.failure(emptyMessage);
        }
        String fileName = FileStorage.getFileName(filePart);
        if (fileName == null || fileName.isBlank()) {
            fileName = fallbackName;
        }
        String contentType = filePart.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }
        try (InputStream in = filePart.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            return uploadMedia(bytes, fileName, contentType, resourceType, targetFolder, timeoutSeconds);
        }
    }

    private UploadResult uploadMultipartFile(MultipartFile file, String resourceType, String targetFolder,
                                             String fallbackName, String emptyMessage, int timeoutSeconds)
            throws IOException {
        if (file == null || file.isEmpty()) {
            return UploadResult.failure(emptyMessage);
        }
        String fileName = FileStorage.getFileName(file);
        if (fileName == null || fileName.isBlank()) {
            fileName = fallbackName;
        }
        String contentType = file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }
        return uploadMedia(file.getBytes(), fileName, contentType, resourceType, targetFolder, timeoutSeconds);
    }

    public UploadResult uploadImage(byte[] fileBytes, String fileName, String contentType) {
        return uploadImage(fileBytes, fileName, contentType, null);
    }

    public UploadResult uploadImage(byte[] fileBytes, String fileName, String contentType, String targetFolder) {
        return uploadMedia(fileBytes, fileName, contentType, "image", targetFolder, IMAGE_TIMEOUT_SECONDS);
    }

    public UploadResult uploadMedia(byte[] fileBytes, String fileName, String contentType,
                                    String resourceType, String targetFolder, int timeoutSeconds) {
        if (!isConfigured()) {
            return UploadResult.failure("Chưa cấu hình Cloudinary (cloudinary.cloud_name / api_key / api_secret).");
        }
        if (fileBytes == null || fileBytes.length == 0) {
            return UploadResult.failure("Dữ liệu tệp tải lên trống.");
        }

        String safeResource = "video".equalsIgnoreCase(resourceType) ? "video" : "image";
        String safeFileName = (fileName == null || fileName.isBlank())
                ? ("video".equals(safeResource) ? "video.mp4" : "image.png") : fileName;
        String safeContentType = (contentType == null || contentType.isBlank())
                ? ("video".equals(safeResource) ? "video/mp4" : "image/png") : contentType;

        URI endpoint = URI.create("https://api.cloudinary.com/v1_1/" + cloudName + "/" + safeResource + "/upload");
        int readTimeoutMs = Math.max(60, timeoutSeconds) * 1000;
        IOException lastNetworkError = null;

        for (int attempt = 1; attempt <= MAX_UPLOAD_ATTEMPTS; attempt++) {
            String boundary = "----ShopMvcCloudinary" + UUID.randomUUID().toString().replace("-", "");
            Map<String, String> fields = buildUploadFields(Instant.now().getEpochSecond(), targetFolder);
            byte[] body = buildMultipartBody(boundary, fields, safeFileName, safeContentType, fileBytes);
            try {
                return sendUploadRequest(endpoint, boundary, body, readTimeoutMs);
            } catch (IOException e) {
                lastNetworkError = e;
                LOGGER.warn("Lần thử upload Cloudinary {}/{} thất bại: {}", attempt, MAX_UPLOAD_ATTEMPTS, e.getMessage());
            }
        }
        String errMsg = lastNetworkError != null && lastNetworkError.getMessage() != null
                ? lastNetworkError.getMessage()
                : "request timed out";
        return UploadResult.networkFailure("Không thể kết nối tới Cloudinary: " + errMsg);
    }

    private UploadResult sendUploadRequest(URI endpoint, String boundary, byte[] body, int readTimeoutMs)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) endpoint.toURL().openConnection();
        try {
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setFixedLengthStreamingMode(body.length);

            try (OutputStream os = conn.getOutputStream()) {
                for (int offset = 0; offset < body.length; offset += STREAM_CHUNK_BYTES) {
                    int len = Math.min(STREAM_CHUNK_BYTES, body.length - offset);
                    os.write(body, offset, len);
                }
                os.flush();
            }

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String respBody = stream == null ? "" : new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            if (status >= 200 && status < 300) {
                String secureUrl = extractJsonString(SECURE_URL_PATTERN, respBody);
                if (secureUrl == null) {
                    secureUrl = extractJsonString(URL_PATTERN, respBody);
                }
                String publicId = extractJsonString(PUBLIC_ID_PATTERN, respBody);
                if (secureUrl != null && !secureUrl.isBlank()) {
                    return UploadResult.success(secureUrl, publicId);
                }
                return UploadResult.failure("Cloudinary không trả về đường dẫn tệp.");
            }
            String remoteError = extractJsonString(ERROR_MESSAGE_PATTERN, respBody);
            return UploadResult.failure(remoteError != null
                    ? "Cloudinary lỗi (" + status + "): " + remoteError
                    : "Upload Cloudinary thất bại (HTTP " + status + ").");
        } finally {
            conn.disconnect();
        }
    }

    Map<String, String> buildUploadFields(long timestampSeconds) {
        return buildUploadFields(timestampSeconds, null);
    }

    Map<String, String> buildUploadFields(long timestampSeconds, String targetFolder) {
        Map<String, String> fields = new TreeMap<>();
        String effectiveFolder = (targetFolder != null && !targetFolder.isBlank()) ? targetFolder.trim() : folder;
        if (!effectiveFolder.isEmpty()) {
            fields.put("folder", effectiveFolder);
        }
        if (isSignedConfigured()) {
            fields.put("timestamp", String.valueOf(timestampSeconds));
            String signature = generateSignature(fields, apiSecret);
            fields.put("api_key", apiKey);
            fields.put("signature", signature);
        } else if (!uploadPreset.isEmpty()) {
            fields.put("upload_preset", uploadPreset);
        }
        return fields;
    }

    static String generateSignature(Map<String, String> paramsToSign, String secret) {
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : paramsToSign.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null || value.isBlank()) {
                continue;
            }
            if ("file".equals(key) || "api_key".equals(key) || "signature".equals(key) || "resource_type".equals(key)) {
                continue;
            }
            sorted.put(key, value);
        }

        StringBuilder payload = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (payload.length() > 0) {
                payload.append('&');
            }
            payload.append(entry.getKey()).append('=').append(entry.getValue());
        }
        payload.append(secret == null ? "" : secret);

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(payload.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format(Locale.ROOT, "%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 algorithm unavailable", e);
        }
    }

    static byte[] buildMultipartBody(String boundary, Map<String, String> fields,
                                     String fileName, String contentType, byte[] fileBytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String lineBreak = "\r\n";
        try {
            for (Map.Entry<String, String> entry : fields.entrySet()) {
                out.write(("--" + boundary + lineBreak).getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"" + entry.getKey() + "\"" + lineBreak)
                        .getBytes(StandardCharsets.UTF_8));
                out.write(lineBreak.getBytes(StandardCharsets.UTF_8));
                out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                out.write(lineBreak.getBytes(StandardCharsets.UTF_8));
            }

            String cleanFileName = fileName.replace("\"", "").replace("\r", "").replace("\n", "");
            out.write(("--" + boundary + lineBreak).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + cleanFileName + "\"" + lineBreak)
                    .getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + contentType + lineBreak).getBytes(StandardCharsets.UTF_8));
            out.write(lineBreak.getBytes(StandardCharsets.UTF_8));
            out.write(fileBytes);
            out.write(lineBreak.getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "--" + lineBreak).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to build multipart body", e);
        }
        return out.toByteArray();
    }

    static String[] parseCloudinaryUrl(String rawUrl) {
        String[] result = {"", "", ""};
        if (rawUrl == null || rawUrl.isBlank()) {
            return result;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!"cloudinary".equalsIgnoreCase(uri.getScheme())) {
                return result;
            }
            String cloud = uri.getHost() == null ? "" : uri.getHost().trim();
            String userInfo = uri.getUserInfo() == null ? "" : uri.getUserInfo();
            int colon = userInfo.indexOf(':');
            if (colon > 0) {
                result[0] = cloud;
                result[1] = userInfo.substring(0, colon).trim();
                result[2] = userInfo.substring(colon + 1).trim();
            }
        } catch (IllegalArgumentException ignored) {
            return new String[]{"", "", ""};
        }
        return result;
    }

    static String extractJsonString(Pattern pattern, String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        Matcher matcher = pattern.matcher(json);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).replace("\\/", "/");
    }

    private Properties loadProperties() {
        Properties props = new Properties();
        loadFromClasspath(props, "db.properties");
        loadFromClasspath(props, "cloudinary.properties");
        return props;
    }

    private void loadFromClasspath(Properties target, String resourceName) {
        try (InputStream in = CloudinaryService.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (in != null) {
                target.load(in);
            }
        } catch (IOException ignored) {
        }
    }

    private String resolve(Properties props, String propKey, String envKey, String defaultValue) {
        String sys = System.getProperty(propKey);
        if (sys != null && !sys.isBlank()) {
            return sys.trim();
        }
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String fromFile = props.getProperty(propKey);
        if (fromFile != null && !fromFile.isBlank()) {
            return fromFile.trim();
        }
        return defaultValue;
    }

    private String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        return fallback == null ? "" : fallback.trim();
    }

    private String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }

    public static class UploadResult {
        private final boolean success;
        private final boolean networkFailure;
        private final String secureUrl;
        private final String publicId;
        private final String errorMessage;

        private UploadResult(boolean success, boolean networkFailure, String secureUrl, String publicId, String errorMessage) {
            this.success = success;
            this.networkFailure = networkFailure;
            this.secureUrl = secureUrl;
            this.publicId = publicId;
            this.errorMessage = errorMessage;
        }

        public static UploadResult success(String secureUrl, String publicId) {
            return new UploadResult(true, false, secureUrl, publicId, null);
        }

        public static UploadResult failure(String errorMessage) {
            return new UploadResult(false, false, null, null, errorMessage);
        }

        public static UploadResult networkFailure(String errorMessage) {
            return new UploadResult(false, true, null, null, errorMessage);
        }

        public boolean isSuccess() {
            return success;
        }

        public boolean isNetworkFailure() {
            return networkFailure;
        }

        public String getSecureUrl() {
            return secureUrl;
        }

        public String getPublicId() {
            return publicId;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }
}
