package app.web;

import app.domain.Character;
import app.security.AppUserPrincipal;
import app.service.GameService;
import app.service.TransferResult;
import app.web.dto.CharacterDetailsResponse;
import app.web.dto.CharacterRequest;
import app.web.dto.CharacterResponse;
import app.web.dto.DamageRequest;
import app.web.dto.ItemRefRequest;
import app.web.dto.SlotRequest;
import app.web.dto.TransferRequest;
import app.web.dto.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

/**
 * Веб-слой: принимает запросы, зовёт сервис и сам превращает сущности домена в
 * DTO ответа. Сервис про DTO веб-слоя ничего не знает.
 */
@RestController
@RequestMapping(value = "/characters", produces = MediaType.APPLICATION_JSON_VALUE)
public class CharacterController {

    private final GameService service;

    public CharacterController(GameService service) {
        this.service = service;
    }

    @GetMapping
    public List<?> list(@AuthenticationPrincipal AppUserPrincipal principal,
                        @RequestParam(required = false) String kind,
                        @RequestParam(defaultValue = "false") boolean withItems) {
        List<Character> found = service.listCharacters(principal.getUser(), kind);
        return withItems
                ? found.stream().map(CharacterDetailsResponse::of).toList()
                : found.stream().map(CharacterResponse::of).toList();
    }

    @GetMapping("/{id}")
    public CharacterResponse get(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable String id) {
        return CharacterResponse.of(service.getCharacter(principal.getUser(), id));
    }

    @PostMapping
    public ResponseEntity<CharacterResponse> create(@AuthenticationPrincipal AppUserPrincipal principal,
                                                    @Valid @RequestBody CharacterRequest body) {
        CharacterResponse character = CharacterResponse.of(
                service.createCharacter(principal.getUser(), body.name(), body.kind(), body.level()));
        return ResponseEntity.created(URI.create("/characters/" + character.id())).body(character);
    }

    @PutMapping("/{id}")
    public CharacterResponse update(@AuthenticationPrincipal AppUserPrincipal principal,
                                    @PathVariable String id,
                                    @Valid @RequestBody CharacterRequest body) {
        return CharacterResponse.of(
                service.updateCharacter(principal.getUser(), id, body.name(), body.kind(), body.level()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable String id) {
        service.deleteCharacter(principal.getUser(), id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------- предметные операции

    @PostMapping("/{id}/equip")
    public CharacterResponse equip(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @PathVariable String id,
                                   @Valid @RequestBody ItemRefRequest body) {
        return CharacterResponse.of(service.equip(principal.getUser(), id, body.itemId()));
    }

    @PostMapping("/{id}/unequip")
    public CharacterResponse unequip(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable String id,
                                     @Valid @RequestBody SlotRequest body) {
        return CharacterResponse.of(service.unequip(principal.getUser(), id, body.slot()));
    }

    @PostMapping("/{id}/use")
    public CharacterResponse use(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @PathVariable String id,
                                 @Valid @RequestBody ItemRefRequest body) {
        return CharacterResponse.of(service.useItem(principal.getUser(), id, body.itemId()));
    }

    @PostMapping("/{id}/damage")
    public CharacterResponse damage(@AuthenticationPrincipal AppUserPrincipal principal,
                                    @PathVariable String id,
                                    @Valid @RequestBody DamageRequest body) {
        return CharacterResponse.of(service.damage(principal.getUser(), id, body.amount()));
    }

    // Передача надетого предмета другому персонажу — изменения сразу в двух
    // связанных объектах, в одной транзакции.
    @PostMapping("/{id}/transfer-item")
    public TransferResponse transfer(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable String id,
                                     @Valid @RequestBody TransferRequest body) {
        TransferResult result = service.transferItem(
                principal.getUser(), id, body.itemId(), body.toCharacterId());
        return new TransferResponse(
                CharacterResponse.of(result.from()),
                CharacterResponse.of(result.to()));
    }
}
