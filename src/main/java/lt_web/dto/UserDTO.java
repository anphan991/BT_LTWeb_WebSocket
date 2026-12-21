package lt_web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.sql.Date;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDTO {
    private Integer id;

    @NotBlank(message = "Tên đăng nhập không được để trống.")
    private String username;

    @Email(message = "Địa chỉ email không đúng định dạng.")
    private String email;

    @NotBlank(message = "Họ và tên không được để trống.")
    private String fullName;

    private String phone;
    private String images;
    private Integer roleid;
    private Long roleId;
    private String roleName;
    private boolean enabled;
    private Integer status;
    private long productCount;
    private Date createdDate;
    private LocalDateTime createdAt;

    public boolean isExternalImage() {
        return images != null && (images.startsWith("http://") || images.startsWith("https://"));
    }
}
