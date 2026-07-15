package az.libraryhub.book.security;

import az.libraryhub.book.exception.NotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {
    }

    public static Long getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || auth.getPrincipal() == null) {
            throw new NotFoundException("Not authenticated user found in security context");
        }
        return (Long) auth.getPrincipal();
    }
}
