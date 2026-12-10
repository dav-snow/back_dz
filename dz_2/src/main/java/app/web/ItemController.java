package app.web;

import app.domain.GameItem;
import app.service.GameService;
import app.web.dto.ItemRequest;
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
@RequestMapping("/items")
public class ItemController {

    private final GameService service;

    public ItemController(GameService service) {
        this.service = service;
    }

    @GetMapping
    public List<GameItem> list(@RequestParam(required = false) String kind,
                               @RequestParam(required = false) String rarity,
                               @RequestParam(required = false) Boolean free) {
        return service.listItems(kind, rarity, free);
    }

    @GetMapping("/{id}")
    public GameItem get(@PathVariable String id) {
        return service.getItem(id);
    }

    @PostMapping
    public ResponseEntity<GameItem> create(@Valid @RequestBody ItemRequest body) {
        GameItem item = service.createItem(body.name(), body.kind(), body.rarity(), body.power());
        return ResponseEntity.created(URI.create("/items/" + item.getId())).body(item);
    }

    @PutMapping("/{id}")
    public GameItem update(@PathVariable String id, @Valid @RequestBody ItemRequest body) {
        return service.updateItem(id, body.name(), body.kind(), body.rarity(), body.power());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.deleteItem(id);
        return ResponseEntity.noContent().build();
    }
}
