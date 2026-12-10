package app.repository;

import app.domain.GameItem;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Хранилище предметов в памяти.
 */
@Repository
public class ItemRepository {

    private final Map<String, GameItem> storage = Collections.synchronizedMap(new LinkedHashMap<>());

    public void save(GameItem item) {
        storage.put(item.getId(), item);
    }

    public Optional<GameItem> findById(String id) {
        return Optional.ofNullable(storage.get(id));
    }

    public List<GameItem> findAll() {
        synchronized (storage) {
            return new ArrayList<>(storage.values());
        }
    }

    public void deleteById(String id) {
        storage.remove(id);
    }
}
