package com.twiggy.genie.user;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "user_preferences")
public class UserPreferences {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "delivery_address")
    private String deliveryAddress;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "diet_type", nullable = false, length = 20)
    private String dietType = "veg";

    @Column(name = "default_budget", precision = 10, scale = 2)
    private BigDecimal defaultBudget;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_allergens", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "allergen", length = 50)
    private Set<String> allergens = new LinkedHashSet<>();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = OffsetDateTime.now();
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getDietType() {
        return dietType;
    }

    public void setDietType(String dietType) {
        this.dietType = dietType;
    }

    public BigDecimal getDefaultBudget() {
        return defaultBudget;
    }

    public void setDefaultBudget(BigDecimal defaultBudget) {
        this.defaultBudget = defaultBudget;
    }

    public Set<String> getAllergens() {
        return allergens;
    }

    public void setAllergens(Set<String> allergens) {
        this.allergens = allergens != null ? new LinkedHashSet<>(allergens) : new LinkedHashSet<>();
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
