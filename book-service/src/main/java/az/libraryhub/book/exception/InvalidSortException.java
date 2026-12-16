package az.libraryhub.book.exception;

import java.util.List;

public class InvalidSortException extends RuntimeException {
    public InvalidSortException(List<String> allowed) {
        super("Unsupported sorting field. Allowed fields are " + String.join(", ", allowed) + ".");
    }
}
