package com.marinatower.modules.workorder.dto;

import lombok.Getter;
import lombok.Setter;

/** Body of POST /work-orders/{id}/close, e.g. {"notes": "Replaced FCU fuse"} */
@Getter
@Setter
public class CloseWorkOrderRequest {

    private String notes;
}
