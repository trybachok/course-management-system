package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CatalogInput(@NotBlank @Size(max = 100) String name) {
    public CatalogInput {
        name = name == null ? null : name.trim();
    }
}
