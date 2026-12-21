package lt_web.services;

import java.util.List;
import java.util.Map;
import lt_web.dto.ProductDTO;
import lt_web.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

public interface ProductService {
    Page<ProductDTO> search(String keyword, Integer categoryId, Integer userId, int page, int size);

    List<ProductDTO> findLatest(int limit);

    ProductDTO findById(Long id);

    ProductDTO create(ProductDTO dto, MultipartFile imageFile, User owner);

    ProductDTO update(Long id, ProductDTO dto, MultipartFile imageFile, User actor, boolean isAdmin);

    boolean delete(Long id, User actor, boolean isAdmin);

    long count();

    long countByUserId(int userId);

    Map<Integer, Long> countProductsByUsers();

    default Page<ProductDTO> findAll(String keyword, int page, int size) {
        return search(keyword, null, null, page, size);
    }

    default long countProducts() {
        return count();
    }

    default long countByUser(Long userId) {
        return userId == null ? 0L : countByUserId(userId.intValue());
    }
}
