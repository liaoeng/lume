import { createRouter, createWebHistory, type RouteRecordRaw } from "vue-router";
import { useAuthStore } from "@/features/auth/auth.store";
import AppShell from "@/layouts/AppShell.vue";

const routes: RouteRecordRaw[] = [
  {
    path: "/login",
    name: "login",
    component: () => import("@/features/auth/pages/LoginPage.vue"),
    meta: { public: true, title: "登录" },
  },
  {
    path: "/",
    component: AppShell,
    redirect: "/dashboard",
    children: [
      {
        path: "dashboard",
        name: "dashboard",
        component: () => import("@/features/dashboard/DashboardPage.vue"),
        meta: { title: "工作台" },
      },
      {
        path: "profile",
        name: "profile",
        component: () => import("@/features/auth/pages/ProfilePage.vue"),
        meta: { title: "个人资料" },
      },
      {
        path: "iam/users",
        name: "iam-users",
        component: () => import("@/features/iam/users/UserListPage.vue"),
        meta: { title: "成员管理", permission: "iam:user:list" },
      },
      {
        path: "iam/roles",
        name: "iam-roles",
        component: () => import("@/features/iam/roles/RoleListPage.vue"),
        meta: { title: "角色权限", permission: "iam:role:list" },
      },
      {
        path: "iam/menus",
        name: "iam-menus",
        component: () => import("@/features/iam/menus/MenuListPage.vue"),
        meta: { title: "菜单管理", permission: "iam:menu:list" },
      },
      {
        path: "iam/depts",
        name: "iam-depts",
        component: () => import("@/features/iam/depts/DeptListPage.vue"),
        meta: { title: "部门架构", permission: "iam:dept:list" },
      },
      {
        path: "platform/notices",
        name: "platform-notices",
        component: () => import("@/features/platform/notices/NoticeListPage.vue"),
        meta: { title: "公告管理", permission: "platform:notice:list" },
      },
      {
        path: "platform/configs",
        name: "platform-configs",
        component: () => import("@/features/platform/configs/ConfigListPage.vue"),
        meta: { title: "参数配置", permission: "platform:config:list" },
      },
      {
        path: "platform/dicts",
        name: "platform-dicts",
        component: () => import("@/features/platform/dicts/DictListPage.vue"),
        meta: { title: "数据字典", permission: "platform:dict:list" },
      },
      {
        path: "platform/files",
        name: "platform-files",
        component: () => import("@/features/platform/files/FileListPage.vue"),
        meta: { title: "文件存储", permission: "platform:file:list" },
      },
      {
        path: "audit/operations",
        name: "audit-operations",
        component: () => import("@/features/platform/audit/AuditLogPage.vue"),
        meta: { title: "操作日志", permission: "platform:audit:list" },
      },
      {
        path: "audit/logins",
        name: "audit-logins",
        component: () => import("@/features/iam/audit/LoginLogPage.vue"),
        meta: { title: "登录记录", permission: "iam:loginlog:list" },
      },
      {
        path: "audit/online",
        name: "audit-online",
        component: () => import("@/features/iam/online/OnlineSessionPage.vue"),
        meta: { title: "在线会话", permission: "iam:online:list" },
      },
      {
        path: "audit/runtime",
        name: "audit-runtime",
        component: () => import("@/features/platform/monitor/RuntimeMonitorPage.vue"),
        meta: { title: "运行概览", permission: "platform:monitor:view" },
      },
    ],
  },
  {
    path: "/:pathMatch(.*)*",
    redirect: "/dashboard",
  },
];

export const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public) {
    if (to.path === "/login" && auth.isAuthenticated) {
      return "/dashboard";
    }
    return true;
  }

  if (!auth.isAuthenticated) {
    return { path: "/login", query: { redirect: to.fullPath } };
  }

  if (!auth.user) {
    try {
      await auth.fetchProfile();
    } catch {
      if (!auth.isAuthenticated) {
        return { path: "/login", query: { redirect: to.fullPath } };
      }
      // Transient backend/network error: keep valid token and avoid login redirect loop
      return true;
    }
  }

  const requiredPerm = to.meta.permission as string | undefined;
  if (requiredPerm && !auth.hasPermission(requiredPerm)) {
    return "/dashboard";
  }

  return true;
});

router.afterEach((to) => {
  document.title =
    typeof to.meta.title === "string" ? `${to.meta.title} · Lume` : "Lume · 光屿工作台";
});
