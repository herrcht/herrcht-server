package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.service.RoleService;
import io.github.herrcht.apps.iam.web.dto.CreateRoleRequest;
import io.github.herrcht.apps.iam.web.dto.RoleResponse;
import io.github.herrcht.apps.iam.web.dto.UpdateRoleRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/iam/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_VIEW')")
    public ResponseEntity<List<RoleResponse>> listRoles() {
        List<RoleResponse> roles = roleService.listAllRoles().stream()
                .map(RoleResponse::from)
                .toList();
        return ResponseEntity.ok(roles);
    }

    @GetMapping("/{roleId}")
    @PreAuthorize("hasAuthority('ROLE_VIEW')")
    public ResponseEntity<RoleResponse> getRole(@PathVariable UUID roleId) {
        return ResponseEntity.ok(RoleResponse.from(roleService.getRoleById(roleId)));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('ROLE_VIEW')")
    public ResponseEntity<List<String>> listAssignablePermissions() {
        List<String> permissions = roleService.listAssignablePermissions().stream()
                .map(Permission::name)
                .toList();
        return ResponseEntity.ok(permissions);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ResponseEntity<RoleResponse> createRole(@Valid @RequestBody CreateRoleRequest request) {
        Role created = roleService.createRole(
                request.code(),
                request.name(),
                request.description(),
                request.resolvedPriority(),
                request.permissions()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(RoleResponse.from(created));
    }

    @PutMapping("/{roleId}")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ResponseEntity<RoleResponse> updateRole(
            @PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleRequest request
    ) {
        Role updated = roleService.updateRole(
                roleId,
                request.name(),
                request.description(),
                request.resolvedPriority(),
                request.permissions()
        );
        return ResponseEntity.ok(RoleResponse.from(updated));
    }

    @DeleteMapping("/{roleId}")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ResponseEntity<Void> deleteRole(@PathVariable UUID roleId) {
        roleService.deleteRole(roleId);
        return ResponseEntity.noContent().build();
    }
}