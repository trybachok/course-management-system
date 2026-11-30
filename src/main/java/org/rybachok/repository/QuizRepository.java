package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.entity.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface QuizRepository extends JpaRepository<Quiz, Long> {
    Optional<Quiz> findByModule_Id(Long moduleId);

    boolean existsByModule_Id(Long moduleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select quiz from Quiz quiz where quiz.module.id = :moduleId")
    Optional<Quiz> findForUpdateByModuleId(@Param("moduleId") Long moduleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select quiz from Quiz quiz where quiz.id = :id")
    Optional<Quiz> findForUpdateById(@Param("id") Long id);
}
