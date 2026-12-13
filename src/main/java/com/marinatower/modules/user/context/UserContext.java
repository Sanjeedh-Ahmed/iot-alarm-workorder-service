package com.marinatower.modules.user.context;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Anyone who acts on a work order. A technician is a user with role TECHNICIAN and a skill.
 * Saved with JPA (UserRepository); id is null until the user is saved.
 */
@Getter
@Setter
@Entity
@Table(name = "users")
public class UserContext {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // MySQL AUTO_INCREMENT
    private Long id;

    private String name;
    private String role;
    private String skill;
}
