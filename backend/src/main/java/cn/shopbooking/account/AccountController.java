package cn.shopbooking.account;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AccountController {
    public record Delete(String confirmation) {}
    @DeleteMapping("/accounts/{role}/{username}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Accounts.Viewer viewer, @PathVariable String role, @PathVariable String username, @RequestBody Delete input) { accounts.delete(viewer, role, username, input.confirmation()); }
    public record Status(Boolean enabled) {}
    public record Password(String password) {}
    public record ChangePassword(String oldPassword, String newPassword) {}
    private final AccountManagement accounts;
    public AccountController(AccountManagement accounts) { this.accounts = accounts; }
    @GetMapping("/accounts")
    public AccountManagement.Page list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String role,
                                       @RequestParam(required = false) Boolean enabled, @RequestParam(defaultValue = "1") int page) {
        return accounts.list(q, role, enabled, page);
    }
    @PutMapping("/accounts/{role}/{username}/status") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void status(@AuthenticationPrincipal Accounts.Viewer viewer, @PathVariable String role, @PathVariable String username,
                       @RequestBody Status input) { accounts.status(viewer, role, username, input.enabled()); }
    @PostMapping("/accounts/{role}/{username}/password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@AuthenticationPrincipal Accounts.Viewer viewer, @PathVariable String role, @PathVariable String username,
                      @RequestBody Password input) { accounts.resetPassword(viewer, role, username, input.password()); }
    @PostMapping("/password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeOwn(@AuthenticationPrincipal Accounts.Viewer viewer, @RequestBody ChangePassword input, HttpServletRequest request) {
        accounts.changeOwnPassword(viewer, input.oldPassword(), input.newPassword());
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        SecurityContextHolder.clearContext();
    }
}
