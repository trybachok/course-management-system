package org.rybachok.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role;

    @OneToOne(mappedBy = "user", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private Profile profile;

    @OneToMany(mappedBy = "teacher", fetch = FetchType.LAZY)
    private List<Course> taughtCourses = new ArrayList<>();

    protected User() {
    }

    public User(String name, String email, UserRole role) {
        update(name, email, role);
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public void update(String name, String email, UserRole role) {
        this.name = name;
        this.email = normalizeEmail(email);
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public UserRole getRole() {
        return role;
    }

    public Profile getProfile() {
        return profile;
    }

    public Profile createProfile(String bio, String avatarUrl) {
        if (profile != null) {
            throw new IllegalStateException("У пользователя уже есть профиль");
        }
        profile = new Profile(bio, avatarUrl, this);
        return profile;
    }

    public void removeProfile() {
        profile = null;
    }

    public List<Course> getTaughtCourses() {
        return Collections.unmodifiableList(taughtCourses);
    }

    void addTaughtCourse(Course course) {
        taughtCourses.add(course);
    }

    void removeTaughtCourse(Course course) {
        taughtCourses.remove(course);
    }
}
