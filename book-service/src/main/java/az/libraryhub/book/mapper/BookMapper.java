package az.libraryhub.book.mapper;

import az.libraryhub.book.entity.Book;
import az.libraryhub.book.model.reqeust.CreateBookRequest;
import az.libraryhub.book.model.reqeust.UpdateBookRequest;
import az.libraryhub.book.model.response.BookResponse;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(componentModel = "spring")
public interface BookMapper {
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "availableCopies", source = "totalCopies")
    @Mapping(target = "active", constant = "true")
    Book toEntity(CreateBookRequest request);

    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    BookResponse toResponse(Book book);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "totalCopies", ignore = true)
    @Mapping(target = "availableCopies", ignore = true)
    void updateBookFromRequest(UpdateBookRequest request, @MappingTarget Book book);
}
