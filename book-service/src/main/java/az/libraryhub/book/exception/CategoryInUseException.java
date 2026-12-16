package az.libraryhub.book.exception;

public class CategoryInUseException extends RuntimeException {
    public CategoryInUseException() {
        super("Category still has books assigned.");
    }
}
