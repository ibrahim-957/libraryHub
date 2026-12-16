package az.libraryhub.book.entity;

import az.libraryhub.book.exception.InvalidBookInventoryException;
import az.libraryhub.book.exception.NoCopiesAvailableException;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "books")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 150)
    private String author;

    @Column(nullable = false, unique = true, length = 20)
    private String isbn;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "total_copies", nullable = false)
    @Setter(AccessLevel.NONE)
    private Integer totalCopies;

    @Column(name = "available_copies", nullable = false)
    @Setter(AccessLevel.NONE)
    private Integer availableCopies;

    @Column(name = "published_year")
    private Integer publishedYear;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(nullable = false, name = "is_active")
    @Builder.Default
    private boolean active = true;

    @OneToMany(mappedBy = "book", fetch = FetchType.LAZY)
    @Builder.Default
    private List<Borrow> borrows = new ArrayList<>();

    public void requireAvailableCopy() {
        if (availableCopies <= 0) {
            throw new NoCopiesAvailableException("No copies available for: " + title);
        }
    }

    public void borrowCopy() {
        requireAvailableCopy();
        availableCopies--;
    }

    public void returnCopy() {
        if (availableCopies >= totalCopies) {
            throw new IllegalStateException("All copies are already available.");
        }
        availableCopies++;
    }

    public void changeTotalCopies(int requested, long outstanding) {
        if (requested < 1 || outstanding < 0) {
            throw new IllegalArgumentException("Invalid inventory counts.");
        }
        if (requested < outstanding) {
            throw new InvalidBookInventoryException(requested, outstanding);
        }
        totalCopies = requested;
        availableCopies = Math.toIntExact(requested - outstanding);
    }
}
