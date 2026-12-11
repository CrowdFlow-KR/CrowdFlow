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
        User user = User.create("ANA@uce.edu.ec", "hash", "  Ana Torres ", Set.of(Role.EMERGENCY_OPERATOR), NOW);

        assertThat(user.id()).isNotNull();
        assertThat(user.active()).isTrue();
        assertThat(user.email()).isEqualTo("ana@uce.edu.ec");
        assertThat(user.fullName()).isEqualTo("Ana Torres");
        assertThat(user.createdAt()).isEqualTo(NOW);
    }

    @Test
    void requiresFullName() {
        assertThatThrownBy(() -> User.create("ana@uce.edu.ec", "hash", " ", Set.of(Role.EMERGENCY_OPERATOR), NOW))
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
    void updateChangesOnlyTheGivenFields() {
        User user = User.create("ana@uce.edu.ec", "hash", "Ana", Set.of(Role.EMERGENCY_OPERATOR), NOW);

        User renamed = user.update(" Ana María ", null, null);
        User disabled = user.update(null, null, false);
        User promoted = user.update(null, Set.of(Role.VENUE_ADMIN), null);

        assertThat(renamed.fullName()).isEqualTo("Ana María");
        assertThat(renamed.roles()).isEqualTo(user.roles());
        assertThat(disabled.active()).isFalse();
        assertThat(promoted.hasRole(Role.VENUE_ADMIN)).isTrue();
        assertThat(promoted.hasRole(Role.EMERGENCY_OPERATOR)).isFalse();
        assertThat(promoted.id()).isEqualTo(user.id());
        assertThatThrownBy(() -> user.update(null, Set.of(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rolesCannotBeChangedFromOutside() {
        Set<Role> roles = new HashSet<>(Set.of(Role.VENUE_ADMIN));
        User user = User.create("ana@uce.edu.ec", "hash", "Ana", roles, NOW);

        roles.add(Role.SUPER_ADMIN);

        assertThat(user.roles()).containsExactly(Role.VENUE_ADMIN);
        assertThatThrownBy(() -> user.roles().add(Role.SUPER_ADMIN)).isInstanceOf(UnsupportedOperationException.class);
    }
}
