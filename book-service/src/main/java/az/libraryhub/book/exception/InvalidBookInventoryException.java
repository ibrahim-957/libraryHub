package az.libraryhub.book.exception;

public class InvalidBookInventoryException extends RuntimeException {
    public InvalidBookInventoryException(int requested, long outstanding) {
        super("Cannot set total copies to " + requested + ". Outstanding loans: " + outstanding + ".");
    }

    public InvalidBookInventoryException(long outstanding) {
        super("Cannot delete this book. Outstanding loans: " + outstanding + ".");
    }
}
