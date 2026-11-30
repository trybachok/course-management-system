package org.rybachok.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.Check;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "quizzes")
@Check(constraints = "time_limit >= 1")
public class Quiz {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "time_limit")
    private Integer timeLimit;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "module_id", nullable = false, unique = true)
    private CourseModule module;

    @OneToMany(mappedBy = "quiz", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<Question> questions = new ArrayList<>();

    protected Quiz() {
    }

    Quiz(String title, Integer timeLimit, CourseModule module) {
        this.title = title;
        this.timeLimit = timeLimit;
        this.module = module;
    }

    public void replaceDetails(String title, Integer timeLimit) {
        this.title = title;
        this.timeLimit = timeLimit;
        questions.clear();
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public Integer getTimeLimit() {
        return timeLimit;
    }

    public CourseModule getModule() {
        return module;
    }

    public List<Question> getQuestions() {
        return Collections.unmodifiableList(questions);
    }

    public Question addQuestion(String text, QuestionType type) {
        Question question = new Question(text, type, this);
        questions.add(question);
        return question;
    }

    public void removeQuestion(Question question) {
        questions.remove(question);
    }
}
