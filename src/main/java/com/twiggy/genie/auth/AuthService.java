package com.twiggy.genie.auth;

import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.common.DietType;
import com.twiggy.genie.user.ProfileService;
import com.twiggy.genie.user.User;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import com.twiggy.genie.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final UserPreferencesRepository preferencesRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            UserPreferencesRepository preferencesRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.preferencesRepository = preferencesRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public UserSummary register(RegisterRequest request) {
        if (request.confirmPassword() != null && !request.password().equals(request.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password and confirm password do not match");
        }

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        User savedUser = userRepository.save(user);

        UserPreferences prefs = new UserPreferences();
        prefs.setUserId(savedUser.getId());
        prefs.setDietType(DietType.VEG.getValue());
        preferencesRepository.save(prefs);

        return toSummary(savedUser);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String diet = preferencesRepository.findById(user.getId())
                .map(UserPreferences::getDietType)
                .orElse(DietType.VEG.getValue());

        String token = jwtService.issueToken(user, diet);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), toSummary(user));
    }

    /**
     * Creates an isolated EVAL user with the requested dietary profile, allergens, city,
     * and budget, returning a signed per-user JWT for automated competition testing.
     */
    @Transactional
    public EvalTokenResponse createEvalToken(EvalTokenRequest request) {
        DietType diet = DietType.fromValue(request.diet());
        Set<String> allergens = ProfileService.normalizeAllergens(request.allergens());
        String city = request.city() != null && !request.city().isBlank() ? request.city().trim() : null;

        User evalUser = new User();
        String suffix = UUID.randomUUID().toString();
        evalUser.setFullName("Eval User (" + diet.getValue() + ")");
        evalUser.setEmail("eval-" + suffix + "@eval.twiggy.local");
        // Random unusable password hashed with BCrypt so eval accounts cannot be logged into via password
        evalUser.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString() + UUID.randomUUID()));
        evalUser.setRole("EVAL");
        User savedUser = userRepository.save(evalUser);

        UserPreferences prefs = new UserPreferences();
        prefs.setUserId(savedUser.getId());
        prefs.setDietType(diet.getValue());
        prefs.setCity(city);
        prefs.setDefaultBudget(request.budget());
        prefs.setAllergens(allergens);
        preferencesRepository.save(prefs);

        String token = jwtService.issueToken(savedUser, diet.getValue());
        return new EvalTokenResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                savedUser.getId(),
                diet.getValue(),
                new TreeSet<>(allergens),
                city,
                request.budget()
        );
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
