package org.rybachok.service;

import org.hibernate.exception.ConstraintViolationException;
import org.rybachok.dto.UserInput;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.User;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public UserResponse create(UserInput input) {
        User user;
        try {
            user = users.save(new User(input.name(), input.email(), input.role()));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) {
                throw new ConflictException("Пользователь с таким email уже есть", exception);
            }
            throw exception;
        }
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
}
