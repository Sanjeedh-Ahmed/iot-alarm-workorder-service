package com.marinatower.modules.location.service;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.location.context.BuildingContext;
import com.marinatower.modules.location.context.FloorContext;
import com.marinatower.modules.location.context.RoomContext;
import com.marinatower.modules.location.dto.LocationRequest;
import com.marinatower.modules.location.repo.BuildingRepository;
import com.marinatower.modules.location.repo.FloorRepository;
import com.marinatower.modules.location.repo.RoomRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Buildings, floors and rooms: list, view, add, rename, delete.
 * A delete is refused (409) while anything still points at the location (floors, rooms, assets).
 *
 * Order in add/rename: validate and check for a duplicate name first, then change and save.
 */
@Service
public class LocationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocationService.class);

    private static final int MAX_NAME_LENGTH = 100;

    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;

    public LocationService(BuildingRepository buildingRepository, FloorRepository floorRepository,
                           RoomRepository roomRepository) {
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
    }

    // ------------------------------------------------------------------ building

    public List<BuildingContext> getBuildings() {
        return buildingRepository.findAllByOrderByIdAsc();
    }

    public BuildingContext getBuilding(long id) {
        BuildingContext building = buildingRepository.findById(id).orElse(null);
        if (building == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Building " + id + " not found");
        }
        return building;
    }

    @Transactional
    public BuildingContext addBuilding(LocationRequest request) {
        String name = getValidatedName(request);
        if (buildingRepository.existsByName(name)) {
            throw new RESTException(ErrorCode.CONFLICT, "A building named '" + name + "' already exists");
        }

        BuildingContext building = new BuildingContext();
        building.setName(name);
        buildingRepository.saveAndFlush(building);
        LOGGER.info("Building {} added: {}", building.getId(), name);
        return building;
    }

    @Transactional
    public BuildingContext updateBuilding(long id, LocationRequest request) {
        BuildingContext building = getBuilding(id);
        String name = getValidatedName(request);
        if (buildingRepository.existsByNameAndIdNot(name, id)) {
            throw new RESTException(ErrorCode.CONFLICT, "A building named '" + name + "' already exists");
        }

        building.setName(name);
        buildingRepository.saveAndFlush(building);
        LOGGER.info("Building {} renamed to {}", id, name);
        return building;
    }

    @Transactional
    public void deleteBuilding(long id) {
        getBuilding(id);
        try {
            buildingRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Building " + id + " still has floors or assets; delete those first");
        }
        LOGGER.info("Building {} deleted", id);
    }

    // ------------------------------------------------------------------ floor

    /** buildingId null = floors of every building */
    public List<FloorContext> getFloors(Long buildingId) {
        if (buildingId == null) {
            return floorRepository.findAllByOrderByIdAsc();
        }
        return floorRepository.findByBuildingIdOrderByIdAsc(buildingId);
    }

    public FloorContext getFloor(long id) {
        FloorContext floor = floorRepository.findById(id).orElse(null);
        if (floor == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Floor " + id + " not found");
        }
        return floor;
    }

    @Transactional
    public FloorContext addFloor(LocationRequest request) {
        String name = getValidatedName(request);
        if (request.getBuildingId() == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "buildingId is required");
        }
        long buildingId = request.getBuildingId();
        if (!buildingRepository.existsById(buildingId)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Building " + buildingId + " does not exist");
        }
        if (floorRepository.existsByBuildingIdAndName(buildingId, name)) {
            throw new RESTException(ErrorCode.CONFLICT, "Building " + buildingId + " already has a floor named '" + name + "'");
        }

        FloorContext floor = new FloorContext();
        floor.setBuildingId(buildingId);
        floor.setName(name);
        floorRepository.saveAndFlush(floor);
        LOGGER.info("Floor {} added: {} in building {}", floor.getId(), name, buildingId);
        return floor;
    }

    @Transactional
    public FloorContext updateFloor(long id, LocationRequest request) {
        FloorContext floor = getFloor(id);
        if (request.getBuildingId() != null && request.getBuildingId() != floor.getBuildingId()) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "A floor cannot move to another building; create a new floor instead");
        }
        String name = getValidatedName(request);
        if (floorRepository.existsByBuildingIdAndNameAndIdNot(floor.getBuildingId(), name, id)) {
            throw new RESTException(ErrorCode.CONFLICT, "Building " + floor.getBuildingId() + " already has a floor named '" + name + "'");
        }

        floor.setName(name);
        floorRepository.saveAndFlush(floor);
        LOGGER.info("Floor {} renamed to {}", id, name);
        return floor;
    }

    @Transactional
    public void deleteFloor(long id) {
        getFloor(id);
        try {
            floorRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Floor " + id + " still has rooms or assets; delete those first");
        }
        LOGGER.info("Floor {} deleted", id);
    }

    // ------------------------------------------------------------------ room

    /** floorId null = rooms of every floor */
    public List<RoomContext> getRooms(Long floorId) {
        if (floorId == null) {
            return roomRepository.findAllByOrderByIdAsc();
        }
        return roomRepository.findByFloorIdOrderByIdAsc(floorId);
    }

    public RoomContext getRoom(long id) {
        RoomContext room = roomRepository.findById(id).orElse(null);
        if (room == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Room " + id + " not found");
        }
        return room;
    }

    /** The building is taken from the floor. */
    @Transactional
    public RoomContext addRoom(LocationRequest request) {
        String name = getValidatedName(request);
        if (request.getFloorId() == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "floorId is required");
        }
        FloorContext floor = floorRepository.findById(request.getFloorId()).orElse(null);
        if (floor == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Floor " + request.getFloorId() + " does not exist");
        }
        if (roomRepository.existsByFloorIdAndName(floor.getId(), name)) {
            throw new RESTException(ErrorCode.CONFLICT, "Floor " + floor.getId() + " already has a room named '" + name + "'");
        }

        RoomContext room = new RoomContext();
        room.setFloorId(floor.getId());
        room.setBuildingId(floor.getBuildingId());
        room.setName(name);
        roomRepository.saveAndFlush(room);
        LOGGER.info("Room {} added: {} on floor {}", room.getId(), name, floor.getId());
        return room;
    }

    @Transactional
    public RoomContext updateRoom(long id, LocationRequest request) {
        RoomContext room = getRoom(id);
        if (request.getFloorId() != null && request.getFloorId() != room.getFloorId()) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "A room cannot move to another floor; create a new room instead");
        }
        String name = getValidatedName(request);
        if (roomRepository.existsByFloorIdAndNameAndIdNot(room.getFloorId(), name, id)) {
            throw new RESTException(ErrorCode.CONFLICT, "Floor " + room.getFloorId() + " already has a room named '" + name + "'");
        }

        room.setName(name);
        roomRepository.saveAndFlush(room);
        LOGGER.info("Room {} renamed to {}", id, name);
        return room;
    }

    @Transactional
    public void deleteRoom(long id) {
        getRoom(id);
        try {
            roomRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Room " + id + " still has assets; move or delete them first");
        }
        LOGGER.info("Room {} deleted", id);
    }

    // ------------------------------------------------------------------ helpers

    private String getValidatedName(LocationRequest request) {
        if (StringUtils.isBlank(request.getName())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name is required");
        }
        String name = request.getName().trim();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        return name;
    }
}
