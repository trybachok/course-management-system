package org.rybachok.repository;

import org.rybachok.entity.AnswerOption;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AnswerOptionRepository extends JpaRepository<AnswerOption, Long> {
    List<AnswerOption> findByQuestion_IdInOrderByIdAsc(Collection<Long> questionIds);
}
