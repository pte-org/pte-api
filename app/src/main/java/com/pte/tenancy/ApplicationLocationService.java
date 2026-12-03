package com.pte.tenancy;

import com.pte.tenancy.internal.exception.InvalidLocationSelectionException;
import com.pte.tenancy.internal.service.VietnamLocationService;
import org.springframework.stereotype.Service;

/**
 * The tenancy module's public face for the administrative-location catalog: billing validates an applicant's
 * province and ward through it without reaching into tenancy internals.
 */
@Service
public class ApplicationLocationService {

    private final VietnamLocationService vietnamLocationService;

    public ApplicationLocationService(VietnamLocationService vietnamLocationService) {
        this.vietnamLocationService = vietnamLocationService;
    }

    /**
     * Resolves a province and one of its wards to their official names.
     *
     * @throws InvalidLocationSelectionException when either is missing, unknown, or the ward is in another province
     */
    public ResolvedLocation resolve(String provinceCode, String wardCode) {
        VietnamLocationService.ResolvedLocation location = vietnamLocationService.resolve(provinceCode, wardCode);
        if (location.provinceCode() == null || location.wardCode() == null) {
            throw new InvalidLocationSelectionException();
        }
        return new ResolvedLocation(location.provinceCode(), location.provinceName(), location.wardCode(),
                location.wardName());
    }

    public record ResolvedLocation(String provinceCode, String provinceName, String wardCode, String wardName) {
    }
}
