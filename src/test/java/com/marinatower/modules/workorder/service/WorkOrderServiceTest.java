package com.marinatower.modules.workorder.service;

import com.marinatower.TestcontainersConfiguration;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.alarm.dto.AlarmRuleRequest;
import com.marinatower.modules.alarm.service.AlarmRuleService;
import com.marinatower.modules.workorder.WorkOrderConstants;
import com.marinatower.modules.workorder.context.WorkOrderContext;
import com.marinatower.modules.workorder.context.WorkOrderHistoryContext;
import com.marinatower.modules.workorder.dto.AssignWorkOrderRequest;
import com.marinatower.modules.workorder.dto.CloseWorkOrderRequest;
import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.service.ReadingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Work orders end to end: a reading raises an alarm, the alarm creates the work order,
 * users move it through its lifecycle. Real MySQL (Testcontainers); each test is rolled back.
 * Seed users: 1 System, 2 Facility Admin, 3 Ahmed (HVAC), 4 Ravi (Plumbing).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class WorkOrderServiceTest {

    private static final long SYSTEM = 1;
    private static final long ADMIN = 2;
    private static final long AHMED = 3;
    private static final long RAVI = 4;

    @Autowired
    private ReadingService readingService;

    @Autowired
    private WorkOrderService workOrderService;

    @Autowired
    private AlarmRuleService alarmRuleService;

    // ---------------------------------------------------------------- helpers

    private void sendLeak(double leakState, String time) {
        long ttime = Instant.parse("2026-12-08T" + time + ":00Z").toEpochMilli();
        readingService.addReadings("leak", List.of(new ReadingContext("LEAK-201", ttime, "leak", leakState, null)));
    }

    /** A leak at 10:05 gives one CRITICAL work order; returns it. */
    private WorkOrderContext createLeakWorkOrder() {
        sendLeak(1, "10:05");
        List<WorkOrderContext> workOrders = workOrderService.getWorkOrders(null, null);
        assertEquals(1, workOrders.size());
        return workOrders.get(0);
    }

    private AssignWorkOrderRequest assignTo(long technicianId) {
        AssignWorkOrderRequest request = new AssignWorkOrderRequest();
        request.setTechnicianId(technicianId);
        return request;
    }

    private CloseWorkOrderRequest closeWith(String notes) {
        CloseWorkOrderRequest request = new CloseWorkOrderRequest();
        request.setNotes(notes);
        return request;
    }

    // ---------------------------------------------------------------- created from alarms

    @Test
    void newAlarmCreatesAnOpenWorkOrder() {
        WorkOrderContext workOrder = createLeakWorkOrder();

        assertEquals("Water leak - LEAK-201", workOrder.getTitle());
        assertEquals("Water leak on LEAK-201: leak 1 is equal to 1", workOrder.getDescription());
        assertEquals("Marina Tower / Floor 1 / Pantry", workOrder.getLocation());
        assertEquals("CRITICAL", workOrder.getPriority());
        assertEquals(WorkOrderConstants.Status.OPEN, workOrder.getStatus());
        assertThat(workOrder.getAlarmId()).isPositive();
        assertEquals(SYSTEM, workOrder.getCreatedById());
        assertEquals(-1, workOrder.getAssignedToId());
        assertEquals(-1, workOrder.getClosedTime());
        assertThat(workOrder.getCreatedTime()).isPositive();
    }

    @Test
    void oneAlarmCreatesOnlyOneWorkOrder() {
        sendLeak(1, "10:05");
        sendLeak(1, "10:06");
        sendLeak(1, "10:07");

        assertEquals(1, workOrderService.getWorkOrders(null, null).size());
    }

    @Test
    void clearedAlarmAddsANoteButDoesNotCloseTheWorkOrder() {
        WorkOrderContext workOrder = createLeakWorkOrder();
        sendLeak(0, "10:10");

        WorkOrderContext afterClear = workOrderService.getWorkOrder(workOrder.getId());
        assertEquals(WorkOrderConstants.Status.OPEN, afterClear.getStatus());
        WorkOrderHistoryContext note = afterClear.getHistory().get(1);
        assertEquals(WorkOrderConstants.Action.NOTE, note.getAction());
        assertEquals("System", note.getPerformedByName());
        assertThat(note.getDetails()).startsWith("Alarm cleared: leak back to normal (0) at 2026-12-08T10:10:00Z");
    }

    @Test
    void disablingTheRuleAlsoNotesTheWorkOrder() {
        WorkOrderContext workOrder = createLeakWorkOrder();

        AlarmRuleRequest request = new AlarmRuleRequest();
        request.setName("Water leak");
        request.setMetric("leak");
        request.setOperator("=");
        request.setThreshold(1.0);
        request.setSeverity("CRITICAL");
        request.setEnabled(false);
        alarmRuleService.updateRule(2, request);

        List<WorkOrderHistoryContext> history = workOrderService.getWorkOrder(workOrder.getId()).getHistory();
        assertThat(history.get(1).getDetails()).contains("rule 'Water leak' was disabled");
    }

    // ---------------------------------------------------------------- lifecycle

    @Test
    void fullLifecycleIsRecordedWithWhoDidEachStep() {
        long id = createLeakWorkOrder().getId();

        workOrderService.assignWorkOrder(id, ADMIN, assignTo(RAVI));
        workOrderService.startWorkOrder(id, RAVI);
        WorkOrderContext closed = workOrderService.closeWorkOrder(id, RAVI, closeWith("Fixed the pipe joint under the sink"));

        assertEquals(WorkOrderConstants.Status.CLOSED, closed.getStatus());
        assertEquals(RAVI, closed.getAssignedToId());
        assertEquals("Ravi", closed.getAssignedToName());
        assertEquals(RAVI, closed.getClosedById());
        assertEquals("Fixed the pipe joint under the sink", closed.getClosingNotes());
        assertThat(closed.getClosedTime()).isPositive();

        assertThat(closed.getHistory()).extracting(WorkOrderHistoryContext::getAction)
                .containsExactly("CREATED", "ASSIGNED", "STARTED", "CLOSED");
        assertThat(closed.getHistory()).extracting(WorkOrderHistoryContext::getPerformedByName)
                .containsExactly("System", "Facility Admin", "Ravi", "Ravi");
        assertThat(closed.getHistory()).extracting(WorkOrderHistoryContext::getToStatus)
                .containsExactly("OPEN", "ASSIGNED", "IN_PROGRESS", "CLOSED");
        assertEquals("Assigned to Ravi (Plumbing)", closed.getHistory().get(1).getDetails());
    }

    @Test
    void cannotJumpFromOpenToClosed() {
        long id = createLeakWorkOrder().getId();

        RESTException e = assertThrows(RESTException.class,
                () -> workOrderService.closeWorkOrder(id, RAVI, closeWith("done")));
        assertEquals(ErrorCode.CONFLICT, e.getErrorCode());
        assertEquals("Cannot close work order " + id + ": it is OPEN, it must be IN_PROGRESS first",
                e.getMessage());
    }

    @Test
    void cannotStartBeforeItIsAssigned() {
        long id = createLeakWorkOrder().getId();

        RESTException e = assertThrows(RESTException.class, () -> workOrderService.startWorkOrder(id, RAVI));
        assertEquals(ErrorCode.CONFLICT, e.getErrorCode());
    }

    @Test
    void cannotAssignTwice() {
        long id = createLeakWorkOrder().getId();
        workOrderService.assignWorkOrder(id, ADMIN, assignTo(RAVI));

        RESTException e = assertThrows(RESTException.class,
                () -> workOrderService.assignWorkOrder(id, ADMIN, assignTo(AHMED)));
        assertEquals(ErrorCode.CONFLICT, e.getErrorCode());
    }

    @Test
    void closedWorkOrderCannotBeReopenedOrChanged() {
        long id = createLeakWorkOrder().getId();
        workOrderService.assignWorkOrder(id, ADMIN, assignTo(RAVI));
        workOrderService.startWorkOrder(id, RAVI);
        workOrderService.closeWorkOrder(id, RAVI, closeWith("Fixed"));

        assertEquals(ErrorCode.CONFLICT, assertThrows(RESTException.class,
                () -> workOrderService.assignWorkOrder(id, ADMIN, assignTo(AHMED))).getErrorCode());
        assertEquals(ErrorCode.CONFLICT, assertThrows(RESTException.class,
                () -> workOrderService.startWorkOrder(id, RAVI)).getErrorCode());
        assertEquals(ErrorCode.CONFLICT, assertThrows(RESTException.class,
                () -> workOrderService.closeWorkOrder(id, RAVI, closeWith("again"))).getErrorCode());
    }

    @Test
    void closingRequiresANote() {
        long id = createLeakWorkOrder().getId();
        workOrderService.assignWorkOrder(id, ADMIN, assignTo(RAVI));
        workOrderService.startWorkOrder(id, RAVI);

        RESTException e = assertThrows(RESTException.class,
                () -> workOrderService.closeWorkOrder(id, RAVI, closeWith("   ")));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertEquals(WorkOrderConstants.Status.IN_PROGRESS, workOrderService.getWorkOrder(id).getStatus());
    }

    @Test
    void onlyATechnicianCanBeAssigned() {
        long id = createLeakWorkOrder().getId();

        RESTException e = assertThrows(RESTException.class,
                () -> workOrderService.assignWorkOrder(id, ADMIN, assignTo(ADMIN)));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        assertEquals("User 2 (Facility Admin) is not a technician", e.getMessage());
    }

    @Test
    void actionsNeedAKnownUser() {
        long id = createLeakWorkOrder().getId();

        assertEquals(ErrorCode.VALIDATION_ERROR, assertThrows(RESTException.class,
                () -> workOrderService.startWorkOrder(id, null)).getErrorCode());
        assertEquals("User 99 does not exist", assertThrows(RESTException.class,
                () -> workOrderService.startWorkOrder(id, 99L)).getMessage());
    }

    @Test
    void unknownWorkOrderGives404() {
        RESTException e = assertThrows(RESTException.class, () -> workOrderService.getWorkOrder(999));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void filterByStatusAndPriority() {
        createLeakWorkOrder();

        assertEquals(1, workOrderService.getWorkOrders("open", "critical").size());
        assertEquals(0, workOrderService.getWorkOrders("OPEN", "LOW").size());
        assertEquals(ErrorCode.VALIDATION_ERROR, assertThrows(RESTException.class,
                () -> workOrderService.getWorkOrders("DONE", null)).getErrorCode());
    }
}
