package lt_web.utils;

/**
 * Kết quả trả về sau khi upload tệp lên Cloudinary gồm URL và publicId dùng cho xóa/cập nhật.
 */
public record CloudinaryUploadResult(String url, String publicId) {
}
