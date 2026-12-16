package az.libraryhub.user.mapper;

import az.libraryhub.user.config.MapperConfiguration;
import az.libraryhub.user.entity.User;
import az.libraryhub.user.model.request.RegisterRequest;
import az.libraryhub.user.model.request.UpdateProfileRequest;
import az.libraryhub.user.model.response.BorrowHistoryResponse;
import az.libraryhub.user.model.response.UserResponse;
import az.libraryhub.user.repository.BorrowHistoryRepository.HistoryRow;
import org.mapstruct.*;

@Mapper(config = MapperConfiguration.class)
public interface UserMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "username", source = "username")
    @Mapping(target = "email", source = "email")
    @Mapping(target = "fullName", source = "fullName")
    User toEntity(RegisterRequest request);

    UserResponse toResponse(User user);

    BorrowHistoryResponse toBorrowHistoryResponse(HistoryRow borrowHistory);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "fullName", source = "fullName")
    @Mapping(target = "email", source = "email")
    void updateUserFromRequest(UpdateProfileRequest request, @MappingTarget User user);
}
