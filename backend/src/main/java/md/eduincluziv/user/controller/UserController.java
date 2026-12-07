package md.eduincluziv.user.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.dto.ChangeRoleRequest;
import md.eduincluziv.user.dto.UpdateProfileRequest;
import md.eduincluziv.user.dto.UserResponse;
import md.eduincluziv.user.service.UserAdministrationService;
import md.eduincluziv.user.command.CommandExecutor;
import md.eduincluziv.user.command.ChangeUserRoleCommand;
import md.eduincluziv.user.command.SuspendUserCommand;
import md.eduincluziv.user.command.ReactivateUserCommand;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserAdministrationService service;
    private final CommandExecutor commands;

    public UserController(UserAdministrationService service, CommandExecutor commands) {
        this.service = service; this.commands = commands;
    }

    @GetMapping("/me")
    public UserResponse current(@AuthenticationPrincipal ActorIdentity actor) {
        return service.getCurrentUser(actor.id());
    }

    @PatchMapping("/me")
    public UserResponse updateProfile(@AuthenticationPrincipal ActorIdentity actor,
                                      @Valid @RequestBody UpdateProfileRequest request) {
        return service.updateDisplayName(actor.id(), request.displayName());
    }

    @GetMapping
    public Page<UserResponse> list(@RequestParam(required = false) String query,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "25") int size) {
        return service.findUsers(query, page, size);
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable UUID userId) {
        return service.findUser(userId);
    }

    @PatchMapping("/{userId}/role")
    public UserResponse changeRole(@AuthenticationPrincipal ActorIdentity actor,
                                   @PathVariable UUID userId,
                                   @Valid @RequestBody ChangeRoleRequest request) {
        return commands.execute(actor, new ChangeUserRoleCommand(userId, request.role(), service));
    }

    @PostMapping("/{userId}/suspensions")
    public UserResponse suspend(@AuthenticationPrincipal ActorIdentity actor, @PathVariable UUID userId) {
        return commands.execute(actor, new SuspendUserCommand(userId, service));
    }

    @DeleteMapping("/{userId}/suspensions")
    public UserResponse reactivate(@AuthenticationPrincipal ActorIdentity actor, @PathVariable UUID userId) {
        return commands.execute(actor, new ReactivateUserCommand(userId, service));
    }
}
