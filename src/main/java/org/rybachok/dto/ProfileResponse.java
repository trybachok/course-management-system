package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProfileResponse(Long id, Long userId, String bio, String avatarUrl) {
}
