package com.pte.tenancy;

/**
 * What an applicant tells us beyond the basics: where the organization is and how it answered the screening
 * questions. The location is already resolved to names; {@code answersJson} is the snapshot the billing module built.
 */
public record ApplicationProfile(
        String provinceCode,
        String provinceName,
        String wardCode,
        String wardName,
        String address,
        String answersJson) {
}
