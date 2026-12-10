package app.repository;

import app.domain.Character;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Хранилище персонажей в памяти. Правил игры не знает — только save/find/delete.
 */
@Repository
public class CharacterRepository {

    private final Map<String, Character> storage = Collections.synchronizedMap(new LinkedHashMap<>());

    public void save(Character character) {
        storage.put(character.getId(), character);
    }

    public Optional<Character> findById(String id) {
        return Optional.ofNullable(storage.get(id));
    }

    public List<Character> findAll() {
        synchronized (storage) {
            return new ArrayList<>(storage.values());
        }
    }

    public void deleteById(String id) {
        storage.remove(id);
    }
}
