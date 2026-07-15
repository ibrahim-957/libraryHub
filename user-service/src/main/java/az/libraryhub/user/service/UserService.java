package az.libraryhub.user.service;

import az.libraryhub.user.model.request.UpdateProfileRequest;
import az.libraryhub.user.model.response.BorrowHistoryResponse;
import az.libraryhub.user.model.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserService {
    UserResponse getMyProfile(String username);

    UserResponse updateMyProfile(String username, UpdateProfileRequest request);

    Page<BorrowHistoryResponse> getMyBorrows(String username, Pageable pageable);

    UserResponse getUserById(Long id);

    Page<UserResponse> getAllUsers(Pageable pageable);

    void deactivateUser(Long id);
}
