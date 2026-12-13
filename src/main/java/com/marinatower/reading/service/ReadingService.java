package com.marinatower.reading.service;

import com.marinatower.common.DateTimeUtil;
import com.marinatower.common.ErrorCode;
import com.marinatower.common.RESTException;
import com.marinatower.modules.alarm.service.AlarmService;
import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.service.AssetService;
import com.marinatower.reading.context.ReadingContext;
import com.marinatower.reading.repo.ReadingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Saves readings against the asset that sent them, runs the alarm rules on them, and reads them back. */
@Service
public class ReadingService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReadingService.class);

    /** Most rows one GET /assets/{id}/readings returns; narrow from/to to see older ones. */
    public static final int MAX_READINGS_PER_REQUEST = 1000;

    private final AssetService assetService;
    private final ReadingRepository readingRepository;
    private final AlarmService alarmService;

    public ReadingService(AssetService assetService, ReadingRepository readingRepository, AlarmService alarmService) {
        this.assetService = assetService;
        this.readingRepository = readingRepository;
        this.alarmService = alarmService;
    }

    /**
     * Saves the readings of one device message and checks them against the alarm rules.
     * Readings and their alarms are saved together, or not at all (@Transactional).
     *
     * @param deviceType the endpoint the message came in on, e.g. "fcu"
     * @throws RESTException VALIDATION_ERROR if the device is unknown or sent to the wrong endpoint
     */
    @Transactional
    public int addReadings(String deviceType, List<ReadingContext> readings) {
        long receivedTime = DateTimeUtil.getCurrentTime();

        for (ReadingContext reading : readings) {
            AssetContext asset = getAssetForDevice(reading.getDeviceId(), deviceType);
            reading.setAssetId(asset.getId());
            reading.setReceivedTime(receivedTime);
        }

        readingRepository.addReadings(readings);
        LOGGER.info("Stored {} readings for {}", readings.size(), readings.get(0).getDeviceId());

        alarmService.processReadings(readings);
        return readings.size();
    }

    /**
     * Readings of one asset in a time range (UTC millis, both optional), newest first.
     *
     * @throws RESTException RESOURCE_NOT_FOUND for an unknown asset, VALIDATION_ERROR if from is after to
     */
    public List<ReadingContext> getReadings(long assetId, Long fromTime, Long toTime) {
        assetService.getAsset(assetId);
        long from = 0;
        if (fromTime != null) {
            from = fromTime;
        }
        long to = Long.MAX_VALUE;
        if (toTime != null) {
            to = toTime;
        }
        if (from > to) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "from (" + from + ") must not be after to (" + to + ")");
        }
        return readingRepository.getReadings(assetId, from, to, MAX_READINGS_PER_REQUEST);
    }

    /** The latest value of each metric of one asset. @throws RESTException RESOURCE_NOT_FOUND */
    public List<ReadingContext> getLatestReadings(long assetId) {
        assetService.getAsset(assetId);
        return readingRepository.getLatestReadings(assetId);
    }

    private AssetContext getAssetForDevice(String deviceId, String deviceType) {
        AssetContext asset = assetService.getAssetByDeviceId(deviceId);
        if (asset == null) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR,
                    "Unknown device '" + deviceId + "': it is not in the asset register");
        }

        String expectedType = asset.getAssetType().getIngestType();
        if (!expectedType.equalsIgnoreCase(deviceType)) {
            throw new RESTException(ErrorCode.VALIDATION_ERROR, "Device '" + deviceId + "' is a "
                    + asset.getAssetType().getName() + "; send its data to /ingest/" + expectedType
                    + ", not /ingest/" + deviceType);
        }
        return asset;
    }
}
