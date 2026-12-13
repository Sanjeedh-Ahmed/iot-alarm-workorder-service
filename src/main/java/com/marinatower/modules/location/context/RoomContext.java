package com.marinatower.modules.location.context;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A room, with the floor and building it belongs to. Saved with JPA (RoomRepository). */
@Getter
@Setter
@Entity
@Table(name = "room")
public class RoomContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    @Column(name = "floor_id")
    private long floorId = -1;

    @Column(name = "building_id")
    private long buildingId = -1;

    private String name;
}
