package io.lume.platform.application;

import cn.dev33.satoken.stp.StpUtil;
import io.lume.iam.api.IamUserFacade;
import io.lume.platform.web.dto.PlatformDtos.AuditLogResponse;
import io.lume.platform.web.dto.PlatformDtos.DashboardOverviewResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Aggregates cross-domain KPIs, recent notices, and permission-scoped audit activity for the workspace dashboard.
 */
@Service
@RequiredArgsConstructor
public class DashboardApplicationService {

    private final IamUserFacade iamUserFacade;
    private final NoticeApplicationService noticeApplicationService;
    private final AuditLogApplicationService auditLogApplicationService;

    public DashboardOverviewResponse overview() {
        boolean canViewAudit = hasPermissionSafely("platform:audit:list");
        long todayAuditEvents = canViewAudit ? auditLogApplicationService.countToday() : 0L;
        List<AuditLogResponse> recentAudits = canViewAudit ? auditLogApplicationService.listRecent(8) : List.of();
        return new DashboardOverviewResponse(
            iamUserFacade.countActiveUsers(),
            iamUserFacade.countActiveRoles(),
            noticeApplicationService.countPublished(),
            todayAuditEvents,
            noticeApplicationService.listRecentPublished(6),
            recentAudits
        );
    }

    private static boolean hasPermissionSafely(String permission) {
        try {
            return StpUtil.hasPermission(permission);
        } catch (Exception ex) {
            return false;
        }
    }
}
