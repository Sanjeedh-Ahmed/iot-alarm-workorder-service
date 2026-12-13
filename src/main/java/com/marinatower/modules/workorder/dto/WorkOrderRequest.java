package com.marinatower.modules.workorder.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body of POST /work-orders (a work order raised by hand, not from an alarm)
 * and PUT /work-orders/{id} (change title, description or priority).
 * Example: {"title":"Ceiling stain in Office 201","description":"Brown stain near the AC vent",
 *           "assetId":4,"priority":"MEDIUM"}
 * The asset cannot change after creation; the status changes only through assign / start / close.
 */
@Getter
@Setter
public class WorkOrderRequest {

    private String title;
    private String description;
    private Long assetId;
    private String priority;
}
