package com.marinatower.modules.workorder;

import java.util.List;
import java.util.Map;

/** Work order statuses, history actions, and the only status moves allowed. */
public class WorkOrderConstants {

    private WorkOrderConstants() {
    }

    public static class Status {
        public static final String OPEN = "OPEN";
        public static final String ASSIGNED = "ASSIGNED";
        public static final String IN_PROGRESS = "IN_PROGRESS";
        public static final String CLOSED = "CLOSED";

        public static final List<String> ALL = List.of(OPEN, ASSIGNED, IN_PROGRESS, CLOSED);
    }

    /** What a work_order_history row records. */
    public static class Action {
        public static final String CREATED = "CREATED";
        public static final String UPDATED = "UPDATED";
        public static final String ASSIGNED = "ASSIGNED";
        public static final String STARTED = "STARTED";
        public static final String CLOSED = "CLOSED";
        public static final String NOTE = "NOTE";
    }

    /**
     * The lifecycle: each status may move only to the one status after it.
     * OPEN -> ASSIGNED -> IN_PROGRESS -> CLOSED. Nothing moves out of CLOSED.
     */
    private static final Map<String, String> NEXT_STATUS = Map.of(
            Status.OPEN, Status.ASSIGNED,
            Status.ASSIGNED, Status.IN_PROGRESS,
            Status.IN_PROGRESS, Status.CLOSED);

    public static boolean isMoveAllowed(String fromStatus, String toStatus) {
        return toStatus.equals(NEXT_STATUS.get(fromStatus));
    }

    /** The status a work order must be in to move to toStatus, e.g. CLOSED needs IN_PROGRESS. */
    public static String getRequiredStatus(String toStatus) {
        for (Map.Entry<String, String> move : NEXT_STATUS.entrySet()) {
            if (move.getValue().equals(toStatus)) {
                return move.getKey();
            }
        }
        return null;
    }
}
