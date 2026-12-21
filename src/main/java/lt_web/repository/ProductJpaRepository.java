package lt_web.repository;

import java.util.List;
import lt_web.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductJpaRepository extends JpaRepository<Product, Long> {
    @Query("""
            SELECT p FROM Product p
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:categoryId IS NULL OR (p.category IS NOT NULL AND p.category.cateid = :categoryId))
              AND (:userId IS NULL OR p.user.id = :userId)
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Page<Product> searchProducts(
            @Param("keyword") String keyword,
            @Param("categoryId") Integer categoryId,
            @Param("userId") Integer userId,
            Pageable pageable);

    long countByUserId(int userId);

    Page<Product> findByUserId(int userId, Pageable pageable);

    @Query("""
            SELECT p FROM Product p JOIN FETCH p.user u
            WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
            """)
    Page<Product> search(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT p.user.id, COUNT(p) FROM Product p GROUP BY p.user.id")
    List<Object[]> countProductsGroupedByUser();
}
