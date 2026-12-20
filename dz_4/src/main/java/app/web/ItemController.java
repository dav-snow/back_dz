package app.web;

import app.domain.GameItem;
import app.security.AppUserPrincipal;
import app.service.GameService;
import app.web.dto.ItemRequest;
import app.web.dto.ItemResponse;
import app.web.dto.ItemWithOwnerResponse;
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
 * Веб-слой предметов: сервис возвращает сущности, DTO собираются здесь.
 */
@RestController
@RequestMapping(value = "/items", produces = MediaType.APPLICATION_JSON_VALUE)
public class ItemController {

    private final GameService service;

    public ItemController(GameService service) {
        this.service = service;
    }

    @GetMapping
    public List<?> list(@AuthenticationPrincipal AppUserPrincipal principal,
                        @RequestParam(required = false) String kind,
                        @RequestParam(required = false) String rarity,
                        @RequestParam(required = false) Boolean free,
                        @RequestParam(defaultValue = "false") boolean withOwner) {
        List<GameItem> found = service.listItems(principal.getUser(), kind, rarity, free);
        return withOwner
                ? found.stream().map(ItemWithOwnerResponse::of).toList()
                : found.stream().map(ItemResponse::of).toList();
    }

    @GetMapping("/{id}")
    public ItemResponse get(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable String id) {
        return ItemResponse.of(service.getItem(principal.getUser(), id));
    }

    @PostMapping
    public ResponseEntity<ItemResponse> create(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @Valid @RequestBody ItemRequest body) {
        ItemResponse item = ItemResponse.of(
                service.createItem(principal.getUser(), body.name(), body.kind(), body.rarity(), body.power()));
        return ResponseEntity.created(URI.create("/items/" + item.id())).body(item);
    }

    @PutMapping("/{id}")
    public ItemResponse update(@AuthenticationPrincipal AppUserPrincipal principal,
                               @PathVariable String id,
                               @Valid @RequestBody ItemRequest body) {
        return ItemResponse.of(service.updateItem(
                principal.getUser(), id, body.name(), body.kind(), body.rarity(), body.power()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable String id) {
        service.deleteItem(principal.getUser(), id);
        return ResponseEntity.noContent().build();
    }
}
