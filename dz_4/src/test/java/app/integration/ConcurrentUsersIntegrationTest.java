package app.integration;

import app.domain.AppUser;
import app.domain.Character;
import app.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Пункт 5 ТЗ: сервис корректно работает при одновременных запросах нескольких
 * пользователей. Каждый пользователь видит только свои ресурсы, а уникальность
 * логина держит база, а не только предварительная проверка сервиса.
 */
class ConcurrentUsersIntegrationTest extends DatabaseTest {

    @Autowired
    private AppUserRepository userRepository;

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
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        List<Throwable> failures = new ArrayList<>();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    await(start);
                    try {
                        authService.register("racer", PASSWORD);
                        succeeded.incrementAndGet();
                    } catch (Throwable error) {
                        synchronized (failures) {
                            failures.add(error);
                        }
                    }
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(succeeded.get()).isEqualTo(1);
        assertThat(failures).hasSize(1);
        assertThat(userRepository.findAll())
                .filteredOn(user -> user.getUsername().equalsIgnoreCase("racer"))
                .hasSize(1);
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
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
