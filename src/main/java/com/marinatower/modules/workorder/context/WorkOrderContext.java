package com.marinatower.modules.workorder.context;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * A maintenance job, created automatically from an alarm and handled by a technician until closed.
 * Times are epoch milliseconds in UTC; -1 means not set (e.g. closedTime while not CLOSED).
 * history is filled only when one work order is fetched (GET /work-orders/{id}).
 */
@Getter
@Setter
public class WorkOrderContext {

    private long id = -1;
    private String title;
    private String description;
    private long assetId = -1;
    private String deviceId;
    private String location;            // e.g. "Marina Tower / Floor 1 / Pantry"
    private String priority;
    private String status;
    private long alarmId = -1;
    private long assignedToId = -1;
    private String assignedToName;
    private long createdById = -1;
    private String createdByName;
    private long createdTime = -1;
    private long closedById = -1;
    private String closedByName;
    private long closedTime = -1;
    private String closingNotes;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<WorkOrderHistoryContext> history;
}
