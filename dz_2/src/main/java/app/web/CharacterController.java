package app.web;

import app.domain.Character;
import app.service.GameService;
import app.web.dto.CharacterRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/characters")
public class CharacterController {

    private final GameService service;

    public CharacterController(GameService service) {
        this.service = service;
    }

    @GetMapping
    public List<Character> list(@RequestParam(required = false) String kind) {
        return service.listCharacters(kind);
    }

    @GetMapping("/{id}")
    public Character get(@PathVariable String id) {
        return service.getCharacter(id);
    }

    @PostMapping
    public ResponseEntity<Character> create(@RequestBody CharacterRequest body) {
        Character character = service.createCharacter(body.name(), body.kind());
        return ResponseEntity.created(URI.create("/characters/" + character.getId())).body(character);
    }

    @PutMapping("/{id}")
    public Character update(@PathVariable String id, @RequestBody CharacterRequest body) {
        return service.updateCharacter(id, body.name(), body.kind());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.deleteCharacter(id);
        return ResponseEntity.noContent().build();
    }
}
