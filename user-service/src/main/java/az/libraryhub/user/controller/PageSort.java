package az.libraryhub.user.controller;

import az.libraryhub.user.exception.InvalidSortException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

enum PageSort {
    USERS("id", "username", "fullName", "createdAt"),
    HISTORY("id", "bookTitle", "borrowedAt", "dueDate", "returnedAt", "status");

    private final List<String> allowed;

    PageSort(String... allowed) {
        this.allowed = List.of(allowed);
    }

    Pageable apply(Pageable page) {
        Sort sort = page.getSort();
        for (Sort.Order order : sort) {
            if (!allowed.contains(order.getProperty())) {
                throw new InvalidSortException(allowed);
            }
        }
        if (sort.getOrderFor("id") == null) {
            sort = sort.and(Sort.by("id"));
        }
        return PageRequest.of(page.getPageNumber(), page.getPageSize(), sort);
    }
}
