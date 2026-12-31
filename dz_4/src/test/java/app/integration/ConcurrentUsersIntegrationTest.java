package app.integration;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.GameException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrentUsersIntegrationTest extends DatabaseTest {

    @Autowired
    private PlatformTransactionManager transactions;

    @Test
    void independentWritesByOneUserCanRunInParallel() throws Exception {
        CountDownLatch bothCreated = new CountDownLatch(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> first = pool.submit(() -> createBeforeCommit("Artur", bothCreated));
            Future<?> second = pool.submit(() -> createBeforeCommit("Merlin", bothCreated));
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        }
        assertThat(service.listCharacters(currentUser, null))
                .extracting(Character::getName).containsExactlyInAnyOrder("Artur", "Merlin");
    }

    private void createBeforeCommit(String name, CountDownLatch bothCreated) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            createCharacter(name, "WARRIOR");
            characterRepository.flush();
            bothCreated.countDown();
            await(bothCreated);
        });
    }

    @Test
    void twoUsersCreateAndEquipResourcesConcurrently() throws Exception {
        AppUser alice = registerUser("alice");
        AppUser bob = registerUser("bob");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> aliceWork = pool.submit(() -> workAs(start, alice, "Alice"));
            Future<?> bobWork = pool.submit(() -> workAs(start, bob, "Bob"));
            start.countDown();
            aliceWork.get(20, TimeUnit.SECONDS);
            bobWork.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        List<Character> aliceCharacters = service.listCharacters(alice, null);
        List<Character> bobCharacters = service.listCharacters(bob, null);
        assertThat(aliceCharacters).hasSize(5);
        assertThat(bobCharacters).hasSize(5);
        assertThat(aliceCharacters).allSatisfy(character -> {
            assertThat(character.getOwner().getId()).isEqualTo(alice.getId());
            assertThat(character.getItems()).hasSize(1);
        });
        assertThat(bobCharacters).allSatisfy(character -> {
            assertThat(character.getOwner().getId()).isEqualTo(bob.getId());
            assertThat(character.getItems()).hasSize(1);
        });
        assertThat(service.listItems(alice, null, null, null)).hasSize(5)
                .allSatisfy(item -> assertThat(item.getOwner().getId()).isEqualTo(alice.getId()));
        assertThat(service.listItems(bob, null, null, null)).hasSize(5)
                .allSatisfy(item -> assertThat(item.getOwner().getId()).isEqualTo(bob.getId()));
    }

    @Test
    void concurrentRegistrationOfSameUsernameCreatesExactlyOneUser() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> tryRegistration(start));
            var second = pool.submit(() -> tryRegistration(start));
            start.countDown();
            assertThat(first.get(20, TimeUnit.SECONDS)).isNotEqualTo(second.get(20, TimeUnit.SECONDS));
        }

        assertThat(userRepository.findAll())
                .filteredOn(user -> user.getUsername().equalsIgnoreCase("racer"))
                .hasSize(1);
    }

    private boolean tryRegistration(CountDownLatch start) {
        await(start);
        try {
            authService.register("racer", PASSWORD);
            return true;
        } catch (GameException ex) {
            assertThat(ex.getType()).isEqualTo(GameException.Type.CONFLICT);
        } catch (DataIntegrityViolationException ex) {
            assertThat(ex.getMostSpecificCause()).hasMessageContaining("app_users_username_unique");
        }
        return false;
    }

    private void workAs(CountDownLatch start, AppUser user, String prefix) {
        await(start);
        for (int i = 0; i < 5; i++) {
            Character character = service.createCharacter(user, prefix + " hero " + i, "WARRIOR", null);
            var item = service.createItem(user, prefix + " sword " + i, "SWORD", "COMMON", 10);
            service.equip(user, character.getId().toString(), item.getId().toString());
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
