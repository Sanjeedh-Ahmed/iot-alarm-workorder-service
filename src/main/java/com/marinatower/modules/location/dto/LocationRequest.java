package com.marinatower.modules.location.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body for creating or renaming a building, floor or room.
 *   POST /buildings {"name": "Marina Tower"}
 *   POST /floors    {"buildingId": 1, "name": "Floor 3"}
 *   POST /rooms     {"floorId": 2, "name": "Office 202"}
 * PUT only changes the name: a floor stays in its building, a room on its floor.
 */
@Getter
@Setter
public class LocationRequest {

    private String name;
    private Long buildingId;
    private Long floorId;
}
