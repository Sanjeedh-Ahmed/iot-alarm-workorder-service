package com.marinatower.modules.workorder.service;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.alarm.AlarmConstants;
import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.repo.AssetRepository;
import com.marinatower.modules.user.UserConstants;
import com.marinatower.modules.user.context.UserContext;
import com.marinatower.modules.user.service.UserService;
import com.marinatower.modules.workorder.WorkOrderConstants;
import com.marinatower.modules.workorder.context.WorkOrderContext;
import com.marinatower.modules.workorder.context.WorkOrderHistoryContext;
import com.marinatower.modules.workorder.dto.AssignWorkOrderRequest;
import com.marinatower.modules.workorder.dto.CloseWorkOrderRequest;
import com.marinatower.modules.workorder.dto.WorkOrderRequest;
import com.marinatower.modules.workorder.repo.WorkOrderRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Work orders: created automatically from alarms, then moved through
 * OPEN -> ASSIGNED -> IN_PROGRESS -> CLOSED by users. Every change is written to the history
 * with the user who made it.
 */
@Service
public class WorkOrderService {

    private static final Logger LOGGER = LoggerFactory.getLogger(WorkOrderService.class);

    private static final int MAX_NOTES_LENGTH = 1000;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final WorkOrderRepository workOrderRepository;
    private final UserService userService;
    private final AssetRepository assetRepository;

    public WorkOrderService(WorkOrderRepository workOrderRepository, UserService userService,
                            AssetRepository assetRepository) {
        this.workOrderRepository = workOrderRepository;
        this.userService = userService;
        this.assetRepository = assetRepository;
    }

    // ------------------------------------------------------------------ called by the alarm engine

    /** Creates the OPEN work order for a newly raised alarm, as the System user. */
    @Transactional
    public long createWorkOrderForAlarm(long alarmId, long assetId, String title, String description, String priority) {
        WorkOrderContext workOrder = new WorkOrderContext();
        workOrder.setTitle(title);
        workOrder.setDescription(description);
        workOrder.setAssetId(assetId);
        workOrder.setPriority(priority);
        workOrder.setAlarmId(alarmId);
        workOrder.setCreatedById(UserConstants.SYSTEM_USER_ID);
        workOrder.setCreatedTime(DateTimeUtil.getCurrentTime());
        long workOrderId = workOrderRepository.addWorkOrder(workOrder);

        addHistory(workOrderId, WorkOrderConstants.Action.CREATED, null, WorkOrderConstants.Status.OPEN,
                "Created automatically from alarm " + alarmId, UserConstants.SYSTEM_USER_ID);
        LOGGER.info("Work order {} created for alarm {} [{}] {}", workOrderId, alarmId, priority, title);
        return workOrderId;
    }

    /**
     * The alarm cleared on its own: tell the technician with a note, but do NOT close the work order.
     * Nothing happens if the alarm has no work order or it is already CLOSED.
     */
    @Transactional
    public void addAlarmClearedNote(long alarmId, String reason) {
        WorkOrderContext workOrder = workOrderRepository.getWorkOrderByAlarmId(alarmId);
        if (workOrder == null || WorkOrderConstants.Status.CLOSED.equals(workOrder.getStatus())) {
            return;
        }
        addHistory(workOrder.getId(), WorkOrderConstants.Action.NOTE, null, null,
                "Alarm cleared: " + reason + ". Not closed automatically: a technician decides.",
                UserConstants.SYSTEM_USER_ID);
        LOGGER.info("Work order {} noted: alarm {} cleared ({})", workOrder.getId(), alarmId, reason);
    }

    // ------------------------------------------------------------------ read

