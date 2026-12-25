# `tmx` 全量功能盘点清单与 Lume 产品化重构设计文档

> **源系统审计对象**：[tmx](file:///F:/_personal/_projects/tmx)（后端）与 [tmx-vue](file:///F:/_personal/_projects/tmx-vue)（前端）  
> **目标产品仓库**：[lume](file:///F:/_personal/_projects/lume)（单仓库管理，`lume-server/` 与 `lume-web/` 目录完全分离、独立构建部署）  
> **文档用途**：完整梳理旧系统所有功能，逐项明确「迁移重写 / 延后扩展 / 彻底舍弃」决策，并沉淀为 Lume 前后端从 0 搭建的统一设计基线。

---

## 一、重构定位与核心原则

1. **功能传承，代码归零**：以旧 `tmx` 的真实业务能力为需求清单，但绝不直接拷贝历史代码或模板结构；所有保留功能均按现代工程标准从 0 重新设计与实现。
2. **单仓管理，物理隔离**：`lume-server/` 与 `lume-web/` 各自拥有独立依赖、构建工具、测试命令、Dockerfile 与 CI 流水线；根目录不混入业务构建配置。
3. **淘汰过时与臃肿技术**：
   - 后端弃用 Swagger UI、WAR 打包、全接口强制加解密、38 模块过度拆分、多套数据库手工 SQL、重叠 ORM/工具包；采用 **Java 21 + Spring Boot 4 + PostgreSQL 17 + Flyway + Sa-Token + MyBatis-Plus + OpenAPI 3.1 / Scalar + ArchUnit**。
   - 前端弃用传统深色重侧栏、TagsView 多标签、Element + VXE 双表格、Sass + UnoCSS 混用及 36 份覆写样式、巨型 Axios 拦截器；采用 **Vue 3.5 + Vite 8 + Tailwind CSS v4 + Reka UI (shadcn-vue 风格) + TanStack Query/Table + Pinia + openapi-fetch + Zod + Lucide Icons**。
4. **严控依赖治理**：后端所有三方版本统一由父 `pom.xml` 管理；前端保持极简、无重复功能的依赖集合。

---

## 二、`tmx` 全量功能全景盘点清单（12 大功能域）

通过对 `tmx` 全部 51 个 Controller、25+ 张核心表、25 个公共子模块以及 `tmx-vue` 全部 50+ 个视图页面的完整扫描，旧系统功能可分为以下 **12 大域**：

### 域 1：身份认证与账号中心
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F01-01 | 账号密码登录 / 退出 | `/auth/login`、`/auth/logout` | `views/login.vue` | 校验用户名密码、发放 Token、登录失败计数锁定、退出清理会话 |
| F01-02 | 图形 / 短信 / 邮箱验证码 | `/auth/code`、`/resource/sms/code`、`/resource/email/code` | `views/login.vue` | 登录数学/字符验证码、手机与邮箱验证码发送 |
| F01-03 | 用户自助注册 | `/auth/register` | `views/register.vue` | 受系统参数开关控制的外部注册入口 |
| F01-04 | 第三方 OAuth 登录与解绑 | `/auth/binding/{source}`、`/auth/social/callback`、`/auth/unlock/{socialId}`、`/system/social` | `profile/thirdParty.vue`、`SocialCallback` | JustAuth 接入多平台绑定与解绑 |
| F01-05 | 个人中心（资料/头像/改密） | `/system/user/profile` | `views/system/user/profile/` | 修改昵称/邮箱/手机、上传裁剪头像、修改登录密码 |
| F01-06 | 个人在线设备管理 | `/monitor/online`（`GET` / `DELETE /myself/{tokenId}`） | `profile/onlineDevice.vue` | 查看当前账号的活跃登录终端并自助踢下线 |
| F01-07 | 多客户端接入管理 | `/system/client` | `views/system/client/` | 管理 Web/App/小程序等 `clientId`、授权模式与 Token 超时策略 |

### 域 2：用户与组织架构
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F02-01 | 用户基础管理（CRUD） | `/system/user` | `views/system/user/index.vue` | 分页检索、按部门树过滤、新增/编辑/批量删除、状态启停、查看详情 |
| F02-02 | 用户密码重置与解锁 | `/system/user/resetPwd`、`/system/user/unlock/{userId}` | `views/system/user/index.vue` | 管理员重置用户密码、解除连续输错密码锁定 |
| F02-03 | 用户角色分配 | `/system/user/authRole` | `views/system/user/authRole.vue` | 为指定用户批量绑定/调整角色 |
| F02-04 | 用户 Excel 导入导出 | `/system/user/export`、`/importData`、`/importTemplate` | `views/system/user/index.vue` | 下载导入模板、批量导入（支持覆盖更新）、条件导出 Excel |
| F02-05 | 部门树管理 | `/system/dept` | `views/system/dept/index.vue` | 树形列表、新增/编辑/删除、排除自身及子节点的父级选择 |
| F02-06 | 岗位管理 | `/system/post` | `views/system/post/index.vue` | 岗位 CRUD、状态切换、导出与部门关联 |

### 域 3：角色与权限控制（RBAC + 数据权限）
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F03-01 | 角色管理（CRUD & 导出） | `/system/role` | `views/system/role/index.vue` | 角色分页、新增/编辑/删除、启停状态、导出 |
| F03-02 | 角色菜单与按钮授权 | `/system/role/permission`、`/system/menu/roleMenuTreeselect/{roleId}` | `views/system/role/index.vue` | 按菜单树勾选分配目录、页面与按钮权限标识 |
| F03-03 | 角色数据权限范围 | `/system/role/deptTree/{roleId}` | `views/system/role/index.vue` | 配置全部 / 自定义部门 / 本部门 / 本部门及以下 / 仅本人数据范围 |
| F03-04 | 角色成员双向分配 | `/system/role/authUser/*` | `role/authUser.vue`、`selectUser.vue` | 查看角色已分配/未分配用户、批量授权与取消授权 |
| F03-05 | 菜单管理与动态路由 | `/system/menu`、`/system/menu/getRouters` | `views/system/menu/index.vue` | 树形菜单 CRUD、级联删除、按当前用户权限下发前端动态路由 |

### 域 4：系统配置与数据字典
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F04-01 | 系统参数配置 | `/system/config` | `views/system/config/index.vue` | 键值对参数 CRUD、按 Key 读取、缓存刷新、导出 |
| F04-02 | 字典类型管理 | `/system/dict/type` | `views/system/dict/index.vue` | 字典分类 CRUD、缓存刷新、下拉选项、导出 |
| F04-03 | 字典数据项管理 | `/system/dict/data` | `views/system/dict/index.vue` | 字典项 CRUD、按类型编码查询（供前端标签与下拉渲染）、导出 |

### 域 5：公告与实时消息推送
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F05-01 | 通知公告管理 | `/system/notice` | `views/system/notice/index.vue` | 公告 CRUD、富文本/正文编辑、状态发布 |
| F05-02 | 站内消息盒子 | `/resource/message/box` | `layout/components/notice/` | 拉取个人消息列表、区分未读/已读、全部已读 |
| F05-03 | 实时消息推送 | `/resource/message`（SSE / WebSocket） | `src/utils/push.ts` | 服务端向在线用户推送实时通知与心跳保活 |

### 域 6：文件管理与对象存储
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F06-01 | 文件资源管理 | `/resource/oss` | `views/system/oss/index.vue` | 文件分页查询、按 ID 批量查、上传、下载、删除、预览开关 |
| F06-02 | 多云存储配置 | `/resource/oss/config` | `views/system/oss/config.vue` | 动态配置 MinIO / 阿里云 / 腾讯云 / 七牛云等存储源并切换默认配置 |

### 域 7：审计日志与系统运维监控
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F07-01 | 操作审计日志 | `/monitor/operlog` | `views/monitor/operlog/` | 记录写接口入参/耗时/状态/异常，支持检索、详情查看、删除、清空、导出 |
| F07-02 | 登录审计日志 | `/monitor/loginInfo` | `views/monitor/logininfo/` | 记录登录 IP/UA/成败原因，支持检索、解锁账号、删除、清空、导出 |
| F07-03 | 在线用户监控与强退 | `/monitor/online` | `views/monitor/online/` | 查询全站活跃会话，支持管理员强制踢人下线 |
| F07-04 | Redis 缓存监控 | `/monitor/cache` | `views/monitor/cache/` | 展示 Redis 基本运行信息、Key 数量与命令耗时统计 |
| F07-05 | 服务健康监控入口 | `tmx-monitor-admin`（独立服务） | `views/monitor/admin/` | 外嵌 Spring Boot Admin 界面 |

### 域 8：工作流引擎（`tmx-workflow`）
| 编号 | 功能项 | 旧后端入口 | 旧前端入口 | 能力说明 |
| :--- | :--- | :--- | :--- | :--- |
| F08-01 | 流程分类与 SpEL 表达式 | `/workflow/category`、`/workflow/spel` | `views/workflow/category/`、`spel/` | 流程分类树、动态办理人/条件表达式管理 |
| F08-02 | 流程定义与设计器 | `/workflow/definition` | `views/workflow/processDefinition/` | WarmFlow 可视化设计、发布/挂起/导入导出 |
| F08-03 | 流程实例与任务中心 | `/workflow/instance`、`/workflow/task` | `views/workflow/processInstance/`、`task/` | 我的发起、待办/已办/抄送、审批/驳回/转办/委派/加签（含 LiteFlow 编排） |
| F08-04 | 请假演示业务 | `/workflow/leave` | `views/workflow/leave/` | 绑定工作流的演示表单 |

### 域 9：分布式任务调度（`tmx-job` + `tmx-snailjob-server`）
- 接入 SnailJob 分布式调度中心，内置广播、静态分片、MapReduce 与对账演示任务；前端通过 `views/monitor/snailjob/` 嵌入外部控制台。

### 域 10：AI 与 MCP 能力（`tmx-ai` + `tmx-common-mcp` + `tmx-snailai-server`）
- `SnailAiController` 仅含 1 个用户同步注册接口，重度依赖外置 `snailai-server`；`tmx-common-mcp` 提供 Spring AI MCP Server/Client 自动装配；前端包含 `views/ai/chat/` 与 `views/monitor/snailai/` 嵌入入口。

### 域 11：开发期工具与框架演示（`tmx-gen` + `tmx-demo`）
- **代码生成器（`tmx-gen`）**：导入数据库表结构、配置字段属性与生成选项、在线预览与打包下载前后端代码（12 个接口 + 5 个前端视图）。
- **框架演示（`tmx-demo`）**：21 个演示 Controller（单表 CRUD、树表、批处理、Excel、Redis 缓存/锁/发布订阅/限流/队列、Sa-Token、短信、邮件、加解密、脱敏、国际化、WebSocket、ES、MQTT、MCP、Swagger 演示）。

### 域 12：底层基础设施能力（`tmx-common-*`）
- 涵盖 25 个细碎公共模块：核心响应、异常、MyBatis-Plus 扩展、多数据源、Redis/Redisson、Sa-Token、加密、脱敏、翻译、Excel、OSS、消息推送、日志、邮件、短信、社交登录、LiteFlow、ES、MQTT、MCP、SpringDoc 等。

---

## 三、Lume 功能迁移决策矩阵

将旧 `tmx` 全部功能按「产品核心价值」与「架构整洁度」划分为 4 个层级：

| 级别 | 含义 | 包含功能 | Lume 中的重构演进方式 |
| :--- | :--- | :--- | :--- |
| **P0（首批核心）** | 产品运行必需的最小完备底座 | • 账号登录/退出/防爆破锁定/个人资料与改密<br>• 用户 / 角色 / 菜单与动态路由 / 部门树<br>• 系统参数 / 数据字典（类型+字典项）<br>• 平台公告 / 站内消息 + SSE 实时推送<br>• 文件上传/下载/删除（Local + S3 兼容）<br>• 操作审计日志 / 登录审计日志 | 全部从 0 按 DDD-Lite 与 Lume Design System 重写：<br>1. 枚举状态改可读字符串（`ACTIVE` / `DISABLED`）<br>2. 统一 RESTful `/api/v1/{domain}/{resource}` 与语义化 HTTP 状态码<br>3. 推送收敛为纯 **SSE**，去除双栈负担<br>4. 存储收敛为配置驱动的 **Local / S3** 统一接口 |
| **P1（第二批完善）** | 高频实用增强能力，首批跑通后迭代补齐 | • 在线用户列表与强退（管理员 & 个人设备）<br>• 可开关的图形验证码（生产默认开、开发默认关）<br>• 角色成员双向分配页 & 数据权限拦截器<br>• 用户/日志标准 CSV 或 Excel 导入导出<br>• 账号解锁接口 & 自助注册开关<br>• 精简版缓存/运行概览（基于 Actuator + Redis Info） | 按统一模块规范增量加入 `lume-iam` 与 `lume-platform`，不破坏现有分层与依赖约束 |
| **P2（独立可选扩展）** | 仅特定业务形态需要，独立模块化按需挂载 | • 原生 AI / RAG / MCP 模块（`lume-ai`，基于 Spring AI 2.0，抛弃外挂 `snailai-server`）<br>• 岗位管理、多客户端管理、第三方 OAuth 登录<br>• 轻量审批流（仅在明确做 OA 类产品时独立引入） | 绝不写死进核心表与启动依赖；需要时作为独立 Maven 模块与独立前端 Feature 拔插 |
| **DROP（彻底舍弃）** | 零产品价值、历史遗留或过时技术 | • `tmx-demo` 全部 21 个演示控制器与演示表<br>• `tmx-workflow` 请假示例与 LiteFlow 强捆绑<br>• `tmx-gen` 代码生成器（绝不进生产应用）<br>• `tmx-job` / `snailjob-server` / `monitor-admin`<br>• Swagger UI、WAR 打包、全接口强制 RSA+AES<br>• ES / MQTT / 4 数据库 16 份手工 SQL<br>• 前端 `TagsView`、`vxe-table`、`animate.css`、36 份覆写 SCSS | 从设计源头彻底移除，保证代码库长期轻盈 |

---

## 四、Lume 后端架构与接口设计（`lume-server`）

### 1. 模块边界与依赖守护

```mermaid
flowchart TB
    Boot["lume-bootstrap<br/>纯启动壳 / 环境配置 / Flyway 迁移 / ArchUnit 测试"]
    IAM["lume-iam<br/>认证 / 用户 / 角色 / 菜单 / 部门 / 登录日志"]
    Platform["lume-platform<br/>参数 / 字典 / 公告 / 站内信与 SSE / 文件 / 操作审计"]
    FW["lume-framework<br/>core / web / security / persistence / storage / realtime / audit / openapi"]

    Boot --> IAM
    Boot --> Platform
    IAM --> FW
    Platform --> FW
    Platform -. 仅允许依赖 io.lume.iam.api .-> IAM
```

**强制架构规范（由 ArchUnit 单元测试自动校验）**：
1. 跨模块只能通过 `*.api` 门面接口或 Spring `ApplicationEvent` 通信（例如 `AuditLogAspect` 发 `AuditEvent`，`lume-platform` 异步消费入库）。
2. `*.web`（Controller）只允许调用 `*.application`，严禁直接注入 Mapper/PO。
3. 禁止 `@Autowired` 字段注入，统一使用构造器注入；DTO/VO/Event 优先使用 Java 21 `record`。
4. 禁止提交任何明文生产密钥；开发环境通过 `/docs` 提供 **Scalar API Reference**，生产环境关闭 OpenAPI 暴露。

### 2. PostgreSQL 17 核心数据模型（Flyway 版本管理）

| 迁移版本 | 表名 | 所属域 | 设计要点（相对旧 `tmx` 的优化） |
| :--- | :--- | :--- | :--- |
| `V1.0.0` | `iam_dept`、`iam_user`、`iam_role`、`iam_menu`、`iam_user_role`、`iam_role_menu`、`iam_login_log` | `lume-iam` | 统一 `TIMESTAMPTZ`、`BOOLEAN deleted` 软删除、条件唯一索引（`WHERE deleted = FALSE`）、可读状态枚举，去除无用历史冗余列 |
| `V1.0.1` | `plt_config`、`plt_dict_type`、`plt_dict_item`、`plt_notice`、`plt_message`、`plt_file`、`plt_audit_log` | `lume-platform` | `plt_dict_item` 增加 `tone` 语义色标供前端直接渲染；`plt_notice` 增加 `pinned` 置顶与 `category` 分类；`plt_audit_log` 记录 `trace_id` 与耗时 |
| `V1.0.2` | 默认种子数据 | 全局 | 初始化组织、角色、14 项核心菜单、基础参数/字典与欢迎公告；超级管理员 `admin` 由幂等引导器生成 BCrypt 密码哈希 |

### 3. P0 核心 API 端点规划总表

| 域 | 路径前缀 | 核心端点 | 权限策略 |
| :--- | :--- | :--- | :--- |
| **Auth** | `/api/v1/auth` | `POST /login`、`POST /logout`、`GET /me`、`PUT /profile`、`PUT /password` | `/login` 公开，其余需登录 |
| **Users** | `/api/v1/iam/users` | `GET` 分页、`POST` 新增、`PUT /{id}` 编辑、`DELETE /{id}` 删除、`PUT /{id}/password` 重置密码 | `iam:user:{list,create,update,delete}` |
| **Roles** | `/api/v1/iam/roles` | `GET` 分页、`GET /all` 下拉、`POST` 新增、`PUT /{id}` 编辑、`DELETE /{id}` 删除 | `iam:role:{list,create,update,delete}` |
| **Menus** | `/api/v1/iam/menus` | `GET /tree` 菜单树、`POST` 新增、`PUT /{id}` 编辑、`DELETE /{id}` 删除 | `iam:menu:{list,create,update,delete}` |
| **Depts** | `/api/v1/iam/depts` | `GET /tree` 部门树、`POST` 新增、`PUT /{id}` 编辑、`DELETE /{id}` 删除 | `iam:dept:{list,create,update,delete}` |
| **LoginLogs** | `/api/v1/iam/login-logs` | `GET` 分页检索 | `iam:loginlog:list` |
| **Configs** | `/api/v1/platform/configs` | `GET` 分页、`GET /by-key/{key}`、`POST`、`PUT /{id}`、`DELETE /{id}` | `platform:config:*` |
| **Dicts** | `/api/v1/platform/dicts` | `GET /types`、`POST /types`、`PUT /types/{id}`、`DELETE /types/{id}`、`GET /{code}/items`、`POST /items`、`PUT /items/{id}`、`DELETE /items/{id}` | `platform:dict:*`（按编码读取登录即可） |
| **Notices** | `/api/v1/platform/notices` | `GET` 分页、`GET /published`（工作台卡片）、`POST`、`PUT /{id}`、`DELETE /{id}` | `platform:notice:*`（`/published` 登录即可） |
| **Messages** | `/api/v1/platform/messages` | `GET` 我的消息、`GET /unread-count`、`PUT /{id}/read`、`PUT /read-all`、`GET /stream`（SSE） | 登录即可 |
| **Files** | `/api/v1/platform/files` | `GET` 分页、`POST /upload`、`GET /{id}/download`、`GET /raw/**`、`DELETE /{id}` | `platform:file:*` |
| **AuditLogs** | `/api/v1/platform/audit-logs` | `GET` 分页检索 | `platform:audit:list` |

---

## 五、Lume 前端信息架构与视觉设计（`lume-web`）

### 1. 信息架构与导航层次

摒弃传统深色大侧栏与 `TagsView` 多标签条，采用 **「顶部悬浮胶囊一级导航 + 按需出现的透明二级细侧栏」**：

- **顶部居中悬浮胶囊（4 大一级域）**：
  1. `工作台`（单页，全宽展示，无左侧边栏）
  2. `组织与权限`（展开左细侧栏：成员管理 · 角色权限 · 菜单管理 · 部门架构）
  3. `平台配置`（展开左细侧栏：公告管理 · 参数配置 · 数据字典 · 文件存储）
  4. `审计中心`（展开左细侧栏：操作日志 · 登录记录）
- **右上角 4 枚精致圆形玻璃工具按钮**：
  - `Cmd + K` 全局快捷跳转面板
  - 主题色 & 浅色/暗黑切换弹层（暖香槟金 `#B89356` 默认 / 极简石墨 `#18181B` / 雾霭青 `#0D9488`）
  - 站内消息铃铛（带未读红点、实时接收 SSE 推送、一键全部已读）
  - 用户头像下拉菜单（个人资料与改密、退出登录）

### 2. Lume Design System 视觉规范

- **画布背景**：低饱和径向弥散光斑（浅色：暖米底 + 香槟/微青/淡紫柔光；暗黑：深曜石底 + 微暖金柔光）。
- **卡片表面**：半透明磨砂玻璃（`backdrop-blur-md`、`rounded-2xl`、1px 极细半透明边框、柔和阴影）。
- **表单与列表交互范式**：
  - 列表页统一由 `PageHeader` + `DataTable`（单行轻筛选 + 状态胶囊 + 分页 + 骨架屏）+ `FormSheet`（右侧滑出抽屉表单）组成，单页代码控制在 **150~220 行**。
  - 全站统一 **Lucide Icons** 细线图标。
- **工作台（Dashboard）内容设计**：
  - 顶部玻璃欢迎卡（个性化问候 + 当前角色/最近登录时间 + 快捷入口按钮）；
  - 中部核心概览指标卡（活跃成员、角色数、已发布公告、今日审计事件等）；
  - 下部左右两栏：最新置顶公告卡片（支持翻页与抽屉看正文）+ 最近操作动态流。

### 3. 前端工程分层（Feature-Sliced 领域聚合）

```text
lume-web/src/
├── app/          # 启动入口、路由与动态权限守卫、Pinia/Vue Query Provider
├── layouts/      # AppShell（弥散画布+胶囊顶栏+按需细侧栏）、AuthLayout
├── shared/       # OpenAPI 自动生成类型与 fetch 客户端、设计系统 UI 原子组件、Composables、Tokens
└── features/     # 高内聚业务域：auth / dashboard / iam / platform（各自闭环 api、queries、pages、sheets）
```

**端到端契约同步流程**：后端变更接口 → 刷新 OpenAPI 3.1 JSON → 前端执行 `pnpm api:gen` 自动更新 `src/shared/api/schema.d.ts` → `vue-tsc` 在编译期即刻发现任何字段不匹配。

---

## 六、分阶段实施与验收计划

| 阶段 | 范围 | 验收标准 |
| :--- | :--- | :--- |
| **阶段 1（后端闭环）** | 补齐 `lume-iam` Controller + 实现 `lume-platform` 6 大能力 + 编写 ArchUnit 与核心单测 | `.\mvnw.cmd test` 全模块编译、架构测试与单元测试全绿；`/v3/api-docs` 与 `/docs`（Scalar）规范输出 |
| **阶段 2（前端底座与壳层）** | 初始化 `lume-web` 精简依赖、Tailwind v4 Design Tokens、磨砂玻璃原子组件、`AppShell`、认证页与工作台 | 浅色/暗黑与 3 套主题无缝切换；`pnpm check` 全绿 |
| **阶段 3（前端业务闭环）** | 落地 `iam` 4 页、`platform` 5 页、个人中心、SSE 实时消息铃铛、`Cmd+K` 命令面板 | 所有 P0 页面联调契约完整、单页代码简洁规范、`pnpm check` 全绿 |
| **阶段 4（P1 增量扩展）** | 按需补齐：在线用户强退、图形验证码开关、Excel 导入导出、角色双向授权、数据权限拦截器 | 增量提交，保持架构边界测试持续通过 |
