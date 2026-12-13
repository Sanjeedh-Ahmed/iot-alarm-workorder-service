package com.marinatower.modules.asset.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body of POST /assets and PUT /assets/{id}.
 * Set exactly one of buildingId, floorId or roomId; the levels above it are filled automatically.
 * PUT changes the name and location; deviceId and assetTypeId stay as they are (if sent, they must match).
 */
@Getter
@Setter
public class AssetRequest {

    private String deviceId;
    private Long assetTypeId;
    private String name;
    private Long buildingId;
    private Long floorId;
    private Long roomId;
}
