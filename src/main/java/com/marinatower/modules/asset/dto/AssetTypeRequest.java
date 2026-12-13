package com.marinatower.modules.asset.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body of POST /asset-types and PUT /asset-types/{id}.
 * Example: {"code":"CO2","name":"CO2 sensor","deviceIdPrefix":"CO2-","ingestType":"co2"}
 * PUT changes only the name: code, prefix and ingest type are fixed once devices use them.
 */
@Getter
@Setter
public class AssetTypeRequest {

    private String code;
    private String name;
    private String deviceIdPrefix;
    private String ingestType;
}
