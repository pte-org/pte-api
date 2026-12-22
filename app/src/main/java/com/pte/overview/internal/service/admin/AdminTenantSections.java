package com.pte.overview.internal.service.admin;

import com.pte.billing.BillingOverviewService;
import com.pte.billing.BillingOverviewService.TenantPlanBrief;
import com.pte.overview.internal.constant.OverviewConstants;
import com.pte.overview.internal.dto.response.AdminSectionData.ProvinceCount;
import com.pte.overview.internal.dto.response.AdminSectionData.RecentTenant;
import com.pte.overview.internal.dto.response.AdminSectionData.RecentTenants;
import com.pte.overview.internal.dto.response.AdminSectionData.Tenants;
import com.pte.overview.internal.dto.response.MonthlyPoint;
import com.pte.overview.internal.service.DashboardWindow;
import com.pte.overview.internal.service.MonthBuckets;
import com.pte.overview.internal.service.TrendCalculator;
import com.pte.tenancy.PlatformTenantCounts;
import com.pte.tenancy.RecentTenantView;
import com.pte.tenancy.TenancyOverviewService;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Payload builders for the tenant-centred admin sections (tenants, recent tenants). Students
 * belong to their tenant only, so nothing here reads or returns a learner count. Plan names and
 * expiries are composed from one batched facade call (never a lookup per tenant). Permission
 * checks happen in the caller, before any of these methods run.
 */
@Component
public class AdminTenantSections {

    private final TenancyOverviewService tenancy;
    private final BillingOverviewService billing;

    public AdminTenantSections(TenancyOverviewService tenancy, BillingOverviewService billing) {
        this.tenancy = tenancy;
        this.billing = billing;
    }

    public Tenants tenants(DashboardWindow w) {
        PlatformTenantCounts counts = tenancy.platformTenantCounts();
        List<Instant> boundaries = MonthBuckets.boundaries(w, OverviewConstants.BUCKET_ZONE_ID,
                OverviewConstants.SERIES_MONTHS);
        List<MonthlyPoint> monthlyCreated = MonthBuckets.toPoints(w.seriesAnchor(), OverviewConstants.BUCKET_ZONE_ID,
                tenancy.countTenantsCreatedPerRange(boundaries));
        return new Tenants(counts.total(), counts.active(), counts.suspended(), counts.byOrganizationType(),
                TrendCalculator.of(tenancy.countTenantsCreatedBetween(w.start(), w.end()),
                        tenancy.countTenantsCreatedBetween(w.previousStart(), w.previousEnd())),
                monthlyCreated,
                tenancy.tenantsByProvince().stream()
                        .map(p -> new ProvinceCount(p.provinceCode(), p.provinceName(), p.count()))
                        .toList());
    }

    public RecentTenants recentTenants(DashboardWindow w) {
        List<RecentTenantView> recent = tenancy.recentTenants(OverviewConstants.RECENT_TENANTS_LIMIT);
        Map<UUID, TenantPlanBrief> plans = billing.currentPlanByTenant(
                recent.stream().map(RecentTenantView::publicId).toList(), w.end());
        return new RecentTenants(recent.stream().map(tenant -> {
            TenantPlanBrief plan = plans.get(tenant.publicId());
            return new RecentTenant(tenant.publicId(), tenant.code(), tenant.name(), tenant.organizationType(),
                    tenant.status(), plan == null ? null : plan.planName(), tenant.studentLimit(),
                    plan == null ? null : plan.expiresAt(), tenant.createdAt());
        }).toList());
    }
}
