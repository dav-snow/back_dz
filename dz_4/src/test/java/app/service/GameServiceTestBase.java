package app.service;

import app.domain.AppUser;
import app.domain.Role;
import app.repository.AppUserRepository;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
abstract class GameServiceTestBase {

    @Mock
    protected CharacterRepository characters;
    @Mock
    protected GameItemRepository items;
    @Mock
    protected AppUserRepository users;

    protected final AppUser actor = new AppUser("alice", "hash", Role.USER);
    protected final AppUser admin = new AppUser("root", "hash", Role.ADMIN);
    protected GameService service;

    @BeforeEach
    void setUpGameService() {
        service = new GameService(characters, items, users);
        lenient().when(users.findActiveForShare(actor.getId(), Role.USER)).thenReturn(Optional.of(actor));
        lenient().when(users.findActiveForShare(admin.getId(), Role.ADMIN)).thenReturn(Optional.of(admin));
    }
}
