package com.marinatower.modules.asset.repo;

import com.marinatower.modules.asset.context.AssetTypeContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** asset_type table. Simple CRUD, so Spring Data JPA writes the SQL from the method names. */
public interface AssetTypeRepository extends JpaRepository<AssetTypeContext, Long> {

    List<AssetTypeContext> findAllByOrderByCodeAsc();

    boolean existsByCode(String code);

    boolean existsByDeviceIdPrefix(String deviceIdPrefix);

    /**
     * Runs the DELETE straight away (not at the end of the transaction), so a "still in use"
     * foreign-key error is thrown here, where the service turns it into a 409.
     * clearAutomatically: forget loaded copies, so a later read in the same transaction sees the row is gone.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM AssetTypeContext t WHERE t.id = :id")
    void deleteNow(@Param("id") long id);
}
