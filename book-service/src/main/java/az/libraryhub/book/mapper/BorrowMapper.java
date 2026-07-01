package az.libraryhub.book.mapper;

import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.model.response.BorrowResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface BorrowMapper {
    @Mapping(target = "bookId", source = "book.id")
    @Mapping(target = "bookTitle", source = "book.title")
    @Mapping(target = "bookAuthor", source = "book.author")
    BorrowResponse toResponse(Borrow borrow);
}
