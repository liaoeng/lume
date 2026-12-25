# Lume（光屿）

**Lume（光屿）** 是一款从零设计的现代全栈企业级基础平台，采用「**单仓管理、前后端物理隔离、契约驱动**」的工程结构，聚焦清晰的模块化单体架构、极简轻量依赖与暖光玻璃拟态（Lume Design System）体验。

---

## 一、技术栈全景

| 维度 | 选型 | 说明 |
| :--- | :--- | :--- |
| **后端核心** | Java 21 · Spring Boot 4.1 · Virtual Threads | 虚拟线程、Java 21 `record` DTO/Event、构造器注入 |
| **持久层与迁移** | PostgreSQL 17 · MyBatis-Plus 3.5 · Flyway 12 | `TIMESTAMPTZ`、布尔软删除、条件唯一索引、全量基线脚本 |
| **认证与权限** | Sa-Token 1.45 · BCrypt · RBAC + 5 级 DataScope | 细粒度菜单/按钮权限、自定义部门数据范围、在线会话与防爆破锁定 |
| **文档与存储** | OpenAPI 3.1 · Scalar · Local / AWS S3 SDK | 开发环境 `/docs` 现代文档界面（移除 Swagger UI）；配置切换 Local/S3/MinIO |
| **实时与审计** | 纯 Server-Sent Events (`SseHub`) · AOP `AuditEvent` | 去除 WebSocket 双栈负担；异步操作日志与 `X-Trace-Id` 链路追踪 |
| **前端核心** | Vue 3.5 · TypeScript 5.9 · Vite 6 · Pinia 3 | Feature-Sliced 领域聚合、路由级代码分割 |
| **UI 与数据层** | Tailwind CSS v4 · Reka UI · TanStack Query & Table · Zod | CSS Variables 主题系统、无头可访问组件、服务端状态缓存 |
| **契约与质量门禁** | `openapi-fetch` · `openapi-typescript` · ArchUnit · Oxc (`oxlint`/`oxfmt`) · Vitest | 端到端类型强校验、架构边界自动守护、GitHub Actions 双 CI |

---

## 二、仓库目录结构

`lume-server` 与 `lume-web` 拥有完全独立的依赖树、构建工具、测试命令、`Dockerfile` 与 CI 流水线，仅通过 **OpenAPI 3.1 Schema** 保持端到端类型契约同步。

```text
lume/
├── lume-server/                      # 独立 Java 后端工程（多模块 Maven）
│   ├── lume-framework/               # 共享底座：core / web / security / persistence / storage / realtime / audit / openapi
│   ├── lume-iam/                     # 身份与组织域：认证 / 验证码 / 在线会话 / 成员 / 角色 / 菜单 / 部门 / 登录日志
│   ├── lume-platform/                # 平台能力域：参数 / 字典 / 公告 / 站内信与 SSE / 文件存储 / 操作审计 / 工作台 / 运行监控
│   ├── lume-bootstrap/               # 纯启动壳：环境配置 / Flyway 全量 SQL / ArchUnit 架构边界测试
│   └── Dockerfile                    # 多阶段构建（Temurin 21 JRE + ZGC）
├── lume-web/                         # 独立 Vue 前端工程（pnpm）
│   ├── src/
│   │   ├── app/                      # 启动入口、路由与权限守卫、Pinia & Vue Query 装配
│   │   ├── layouts/                  # AppShell（弥散画布 + 顶部悬浮胶囊 + 按需细侧栏 + 4 枚工具按钮）、AuthLayout
│   │   ├── shared/                   # OpenAPI 契约与 fetch 客户端、Design System 原子组件、Composables、工具与主题 Token
│   │   └── features/                 # 高内聚业务域：auth / dashboard / iam / platform
│   ├── nginx.conf                    # 生产静态托管 + `/api/` 反向代理（已关闭 SSE 缓冲）
│   └── Dockerfile                    # 多阶段构建（Node 22 + Nginx 1.27）
├── deploy/                           # Docker Compose 基础设施编排（PostgreSQL 17 / Redis 7 / MinIO）
├── docs/                             # 架构设计文档与功能盘点基线
└── .github/workflows/                # server-ci.yml 与 web-ci.yml 独立流水线
```

