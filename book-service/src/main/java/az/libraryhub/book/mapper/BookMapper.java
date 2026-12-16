package az.libraryhub.book.mapper;

import az.libraryhub.book.config.MapperConfiguration;
import az.libraryhub.book.entity.Book;
import az.libraryhub.book.model.request.CreateBookRequest;
import az.libraryhub.book.model.request.UpdateBookRequest;
import az.libraryhub.book.model.response.BookResponse;
import org.mapstruct.*;

@Mapper(config = MapperConfiguration.class)
public interface BookMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "title", source = "title")
    @Mapping(target = "author", source = "author")
    @Mapping(target = "isbn", source = "isbn")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "totalCopies", source = "totalCopies")
    @Mapping(target = "publishedYear", source = "publishedYear")
    @Mapping(target = "availableCopies", source = "totalCopies")
    @Mapping(target = "active", constant = "true")
    Book toEntity(CreateBookRequest request);

    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    BookResponse toResponse(Book book);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "title", source = "title")
    @Mapping(target = "author", source = "author")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "publishedYear", source = "publishedYear")
    void updateBookFromRequest(UpdateBookRequest request, @MappingTarget Book book);
}
