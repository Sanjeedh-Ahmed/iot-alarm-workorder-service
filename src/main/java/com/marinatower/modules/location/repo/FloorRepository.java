package com.marinatower.modules.location.repo;

import com.marinatower.modules.location.context.FloorContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** floor table. Simple CRUD, so Spring Data JPA writes the SQL from the method names. */
public interface FloorRepository extends JpaRepository<FloorContext, Long> {

    List<FloorContext> findAllByOrderByIdAsc();

    List<FloorContext> findByBuildingIdOrderByIdAsc(long buildingId);

    boolean existsByBuildingIdAndName(long buildingId, String name);

    /** Is the name used by another floor of the same building? (for a rename) */
    boolean existsByBuildingIdAndNameAndIdNot(long buildingId, String name, Long id);

    /**
     * Runs the DELETE straight away (not at the end of the transaction), so a "still in use"
     * foreign-key error is thrown here, where the service turns it into a 409.
     * clearAutomatically: forget loaded copies, so a later read in the same transaction sees the row is gone.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM FloorContext f WHERE f.id = :id")
    void deleteNow(@Param("id") long id);
}
