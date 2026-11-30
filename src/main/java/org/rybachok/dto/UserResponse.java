package org.rybachok.dto;

import org.rybachok.entity.UserRole;

public record UserResponse(Long id, String name, String email, UserRole role) {
}
