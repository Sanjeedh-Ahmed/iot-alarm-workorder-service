package com.marinatower.modules.user.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Body of POST /users and PUT /users/{id}.
 * Example: {"name": "Sara", "role": "TECHNICIAN", "skill": "Electrical"}
 * role is ADMIN or TECHNICIAN; a technician needs a skill.
 */
@Getter
@Setter
public class UserRequest {

    private String name;
    private String role;
    private String skill;
}
