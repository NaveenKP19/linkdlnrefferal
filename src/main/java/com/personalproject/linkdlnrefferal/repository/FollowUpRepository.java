package com.personalproject.linkdlnrefferal.repository;

import com.personalproject.linkdlnrefferal.entity.FollowUp;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface FollowUpRepository extends OwnedEntityRepository<FollowUp> {

    List<FollowUp> findAllByStatusNotAndDueDateLessThanEqual(String status, LocalDate dueDate);
}
