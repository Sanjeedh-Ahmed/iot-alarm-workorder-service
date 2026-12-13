package com.marinatower.modules.asset.context;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A kind of device, from the asset_type table. Example: FCU, "FCU controller", "FCU-", "fcu".
 * Saved with JPA (AssetTypeRepository). id is generated; code is a unique, human-readable name.
 */
@Getter
@Setter
@Entity
@Table(name = "asset_type")
public class AssetTypeContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    private String code;

    private String name;

    @Column(name = "device_id_prefix")
    private String deviceIdPrefix;

    @Column(name = "ingest_type")
    private String ingestType;
}
