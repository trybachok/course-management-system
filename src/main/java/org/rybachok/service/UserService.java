package org.rybachok.service;

import org.rybachok.dto.ProfileInput;
import org.rybachok.dto.ProfileResponse;
import org.rybachok.dto.UserInput;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.Profile;
import org.rybachok.entity.User;
import org.rybachok.repository.ProfileRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
public class UserService {
    private static final String EMAIL_CONFLICT = "Пользователь с таким email уже есть";
    private static final String USER_IN_USE = "Пользователь связан с курсами или учебной историей";

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final TransactionTemplate transactions;

    public UserService(UserRepository users, ProfileRepository profiles, TransactionTemplate transactions) {
        this.users = users;
        this.profiles = profiles;
        this.transactions = transactions;
    }

    public UserResponse create(UserInput input) {
        User user = new User(input.name(), input.email(), input.role());
        String email = user.getEmail();
        if (users.existsByEmail(email)) {
            throw new ConflictException(EMAIL_CONFLICT);
        }

        try {
            return toResponse(users.save(user));
        } catch (DataIntegrityViolationException exception) {
            if (users.existsByEmail(email)) {
                throw new ConflictException(EMAIL_CONFLICT, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findResponses();
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return users.findById(id)
                .map(UserService::toResponse)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
    }

    public UserResponse update(Long id, UserInput input) {
        String email = User.normalizeEmail(input.email());
        try {
            return transactions.execute(status -> {
                User user = lockUser(id);
                if (user.getRole() != input.role() && users.existsRoleUsage(id)) {
                    throw new ConflictException("Нельзя изменить роль пользователя, связанного с учебной историей");
                }
                if (!user.getEmail().equals(email) && users.existsByEmailAndIdNot(email, id)) {
                    throw new ConflictException(EMAIL_CONFLICT);
                }
                user.update(input.name(), email, input.role());
                return toResponse(user);
            });
        } catch (DataIntegrityViolationException exception) {
            if (users.existsByEmailAndIdNot(email, id)) {
                throw new ConflictException(EMAIL_CONFLICT, exception);
            }
            throw exception;
        }
    }

    public void delete(Long id) {
        try {
            transactions.executeWithoutResult(status -> {
                User user = lockUser(id);
                if (users.existsRoleUsage(id)) {
                    throw new ConflictException(USER_IN_USE);
                }
                users.delete(user);
            });
        } catch (DataIntegrityViolationException exception) {
            if (users.existsRoleUsage(id)) {
                throw new ConflictException(USER_IN_USE, exception);
            }
            throw exception;
        }
    }

    @Transactional
    public ProfileResponse createProfile(Long userId, ProfileInput input) {
        User user = lockUser(userId);
        if (user.getProfile() != null) {
            throw new ConflictException("У пользователя уже есть профиль");
        }
        Profile profile = profiles.save(user.createProfile(input.bio(), input.avatarUrl()));
        return toResponse(profile, userId);
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(Long userId) {
        return profiles.findByUser_Id(userId)
                .map(profile -> toResponse(profile, userId))
                .orElseThrow(() -> new NotFoundException("Профиль не найден"));
    }

    @Transactional
    public ProfileResponse updateProfile(Long userId, ProfileInput input) {
        Profile profile = requireProfile(lockUser(userId));
        profile.update(input.bio(), input.avatarUrl());
        return toResponse(profile, userId);
    }

    @Transactional
    public void deleteProfile(Long userId) {
        User user = lockUser(userId);
        requireProfile(user);
        user.removeProfile();
    }

    private User lockUser(Long id) {
        return users.findForUpdateById(id)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
    }

    private static Profile requireProfile(User user) {
        Profile profile = user.getProfile();
        if (profile == null) {
            throw new NotFoundException("Профиль не найден");
        }
        return profile;
    }

    private static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    private static ProfileResponse toResponse(Profile profile, Long userId) {
        return new ProfileResponse(profile.getId(), userId, profile.getBio(), profile.getAvatarUrl());
    }
}
