package az.libraryhub.user.service;

import az.libraryhub.user.model.request.UpdateProfileRequest;
import az.libraryhub.user.model.response.BorrowHistoryResponse;
import az.libraryhub.user.model.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserService {
    UserResponse getMyProfile(String username);

    UserResponse updateMyProfile(String username, UpdateProfileRequest request);

    Page<BorrowHistoryResponse> getMyBorrows(Long userId, Pageable pageable);

    UserResponse getById(Long id);

    Page<UserResponse> getAll(Pageable pageable);

    void deactivate(Long id);
}
