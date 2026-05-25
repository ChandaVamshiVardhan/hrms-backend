package com.hrms.backend.repository;

import com.hrms.backend.entity.Worker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WorkerRepository extends JpaRepository<Worker, Long> {
    Optional<Worker> findByPhoneAndActive(String phone, Boolean active);
    Optional<Worker> findByIdAndActive(Long id, Boolean active);
}
