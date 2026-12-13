package com.marinatower.modules.location.context;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A building, e.g. Marina Tower. Saved with JPA (BuildingRepository).
 * id is null until the building is saved: that is how JPA knows it is a new row.
 */
@Getter
@Setter
@Entity
@Table(name = "building")
public class BuildingContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    private String name;
}
