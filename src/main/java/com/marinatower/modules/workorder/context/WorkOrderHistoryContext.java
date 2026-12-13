package com.marinatower.modules.workorder.context;

import lombok.Getter;
import lombok.Setter;

/**
 * One change to a work order: what happened, who did it, when (UTC millis).
 * fromStatus/toStatus are null when the status did not change (a NOTE).
 */
@Getter
@Setter
public class WorkOrderHistoryContext {

    private long id = -1;
    private long workOrderId = -1;
    private String action;
    private String fromStatus;
    private String toStatus;
    private String details;
    private long performedById = -1;
    private String performedByName;
    private long performedTime = -1;
}
