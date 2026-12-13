package com.marinatower.modules.location.controller;

import com.marinatower.modules.location.context.BuildingContext;
import com.marinatower.modules.location.context.FloorContext;
import com.marinatower.modules.location.context.RoomContext;
import com.marinatower.modules.location.dto.LocationRequest;
import com.marinatower.modules.location.service.LocationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** CRUD for /buildings, /floors and /rooms. */
@RestController
public class LocationController {

    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    // ------------------------------------------------------------------ buildings

    @GetMapping("/buildings")
    public List<BuildingContext> getBuildings() {
        return locationService.getBuildings();
    }

    @GetMapping("/buildings/{id}")
    public BuildingContext getBuilding(@PathVariable long id) {
        return locationService.getBuilding(id);
    }

    @PostMapping("/buildings")
    @ResponseStatus(HttpStatus.CREATED)
    public BuildingContext addBuilding(@RequestBody LocationRequest request) {
        return locationService.addBuilding(request);
    }

    @PutMapping("/buildings/{id}")
    public BuildingContext updateBuilding(@PathVariable long id, @RequestBody LocationRequest request) {
        return locationService.updateBuilding(id, request);
    }

    @DeleteMapping("/buildings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBuilding(@PathVariable long id) {
        locationService.deleteBuilding(id);
    }

    // ------------------------------------------------------------------ floors

    /** GET /floors, or GET /floors?buildingId=1 */
    @GetMapping("/floors")
    public List<FloorContext> getFloors(@RequestParam(required = false) Long buildingId) {
        return locationService.getFloors(buildingId);
    }

    @GetMapping("/floors/{id}")
    public FloorContext getFloor(@PathVariable long id) {
        return locationService.getFloor(id);
    }

    @PostMapping("/floors")
    @ResponseStatus(HttpStatus.CREATED)
    public FloorContext addFloor(@RequestBody LocationRequest request) {
        return locationService.addFloor(request);
    }

    @PutMapping("/floors/{id}")
    public FloorContext updateFloor(@PathVariable long id, @RequestBody LocationRequest request) {
        return locationService.updateFloor(id, request);
    }

    @DeleteMapping("/floors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFloor(@PathVariable long id) {
        locationService.deleteFloor(id);
    }

    // ------------------------------------------------------------------ rooms

    /** GET /rooms, or GET /rooms?floorId=2 */
    @GetMapping("/rooms")
    public List<RoomContext> getRooms(@RequestParam(required = false) Long floorId) {
        return locationService.getRooms(floorId);
    }

    @GetMapping("/rooms/{id}")
    public RoomContext getRoom(@PathVariable long id) {
        return locationService.getRoom(id);
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomContext addRoom(@RequestBody LocationRequest request) {
        return locationService.addRoom(request);
    }

    @PutMapping("/rooms/{id}")
    public RoomContext updateRoom(@PathVariable long id, @RequestBody LocationRequest request) {
        return locationService.updateRoom(id, request);
    }

    @DeleteMapping("/rooms/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoom(@PathVariable long id) {
        locationService.deleteRoom(id);
    }
}
