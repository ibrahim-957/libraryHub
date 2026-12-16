package az.libraryhub.book.mapper;

import az.libraryhub.book.config.MapperConfiguration;
import az.libraryhub.book.entity.Borrow;
import az.libraryhub.book.messaging.BorrowEventType;
import az.libraryhub.book.messaging.dto.BorrowEvent;
import az.libraryhub.book.model.response.BorrowResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MapperConfiguration.class)
public interface BorrowMapper {
    @Mapping(target = "bookId", source = "book.id")
    @Mapping(target = "bookTitle", source = "book.title")
    @Mapping(target = "bookAuthor", source = "book.author")
    BorrowResponse toResponse(Borrow borrow);

    @Mapping(target = "borrowId", source = "borrow.id")
    @Mapping(target = "bookId", source = "borrow.book.id")
    @Mapping(target = "bookTitle", source = "borrow.book.title")
    @Mapping(target = "eventType", source = "type")
    @Mapping(target = "timestamp",
            expression = "java(type == BorrowEventType.RETURNED ? borrow.getReturnedAt() : borrow.getBorrowedAt())")
    BorrowEvent toEvent(Borrow borrow, BorrowEventType type);
}
