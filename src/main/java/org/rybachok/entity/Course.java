package org.rybachok.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "courses")
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 4000)
    private String description;

    @Column(length = 80)
    private String duration;

    @Column(name = "start_date")
    private LocalDate startDate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @OneToMany(mappedBy = "course", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<CourseModule> modules = new ArrayList<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "course_tag",
            joinColumns = @JoinColumn(name = "course_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "tag_id", nullable = false),
            uniqueConstraints = @UniqueConstraint(columnNames = {"course_id", "tag_id"})
    )
    private Set<Tag> tags = new HashSet<>();

    protected Course() {
    }

    public Course(
            String title,
            String description,
            String duration,
            LocalDate startDate,
            User teacher,
            Category category
    ) {
        this.title = title;
        this.description = description;
        this.duration = duration;
        this.startDate = startDate;
        this.teacher = teacher;
        this.category = category;
        teacher.addTaughtCourse(this);
    }

    public Long getId() {
        return id;
    }

    public void update(
            String title,
            String description,
            String duration,
            LocalDate startDate,
            User teacher,
            Category category
    ) {
        Long currentTeacherId = this.teacher.getId();
        if (this.teacher != teacher && (currentTeacherId == null || !currentTeacherId.equals(teacher.getId()))) {
            this.teacher.removeTaughtCourse(this);
            this.teacher = teacher;
            teacher.addTaughtCourse(this);
        }
        this.title = title;
        this.description = description;
        this.duration = duration;
        this.startDate = startDate;
        this.category = category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getDuration() {
        return duration;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public User getTeacher() {
        return teacher;
    }

    public Category getCategory() {
        return category;
    }

    public List<CourseModule> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public Set<Tag> getTags() {
        return Collections.unmodifiableSet(tags);
    }

    public CourseModule addModule(String title, int orderIndex, String description) {
        CourseModule module = new CourseModule(title, orderIndex, description, this);
        modules.add(module);
        return module;
    }

    public void removeModule(CourseModule module) {
        modules.remove(module);
    }

    public void addTag(Tag tag) {
        tags.add(tag);
    }

    public void removeTag(Tag tag) {
        tags.remove(tag);
    }

    public void replaceTags(Collection<Tag> replacement) {
        var selected = new HashSet<>(replacement);
        tags.retainAll(selected);
        tags.addAll(selected);
    }
}
