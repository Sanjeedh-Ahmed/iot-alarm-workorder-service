package com.marinatower.modules.workorder.repo;

import com.marinatower.modules.workorder.WorkOrderConstants;
import com.marinatower.modules.workorder.context.WorkOrderContext;
import com.marinatower.modules.workorder.context.WorkOrderHistoryContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/** SQL for the work_order and work_order_history tables. */
@Repository
public class WorkOrderRepository {

    private static final String SELECT_WORK_ORDER =
            "SELECT wo.id, wo.title, wo.description, wo.asset_id, a.device_id, "
                    + "b.name AS building_name, f.name AS floor_name, r.name AS room_name, "
                    + "wo.priority, wo.status, wo.alarm_id, "
                    + "wo.assigned_to, assigned.name AS assigned_to_name, "
                    + "wo.created_by, creator.name AS created_by_name, wo.created_time, "
                    + "wo.closed_by, closer.name AS closed_by_name, wo.closed_time, wo.closing_notes "
                    + "FROM work_order wo "
                    + "JOIN asset a ON a.id = wo.asset_id "
                    + "JOIN building b ON b.id = a.building_id "
                    + "LEFT JOIN floor f ON f.id = a.floor_id "
                    + "LEFT JOIN room r ON r.id = a.room_id "
                    + "LEFT JOIN users assigned ON assigned.id = wo.assigned_to "
                    + "JOIN users creator ON creator.id = wo.created_by "
                    + "LEFT JOIN users closer ON closer.id = wo.closed_by ";

    private static final String INSERT_WORK_ORDER =
            "INSERT INTO work_order (title, description, asset_id, priority, status, alarm_id, created_by, created_time) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    // Every status change also checks the current status ("AND status = ?"), so two people
    // changing the same work order at the same moment cannot both succeed.
    private static final String ASSIGN_WORK_ORDER =
            "UPDATE work_order SET status = ?, assigned_to = ? WHERE id = ? AND status = ?";

    private static final String START_WORK_ORDER =
            "UPDATE work_order SET status = ? WHERE id = ? AND status = ?";

    private static final String CLOSE_WORK_ORDER =
            "UPDATE work_order SET status = ?, closed_by = ?, closed_time = ?, closing_notes = ? WHERE id = ? AND status = ?";

    private static final String UPDATE_DETAILS =
            "UPDATE work_order SET title = ?, description = ?, priority = ? WHERE id = ? AND status <> ?";

    private static final String INSERT_HISTORY =
            "INSERT INTO work_order_history (work_order_id, action, from_status, to_status, details, performed_by, performed_time) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String SELECT_HISTORY =
            "SELECT h.id, h.work_order_id, h.action, h.from_status, h.to_status, h.details, "
                    + "h.performed_by, u.name AS performed_by_name, h.performed_time "
                    + "FROM work_order_history h JOIN users u ON u.id = h.performed_by "
                    + "WHERE h.work_order_id = ? ORDER BY h.performed_time, h.id";

    private final JdbcTemplate jdbcTemplate;

    public WorkOrderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** @return the work order (without history), or null if it does not exist */
    public WorkOrderContext getWorkOrderById(long id) {
        List<WorkOrderContext> workOrders = jdbcTemplate.query(SELECT_WORK_ORDER + "WHERE wo.id = ?",
                (resultSet, rowNum) -> toWorkOrder(resultSet), id);
        return workOrders.isEmpty() ? null : workOrders.get(0);
    }

    /** @return the work order created from this alarm, or null if there is none */
    public WorkOrderContext getWorkOrderByAlarmId(long alarmId) {
        List<WorkOrderContext> workOrders = jdbcTemplate.query(SELECT_WORK_ORDER + "WHERE wo.alarm_id = ?",
                (resultSet, rowNum) -> toWorkOrder(resultSet), alarmId);
        return workOrders.isEmpty() ? null : workOrders.get(0);
    }

    /** Newest first. A null filter means "any". */
    public List<WorkOrderContext> getWorkOrders(String status, String priority) {
        StringBuilder sql = new StringBuilder(SELECT_WORK_ORDER).append("WHERE 1 = 1 ");
        List<Object> args = new ArrayList<>();
        if (status != null) {
            sql.append("AND wo.status = ? ");
            args.add(status);
        }
        if (priority != null) {
            sql.append("AND wo.priority = ? ");
            args.add(priority);
        }
        sql.append("ORDER BY wo.created_time DESC, wo.id DESC");
        return jdbcTemplate.query(sql.toString(), (resultSet, rowNum) -> toWorkOrder(resultSet), args.toArray());
    }

