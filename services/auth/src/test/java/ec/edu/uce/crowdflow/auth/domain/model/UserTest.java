package ec.edu.uce.crowdflow.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    @Test
    void normalizeEmailTrimsAndLowercases() {
        assertThat(User.normalizeEmail("  Ana.Torres@UCE.edu.EC ")).isEqualTo("ana.torres@uce.edu.ec");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ana", "   "})
    void normalizeEmailRejectsValuesWithoutAt(String email) {
        assertThatThrownBy(() -> User.normalizeEmail(email))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void createStartsActiveWithTrimmedNameAndNormalizedEmail() {
        User user = User.create("ANA@uce.edu.ec", "hash", "  Ana Torres ", Set.of(Role.VIEWER), NOW);

        assertThat(user.id()).isNotNull();
        assertThat(user.active()).isTrue();
        assertThat(user.email()).isEqualTo("ana@uce.edu.ec");
        assertThat(user.fullName()).isEqualTo("Ana Torres");
        assertThat(user.createdAt()).isEqualTo(NOW);
    }

    @Test
    void requiresFullName() {
        assertThatThrownBy(() -> User.create("ana@uce.edu.ec", "hash", " ", Set.of(Role.VIEWER), NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fullName");
    }

    @Test
    void requiresAtLeastOneRole() {
        assertThatThrownBy(() -> User.create("ana@uce.edu.ec", "hash", "Ana", Set.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("role");
    }

    @Test
    void rolesCannotBeChangedFromOutside() {
        Set<Role> roles = new HashSet<>(Set.of(Role.OPERATOR));
        User user = User.create("ana@uce.edu.ec", "hash", "Ana", roles, NOW);

        roles.add(Role.ADMIN);

        assertThat(user.roles()).containsExactly(Role.OPERATOR);
        assertThatThrownBy(() -> user.roles().add(Role.ADMIN)).isInstanceOf(UnsupportedOperationException.class);
    }
}
