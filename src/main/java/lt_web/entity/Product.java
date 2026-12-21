package lt_web.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@SuppressWarnings("serial")
@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Product implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Tên sản phẩm không được để trống.")
    @Size(max = 200, message = "Tên sản phẩm không được vượt quá 200 ký tự.")
    @Column(nullable = false, length = 200)
    private String name;

    @Size(max = 2000, message = "Mô tả sản phẩm không được vượt quá 2000 ký tự.")
    @Column(length = 2000)
    private String description;

    @NotNull(message = "Giá sản phẩm không được để trống.")
    @DecimalMin(value = "0.0", inclusive = true, message = "Giá sản phẩm phải lớn hơn hoặc bằng 0.")
    @Column(nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal price = BigDecimal.ZERO;

    @NotNull(message = "Số lượng tồn kho không được để trống.")
    @Min(value = 0, message = "Số lượng tồn kho phải lớn hơn hoặc bằng 0.")
    @Column(nullable = false)
    @Builder.Default
    private Integer quantity = 0;

    @Size(max = 500, message = "Đường dẫn ảnh không được vượt quá 500 ký tự.")
    @Column(length = 500)
    private String images;

    @Size(max = 255, message = "Public ID ảnh không được vượt quá 255 ký tự.")
    @Column(name = "image_public_id", length = 255)
    private String imagePublicId;

    @Column(nullable = false)
    @Builder.Default
    private Integer status = 1;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private Category category;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (price == null) {
            price = BigDecimal.ZERO;
        }
        if (quantity == null) {
            quantity = 0;
        }
        if (status == null) {
            status = 1;
        }
    }

    public String getImageUrl() {
        if (images == null) {
            return null;
        }
        int sep = images.indexOf('|');
        return sep >= 0 ? images.substring(0, sep) : images;
    }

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
