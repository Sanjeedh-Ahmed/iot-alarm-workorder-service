package com.marinatower.modules.workorder.dto;

import lombok.Getter;
import lombok.Setter;

/** Body of POST /work-orders/{id}/assign, e.g. {"technicianId": 4} */
@Getter
@Setter
public class AssignWorkOrderRequest {

    private Long technicianId;
}
