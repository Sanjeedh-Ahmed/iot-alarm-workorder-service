package com.marinatower.modules.alarm.repo;

import com.marinatower.modules.alarm.context.AlarmRuleContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** alarm_rule table. Simple CRUD, so Spring Data JPA writes the SQL from the method names. */
public interface AlarmRuleRepository extends JpaRepository<AlarmRuleContext, Long> {

    List<AlarmRuleContext> findAllByOrderByIdAsc();

    /** The enabled rules that check this metric, e.g. every rule on "temperature". */
    List<AlarmRuleContext> findByMetricAndEnabledTrueOrderByIdAsc(String metric);

    boolean existsByName(String name);

    /** Is the name used by another rule? (for an update) */
    boolean existsByNameAndIdNot(String name, Long id);

    /**
     * Runs the DELETE straight away (not at the end of the transaction), so a "still in use"
     * foreign-key error is thrown here, where the service turns it into a 409.
     * clearAutomatically: forget loaded copies, so a later read in the same transaction sees the row is gone.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM AlarmRuleContext r WHERE r.id = :id")
    void deleteNow(@Param("id") long id);
}
