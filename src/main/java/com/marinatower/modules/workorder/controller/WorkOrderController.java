package com.marinatower.modules.workorder.controller;

import com.marinatower.modules.user.UserConstants;
import com.marinatower.modules.workorder.context.WorkOrderContext;
import com.marinatower.modules.workorder.dto.AssignWorkOrderRequest;
import com.marinatower.modules.workorder.dto.CloseWorkOrderRequest;
import com.marinatower.modules.workorder.dto.WorkOrderRequest;
import org.springframework.http.HttpStatus;
import com.marinatower.modules.workorder.service.WorkOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * /work-orders: list, view, create by hand, update details, and move through the lifecycle.
 * Changes need the X-User-Id header (who is doing it); it is written to the history.
 * There is no DELETE: a work order is a maintenance record and is closed, never removed.
 */
@RestController
@RequestMapping("/work-orders")
public class WorkOrderController {

    private final WorkOrderService workOrderService;

    public WorkOrderController(WorkOrderService workOrderService) {
        this.workOrderService = workOrderService;
    }

    /** GET /work-orders?status=OPEN&priority=CRITICAL (both optional). Newest first. */
    @GetMapping
    public List<WorkOrderContext> getWorkOrders(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) String priority) {
        return workOrderService.getWorkOrders(status, priority);
    }

    /** One work order with its history. */
    @GetMapping("/{id}")
    public WorkOrderContext getWorkOrder(@PathVariable long id) {
        return workOrderService.getWorkOrder(id);
    }

    /** A work order raised by hand. Body: WorkOrderRequest. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrderContext addWorkOrder(@RequestHeader(value = UserConstants.USER_ID_HEADER, required = false) Long userId,
                                         @RequestBody WorkOrderRequest request) {
        return workOrderService.addWorkOrder(userId, request);
    }

    /** Change title, description, priority. */
    @PutMapping("/{id}")
    public WorkOrderContext updateWorkOrder(@PathVariable long id,
                                            @RequestHeader(value = UserConstants.USER_ID_HEADER, required = false) Long userId,
                                            @RequestBody WorkOrderRequest request) {
        return workOrderService.updateWorkOrder(id, userId, request);
    }

    /** OPEN -> ASSIGNED. Body: {"technicianId": 4} */
    @PostMapping("/{id}/assign")
    public WorkOrderContext assignWorkOrder(@PathVariable long id,
                                            @RequestHeader(value = UserConstants.USER_ID_HEADER, required = false) Long userId,
                                            @RequestBody AssignWorkOrderRequest request) {
        return workOrderService.assignWorkOrder(id, userId, request);
    }

    /** ASSIGNED -> IN_PROGRESS. */
    @PostMapping("/{id}/start")
    public WorkOrderContext startWorkOrder(@PathVariable long id,
                                           @RequestHeader(value = UserConstants.USER_ID_HEADER, required = false) Long userId) {
        return workOrderService.startWorkOrder(id, userId);
    }

    /** IN_PROGRESS -> CLOSED. Body: {"notes": "Replaced FCU fuse"} */
    @PostMapping("/{id}/close")
    public WorkOrderContext closeWorkOrder(@PathVariable long id,
                                           @RequestHeader(value = UserConstants.USER_ID_HEADER, required = false) Long userId,
                                           @RequestBody CloseWorkOrderRequest request) {
        return workOrderService.closeWorkOrder(id, userId, request);
    }
}
