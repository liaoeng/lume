-- Default Full Seed Data for Lume
-- Default Admin: admin / Lume@2026 (initialized idempotently by DefaultAdminBootstrap)

INSERT INTO iam_dept (id, parent_id, ancestors, name, sort_order, leader, status)
VALUES (1, 0, '0', 'Lume 总部', 0, 'Administrator', 'ACTIVE'),
       (2, 1, '0,1', '产品研发部', 1, 'Tech Lead', 'ACTIVE'),
       (3, 1, '0,1', '运营支持部', 2, 'Ops Lead', 'ACTIVE');

INSERT INTO iam_role (id, code, name, data_scope, sort_order, status, description)
VALUES (1, 'SUPER_ADMIN', '超级管理员', 'ALL', 0, 'ACTIVE', '拥有系统全部权限'),
       (2, 'MEMBER', '普通成员', 'SELF', 1, 'ACTIVE', '标准工作台访问权限');

-- Navigation directories, pages, and button-level RBAC permission nodes
INSERT INTO iam_menu (id, parent_id, type, title, path, component, permission, icon, sort_order, visible, status)
VALUES (100, 0, 'MENU', '工作台', '/dashboard', 'dashboard/DashboardPage', 'dashboard:view', 'LayoutDashboard', 1, TRUE, 'ACTIVE'),

       -- 组织与权限
       (200, 0, 'DIRECTORY', '组织与权限', '/iam', NULL, NULL, 'Users', 2, TRUE, 'ACTIVE'),
       (201, 200, 'MENU', '成员管理', '/iam/users', 'iam/users/UserListPage', 'iam:user:list', 'UserCog', 1, TRUE, 'ACTIVE'),
       (2011, 201, 'BUTTON', '新增成员', NULL, NULL, 'iam:user:create', NULL, 1, FALSE, 'ACTIVE'),
       (2012, 201, 'BUTTON', '编辑成员', NULL, NULL, 'iam:user:update', NULL, 2, FALSE, 'ACTIVE'),
       (2013, 201, 'BUTTON', '删除成员', NULL, NULL, 'iam:user:delete', NULL, 3, FALSE, 'ACTIVE'),

       (202, 200, 'MENU', '角色权限', '/iam/roles', 'iam/roles/RoleListPage', 'iam:role:list', 'ShieldCheck', 2, TRUE, 'ACTIVE'),
       (2021, 202, 'BUTTON', '新增角色', NULL, NULL, 'iam:role:create', NULL, 1, FALSE, 'ACTIVE'),
       (2022, 202, 'BUTTON', '编辑角色', NULL, NULL, 'iam:role:update', NULL, 2, FALSE, 'ACTIVE'),
       (2023, 202, 'BUTTON', '删除角色', NULL, NULL, 'iam:role:delete', NULL, 3, FALSE, 'ACTIVE'),

       (203, 200, 'MENU', '菜单管理', '/iam/menus', 'iam/menus/MenuListPage', 'iam:menu:list', 'ListTree', 3, TRUE, 'ACTIVE'),
       (2031, 203, 'BUTTON', '新增菜单', NULL, NULL, 'iam:menu:create', NULL, 1, FALSE, 'ACTIVE'),
       (2032, 203, 'BUTTON', '编辑菜单', NULL, NULL, 'iam:menu:update', NULL, 2, FALSE, 'ACTIVE'),
       (2033, 203, 'BUTTON', '删除菜单', NULL, NULL, 'iam:menu:delete', NULL, 3, FALSE, 'ACTIVE'),

       (204, 200, 'MENU', '部门架构', '/iam/depts', 'iam/depts/DeptListPage', 'iam:dept:list', 'Building2', 4, TRUE, 'ACTIVE'),
       (2041, 204, 'BUTTON', '新增部门', NULL, NULL, 'iam:dept:create', NULL, 1, FALSE, 'ACTIVE'),
       (2042, 204, 'BUTTON', '编辑部门', NULL, NULL, 'iam:dept:update', NULL, 2, FALSE, 'ACTIVE'),
       (2043, 204, 'BUTTON', '删除部门', NULL, NULL, 'iam:dept:delete', NULL, 3, FALSE, 'ACTIVE'),

       -- 平台配置
       (300, 0, 'DIRECTORY', '平台配置', '/platform', NULL, NULL, 'SlidersHorizontal', 3, TRUE, 'ACTIVE'),
       (301, 300, 'MENU', '公告管理', '/platform/notices', 'platform/notices/NoticeListPage', 'platform:notice:list', 'Megaphone', 1, TRUE, 'ACTIVE'),
       (3011, 301, 'BUTTON', '发布公告', NULL, NULL, 'platform:notice:create', NULL, 1, FALSE, 'ACTIVE'),
       (3012, 301, 'BUTTON', '编辑公告', NULL, NULL, 'platform:notice:update', NULL, 2, FALSE, 'ACTIVE'),
       (3013, 301, 'BUTTON', '删除公告', NULL, NULL, 'platform:notice:delete', NULL, 3, FALSE, 'ACTIVE'),

       (302, 300, 'MENU', '参数配置', '/platform/configs', 'platform/configs/ConfigListPage', 'platform:config:list', 'Settings2', 2, TRUE, 'ACTIVE'),
       (3021, 302, 'BUTTON', '新增参数', NULL, NULL, 'platform:config:create', NULL, 1, FALSE, 'ACTIVE'),
       (3022, 302, 'BUTTON', '编辑参数', NULL, NULL, 'platform:config:update', NULL, 2, FALSE, 'ACTIVE'),
       (3023, 302, 'BUTTON', '删除参数', NULL, NULL, 'platform:config:delete', NULL, 3, FALSE, 'ACTIVE'),

       (303, 300, 'MENU', '数据字典', '/platform/dicts', 'platform/dicts/DictListPage', 'platform:dict:list', 'BookOpen', 3, TRUE, 'ACTIVE'),
       (3031, 303, 'BUTTON', '新增字典', NULL, NULL, 'platform:dict:create', NULL, 1, FALSE, 'ACTIVE'),
       (3032, 303, 'BUTTON', '编辑字典', NULL, NULL, 'platform:dict:update', NULL, 2, FALSE, 'ACTIVE'),
       (3033, 303, 'BUTTON', '删除字典', NULL, NULL, 'platform:dict:delete', NULL, 3, FALSE, 'ACTIVE'),

       (304, 300, 'MENU', '文件存储', '/platform/files', 'platform/files/FileListPage', 'platform:file:list', 'FolderArchive', 4, TRUE, 'ACTIVE'),
       (3041, 304, 'BUTTON', '上传文件', NULL, NULL, 'platform:file:upload', NULL, 1, FALSE, 'ACTIVE'),
       (3042, 304, 'BUTTON', '删除文件', NULL, NULL, 'platform:file:delete', NULL, 2, FALSE, 'ACTIVE'),

       -- 审计中心
       (400, 0, 'DIRECTORY', '审计中心', '/audit', NULL, NULL, 'Activity', 4, TRUE, 'ACTIVE'),
       (401, 400, 'MENU', '操作日志', '/audit/operations', 'platform/audit/AuditLogPage', 'platform:audit:list', 'FileClock', 1, TRUE, 'ACTIVE'),
       (402, 400, 'MENU', '登录记录', '/audit/logins', 'iam/audit/LoginLogPage', 'iam:loginlog:list', 'KeyRound', 2, TRUE, 'ACTIVE'),
       (403, 400, 'MENU', '在线会话', '/audit/online', 'iam/online/OnlineSessionPage', 'iam:online:list', 'MonitorSmartphone', 3, TRUE, 'ACTIVE'),
       (4031, 403, 'BUTTON', '强退会话', NULL, NULL, 'iam:online:kick', NULL, 1, FALSE, 'ACTIVE'),
       (404, 400, 'MENU', '运行概览', '/audit/runtime', 'platform/monitor/RuntimeMonitorPage', 'platform:monitor:view', 'Cpu', 4, TRUE, 'ACTIVE');

