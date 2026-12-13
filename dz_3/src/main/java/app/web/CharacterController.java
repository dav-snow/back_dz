package app.web;

import app.service.GameService;
import app.web.dto.CharacterRequest;
import app.web.dto.CharacterDetailsResponse;
import app.web.dto.CharacterResponse;
import app.web.dto.DamageRequest;
import app.web.dto.ItemRefRequest;
import app.web.dto.SlotRequest;
import app.web.dto.TransferRequest;
import app.web.dto.TransferResponse;
import jakarta.validation.Valid;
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
    public List<?> list(@RequestParam(required = false) String kind,
                        @RequestParam(defaultValue = "false") boolean withItems) {
        return withItems ? service.listCharacterDetails(kind) : service.listCharacters(kind);
    }

    @GetMapping("/{id}")
    public CharacterResponse get(@PathVariable String id) {
        return service.getCharacter(id);
    }

    @PostMapping
    public ResponseEntity<CharacterResponse> create(@Valid @RequestBody CharacterRequest body) {
        CharacterResponse character = service.createCharacter(body.name(), body.kind());
        return ResponseEntity.created(URI.create("/characters/" + character.id())).body(character);
    }

    @PutMapping("/{id}")
    public CharacterResponse update(@PathVariable String id, @Valid @RequestBody CharacterRequest body) {
        return service.updateCharacter(id, body.name(), body.kind());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.deleteCharacter(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------- предметные операции

    @PostMapping("/{id}/equip")
    public CharacterResponse equip(@PathVariable String id, @Valid @RequestBody ItemRefRequest body) {
        return service.equip(id, body.itemId());
    }

    @PostMapping("/{id}/unequip")
    public CharacterResponse unequip(@PathVariable String id, @Valid @RequestBody SlotRequest body) {
        return service.unequip(id, body.slot());
    }

    @PostMapping("/{id}/use")
    public CharacterResponse use(@PathVariable String id, @Valid @RequestBody ItemRefRequest body) {
        return service.useItem(id, body.itemId());
    }

    @PostMapping("/{id}/damage")
    public CharacterResponse damage(@PathVariable String id, @Valid @RequestBody DamageRequest body) {
        return service.damage(id, body.amount());
    }

    // Передача надетого предмета другому персонажу — изменения сразу в двух
    // связанных объектах, в одной транзакции.
    @PostMapping("/{id}/transfer-item")
    public TransferResponse transfer(@PathVariable String id, @Valid @RequestBody TransferRequest body) {
        return service.transferItem(id, body.itemId(), body.toCharacterId());
    }
}
