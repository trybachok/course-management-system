package org.rybachok.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record ProfileInput(
        @Size(max = 2000) @Pattern(regexp = "(?s).*\\S.*") String bio,
        @Size(max = 2048) @Pattern(regexp = "^https?://.*") @URL String avatarUrl
) {
    public ProfileInput {
        bio = bio == null ? null : bio.trim();
        avatarUrl = avatarUrl == null ? null : avatarUrl.trim();
    }
}
