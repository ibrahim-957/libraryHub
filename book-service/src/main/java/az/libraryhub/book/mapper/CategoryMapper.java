package az.libraryhub.book.mapper;

import az.libraryhub.book.config.MapperConfiguration;
import az.libraryhub.book.entity.Category;
import az.libraryhub.book.model.request.CreateCategoryRequest;
import az.libraryhub.book.model.request.UpdateCategoryRequest;
import az.libraryhub.book.model.response.CategoryResponse;
import org.mapstruct.*;

@Mapper(config = MapperConfiguration.class)
public interface CategoryMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    Category toEntity(CreateCategoryRequest request);

    CategoryResponse toResponse(Category category);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    void updateCategoryFromRequest(UpdateCategoryRequest request, @MappingTarget Category category);
}
