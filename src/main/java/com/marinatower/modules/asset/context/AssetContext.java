package com.marinatower.modules.asset.context;

import lombok.Getter;
import lombok.Setter;

/**
 * A registered device and where it is.
 * Mapped to a room: roomId, floorId and buildingId are set.
 * Mapped to a floor: floorId and buildingId are set.
 * Mapped to a building: only buildingId is set.
 */
@Getter
@Setter
public class AssetContext {

    private long id = -1;
    private String deviceId;
    private String name;
    private AssetTypeContext assetType;
    private long buildingId = -1;
    private Long floorId;
    private Long roomId;
    private String location;    // e.g. "Marina Tower / Floor 1 / Pantry"
}