    /** Inserts an OPEN work order and returns the new id. */
    public long addWorkOrder(WorkOrderContext workOrder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(INSERT_WORK_ORDER, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, workOrder.getTitle());
            statement.setString(2, workOrder.getDescription());
            statement.setLong(3, workOrder.getAssetId());
            statement.setString(4, workOrder.getPriority());
            statement.setString(5, WorkOrderConstants.Status.OPEN);
            if (workOrder.getAlarmId() > 0) {
                statement.setLong(6, workOrder.getAlarmId());
            } else {
                statement.setNull(6, Types.BIGINT);   // raised by hand, not from an alarm
            }
            statement.setLong(7, workOrder.getCreatedById());
            statement.setLong(8, workOrder.getCreatedTime());
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    /** OPEN -> ASSIGNED. @return 1 if changed, 0 if it was no longer OPEN */
    public int assignWorkOrder(long id, long technicianId) {
        return jdbcTemplate.update(ASSIGN_WORK_ORDER, WorkOrderConstants.Status.ASSIGNED, technicianId, id,
                WorkOrderConstants.Status.OPEN);
    }

    /** ASSIGNED -> IN_PROGRESS. @return 1 if changed, 0 if it was no longer ASSIGNED */
    public int startWorkOrder(long id) {
        return jdbcTemplate.update(START_WORK_ORDER, WorkOrderConstants.Status.IN_PROGRESS, id,
                WorkOrderConstants.Status.ASSIGNED);
    }

    /** IN_PROGRESS -> CLOSED. @return 1 if changed, 0 if it was no longer IN_PROGRESS */
    public int closeWorkOrder(long id, long closedBy, long closedTime, String notes) {
        return jdbcTemplate.update(CLOSE_WORK_ORDER, WorkOrderConstants.Status.CLOSED, closedBy, closedTime, notes, id,
                WorkOrderConstants.Status.IN_PROGRESS);
    }

    /** Title, description, priority. @return 1 if changed, 0 if it was CLOSED meanwhile */
    public int updateWorkOrderDetails(WorkOrderContext workOrder) {
        return jdbcTemplate.update(UPDATE_DETAILS, workOrder.getTitle(), workOrder.getDescription(),
                workOrder.getPriority(), workOrder.getId(), WorkOrderConstants.Status.CLOSED);
    }

    public void addHistory(WorkOrderHistoryContext history) {
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(INSERT_HISTORY);
            statement.setLong(1, history.getWorkOrderId());
            statement.setString(2, history.getAction());
            statement.setObject(3, history.getFromStatus(), Types.VARCHAR);
            statement.setObject(4, history.getToStatus(), Types.VARCHAR);
            statement.setObject(5, history.getDetails(), Types.VARCHAR);
            statement.setLong(6, history.getPerformedById());
            statement.setLong(7, history.getPerformedTime());
            return statement;
        });
    }

    /** Oldest first. */
    public List<WorkOrderHistoryContext> getHistory(long workOrderId) {
        return jdbcTemplate.query(SELECT_HISTORY, (resultSet, rowNum) -> {
            WorkOrderHistoryContext history = new WorkOrderHistoryContext();
            history.setId(resultSet.getLong("id"));
            history.setWorkOrderId(resultSet.getLong("work_order_id"));
            history.setAction(resultSet.getString("action"));
            history.setFromStatus(resultSet.getString("from_status"));
            history.setToStatus(resultSet.getString("to_status"));
            history.setDetails(resultSet.getString("details"));
            history.setPerformedById(resultSet.getLong("performed_by"));
            history.setPerformedByName(resultSet.getString("performed_by_name"));
            history.setPerformedTime(resultSet.getLong("performed_time"));
            return history;
        }, workOrderId);
    }

    private WorkOrderContext toWorkOrder(ResultSet resultSet) throws SQLException {
        WorkOrderContext workOrder = new WorkOrderContext();
        workOrder.setId(resultSet.getLong("id"));
        workOrder.setTitle(resultSet.getString("title"));
        workOrder.setDescription(resultSet.getString("description"));
        workOrder.setAssetId(resultSet.getLong("asset_id"));
        workOrder.setDeviceId(resultSet.getString("device_id"));
        workOrder.setLocation(getLocation(resultSet));
        workOrder.setPriority(resultSet.getString("priority"));
        workOrder.setStatus(resultSet.getString("status"));
        workOrder.setAssignedToName(resultSet.getString("assigned_to_name"));
        workOrder.setCreatedById(resultSet.getLong("created_by"));
        workOrder.setCreatedByName(resultSet.getString("created_by_name"));
        workOrder.setCreatedTime(resultSet.getLong("created_time"));
        workOrder.setClosedByName(resultSet.getString("closed_by_name"));
        workOrder.setClosingNotes(resultSet.getString("closing_notes"));

        // Nullable columns: keep -1 when the column is NULL (getLong would give 0)
        Long alarmId = resultSet.getObject("alarm_id", Long.class);
        if (alarmId != null) {
            workOrder.setAlarmId(alarmId);
        }
        Long assignedTo = resultSet.getObject("assigned_to", Long.class);
        if (assignedTo != null) {
            workOrder.setAssignedToId(assignedTo);
        }
        Long closedBy = resultSet.getObject("closed_by", Long.class);
        if (closedBy != null) {
            workOrder.setClosedById(closedBy);
        }
        Long closedTime = resultSet.getObject("closed_time", Long.class);
        if (closedTime != null) {
            workOrder.setClosedTime(closedTime);
        }
        return workOrder;
    }

    /** "Marina Tower / Floor 1 / Pantry", or shorter when the asset is mapped to a floor or building. */
    private String getLocation(ResultSet resultSet) throws SQLException {
        String location = resultSet.getString("building_name");
        if (resultSet.getString("floor_name") != null) {
            location = location + " / " + resultSet.getString("floor_name");
        }
        if (resultSet.getString("room_name") != null) {
            location = location + " / " + resultSet.getString("room_name");
        }
        return location;
    }
}
