package com.seoanalytics.repository;

import com.seoanalytics.entity.KeywordTrackerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KeywordTrackerRepository extends JpaRepository<KeywordTrackerEntity, UUID> {

    Optional<KeywordTrackerEntity> findByKeywordKey(String keywordKey);

    List<KeywordTrackerEntity> findAllByOrderByLastCheckedAtDesc();

    List<KeywordTrackerEntity> findAllByOrderByLastCheckedAtAsc();

    long count();
}
