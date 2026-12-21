package lt_web.mapper;

import lt_web.dto.UserDTO;
import lt_web.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserMapper {
    @Mapping(target = "username", source = "userName")
    @Mapping(target = "images", source = "avatar")
    @Mapping(target = "roleId", source = "role.id")
    @Mapping(target = "roleName", expression = "java(entity.getRoleName())")
    @Mapping(target = "enabled", expression = "java(entity.isEnabled())")
    UserDTO toDto(User entity);

    default UserDTO toDTO(User entity) {
        return toDto(entity);
    }

    @Mapping(target = "userName", source = "username")
    @Mapping(target = "avatar", source = "images")
    @Mapping(target = "role", ignore = true)
    @Mapping(target = "products", ignore = true)
    @Mapping(target = "videos", ignore = true)
    @Mapping(target = "passWord", ignore = true)
    User toEntity(UserDTO dto);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userName", ignore = true)
    @Mapping(target = "avatar", source = "images")
    @Mapping(target = "role", ignore = true)
    @Mapping(target = "products", ignore = true)
    @Mapping(target = "videos", ignore = true)
    @Mapping(target = "passWord", ignore = true)
    @Mapping(target = "createdDate", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    void updateEntityFromDto(UserDTO dto, @MappingTarget User entity);
}