---

## 三、系统架构设计

### 1. 后端模块化单体边界

```mermaid
flowchart TB
    Boot["lume-bootstrap<br/>纯启动壳 · 环境配置 · Flyway 全量脚本 · ArchUnit 守护"]
    IAM["lume-iam<br/>认证 · 验证码 · 在线会话 · 用户 · 角色 · 菜单 · 部门 · 登录日志"]
    Platform["lume-platform<br/>参数 · 字典 · 公告 · 站内信/SSE · 文件 · 操作审计 · 工作台 · 运行概览"]
    FW["lume-framework<br/>core · web · security · persistence · storage · realtime · audit · openapi"]

    Boot --> IAM
    Boot --> Platform
    IAM --> FW
    Platform --> FW
    Platform -. 仅允许依赖 io.lume.iam.api .-> IAM
    IAM -. 通过 RuntimeConfigProvider 端口读取配置 .-> FW
```

**架构硬性约束（由 `ArchitectureRulesTest` 在每次 `mvn test` 自动校验）**：
1. `lume-framework` 严禁依赖任何业务模块；`lume-iam` 严禁依赖 `lume-platform`。
2. `lume-platform` 仅允许依赖 `io.lume.iam.api..`（如 `IamUserFacade`），禁止触碰 `iam` 的内部服务、PO 或 Mapper。
3. 跨模块解耦通信采用三种标准方式：**门面接口**（`*.api`）、**框架级依赖倒置端口**（如 `RuntimeConfigProvider`）与 **Spring `ApplicationEvent`**（如 `@AuditLog` 发 `AuditEvent` 异步落库）。
4. 每个业务模块内部严格遵循 DDD-Lite 分层：`web.controller` → `application` → `infrastructure.persistence.{mapper,po}`，Controller 严禁直接访问持久化层。
5. 全项目禁止 `@Autowired` 字段注入，统一使用构造器注入；DTO / VO / Event 统一使用 Java 21 `record`。

### 2. 数据库全量基线模型（PostgreSQL 17 + Flyway）

| 脚本 | 表清单 | 设计要点 |
| :--- | :--- | :--- |
| [V1.0.0__init_iam.sql](lume-server/lume-bootstrap/src/main/resources/db/migration/V1.0.0__init_iam.sql) | `iam_dept`、`iam_user`、`iam_role`、`iam_menu`、`iam_user_role`、`iam_role_menu`、`iam_role_dept`、`iam_login_log` | 64 位 Snowflake 主键、`TIMESTAMPTZ`、`BOOLEAN deleted` 软删除、条件唯一索引（`WHERE deleted = FALSE`）、可读状态枚举（`ACTIVE` / `DISABLED`） |
| [V1.0.1__init_platform.sql](lume-server/lume-bootstrap/src/main/resources/db/migration/V1.0.1__init_platform.sql) | `plt_config`、`plt_dict_type`、`plt_dict_item`、`plt_notice`、`plt_message`、`plt_file`、`plt_audit_log` | 字典项内置 `tone` 语义色标；公告支持 `pinned` 置顶与 `category` 分类；审计日志记录 `trace_id` 与耗时 |
| [V1.0.2__seed_defaults.sql](lume-server/lume-bootstrap/src/main/resources/db/migration/V1.0.2__seed_defaults.sql) | 默认全量种子数据 | 初始化组织树、角色（`SUPER_ADMIN` / `MEMBER`）、16 项导航与 24 项按钮权限节点、基础参数/字典与欢迎公告；超级管理员 `admin` 由 `DefaultAdminBootstrap` 幂等生成 BCrypt 哈希 |

### 3. 前端信息架构与 Lume Design System

