package org.rybachok.repository;

import org.rybachok.entity.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    List<Lesson> findByModule_IdOrderByIdAsc(Long moduleId);

    List<Lesson> findByModule_IdInOrderByIdAsc(Collection<Long> moduleIds);
}
