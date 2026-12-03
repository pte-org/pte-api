package com.pte.tenancy.internal.controller;

import com.pte.shared.web.ApiResponse;
import com.pte.tenancy.internal.dto.response.LocationOptionResponse;
import com.pte.tenancy.internal.service.VietnamLocationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The same province and ward catalog as {@link HostLocationController}, readable without signing in so the public
 * organization application form can offer it. Read-only; the catalog itself is public administrative data.
 */
@RestController
@RequestMapping("/api/v1/public/locations/vietnam")
public class PublicLocationController {

    private final VietnamLocationService vietnamLocationService;

    public PublicLocationController(VietnamLocationService vietnamLocationService) {
        this.vietnamLocationService = vietnamLocationService;
    }

    @GetMapping("/provinces")
    public ApiResponse<List<LocationOptionResponse>> provinces() {
        return ApiResponse.success(vietnamLocationService.listProvinces());
    }

    @GetMapping("/provinces/{provinceCode}/wards")
    public ApiResponse<List<LocationOptionResponse>> wards(@PathVariable String provinceCode) {
        return ApiResponse.success(vietnamLocationService.listWards(provinceCode));
    }
}
