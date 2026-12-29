package com.surnekev.ticketing.repository;

import com.surnekev.ticketing.domain.SchemeRequestFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SchemeRequestFileRepository extends JpaRepository<SchemeRequestFile, Long> {

    List<SchemeRequestFile> findByRequestIdOrderByIdAsc(Long requestId);

    Optional<SchemeRequestFile> findByIdAndRequestId(Long id, Long requestId);
}
