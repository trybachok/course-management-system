package org.rybachok.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Check;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "course_modules", uniqueConstraints = @UniqueConstraint(columnNames = {"course_id", "order_index"}))
@Check(constraints = "order_index >= 1")
public class CourseModule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(length = 4000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @OneToMany(mappedBy = "module", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<Lesson> lessons = new ArrayList<>();

    @OneToOne(mappedBy = "module", cascade = CascadeType.ALL, orphanRemoval = true)
    private Quiz quiz;

    protected CourseModule() {
    }

    CourseModule(String title, int orderIndex, String description, Course course) {
        update(title, orderIndex, description);
        this.course = course;
    }

    public void update(String title, int orderIndex, String description) {
        this.title = title;
        this.orderIndex = orderIndex;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    public String getDescription() {
        return description;
    }

    public Course getCourse() {
        return course;
    }

    public List<Lesson> getLessons() {
        return Collections.unmodifiableList(lessons);
    }

    public Quiz getQuiz() {
        return quiz;
    }

    public Lesson addLesson(String title, String content, String videoUrl) {
        Lesson lesson = new Lesson(title, content, videoUrl, this);
        lessons.add(lesson);
        return lesson;
    }

    public void removeLesson(Lesson lesson) {
        lessons.remove(lesson);
    }

    public Quiz createQuiz(String title, Integer timeLimit) {
        if (quiz != null) {
            throw new IllegalStateException("У модуля уже есть тест");
        }
        quiz = new Quiz(title, timeLimit, this);
        return quiz;
    }

    public void removeQuiz() {
        quiz = null;
    }
}
