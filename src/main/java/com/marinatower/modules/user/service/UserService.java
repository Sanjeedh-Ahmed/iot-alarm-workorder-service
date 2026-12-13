package com.marinatower.modules.user.service;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.user.UserConstants;
import com.marinatower.modules.user.context.UserContext;
import com.marinatower.modules.user.dto.UserRequest;
import com.marinatower.modules.user.repo.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Users: admins and technicians, plus the built-in System user. */
@Service
public class UserService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserService.class);

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_SKILL_LENGTH = 50;

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------ CRUD

    public List<UserContext> getUsers() {
        return userRepository.findAllByOrderByIdAsc();
    }

    /** @throws RESTException RESOURCE_NOT_FOUND if there is no user with this id */
    public UserContext getUser(long id) {
        UserContext user = userRepository.findById(id).orElse(null);
        if (user == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "User " + id + " not found");
        }
        return user;
    }

    @Transactional
    public UserContext addUser(UserRequest request) {
        UserContext user = getValidatedUser(request);
        if (userRepository.existsByName(user.getName())) {
            throw new RESTException(ErrorCode.CONFLICT, "A user named '" + user.getName() + "' already exists");
        }

        userRepository.saveAndFlush(user);
        LOGGER.info("User {} added: {} ({})", user.getId(), user.getName(), user.getRole());
        return user;
    }

    /** Validate and check the name first, then copy the new values onto the saved user. */
    @Transactional
    public UserContext updateUser(long id, UserRequest request) {
        UserContext user = getUser(id);
        checkNotSystemUser(id);
        UserContext changes = getValidatedUser(request);
        if (userRepository.existsByNameAndIdNot(changes.getName(), id)) {
            throw new RESTException(ErrorCode.CONFLICT, "A user named '" + changes.getName() + "' already exists");
        }

        user.setName(changes.getName());
        user.setRole(changes.getRole());
        user.setSkill(changes.getSkill());
        userRepository.saveAndFlush(user);
        LOGGER.info("User {} updated: {} ({})", id, user.getName(), user.getRole());
        return user;
    }

    /** Refused (409) once the user appears on a work order or its history: that record must stay. */
    @Transactional
    public void deleteUser(long id) {
        getUser(id);
        checkNotSystemUser(id);
        try {
            userRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "User " + id + " appears on work orders, so it cannot be deleted");
        }
        LOGGER.info("User {} deleted", id);
    }

    // ------------------------------------------------------------------ used by work orders

    /**
     * The user from the X-User-Id header: who is doing this action.
     *
     * @throws RESTException VALIDATION_ERROR if the header is missing or the user does not exist
     */
    public UserContext getActingUser(Long userId) {
        if (userId == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "Header " + UserConstants.USER_ID_HEADER + " is required: which user is doing this?");
        }
        UserContext user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "User " + userId + " does not exist");
        }
        return user;
    }

    /** @throws RESTException VALIDATION_ERROR if the user does not exist or is not a technician */
    public UserContext getTechnician(Long technicianId) {
        if (technicianId == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "technicianId is required");
        }
        UserContext user = userRepository.findById(technicianId).orElse(null);
        if (user == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Technician " + technicianId + " does not exist");
        }
        if (!UserConstants.Role.TECHNICIAN.equals(user.getRole())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "User " + technicianId + " (" + user.getName() + ") is not a technician");
        }
        return user;
    }

    // ------------------------------------------------------------------ helpers

    private void checkNotSystemUser(long id) {
        if (id == UserConstants.SYSTEM_USER_ID) {
            throw new RESTException(ErrorCode.CONFLICT, "The System user is built in and cannot be changed or deleted");
        }
    }

    private UserContext getValidatedUser(UserRequest request) {
        if (StringUtils.isBlank(request.getName())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name is required");
        }
        if (request.getName().trim().length() > MAX_NAME_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (StringUtils.isBlank(request.getRole())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "role is required");
        }
        String role = request.getRole().trim().toUpperCase();
        if (!UserConstants.Role.ASSIGNABLE.contains(role)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown role '" + request.getRole()
                    + "' (allowed: " + String.join(", ", UserConstants.Role.ASSIGNABLE) + ")");
        }
        String skill = StringUtils.trimToNull(request.getSkill());
        if (UserConstants.Role.TECHNICIAN.equals(role) && skill == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "A technician needs a skill, e.g. HVAC");
        }
        if (skill != null && skill.length() > MAX_SKILL_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "skill must be at most " + MAX_SKILL_LENGTH + " characters");
        }

        UserContext user = new UserContext();
        user.setName(request.getName().trim());
        user.setRole(role);
        user.setSkill(skill);
        return user;
    }
}
