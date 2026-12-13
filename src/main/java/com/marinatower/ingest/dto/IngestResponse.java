package com.marinatower.ingest.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Returned by POST /ingest/{deviceType}: {"deviceType":"fcu","deviceIds":["FCU-301"],"stored":3} */
@Getter
@Setter
public class IngestResponse {

    private String deviceType;
    private List<String> deviceIds;
    private int stored;
}
