package com.twiggy.genie.user;

import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.common.DietType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final UserPreferencesRepository preferencesRepository;

    public ProfileService(
            UserRepository userRepository,
            UserPreferencesRepository preferencesRepository
    ) {
        this.userRepository = userRepository;
        this.preferencesRepository = preferencesRepository;
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        UserPreferences prefs = preferencesRepository.findById(userId)
                .orElseGet(() -> defaultPreferences(userId));
        return toResponse(user, prefs);
    }

    @Transactional
    public ProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (request.fullName() != null) {
            String trimmedName = request.fullName().trim();
            if (trimmedName.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Full name must not be blank");
            }
            user.setFullName(trimmedName);
            userRepository.save(user);
        }

        UserPreferences prefs = preferencesRepository.findById(userId)
                .orElseGet(() -> defaultPreferences(userId));

        if (request.deliveryAddress() != null) {
            prefs.setDeliveryAddress(request.deliveryAddress().trim());
        }
        if (request.city() != null) {
            prefs.setCity(request.city().trim());
        }
        if (request.diet() != null) {
            prefs.setDietType(DietType.fromValue(request.diet()).getValue());
        }
        if (request.allergens() != null) {
            prefs.setAllergens(normalizeAllergens(request.allergens()));
        }
        if (request.defaultBudget() != null) {
            prefs.setDefaultBudget(request.defaultBudget());
        }

        UserPreferences saved = preferencesRepository.save(prefs);
        return toResponse(user, saved);
    }

    public static Set<String> normalizeAllergens(Set<String> rawAllergens) {
        Set<String> normalized = new TreeSet<>();
        if (rawAllergens != null) {
            for (String item : rawAllergens) {
                if (item != null && !item.isBlank()) {
                    normalized.add(item.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return new LinkedHashSet<>(normalized);
    }

    private UserPreferences defaultPreferences(UUID userId) {
        UserPreferences prefs = new UserPreferences();
        prefs.setUserId(userId);
        prefs.setDietType(DietType.VEG.getValue());
        return prefs;
    }

    private ProfileResponse toResponse(User user, UserPreferences prefs) {
        return new ProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                prefs.getDeliveryAddress(),
                prefs.getCity(),
                prefs.getDietType(),
                new TreeSet<>(prefs.getAllergens()),
                prefs.getDefaultBudget(),
                prefs.getUpdatedAt()
        );
    }
}
