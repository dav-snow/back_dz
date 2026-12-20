package app.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppUserTest {

    @Test
    void newUserIsEnabledRegularUser() {
        AppUser user = new AppUser("alice", "hash", Role.USER);

        assertNotNull(user.getId());
        assertEquals("alice", user.getUsername());
        assertEquals("hash", user.getPasswordHash());
        assertEquals(Role.USER, user.getRole());
        assertTrue(user.isEnabled());
        assertFalse(user.isAdmin());
    }

    @Test
    void adminRoleRecognized() {
        AppUser admin = new AppUser("root", "hash", Role.ADMIN);

        assertTrue(admin.isAdmin());
    }

    @Test
    void roleAndEnabledCanBeChanged() {
        AppUser user = new AppUser("alice", "hash", Role.USER);

        user.setRole(Role.ADMIN);
        user.setEnabled(false);

        assertEquals(Role.ADMIN, user.getRole());
        assertTrue(user.isAdmin());
        assertFalse(user.isEnabled());
    }
}