    /** Newest first. status and priority are optional filters. */
    public List<WorkOrderContext> getWorkOrders(String status, String priority) {
        String statusFilter = null;
        if (status != null) {
            statusFilter = status.trim().toUpperCase();
            if (!WorkOrderConstants.Status.ALL.contains(statusFilter)) {
                throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown status '" + status
                        + "' (allowed: " + String.join(", ", WorkOrderConstants.Status.ALL) + ")");
            }
        }
        String priorityFilter = null;
        if (priority != null) {
            priorityFilter = priority.trim().toUpperCase();
            if (!AlarmConstants.Severity.ALL.contains(priorityFilter)) {
                throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown priority '" + priority
                        + "' (allowed: " + String.join(", ", AlarmConstants.Severity.ALL) + ")");
            }
        }
        return workOrderRepository.getWorkOrders(statusFilter, priorityFilter);
    }

    /** One work order with its full history. @throws RESTException RESOURCE_NOT_FOUND */
    public WorkOrderContext getWorkOrder(long id) {
        WorkOrderContext workOrder = getWorkOrderOrThrow(id);
        workOrder.setHistory(workOrderRepository.getHistory(id));
        return workOrder;
    }

    // ------------------------------------------------------------------ create and update by hand

    /** A work order raised by a user (e.g. a complaint), not from an alarm. Starts OPEN. */
    @Transactional
    public WorkOrderContext addWorkOrder(Long userId, WorkOrderRequest request) {
        UserContext actingUser = userService.getActingUser(userId);
        validateDetails(request);
        if (request.getAssetId() == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "assetId is required");
        }
        AssetContext asset = assetRepository.getAssetById(request.getAssetId());
        if (asset == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Asset " + request.getAssetId() + " does not exist");
        }

        WorkOrderContext workOrder = new WorkOrderContext();
        workOrder.setTitle(request.getTitle().trim());
        workOrder.setDescription(request.getDescription().trim());
        workOrder.setAssetId(asset.getId());
        workOrder.setPriority(request.getPriority().trim().toUpperCase());
        workOrder.setCreatedById(actingUser.getId());
        workOrder.setCreatedTime(DateTimeUtil.getCurrentTime());
        long id = workOrderRepository.addWorkOrder(workOrder);

        addHistory(id, WorkOrderConstants.Action.CREATED, null, WorkOrderConstants.Status.OPEN,
                "Created by hand", actingUser.getId());
        LOGGER.info("Work order {} created by {} [{}] {}", id, actingUser.getName(), workOrder.getPriority(),
                workOrder.getTitle());
        return getWorkOrder(id);
    }

    /** Changes title, description and priority; each change is written to the history. Not allowed once CLOSED. */
    @Transactional
    public WorkOrderContext updateWorkOrder(long id, Long userId, WorkOrderRequest request) {
        UserContext actingUser = userService.getActingUser(userId);
        WorkOrderContext workOrder = getWorkOrderOrThrow(id);
        validateDetails(request);
        if (request.getAssetId() != null && request.getAssetId() != workOrder.getAssetId()) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "The asset of a work order cannot be changed");
        }
        if (WorkOrderConstants.Status.CLOSED.equals(workOrder.getStatus())) {
            throw new RESTException(ErrorCode.CONFLICT, "Work order " + id + " is CLOSED and cannot be changed");
        }

        String title = request.getTitle().trim();
        String description = request.getDescription().trim();
        String priority = request.getPriority().trim().toUpperCase();
        List<String> changes = new ArrayList<>();
        if (!title.equals(workOrder.getTitle())) {
            changes.add("title: '" + workOrder.getTitle() + "' -> '" + title + "'");
        }
        if (!description.equals(workOrder.getDescription())) {
            changes.add("description changed");
        }
        if (!priority.equals(workOrder.getPriority())) {
            changes.add("priority: " + workOrder.getPriority() + " -> " + priority);
        }
        if (changes.isEmpty()) {
            return getWorkOrder(id);   // nothing to change, nothing to record
        }

        workOrder.setTitle(title);
        workOrder.setDescription(description);
        workOrder.setPriority(priority);
        int updated = workOrderRepository.updateWorkOrderDetails(workOrder);
        checkUpdated(updated, id);

        String details = String.join("; ", changes);
        addHistory(id, WorkOrderConstants.Action.UPDATED, null, null, details, actingUser.getId());
        LOGGER.info("Work order {} updated by {}: {}", id, actingUser.getName(), details);
        return getWorkOrder(id);
    }

    // ------------------------------------------------------------------ lifecycle

    /** OPEN -> ASSIGNED. */
    @Transactional
    public WorkOrderContext assignWorkOrder(long id, Long userId, AssignWorkOrderRequest request) {
        UserContext actingUser = userService.getActingUser(userId);
        WorkOrderContext workOrder = getWorkOrderOrThrow(id);
        UserContext technician = userService.getTechnician(request.getTechnicianId());
        validateMove(workOrder, WorkOrderConstants.Status.ASSIGNED, "assign");

        int updated = workOrderRepository.assignWorkOrder(id, technician.getId());
        checkUpdated(updated, id);

        addHistory(id, WorkOrderConstants.Action.ASSIGNED, WorkOrderConstants.Status.OPEN,
                WorkOrderConstants.Status.ASSIGNED,
                "Assigned to " + technician.getName() + " (" + technician.getSkill() + ")", actingUser.getId());
        LOGGER.info("Work order {} assigned to {} by {}", id, technician.getName(), actingUser.getName());
        return getWorkOrder(id);
    }

    /** ASSIGNED -> IN_PROGRESS. */
    @Transactional
    public WorkOrderContext startWorkOrder(long id, Long userId) {
        UserContext actingUser = userService.getActingUser(userId);
        WorkOrderContext workOrder = getWorkOrderOrThrow(id);
        validateMove(workOrder, WorkOrderConstants.Status.IN_PROGRESS, "start");

        int updated = workOrderRepository.startWorkOrder(id);
        checkUpdated(updated, id);

        addHistory(id, WorkOrderConstants.Action.STARTED, WorkOrderConstants.Status.ASSIGNED,
                WorkOrderConstants.Status.IN_PROGRESS, "Work started", actingUser.getId());
        LOGGER.info("Work order {} started by {}", id, actingUser.getName());
        return getWorkOrder(id);
    }

    /** IN_PROGRESS -> CLOSED. A closing note is required, e.g. "Replaced FCU fuse". */
    @Transactional
    public WorkOrderContext closeWorkOrder(long id, Long userId, CloseWorkOrderRequest request) {
        UserContext actingUser = userService.getActingUser(userId);
        WorkOrderContext workOrder = getWorkOrderOrThrow(id);
        if (StringUtils.isBlank(request.getNotes())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "notes are required to close a work order");
        }
        String notes = request.getNotes().trim();
        if (notes.length() > MAX_NOTES_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "notes must be at most " + MAX_NOTES_LENGTH + " characters");
        }
        validateMove(workOrder, WorkOrderConstants.Status.CLOSED, "close");

        int updated = workOrderRepository.closeWorkOrder(id, actingUser.getId(), DateTimeUtil.getCurrentTime(), notes);
        checkUpdated(updated, id);

        addHistory(id, WorkOrderConstants.Action.CLOSED, WorkOrderConstants.Status.IN_PROGRESS,
                WorkOrderConstants.Status.CLOSED, notes, actingUser.getId());
        LOGGER.info("Work order {} closed by {}: {}", id, actingUser.getName(), notes);
        return getWorkOrder(id);
    }

    // ------------------------------------------------------------------ helpers

    private void validateDetails(WorkOrderRequest request) {
        if (StringUtils.isBlank(request.getTitle())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "title is required");
        }
        if (request.getTitle().trim().length() > MAX_TITLE_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "title must be at most " + MAX_TITLE_LENGTH + " characters");
        }
        if (StringUtils.isBlank(request.getDescription())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "description is required");
        }
        if (request.getDescription().trim().length() > MAX_DESCRIPTION_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "description must be at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        if (StringUtils.isBlank(request.getPriority())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "priority is required");
        }
        if (!AlarmConstants.Severity.ALL.contains(request.getPriority().trim().toUpperCase())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown priority '" + request.getPriority()
                    + "' (allowed: " + String.join(", ", AlarmConstants.Severity.ALL) + ")");
        }
    }

    private WorkOrderContext getWorkOrderOrThrow(long id) {
        WorkOrderContext workOrder = workOrderRepository.getWorkOrderById(id);
        if (workOrder == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Work order " + id + " not found");
        }
        return workOrder;
    }

    /** CONFLICT (409) unless the lifecycle allows moving from the current status to newStatus. */
    private void validateMove(WorkOrderContext workOrder, String newStatus, String actionName) {
        if (!WorkOrderConstants.isMoveAllowed(workOrder.getStatus(), newStatus)) {
            throw new RESTException(ErrorCode.CONFLICT, "Cannot " + actionName + " work order " + workOrder.getId()
                    + ": it is " + workOrder.getStatus() + ", it must be "
                    + WorkOrderConstants.getRequiredStatus(newStatus) + " first");
        }
    }

    /** 0 rows updated = someone else changed the status between our read and our update. */
    private void checkUpdated(int updatedRows, long id) {
        if (updatedRows == 0) {
            throw new RESTException(ErrorCode.CONFLICT, "Work order " + id + " was changed by someone else; reload and try again");
        }
    }

    private void addHistory(long workOrderId, String action, String fromStatus, String toStatus, String details,
                            long performedById) {
        WorkOrderHistoryContext history = new WorkOrderHistoryContext();
        history.setWorkOrderId(workOrderId);
        history.setAction(action);
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setDetails(details);
        history.setPerformedById(performedById);
        history.setPerformedTime(DateTimeUtil.getCurrentTime());
        workOrderRepository.addHistory(history);
    }
}
