package com.pte.overview.internal.dto.response;

import com.pte.overview.internal.dto.response.AdminSectionData.Applications;
import com.pte.overview.internal.dto.response.AdminSectionData.Licenses;
import com.pte.overview.internal.dto.response.AdminSectionData.Plans;
import com.pte.overview.internal.dto.response.AdminSectionData.QuestionBank;
import com.pte.overview.internal.dto.response.AdminSectionData.RecentTenants;
import com.pte.overview.internal.dto.response.AdminSectionData.Revenue;
import com.pte.overview.internal.dto.response.AdminSectionData.Subscriptions;
import com.pte.overview.internal.dto.response.AdminSectionData.Support;
import com.pte.overview.internal.dto.response.AdminSectionData.Tenants;

/**
 * Platform admin dashboard aggregate. A section the caller may not see is returned as FORBIDDEN
 * with null data (HTTP stays 200); later releases add sections additively. Students belong to their
 * tenant only, so no section carries a learner count or any per-student figure.
 */
public record AdminDashboardResponse(
        DashboardMeta meta,
        DashboardSection<Tenants> tenants,
        DashboardSection<RecentTenants> recentTenants,
        DashboardSection<Applications> applications,
        DashboardSection<Licenses> licenses,
        DashboardSection<Subscriptions> subscriptions,
        DashboardSection<Plans> plans,
        DashboardSection<Support> support,
        DashboardSection<Revenue> revenue,
        DashboardSection<QuestionBank> questionBank) {
}
