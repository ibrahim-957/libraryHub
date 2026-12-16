package az.libraryhub.book.repository;

import az.libraryhub.book.entity.Book;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookRepository extends JpaRepository<Book, Long> {
    // Inactive books still reserve their ISBN and reference their category.
    boolean existsByIsbn(String isbn);

    boolean existsByCategoryId(Long categoryId);

    @Query("SELECT b FROM Book b " +
            "JOIN FETCH b.category " +
            "WHERE b.active = true AND (LOWER(b.title) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(b.author) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<Book> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Book b " +
            "WHERE b.active = true AND b.id = :id")
    Optional<Book> findByIdForUpdate(@Param("id") Long id);

    @Query(value = "SELECT b FROM Book b JOIN FETCH b.category " +
            "WHERE b.active = true AND b.category.id = :categoryId",
            countQuery = "SELECT COUNT(b) FROM Book b WHERE b.active = true AND b.category.id = :categoryId")
    Page<Book> findByCategoryId(Long categoryId, Pageable pageable);

    @EntityGraph(attributePaths = {"category"})
    Optional<Book> findByIdAndActiveTrue(Long id);

    @Query("SELECT b FROM Book b JOIN FETCH b.category WHERE b.active = true")
    Page<Book> findAllWithCategory(Pageable pageable);
}
