package az.libraryhub.user.mapper;

import az.libraryhub.user.entity.BorrowHistory;
import az.libraryhub.user.entity.User;
import az.libraryhub.user.model.request.RegisterRequest;
import az.libraryhub.user.model.request.UpdateProfileRequest;
import az.libraryhub.user.model.response.BorrowHistoryResponse;
import az.libraryhub.user.model.response.UserResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring")
public interface UserMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "username", source = "username")
    @Mapping(target = "email", source = "email")
    @Mapping(target = "fullName", source = "fullName")
    @Mapping(target = "password", source = "password")
    User toEntity(RegisterRequest request);

    UserResponse toResponse(User user);

    BorrowHistoryResponse toBorrowHistoryResponse(BorrowHistory borrowHistory);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "fullName", source = "fullName")
    @Mapping(target = "email", source = "email")
    void updateUserFromRequest(UpdateProfileRequest request, @MappingTarget User user);
}