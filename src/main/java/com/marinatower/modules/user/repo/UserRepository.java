package com.marinatower.modules.user.repo;

import com.marinatower.modules.user.context.UserContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** users table. Simple CRUD, so Spring Data JPA writes the SQL from the method names. */
public interface UserRepository extends JpaRepository<UserContext, Long> {

    List<UserContext> findAllByOrderByIdAsc();

    boolean existsByName(String name);

    /** Is the name used by another user? (for an update) */
    boolean existsByNameAndIdNot(String name, Long id);

    /**
     * Runs the DELETE straight away (not at the end of the transaction), so a "still in use"
     * foreign-key error is thrown here, where the service turns it into a 409.
     * clearAutomatically: forget loaded copies, so a later read in the same transaction sees the row is gone.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM UserContext u WHERE u.id = :id")
    void deleteNow(@Param("id") long id);
}