- **空间布局**：摒弃传统深色重侧栏与多标签条，采用「**顶部居中悬浮胶囊一级导航 + 按需出现的透明二级细侧栏**」：
  - **工作台**：全宽无侧栏，展示欢迎玻璃卡、4 项核心 KPI、置顶公告卡片（抽屉阅读正文）与最近操作动态流。
  - **组织与权限 / 平台配置 / 审计中心**：自动展开轻量磨砂玻璃二级细侧栏，移动端自适应为横向胶囊导航。
- **右上角 4 枚圆形玻璃工具按钮**：
  1. `Cmd + K` / `Ctrl + K` 全局快捷跳转面板；
  2. 外观与主题弹层（**暖香槟金 `#B89356`** / **极简石墨 `#18181B`** / **雾霭青 `#0D9488`** + 浅色/暗黑无缝切换）；
  3. 站内消息铃铛（未读角标、SSE 实时推送通知、单条/全部已读）；
  4. 用户头像下拉菜单（个人资料、头像上传、改密、个人在线设备管理、退出登录）。
- **页面范式与契约同步**：列表页统一由 `PageHeader` + `DataTable`（250ms 防抖单行轻筛选 + 状态胶囊 + 骨架屏 + 分页）+ `FormSheet`（右侧滑出磨砂抽屉）组成；后端变更后运行 `pnpm api:gen` 同步 `schema.d.ts`，由 `vue-tsc` 在编译期拦截字段不匹配。

---

## 四、核心功能清单与 API 速查

### 1. 认证与账号中心（`/api/v1/auth`）
- **账号密码登录 / 退出**：支持连续失败次数 Redis 锁定与管理员一键解锁。
- **可开关图形验证码**：内联 SVG 算术验证码（生产默认开、开发默认关，一次性消费，支持无 Redis 降级）。
- **动态开关自助注册**：由系统参数 `auth.register.enabled` 实时控制，注册自动赋予标准 `MEMBER` 角色。
- **个人中心与在线设备**：维护个人资料、头像直传（`/api/v1/platform/files/avatar`，限图片 ≤5MB）、修改密码、查看当前账号活跃设备并自助下线。

### 2. 组织与权限（`/api/v1/iam/*`）
- **成员管理**（`/iam/users`）：CRUD、部门与状态筛选、改密、解锁、UTF-8 BOM CSV 导出、模板下载与批量导入（含行级校验报告与公式注入防护）。
- **角色权限**（`/iam/roles`）：CRUD、菜单/按钮树父子联动授权、5 级数据权限（`ALL` / `CUSTOM` 自定义部门 / `DEPT_AND_CHILD` / `DEPT` / `SELF`）与角色成员双向批量分配。
- **菜单管理**（`/iam/menus`）：目录/页面/按钮树形维护、防循环父节点校验、保存后实时刷新顶部与侧栏导航、非超管自动补齐祖先目录防孤儿节点。
- **部门架构**（`/iam/depts`）：树形部门维护、防循环引用校验、移动父节点自动级联刷新所有子孙 `ancestors`。

### 3. 平台配置（`/api/v1/platform/*`）
- **公告管理**（`/platform/notices`）：草稿/发布/归档全生命周期、分类与置顶管理，发布时自动广播全员站内消息并触发 SSE 推送。
- **参数配置**（`/platform/configs`）：运行时键值对动态维护、系统内置参数删除保护、按键名读取。
- **数据字典**（`/platform/dicts`）：左分类右字典项分栏维护，支持 `primary` / `success` / `warning` / `danger` / `muted` 语义色标。
- **文件存储**（`/platform/files`）：统一抽象 `FileStorage` 接口，配置切换本地存储（`local`）与 S3/MinIO/R2/OSS（`s3`），支持上传、下载、直链访问（带 `Cache-Control`）与删除。
- **站内消息与 SSE**（`/platform/messages`）：分页查询、未读统计、单条/全量已读、`GET /stream` 实时推送与 30s 心跳保活。

