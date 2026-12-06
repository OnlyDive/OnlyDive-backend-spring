package com.onlydive.onlydive.repository;

import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.SpotComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SpotCommentRepository extends JpaRepository<SpotComment, Long> {

    List<SpotComment> findAllBySpot(Spot spot, Pageable pageable);
    Optional<SpotComment> findByUuid(UUID uuid);
    Optional<SpotComment> findByImagesUuid(UUID imageUuid);

    /** comments on the spot since the given time that report a water temperature, newest first */
    @Query("""
            select c from SpotComment c join fetch c.user
            where c.spot = :spot and c.creationDate > :since
              and (c.surfaceTemperature is not null or c.depthTemperature is not null)
            order by c.creationDate desc""")
    List<SpotComment> findTemperatureReports(@Param("spot") Spot spot, @Param("since") Instant since, Pageable page);

}
