package az.libraryhub.user.service.impl;

import az.libraryhub.user.entity.User;
import az.libraryhub.user.exception.DuplicateEmailException;
import az.libraryhub.user.exception.NotFoundException;
import az.libraryhub.user.mapper.UserMapper;
import az.libraryhub.user.model.request.UpdateProfileRequest;
import az.libraryhub.user.model.response.BorrowHistoryResponse;
import az.libraryhub.user.model.response.UserResponse;
import az.libraryhub.user.repository.BorrowHistoryRepository;
import az.libraryhub.user.repository.UserRepository;
import az.libraryhub.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final BorrowHistoryRepository borrowHistoryRepository;
    private final UserMapper userMapper;

    @Override
    @Cacheable(value = "users", key = "#username")
    public UserResponse getMyProfile(String username) {
        return userMapper.toResponse(findByUsernameOrThrow(username));
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#username")
    public UserResponse updateMyProfile(String username, UpdateProfileRequest request) {
        User user = findByUsernameOrThrow(username);

        if (request.getEmail() != null && !request.getEmail().equals(user.getEmail())) {
            if (userRepository.existsByEmail(request.getEmail())) {
                throw new DuplicateEmailException(request.getEmail());
            }
        }
        if (request.getFullName() != null){
            user.setFullName(request.getFullName());
        }
        userMapper.updateUserFromRequest(request, user);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    public Page<BorrowHistoryResponse> getMyBorrows(String username, Pageable pageable) {
        User user = findByUsernameOrThrow(username);
        return borrowHistoryRepository.findByUserId(user.getId(), pageable)
                .map(userMapper::toBorrowHistoryResponse);
    }

    @Override
    @Cacheable(value = "users", key = "#id")
    public UserResponse getUserById(Long id) {
        return userMapper.toResponse(findByIdOrThrow(id));
    }

    @Override
    public Page<UserResponse> getAllUsers(Pageable pageable) {
        return userRepository.findAllByActive(true, pageable)
                .map(userMapper::toResponse);
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#id")
    public void deactivateUser(Long id) {
        User user = findByIdOrThrow(id);
        user.setActive(false);
        userRepository.save(user);
    }

    private User findByUsernameOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found: " + username));
    }

    private User findByIdOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found with id: " + id));
    }
}
