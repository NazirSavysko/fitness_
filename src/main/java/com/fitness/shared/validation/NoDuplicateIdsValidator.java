package com.fitness.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class NoDuplicateIdsValidator implements ConstraintValidator<NoDuplicateIds, Collection<?>> {

    @Override
    public boolean isValid(@Nullable Collection<?> values, ConstraintValidatorContext context) {
        if (values == null) {
            return true;
        }
        Set<Object> unique = new HashSet<>();
        for (Object value : values) {
            if (!unique.add(value)) {
                return false;
            }
        }
        return true;
    }
}
