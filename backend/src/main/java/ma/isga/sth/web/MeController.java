package ma.isga.sth.web;

import jakarta.validation.Valid;
import ma.isga.sth.dto.AuthDtos.ChangePasswordRequest;
import ma.isga.sth.dto.AuthDtos.UserDto;
import ma.isga.sth.dto.ResourceDtos.PageResponse;
import ma.isga.sth.dto.ResourceDtos.ProgressDto;
import ma.isga.sth.dto.ResourceDtos.ResourceCard;
import ma.isga.sth.dto.UserDtos.*;
import ma.isga.sth.security.CurrentUser;
import ma.isga.sth.service.AuthService;
import ma.isga.sth.service.InteractionService;
import ma.isga.sth.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Espace utilisateur : profil, préférences, favoris, historique, progression, données personnelles. */
@RestController
@RequestMapping("/api/me")
public class MeController {
    private final UserService users;
    private final InteractionService interactions;
    private final AuthService auth;

    public MeController(UserService users, InteractionService interactions, AuthService auth) {
        this.users = users;
        this.interactions = interactions;
        this.auth = auth;
    }

    private static Long uid() {
        return CurrentUser.require().id();
    }

    @GetMapping
    public UserDto me() {
        return users.me(uid());
    }

    @PatchMapping
    public UserDto update(@Valid @RequestBody ProfileUpdate req) {
        return users.updateProfile(uid(), req);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(uid(), req);
    }

    @GetMapping("/preferences")
    public Preferences preferences() {
        return users.preferences(uid());
    }

    @PutMapping("/preferences")
    public Preferences savePreferences(@Valid @RequestBody Preferences req) {
        return users.savePreferences(uid(), req);
    }

    @GetMapping("/favorites")
    public PageResponse<ResourceCard> favorites(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "24") int size) {
        return interactions.listFavorites(uid(), page, size);
    }

    @GetMapping("/progress")
    public List<ProgressDto> progress() {
        return interactions.listProgress(uid());
    }

    @GetMapping("/history")
    public PageResponse<HistoryItem> history(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "30") int size) {
        return users.history(uid(), page, size);
    }

    @DeleteMapping("/history")
    public Map<String, Integer> deleteHistory() {
        return Map.of("deleted", users.deleteHistory(uid()));
    }

    @GetMapping("/data")
    public MyData myData() {
        return users.myData(uid());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount() {
        users.deleteAccount(uid());
    }
}