### 4. 审计与轻量运维（`/audit/*`）
- **操作审计日志**（`/platform/audit-logs`）：基于 `@AuditLog` AOP 异步采集操作人、URI、耗时、异常摘要与 `TraceId`，支持详情抽屉与 CSV 导出。
- **登录审计记录**（`/iam/login-logs`）：记录全部成败登录 IP、UA 与原因，支持检索与 CSV 导出。
- **全站在线会话**（`/iam/online-sessions`）：使用不透明 `sessionId`（不暴露明文 Token）实时监控活跃会话，支持管理员一键强退。
- **运行概览**（`/platform/monitor/overview`）：轻量聚合 JVM 堆内存/线程/运行时间、SSE 活跃连接数以及 Redis 内存/Key/Top 命令统计。

---

## 五、快速启动

### 1. 启动本地基础设施（PostgreSQL 17 + Redis 7）

```bash
docker compose -f deploy/docker-compose.dev.yml up -d
# 如需本地 S3 兼容对象存储（MinIO，自动初始化 lume 存储桶）：
docker compose -f deploy/docker-compose.dev.yml --profile storage up -d
# 切换 S3 本地联调时可注入：LUME_STORAGE_TYPE=s3 LUME_S3_ENDPOINT=http://localhost:9000 LUME_S3_ACCESS_KEY=lumeadmin LUME_S3_SECRET_KEY=lumeadmin123
```

### 2. 启动后端（`lume-server`）

要求 **JDK 21+**（Windows 如默认 JDK 非 21+，先设置 `JAVA_HOME`）：

```powershell
cd lume-server
.\mvnw.cmd install -DskipTests
.\mvnw.cmd -pl lume-bootstrap spring-boot:run -Dspring-boot.run.profiles=dev
```

- 后端接口地址：`http://localhost:8080`
- Scalar API 文档（仅 dev 环境开启）：`http://localhost:8080/docs`
- OpenAPI 3.1 JSON：`http://localhost:8080/v3/api-docs`
- 默认管理员账号：`admin` / `Lume@2026`

### 3. 启动前端（`lume-web`）

要求 **Node.js 22+ & pnpm 10+**（支持 `corepack pnpm`）：

```powershell
cd lume-web
pnpm install
pnpm dev
```

- 前端访问地址：`http://localhost:5173`（已内置 `/api` 代理至 `http://localhost:8080`）
- 同步后端最新 OpenAPI 类型契约：`pnpm api:gen`

### 4. 质量校验命令

```powershell
# 后端全模块编译 + 单元测试 + ArchUnit 架构边界守护
cd lume-server && .\mvnw.cmd test

# 前端 Lint + Format + TypeCheck + Vitest + 生产构建
cd lume-web && pnpm check
```

---

## 六、生产部署与扩展指南

### 生产配置
- 复制 [application-prod.example.yml](lume-server/lume-bootstrap/src/main/resources/application-prod.example.yml) 并通过环境变量注入 `LUME_DB_*`、`LUME_REDIS_*`、`LUME_CORS_ORIGIN`、`LUME_INIT_ADMIN_PASSWORD` 及 `LUME_STORAGE_*`（严禁将真实密钥提交至仓库）。
- 生产环境默认关闭 OpenAPI 与 Scalar 暴露，默认开启登录图形验证码（`lume.security.captcha-enabled: true`）。

### 业务模块与水平扩展指南（含关键注意点）

#### 1. 接入新业务域（模块化单体模式，推荐首选）
- **后端新增子模块**：在 `lume-server/` 下新增独立 Maven 模块（如 `lume-ai/`、`lume-order/`），在 `lume-server/pom.xml` 和 `lume-bootstrap/pom.xml` 中注册即可自动装配。
  - **依赖约束**：新模块仅允许依赖 `lume-framework` 及其他业务模块的 `*.api` 门面（如 `io.lume.iam.api`），并在 [ArchitectureRulesTest.java](lume-server/lume-bootstrap/src/test/java/io/lume/ArchitectureRulesTest.java) 补充边界规则。
  - **数据库隔离**：新业务表统一使用独立前缀（如 `ai_*`、`ord_*`），**严禁跨模块建外键或跨模块 JOIN**，为未来独立拆库保留干净边界。
  - **数据权限复用**：需要按部门/本人隔离数据时，直接复用 `DataScopeQueryHelper.apply(...)`，并在写操作（编辑/删除）同样校验目标记录范围。
