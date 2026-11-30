package org.rybachok.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.rybachok.validation.HttpUrl;

public record ProfileInput(
        @Size(max = 2000) @Pattern(regexp = "(?s).*\\S.*") String bio,
        @Size(max = 2048) @HttpUrl String avatarUrl
) {
    public ProfileInput {
        bio = bio == null ? null : bio.trim();
        avatarUrl = avatarUrl == null ? null : avatarUrl.trim();
    }
}
