package lt_web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductDTO {
    private Long id;

    @NotBlank(message = "Tên sản phẩm không được để trống.")
    @Size(max = 200, message = "Tên sản phẩm không được vượt quá 200 ký tự.")
    private String name;

    @Size(max = 2000, message = "Mô tả sản phẩm không được vượt quá 2000 ký tự.")
    private String description;

    @NotNull(message = "Giá sản phẩm không được để trống.")
    @DecimalMin(value = "0.0", inclusive = true, message = "Giá sản phẩm phải lớn hơn hoặc bằng 0.")
    private BigDecimal price;

    @NotNull(message = "Số lượng tồn kho không được để trống.")
    @Min(value = 0, message = "Số lượng tồn kho phải lớn hơn hoặc bằng 0.")
    @Builder.Default
    private Integer quantity = 1;

    private String images;
    private String imagePublicId;
    private MultipartFile image;
    @Builder.Default
    private Integer status = 1;
    private Integer userId;
    private String username;
    private String userFullName;
    private Integer categoryId;
    private String categoryName;
    private LocalDateTime createdAt;

    /**
     * Trả về URL ảnh hiển thị (cắt phần {@code |publicId} nếu chuỗi ảnh lưu theo định dạng kết hợp).
     */
    public String getImageUrl() {
        if (images == null) {
            return null;
        }
        int sep = images.indexOf('|');
        return sep >= 0 ? images.substring(0, sep) : images;
    }

    /**
     * Gán URL ảnh hiển thị và tách {@code publicId} nếu giá trị chứa {@code |}.
     */
    public void setImageUrl(String imageUrl) {
        if (imageUrl == null) {
            this.images = null;
            return;
        }
        int sep = imageUrl.indexOf('|');
        if (sep >= 0) {
            this.images = imageUrl.substring(0, sep);
            this.imagePublicId = imageUrl.substring(sep + 1);
        } else {
            this.images = imageUrl;
        }
    }

    public boolean isExternalImage() {
        String url = getImageUrl();
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }
}
