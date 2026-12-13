package com.marinatower.modules.location.repo;

import com.marinatower.modules.location.context.RoomContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** room table. Simple CRUD, so Spring Data JPA writes the SQL from the method names. */
public interface RoomRepository extends JpaRepository<RoomContext, Long> {

    List<RoomContext> findAllByOrderByIdAsc();

    List<RoomContext> findByFloorIdOrderByIdAsc(long floorId);

    boolean existsByFloorIdAndName(long floorId, String name);

    /** Is the name used by another room on the same floor? (for a rename) */
    boolean existsByFloorIdAndNameAndIdNot(long floorId, String name, Long id);

    /**
     * Runs the DELETE straight away (not at the end of the transaction), so a "still in use"
     * foreign-key error is thrown here, where the service turns it into a 409.
     * clearAutomatically: forget loaded copies, so a later read in the same transaction sees the row is gone.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM RoomContext r WHERE r.id = :id")
    void deleteNow(@Param("id") long id);
}
