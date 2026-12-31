package app.web;

import app.domain.AppUser;
import app.security.AppUserPrincipal;
import app.service.AdminService;
import app.web.dto.UserResponse;
import app.web.dto.UserUpdateRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Управление учётными записями. Доступ к /admin/** дополнительно закрыт
 * правилом SecurityFilterChain (роль ADMIN); сервис проверяет право ещё раз.
 */
@RestController
@RequestMapping(value = "/admin/users", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public List<UserResponse> list(@AuthenticationPrincipal AppUserPrincipal principal) {
        return adminService.listUsers(principal.getUser()).stream()
                .map(UserResponse::of)
                .toList();
    }

    @GetMapping("/{id}")
    public UserResponse get(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable String id) {
        return UserResponse.of(adminService.getUser(principal.getUser(), id));
    }

    @PatchMapping("/{id}")
    public UserResponse update(@AuthenticationPrincipal AppUserPrincipal principal,
                               @PathVariable String id,
                               @RequestBody UserUpdateRequest body) {
        AppUser updated = adminService.updateUser(principal.getUser(), id, body.role(), body.enabled());
        return UserResponse.of(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable String id) {
        adminService.deleteUser(principal.getUser(), id);
        return ResponseEntity.noContent().build();
    }
}
