package com.marinatower.modules.asset.service;

import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.ingest.converter.ConverterRegistry;
import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.context.AssetTypeContext;
import com.marinatower.modules.asset.dto.AssetRequest;
import com.marinatower.modules.asset.dto.AssetTypeRequest;
import com.marinatower.modules.asset.repo.AssetRepository;
import com.marinatower.modules.asset.repo.AssetTypeRepository;
import com.marinatower.modules.location.context.FloorContext;
import com.marinatower.modules.location.context.RoomContext;
import com.marinatower.modules.location.repo.BuildingRepository;
import com.marinatower.modules.location.repo.FloorRepository;
import com.marinatower.modules.location.repo.RoomRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The asset register: assets (devices) and asset types. */
@Service
public class AssetService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AssetService.class);

    private static final String DEVICE_ID_PATTERN = "[A-Za-z0-9_-]{1,64}";
    private static final String ASSET_TYPE_CODE_PATTERN = "[A-Z][A-Z0-9_]{0,29}";
    private static final String DEVICE_ID_PREFIX_PATTERN = "[A-Za-z0-9_-]{1,20}";
    private static final int MAX_NAME_LENGTH = 100;

    private final AssetRepository assetRepository;
    private final AssetTypeRepository assetTypeRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final ConverterRegistry converterRegistry;

    public AssetService(AssetRepository assetRepository, AssetTypeRepository assetTypeRepository,
                        BuildingRepository buildingRepository, FloorRepository floorRepository,
                        RoomRepository roomRepository, ConverterRegistry converterRegistry) {
        this.assetRepository = assetRepository;
        this.assetTypeRepository = assetTypeRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.converterRegistry = converterRegistry;
    }

    // ------------------------------------------------------------------ asset

    public List<AssetContext> getAssets() {
        return assetRepository.getAssets();
    }

    /** @throws RESTException RESOURCE_NOT_FOUND if there is no asset with this id */
    public AssetContext getAsset(long id) {
        AssetContext asset = assetRepository.getAssetById(id);
        if (asset == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Asset " + id + " not found");
        }
        return asset;
    }

    /** @return the asset, or null if no asset has this device id */
    public AssetContext getAssetByDeviceId(String deviceId) {
        return assetRepository.getAssetByDeviceId(deviceId);
    }

    /**
     * Registers an asset at one level (room, floor or building) and fills in the levels above it.
     *
     * @throws RESTException VALIDATION_ERROR for bad input, RESOURCE_NOT_FOUND for an unknown
     *                       room/floor/building, CONFLICT if the device id already exists
     */
    @Transactional
    public AssetContext addAsset(AssetRequest request) {
        if (StringUtils.isBlank(request.getDeviceId())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "deviceId is required");
        }
        if (request.getAssetTypeId() == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "assetTypeId is required");
        }
        if (!request.getDeviceId().matches(DEVICE_ID_PATTERN)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "deviceId '" + request.getDeviceId()
                    + "' may only contain letters, digits, '-' and '_' (max 64)");
        }
        validateName(request.getName());
        validateOneLevel(request);

        AssetTypeContext assetType = getAssetType(request.getAssetTypeId());
        if (!request.getDeviceId().startsWith(assetType.getDeviceIdPrefix())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "deviceId '" + request.getDeviceId()
                    + "' must start with '" + assetType.getDeviceIdPrefix() + "' for asset type " + assetType.getCode());
        }

        AssetContext asset = new AssetContext();
        asset.setDeviceId(request.getDeviceId());
        asset.setName(request.getName().trim());
        asset.setAssetType(assetType);
        fillLocation(asset, request);

        long assetId;
        try {
            assetId = assetRepository.addAsset(asset);
        } catch (DuplicateKeyException e) {
            throw new RESTException(ErrorCode.CONFLICT, "An asset with deviceId '" + asset.getDeviceId() + "' already exists");
        }

        LOGGER.info("Asset added: {} ({}) building={} floor={} room={}", asset.getDeviceId(),
                assetType.getCode(), asset.getBuildingId(), asset.getFloorId(), asset.getRoomId());
        return getAsset(assetId);
    }

    /** Changes the name and location. deviceId and assetTypeId cannot change (readings are stored against them). */
    @Transactional
    public AssetContext updateAsset(long id, AssetRequest request) {
        AssetContext asset = getAsset(id);
        if (request.getDeviceId() != null && !request.getDeviceId().equals(asset.getDeviceId())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "deviceId cannot be changed; register a new asset instead");
        }
        if (request.getAssetTypeId() != null && !request.getAssetTypeId().equals(asset.getAssetType().getId())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "assetTypeId cannot be changed; register a new asset instead");
        }
        validateName(request.getName());
        validateOneLevel(request);

        asset.setName(request.getName().trim());
        asset.setBuildingId(-1);
        asset.setFloorId(null);
        asset.setRoomId(null);
        fillLocation(asset, request);
        assetRepository.updateAsset(asset);

        LOGGER.info("Asset {} updated: {} building={} floor={} room={}", asset.getDeviceId(), asset.getName(),
                asset.getBuildingId(), asset.getFloorId(), asset.getRoomId());
        return getAsset(id);
    }

    /** Refused (409) once the asset has readings, alarms or work orders: that history must stay. */
    @Transactional
    public void deleteAsset(long id) {
        AssetContext asset = getAsset(id);
        try {
            assetRepository.deleteAsset(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Asset " + asset.getDeviceId()
                    + " has readings, alarms or work orders, so it cannot be deleted");
        }
        LOGGER.info("Asset {} deleted", asset.getDeviceId());
    }

    // ------------------------------------------------------------------ asset type

    public List<AssetTypeContext> getAssetTypes() {
        return assetTypeRepository.findAllByOrderByCodeAsc();
    }

    /** @throws RESTException RESOURCE_NOT_FOUND if there is no asset type with this id */
    public AssetTypeContext getAssetType(long id) {
        AssetTypeContext type = assetTypeRepository.findById(id).orElse(null);
        if (type == null) {
            throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Asset type " + id + " not found");
        }
        return type;
    }

    /** The ingest type must be a device type we have a converter for. */
    @Transactional
    public AssetTypeContext addAssetType(AssetTypeRequest request) {
        if (StringUtils.isBlank(request.getCode()) || !request.getCode().matches(ASSET_TYPE_CODE_PATTERN)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "code is required: capital letters, digits and '_', starting with a letter (max 30), e.g. CO2_SENSOR");
        }
        validateName(request.getName());
        if (StringUtils.isBlank(request.getDeviceIdPrefix()) || !request.getDeviceIdPrefix().matches(DEVICE_ID_PREFIX_PATTERN)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "deviceIdPrefix is required: letters, digits, '-' and '_' (max 20), e.g. CO2-");
        }
        if (StringUtils.isBlank(request.getIngestType())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "ingestType is required");
        }
        String ingestType = request.getIngestType().trim().toLowerCase();
        if (!converterRegistry.getSupportedTypes().contains(ingestType)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Unknown ingestType '" + request.getIngestType()
                    + "' (supported: " + String.join(", ", converterRegistry.getSupportedTypes()) + ")");
        }

        // Checked before saving, so the caller gets a clear 409 instead of a database error.
        if (assetTypeRepository.existsByCode(request.getCode())
                || assetTypeRepository.existsByDeviceIdPrefix(request.getDeviceIdPrefix())) {
            throw new RESTException(ErrorCode.CONFLICT, "An asset type with code '" + request.getCode()
                    + "' or prefix '" + request.getDeviceIdPrefix() + "' already exists");
        }

        AssetTypeContext type = new AssetTypeContext();
        type.setCode(request.getCode());
        type.setName(request.getName().trim());
        type.setDeviceIdPrefix(request.getDeviceIdPrefix());
        type.setIngestType(ingestType);
        assetTypeRepository.saveAndFlush(type);
        LOGGER.info("Asset type added: {} ({}, prefix {}, /ingest/{})", type.getCode(), type.getName(),
                type.getDeviceIdPrefix(), type.getIngestType());
        return getAssetType(type.getId());
    }

    /** Only the name can change: code, prefix and ingest type are fixed once devices use them. */
    @Transactional
    public AssetTypeContext updateAssetType(long id, AssetTypeRequest request) {
        AssetTypeContext type = getAssetType(id);
        if (request.getCode() != null && !request.getCode().equals(type.getCode())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "code cannot be changed");
        }
        if (request.getDeviceIdPrefix() != null && !request.getDeviceIdPrefix().equals(type.getDeviceIdPrefix())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "deviceIdPrefix cannot be changed");
        }
        if (request.getIngestType() != null && !request.getIngestType().equalsIgnoreCase(type.getIngestType())) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "ingestType cannot be changed");
        }
        validateName(request.getName());
        type.setName(request.getName().trim());
        assetTypeRepository.saveAndFlush(type);
        LOGGER.info("Asset type {} renamed to {}", type.getCode(), type.getName());
        return type;
    }

    /** Refused (409) while assets of this type exist. */
    @Transactional
    public void deleteAssetType(long id) {
        AssetTypeContext type = getAssetType(id);
        try {
            assetTypeRepository.deleteNow(id);
        } catch (DataIntegrityViolationException e) {
            throw new RESTException(ErrorCode.CONFLICT, "Asset type " + type.getCode() + " is still used by assets; delete those first");
        }
        LOGGER.info("Asset type {} deleted", type.getCode());
    }

    // ------------------------------------------------------------------ helpers

    private void validateName(String name) {
        if (StringUtils.isBlank(name)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name is required");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "name must be at most " + MAX_NAME_LENGTH + " characters");
        }
    }

    private void validateOneLevel(AssetRequest request) {
        int levelsChosen = 0;
        if (request.getBuildingId() != null) levelsChosen++;
        if (request.getFloorId() != null) levelsChosen++;
        if (request.getRoomId() != null) levelsChosen++;
        if (levelsChosen != 1) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "Set exactly one of buildingId, floorId or roomId (got " + levelsChosen + ")");
        }
    }

    /** Sets the chosen level on the asset plus every level above it. */
    private void fillLocation(AssetContext asset, AssetRequest request) {
        if (request.getRoomId() != null) {
            RoomContext room = roomRepository.findById(request.getRoomId()).orElse(null);
            if (room == null) {
                throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Room " + request.getRoomId() + " not found");
            }
            asset.setRoomId(room.getId());
            asset.setFloorId(room.getFloorId());
            asset.setBuildingId(room.getBuildingId());

        } else if (request.getFloorId() != null) {
            FloorContext floor = floorRepository.findById(request.getFloorId()).orElse(null);
            if (floor == null) {
                throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Floor " + request.getFloorId() + " not found");
            }
            asset.setFloorId(floor.getId());
            asset.setBuildingId(floor.getBuildingId());

        } else {
            if (!buildingRepository.existsById(request.getBuildingId())) {
                throw new RESTException(ErrorCode.RESOURCE_NOT_FOUND, "Building " + request.getBuildingId() + " not found");
            }
            asset.setBuildingId(request.getBuildingId());
        }
    }
}
