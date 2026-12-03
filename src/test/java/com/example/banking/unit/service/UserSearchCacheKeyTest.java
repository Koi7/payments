package com.example.banking.unit.service;

import com.example.banking.service.UserSearchService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class UserSearchCacheKeyTest {

    @Test
    void separatorInsideValueCannotCollideWithAnotherFilterCombination() {
        String nameWithSeparator = UserSearchService.searchCacheKey(
                "a|2020-01-01", null, null, null, 0, 20);
        String separateDateFilter = UserSearchService.searchCacheKey(
                "a", LocalDate.of(2020, 1, 1), null, null, 0, 20);

        assertThat(nameWithSeparator).isNotEqualTo(separateDateFilter);
    }

    @Test
    void nullAndLiteralDashAreDistinct() {
        String absentName = UserSearchService.searchCacheKey(null, null, null, null, 0, 20);
        String literalDash = UserSearchService.searchCacheKey("-", null, null, null, 0, 20);

        assertThat(absentName).isNotEqualTo(literalDash);
    }
}
