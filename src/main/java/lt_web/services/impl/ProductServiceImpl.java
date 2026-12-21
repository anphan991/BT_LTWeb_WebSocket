package lt_web.services.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lt_web.dto.ProductDTO;
import lt_web.entity.Category;
import lt_web.entity.Product;
import lt_web.entity.User;
import lt_web.exceptions.DataAccessException;
import lt_web.mapper.ProductMapper;
import lt_web.repository.CategoryJpaRepository;
import lt_web.repository.ProductJpaRepository;
import lt_web.repository.UserJpaRepository;
import lt_web.services.ProductService;
import lt_web.utils.CloudinaryService;
import lt_web.utils.FileStorage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {
    private static final String DEFAULT_PRODUCT_IMAGE = "default-product.svg";
    private static final String CLOUD_FOLDER = "shopmvc/products";

    private final ProductJpaRepository productRepo;
    private final UserJpaRepository userRepo;
    private final CategoryJpaRepository categoryRepo;
    private final ProductMapper productMapper;
    private final CloudinaryService cloudinaryService;

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> search(String keyword, Integer categoryId, Integer userId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        String cleanKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return productRepo.searchProducts(cleanKeyword, categoryId, userId, PageRequest.of(safePage, safeSize))
                .map(productMapper::toDto);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> findLatest(int limit) {
        int safeLimit = Math.max(1, limit);
        return productRepo.searchProducts(null, null, null, PageRequest.of(0, safeLimit))
                .getContent()
                .stream()
                .map(productMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDTO findById(Long id) {
        if (id == null || id <= 0) {
            return null;
        }
        return productRepo.findById(id).map(productMapper::toDto).orElse(null);
    }

    @Override
    public ProductDTO create(ProductDTO dto, MultipartFile imageFile, User owner) {
        if (dto == null || owner == null) {
            throw new IllegalArgumentException("Thông tin sản phẩm hoặc người sở hữu không hợp lệ.");
        }
        User managedOwner = userRepo.findById(owner.getId())
                .orElseThrow(() -> new DataAccessException("Không tìm thấy tài khoản sở hữu sản phẩm.", null));

        Product entity = productMapper.toEntity(dto);
        entity.setId(null);
        entity.setUser(managedOwner);
        entity.setCategory(resolveCategory(dto.getCategoryId()));
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }

        String uploadedImage = uploadProductImage(imageFile);
        if (uploadedImage != null) {
            entity.setImageUrl(uploadedImage);
            if (entity.getImagePublicId() == null) {
                entity.setImagePublicId(cloudinaryService.extractPublicIdFromUrl(uploadedImage));
            }
        } else if (entity.getImages() == null || entity.getImages().isBlank()) {
            entity.setImages(DEFAULT_PRODUCT_IMAGE);
        }

        Product saved = productRepo.save(entity);
        return productMapper.toDto(saved);
    }

    @Override
    public ProductDTO update(Long id, ProductDTO dto, MultipartFile imageFile, User actor, boolean isAdmin) {
        if (id == null || id <= 0 || dto == null || actor == null) {
            return null;
        }
        Product existing = productRepo.findById(id).orElse(null);
        if (existing == null) {
            return null;
        }
        if (!canManage(existing, actor, isAdmin)) {
            throw new SecurityException("Bạn không có quyền chỉnh sửa sản phẩm này.");
        }

        String oldImage = existing.getImages();
        String oldPublicId = existing.getImagePublicId() != null && !existing.getImagePublicId().isBlank()
                ? existing.getImagePublicId()
                : cloudinaryService.extractPublicIdFromUrl(oldImage);
        productMapper.updateEntityFromDto(dto, existing);
        existing.setCategory(resolveCategory(dto.getCategoryId()));
        if (existing.getStatus() == null) {
            existing.setStatus(1);
        }

        String uploadedImage = uploadProductImage(imageFile);
        if (uploadedImage != null) {
            existing.setImageUrl(uploadedImage);
            if (existing.getImagePublicId() == null || existing.getImagePublicId().equals(oldPublicId)) {
                existing.setImagePublicId(cloudinaryService.extractPublicIdFromUrl(uploadedImage));
            }
            deleteOldImage(oldImage, oldPublicId);
        } else if (existing.getImages() == null || existing.getImages().isBlank()) {
            existing.setImages((oldImage != null && !oldImage.isBlank()) ? oldImage : DEFAULT_PRODUCT_IMAGE);
        }

        Product saved = productRepo.save(existing);
        return productMapper.toDto(saved);
    }

    @Override
    public boolean delete(Long id, User actor, boolean isAdmin) {
        if (id == null || id <= 0 || actor == null) {
            return false;
        }
        Product existing = productRepo.findById(id).orElse(null);
        if (existing == null) {
            return false;
        }
        if (!canManage(existing, actor, isAdmin)) {
            throw new SecurityException("Bạn không có quyền xóa sản phẩm này.");
        }
        String oldImage = existing.getImages();
        String oldPublicId = existing.getImagePublicId() != null && !existing.getImagePublicId().isBlank()
                ? existing.getImagePublicId()
                : cloudinaryService.extractPublicIdFromUrl(oldImage);
        productRepo.delete(existing);
        deleteOldImage(oldImage, oldPublicId);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        return productRepo.count();
    }

    @Override
    @Transactional(readOnly = true)
    public long countByUserId(int userId) {
        if (userId <= 0) {
            return 0;
        }
        return productRepo.countByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, Long> countProductsByUsers() {
        Map<Integer, Long> result = new HashMap<>();
        for (Object[] row : productRepo.countProductsGroupedByUser()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number uid && row[1] instanceof Number cnt) {
                result.put(uid.intValue(), cnt.longValue());
            }
        }
        return result;
    }

    private Category resolveCategory(Integer categoryId) {
        if (categoryId == null || categoryId <= 0) {
            return null;
        }
        return categoryRepo.findById(categoryId).orElse(null);
    }

    private String uploadProductImage(MultipartFile imageFile) {
        if (imageFile == null || imageFile.isEmpty()) {
            return null;
        }
        if (imageFile.getSize() > 5L * 1024 * 1024) {
            throw new IllegalStateException("Kích thước ảnh sản phẩm tối đa là 5MB.");
        }
        try {
            return cloudinaryService.saveImageWithCloudFallback(imageFile, CLOUD_FOLDER, 500);
        } catch (Exception e) {
            throw new DataAccessException(
                    e.getMessage() != null && !e.getMessage().isBlank()
                            ? e.getMessage()
                            : "Không thể upload ảnh sản phẩm.",
                    e);
        }
    }

    private boolean canManage(Product product, User actor, boolean isAdmin) {
        if (isAdmin || actor.getRoleid() == 1 || actor.getRoleid() == 2) {
            return true;
        }
        return product.getUser() != null && product.getUser().getId() == actor.getId();
    }

    private void deleteOldImage(String oldImage, String oldPublicId) {
        if (oldPublicId != null && !oldPublicId.isBlank()) {
            cloudinaryService.delete(oldPublicId);
        }
        if (oldImage != null && !oldImage.isBlank() && !DEFAULT_PRODUCT_IMAGE.equals(oldImage)
                && !oldImage.startsWith("http://") && !oldImage.startsWith("https://")) {
            FileStorage.deleteQuietly(oldImage);
        }
    }
}
