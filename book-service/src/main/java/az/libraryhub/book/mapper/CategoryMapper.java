package az.libraryhub.book.mapper;

import az.libraryhub.book.entity.Category;
import az.libraryhub.book.model.reqeust.CreateCategoryRequest;
import az.libraryhub.book.model.reqeust.UpdateCategoryRequest;
import az.libraryhub.book.model.response.CategoryResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    Category toEntity(CreateCategoryRequest request);

    CategoryResponse toResponse(Category category);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateCategoryFromRequest(UpdateCategoryRequest request, @MappingTarget Category category);
}
