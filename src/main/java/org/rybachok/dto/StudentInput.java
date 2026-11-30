package org.rybachok.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StudentInput(@NotNull @Positive Long studentId) {
}