-- Default MEMBER role (id=2) can access Dashboard
INSERT INTO iam_role_menu (role_id, menu_id)
VALUES (2, 100);

INSERT INTO plt_config (id, config_key, config_value, name, built_in, description)
VALUES (1, 'site.name', 'Lume', '站点名称', TRUE, '全局品牌名称'),
       (2, 'site.theme.default', 'champagne', '默认配色主题', TRUE, 'champagne / graphite / teal'),
       (3, 'auth.register.enabled', 'false', '开放自助注册', TRUE, '是否允许外部自助注册账号');

INSERT INTO plt_dict_type (id, code, name, status, description)
VALUES (1, 'common_status', '通用状态', 'ACTIVE', '启用/停用状态'),
       (2, 'notice_category', '公告类型', 'ACTIVE', '平台公告分类');

INSERT INTO plt_dict_item (id, dict_code, label, value, tone, sort_order, status)
VALUES (1, 'common_status', '正常', 'ACTIVE', 'success', 1, 'ACTIVE'),
       (2, 'common_status', '停用', 'DISABLED', 'muted', 2, 'ACTIVE'),
       (3, 'notice_category', '平台公告', 'ANNOUNCEMENT', 'primary', 1, 'ACTIVE'),
       (4, 'notice_category', '版本更新', 'RELEASE', 'success', 2, 'ACTIVE'),
       (5, 'notice_category', '维护通知', 'MAINTENANCE', 'warning', 3, 'ACTIVE');

INSERT INTO plt_notice (id, title, category, content, pinned, status, published_at)
VALUES (1, '欢迎来到 Lume 1.0 全新工作台', 'RELEASE', 'Lume 已完成前后端分离架构升级，采用 Java 21 + Spring Boot 4 与 Vue 3 + Tailwind v4 打造，祝使用愉快。', TRUE, 'PUBLISHED', CURRENT_TIMESTAMP);