- **前端新增领域目录**：在 `lume-web/src/features/<domain>/` 内闭环 `api` / `pages` / `sheets`，在 [router.ts](lume-web/src/app/router.ts) 注册路由，运行 `pnpm api:gen` 同步 OpenAPI 类型，并在菜单管理中添加页面及按钮权限节点。
  - **64 位 ID 精度注意**：后端使用 Snowflake 64 位长整型主键，前端表单提交 ID 时必须使用 [id.ts](lume-web/src/shared/utils/id.ts) 中的 `toEntityId` / `toEntityIds`，避免 `Number()` 造成末位精度丢失。

#### 2. 会话持久化与 Spring Boot 4 兼容性（已内置可切换）
- **配置切换**：已内置 [RedisSaTokenDao.java](lume-server/lume-framework/src/main/java/io/lume/framework/security/RedisSaTokenDao.java)，通过 `lume.security.session-store`（环境变量 `LUME_SESSION_STORE`）切换：
  - `memory`（开发环境默认）：不依赖 Redis 即可登录调试，重启进程清空会话；
  - `redis`（生产环境样例默认）：单机重启不掉线，多机/微服务共享登录态与跨节点强退。
- **Jackson 3 安全设计**：绕开传统 `sa-token-redis-jackson`（Jackson 2）与 Spring Boot 4（Jackson 3）的冲突，复用 `StringRedisTemplate`、非阻塞 Redis `SCAN` 与严格白名单 `ObjectInputFilter`，原生兼容 Java 21 `record` 会话对象。

#### 3. 多节点部署与 SSE 实时推送（已内置可切换）
- **配置切换**：已内置 [SseMessageBroker.java](lume-server/lume-framework/src/main/java/io/lume/framework/realtime/SseMessageBroker.java) 两种实现，通过 `lume.realtime.sse-broker`（环境变量 `LUME_SSE_BROKER`）切换：
  - `local`（开发环境默认）：基于 [SseLocalRegistry.java](lume-server/lume-framework/src/main/java/io/lume/framework/realtime/SseLocalRegistry.java) 本机直投，单机零额外开销；
  - `redis`（生产环境样例默认）：通过 [RedisSseMessageBroker.java](lume-server/lume-framework/src/main/java/io/lume/framework/realtime/RedisSseMessageBroker.java) 经 Redis Pub/Sub（频道 `lume.realtime.redis-channel`）广播至所有实例，命中本机连接即推送；若 Redis 瞬时异常自动降级本地投递，且 30s 心跳仅走本机不消耗 Pub/Sub 流量。
- **反向代理配置**：Nginx / 网关转发 `/api/v1/platform/messages/stream` 时必须关闭代理缓冲并延长读超时（[lume-web/nginx.conf](lume-web/nginx.conf) 已预设 `proxy_buffering off` 与 `proxy_read_timeout 3600s`）。

#### 4. 拆分为独立微服务的演进路径
当单个业务域出现独立扩缩容或独立团队高频发版需求时，可按模块逐一拆出，核心业务代码几乎无需重写：
1. **独立启动壳**：为待拆模块增加独立的 `Application` 启动类与 `Dockerfile`，从 `lume-bootstrap` 移除依赖。
2. **网关按前缀路由**：前置 Nginx / Spring Cloud Gateway 按既有的 `/api/v1/{domain}/**` 前缀分发，前端零改动。
3. **通信方式替换**：将跨模块同步门面（`IamUserFacade` / `RuntimeConfigProvider`）由本地 Bean 替换为 HTTP Interface（`@HttpExchange`）或 gRPC Client；将异步 `ApplicationEvent` 替换为 Kafka / RabbitMQ 桥接。
4. **共享登录态与数据拆分**：各服务接入同一套 Redis 共享 Sa-Token 会话，并按表前缀平滑迁移至独立 PostgreSQL Schema 或独立实例。
