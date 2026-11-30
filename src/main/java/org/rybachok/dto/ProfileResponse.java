package org.rybachok.dto;

public record ProfileResponse(Long id, Long userId, String bio, String avatarUrl) {
}
