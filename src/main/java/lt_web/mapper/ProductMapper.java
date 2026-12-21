package lt_web.mapper;

import lt_web.dto.ProductDTO;
import lt_web.entity.Product;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ProductMapper {
    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "username", source = "user.userName")
    @Mapping(target = "userFullName", source = "user.fullName")
    @Mapping(target = "categoryId", source = "category.cateid")
    @Mapping(target = "categoryName", source = "category.catename")
    @Mapping(target = "image", ignore = true)
    ProductDTO toDto(Product entity);

    default ProductDTO toDTO(Product entity) {
        return toDto(entity);
    }

    @Mapping(target = "user", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    Product toEntity(ProductDTO dto);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    void updateEntityFromDto(ProductDTO dto, @MappingTarget Product entity);
}
