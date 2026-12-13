package com.marinatower.modules.asset.controller;

import com.marinatower.modules.asset.context.AssetContext;
import com.marinatower.modules.asset.context.AssetTypeContext;
import com.marinatower.modules.asset.dto.AssetRequest;
import com.marinatower.modules.asset.dto.AssetTypeRequest;
import com.marinatower.modules.asset.service.AssetService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** CRUD for /assets (with their location) and /asset-types. */
@RestController
public class AssetController {

    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    // ------------------------------------------------------------------ assets

    @GetMapping("/assets")
    public List<AssetContext> getAssets() {
        return assetService.getAssets();
    }

    @GetMapping("/assets/{id}")
    public AssetContext getAsset(@PathVariable long id) {
        return assetService.getAsset(id);
    }

    @PostMapping("/assets")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetContext addAsset(@RequestBody AssetRequest request) {
        return assetService.addAsset(request);
    }

    @PutMapping("/assets/{id}")
    public AssetContext updateAsset(@PathVariable long id, @RequestBody AssetRequest request) {
        return assetService.updateAsset(id, request);
    }

    @DeleteMapping("/assets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAsset(@PathVariable long id) {
        assetService.deleteAsset(id);
    }

    // ------------------------------------------------------------------ asset types

    @GetMapping("/asset-types")
    public List<AssetTypeContext> getAssetTypes() {
        return assetService.getAssetTypes();
    }

    @GetMapping("/asset-types/{id}")
    public AssetTypeContext getAssetType(@PathVariable long id) {
        return assetService.getAssetType(id);
    }

    @PostMapping("/asset-types")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetTypeContext addAssetType(@RequestBody AssetTypeRequest request) {
        return assetService.addAssetType(request);
    }

    @PutMapping("/asset-types/{id}")
    public AssetTypeContext updateAssetType(@PathVariable long id, @RequestBody AssetTypeRequest request) {
        return assetService.updateAssetType(id, request);
    }

    @DeleteMapping("/asset-types/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssetType(@PathVariable long id) {
        assetService.deleteAssetType(id);
    }
}
