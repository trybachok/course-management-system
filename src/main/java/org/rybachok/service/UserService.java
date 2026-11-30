package org.rybachok.service;

import org.rybachok.dto.UserInput;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.User;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private static final String EMAIL_CONFLICT = "Пользователь с таким email уже есть";

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public UserResponse create(UserInput input) {
        User user = new User(input.name(), input.email(), input.role());
        String email = user.getEmail();
        if (users.existsByEmail(email)) {
            throw new ConflictException(EMAIL_CONFLICT);
        }

        User saved;
        try {
            saved = users.save(user);
        } catch (DataIntegrityViolationException exception) {
            // Транзакция save уже откатилась, повторная проверка выполняется отдельно.
            if (users.existsByEmail(email)) {
                throw new ConflictException(EMAIL_CONFLICT, exception);
            }
            throw exception;
        }
        return new UserResponse(saved.getId(), saved.getName(), saved.getEmail(), saved.getRole());
    }
}
