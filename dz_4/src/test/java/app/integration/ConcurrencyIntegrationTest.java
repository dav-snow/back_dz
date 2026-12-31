package app.integration;

import app.domain.CharacterKind;
import app.domain.GameException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Конкурентные сценарии из ревью: «сменить класс» и «надеть/передать предмет»
 * одновременно. Без блокировки строки персонажа обе операции читают старое
 * состояние и обе проходят — маг остаётся с мечом. С пессимистичной блокировкой
 * вторая операция ждёт коммита первой и видит уже новый класс.
 */
class ConcurrencyIntegrationTest extends DatabaseTest {

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void classChangeAndEquipDoNotRace() throws Exception {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseClassChange = new CountDownLatch(1);
        CountDownLatch equipStarted = new CountDownLatch(1);
        try {
            Future<?> classChange = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        service.updateCharacter(currentUser, warrior.getId().toString(), "Artur", "MAGE", null);
                        lockHeld.countDown();
                        awaitQuietly(releaseClassChange);
                        return null;
                    }));

            assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

            Future<Throwable> equipAttempt = pool.submit(() -> {
                equipStarted.countDown();
                try {
                    service.equip(currentUser, warrior.getId().toString(), sword.getId().toString());
                    return null;
                } catch (Throwable error) {
                    return error;
                }
            });

            assertThat(equipStarted.await(5, TimeUnit.SECONDS)).isTrue();
            // Экипировка обязана встать на блокировке строки персонажа, а не
            // проскочить со старым классом, пока транзакция смены класса открыта.
            Thread.sleep(500);
            assertThat(equipAttempt.isDone()).isFalse();

            releaseClassChange.countDown();
            classChange.get(5, TimeUnit.SECONDS);
            Throwable error = equipAttempt.get(5, TimeUnit.SECONDS);

            assertThat(error)
                    .isInstanceOf(GameException.class)
                    .hasMessageContaining("не может использовать");
        } finally {
            releaseClassChange.countDown();
            pool.shutdownNow();
        }

        var warriorStored = characterRepository.findById(warrior.getId()).orElseThrow();
        assertThat(warriorStored.getKind()).isEqualTo(CharacterKind.MAGE);
        var swordStored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(swordStored.getWearer()).isNull();
    }

    @Test
    void classChangeAndTransferDoNotRace() throws Exception {
        var source = createCharacter("Artur", "WARRIOR");
        var target = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(source.getId().toString(), sword.getId().toString());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseClassChange = new CountDownLatch(1);
        CountDownLatch transferStarted = new CountDownLatch(1);
        try {
            // Получателю меняют класс на MAGE, пока передача пытается отдать ему меч.
            Future<?> classChange = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        service.updateCharacter(currentUser, target.getId().toString(), "Lancelot", "MAGE", null);
                        lockHeld.countDown();
                        awaitQuietly(releaseClassChange);
                        return null;
                    }));

            assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

            Future<Throwable> transferAttempt = pool.submit(() -> {
                transferStarted.countDown();
                try {
                    service.transferItem(
                            currentUser, source.getId().toString(), sword.getId().toString(), target.getId().toString());
                    return null;
                } catch (Throwable error) {
                    return error;
                }
            });

            assertThat(transferStarted.await(5, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(500);
            assertThat(transferAttempt.isDone()).isFalse();

            releaseClassChange.countDown();
            classChange.get(5, TimeUnit.SECONDS);
            Throwable error = transferAttempt.get(5, TimeUnit.SECONDS);

            assertThat(error)
                    .isInstanceOf(GameException.class)
                    .hasMessageContaining("не может использовать");
        } finally {
            releaseClassChange.countDown();
            pool.shutdownNow();
        }

        var swordStored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(swordStored.getWearer().getId()).isEqualTo(source.getId());
        var targetStored = characterRepository.findById(target.getId()).orElseThrow();
        assertThat(targetStored.getKind()).isEqualTo(CharacterKind.MAGE);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
