package com.marinatower.modules.location.context;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A floor, with the building it belongs to. Saved with JPA (FloorRepository). */
@Getter
@Setter
@Entity
@Table(name = "floor")
public class FloorContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    @Column(name = "building_id")
    private long buildingId = -1;

    private String name;
}
