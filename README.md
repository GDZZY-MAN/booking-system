# 时宜 · 校园学习协同预约平台

从找到共同空闲，到约好一起学习，再到预约相邻座位。时宜将校园空间预约、课表管理、学习组队与馆内交流放在同一个平台中，让同学可以围绕一次学习安排完成协商和预约。

**[在线体验](https://8.163.11.192/)** · [功能接口](docs/api.md) · [部署与维护](docs/deployment.md) · [项目讲解](代码答辩准备.md)

## 核心功能

| 功能 | 可以做什么 |
| --- | --- |
| 找座位 | 查看校园图书馆、自习室与研讨间，选择日期、时段和楼层，在座位平面图中选座预约。 |
| 和朋友约时间 | 创建 2–6 人学习活动，通过邀请链接加入，计算共同空闲，由每位成员独立确认时间。 |
| 找学习伙伴 | 浏览学习小组招募、申请加入，也可自愿开启个人搭子匹配，与目标相近的同学建立联系。 |
| 我的课表 | 按周管理课程、私人安排与可用时间，支持截图 OCR 草稿识别和手动录入。 |
| 我的安排 | 集中查看学习活动和座位预约，取消未开始的预约，或提前结束正在使用的座位。 |
| 消息与聊天 | 处理学习邀请和同馆聊天邀请，双方同意后私聊，支持结束会话、屏蔽和安静提醒。 |
| 平台管理 | 统一维护校园空间、楼层座位、开放时间、预约记录和学生账号，生成场馆分享链接与二维码。 |

页面适配电脑和手机，支持主题切换；手机、减少动态效果及省流量模式使用静态背景。

## 使用流程

### 预约一个座位

1. 注册并登录学生账号，进入「找座位」，或打开场馆分享链接。
2. 选择预约日期和时段，在楼层平面图中选择可用座位并提交。
3. 在「我的安排」中查看预约；时段开始后自动生效，到期自动释放，无需签到。

默认可预约今天起七天内的时段，每个读者同时只能有一笔有效座位预约。开始前可取消，使用期间可提前结束。

### 和朋友一起学习

1. 在「学习组队 → 和朋友约时间」创建活动，分享邀请链接，由发起人审核加入申请。
2. 各成员确认活动所在周的课表与可用时间，系统计算满足活动时长的共同空闲。
3. 发起人提出活动时间，全员确认后加入「我的安排」。只约时间也可以完成活动约定。
4. 如果需要座位，再查询与活动时间一致的座位方案，选择同排或附近座位，由全员确认后整组提交。

座位方案确认期间不占座，方案有效期为 15 分钟且不超过活动开始时间。提交时重新核对余位，整组成功或整组失败。个人取消座位不会取消同伴的座位或已经约定的活动。

管理员入口在首页底部「平台管理」，也可直接访问 `/admin/login`。首次使用时先创建场馆，设置开放时间、预约时段和座位，再开放读者预约。

## 实现要点

- **共同空闲计算**：从个人可用时间中扣除课程及前后缓冲、私人安排、有效预约和已确认活动，再计算全组交集；未确认课表的成员不会被视为全天有空。
- **多人确认与并发预约**：活动时间与座位方案分别确认。成员、时间或相关资料变化时校验确认版本；最终预约在同一事务内提交，PostgreSQL 排他约束防止同一座位被重叠占用。
- **课表隐私与 OCR 校对**：其他成员不能查看个人课程名称、原始截图和完整个人空闲日程。OCR 在部署服务器本地识别，不调用大模型 API；识别结果需本人校对确认，识别失败不会被当作没有课程。
- **有边界的交流**：聊天需对方接受邀请，会话绑定双方账号；后续使用同一座位的人不能读取此前会话。安静提醒对接收者隐藏发送账号和来源座位，后台保留发送记录。

朋友组队、公开招募和个人匹配的具体规则见 [学习组队说明](docs/study.md) 与 [小组招募说明](docs/study-recruitment.md)。

## 技术栈与目录

| 层次 | 技术 |
| --- | --- |
| 前端 | Vue 3、TypeScript、Vue Router、Vite |
| 后端 | Java 21、Spring Boot、Spring Security、JDBC |
| 数据库 | PostgreSQL 17、Flyway 增量迁移 |
| 课表识别 | Python 3.11、PaddleOCR、OpenCV |
| 部署 | Docker Compose、Nginx、HTTPS、GitHub Actions、GHCR |

```text
booking-system/
├── frontend/                   # 页面、组件、样式与 Nginx 配置
├── backend/
│   └── src/
│       ├── main/java/          # account、library、study、social 等业务模块
│       ├── main/resources/     # 应用配置与数据库迁移
│       └── test/               # 单元测试与 PostgreSQL 集成测试
├── ocr/                        # 课表截图识别服务
├── scripts/                    # 部署、备份、预览与浏览器回归脚本
├── docs/                       # 接口、功能与运维说明
├── .github/workflows/          # 应用镜像构建与发布
├── .env.example                # 环境变量示例
├── compose.yml                 # 本地容器运行
└── compose.https.yml            # 服务器 HTTPS 配置
```

## 快速启动

需要 Docker Engine 或 Docker Desktop，以及 Docker Compose **2.24.4 或更高版本**。

```bash
git clone https://github.com/GDZZY-MAN/booking-system.git
cd booking-system
cp .env.example .env
```

Windows PowerShell 中将最后一条替换为 `Copy-Item .env.example .env`。编辑 `.env` 后再启动：

| 变量 | 配置说明 |
| --- | --- |
| `POSTGRES_PASSWORD` | 必填，改为随机强密码。 |
| `PLATFORM_ADMIN_USERNAME` | 初始化平台管理员的用户名。 |
| `PLATFORM_ADMIN_PASSWORD` | 初始化平台管理员的密码，至少 8 位；与用户名一起填写。 |
| `WEB_PORT` | 本地网页端口，默认 `8080`。 |
| `WEB_BIND_ADDRESS` | 默认 `127.0.0.1`，仅本机访问。 |
| `COOKIE_SECURE` | 本地 HTTP 使用 `false`；HTTPS 部署由覆盖配置设为 `true`。 |

平台管理员没有公开注册入口。初始化配置用于创建账号，重启应用不会覆盖已有管理员密码。

```bash
docker compose up -d --build
docker compose ps
```

启动后访问 [本地首页](http://localhost:8080)，通过 [健康接口](http://localhost:8080/health) 查看后端状态。首次启动由 Flyway 创建数据库表；首次构建 OCR 会下载依赖与模型，需要较长时间。OCR 不可用时仍可手动录入课表。

## 本地开发

分开启动各服务时，需要 **Java 21、Maven 3.9、Node.js 22 和 PostgreSQL 17**。OCR 开发另外需要 Python 3.11，安装与模型缓存配置见 [本地 OCR 说明](docs/study.md#本地-ocr)。

先以数据库管理员身份创建开发库与账号，替换下面的密码；数据库账号需有创建 `btree_gist` 扩展的权限。

```sql
CREATE ROLE shopbooking LOGIN PASSWORD 'replace-with-your-development-password';
CREATE DATABASE shopbooking OWNER shopbooking;
```

在项目根目录启动后端，以下为 PowerShell 示例：

```powershell
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/shopbooking'
$env:DB_USER = 'shopbooking'
$env:DB_PASSWORD = 'replace-with-your-development-password'
mvn.cmd -f backend/pom.xml spring-boot:run
```

另开终端启动前端：

```bash
cd frontend
npm ci
npm run dev
```

访问 Vite 输出的地址。前端默认代理到 `http://127.0.0.1:8080`；后端端口变更时，在启动 Vite 前设置 `BOOKING_API_ORIGIN`。分开启动后端时，管理员初始化同样通过 `PLATFORM_ADMIN_USERNAME` 和 `PLATFORM_ADMIN_PASSWORD` 环境变量配置。

Windows 也可在后端启动后运行 `powershell -File scripts/start-preview.ps1 -OpenBrowser`，使用固定的 `http://127.0.0.1:15173` 预览。局域网测试可增加 `-Port 15174 -ListenAddress <电脑局域网IPv4>`，在同一网络下用手机访问。

## 构建与验证

在项目根目录执行：

```bash
npm --prefix frontend run build
mvn -f backend/pom.xml package
npm --prefix frontend run size
```

前端构建包含 TypeScript 类型检查；`size` 输出代码与构建产物规模。

PostgreSQL 集成测试需要专用测试库。以下为 PowerShell 示例，运行前替换测试库连接与密码：

```powershell
$env:SEAT_TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/shopbooking_test'
$env:SEAT_TEST_DB_USER = 'shopbooking'
$env:SEAT_TEST_DB_PASSWORD = 'replace-with-your-test-password'
mvn.cmd -f backend/pom.xml test
```

测试账号需有创建 schema 和 `btree_gist` 扩展的权限。集成测试在独立临时 schema 中运行并清理数据；未设置 `SEAT_TEST_DB_URL` 时，相关数据库测试会跳过。

浏览器回归需安装 Microsoft Edge 和 Playwright，并设置 `STUDY_TEST_ADMIN`、`STUDY_TEST_PASSWORD`、`BOOKING_PLAYWRIGHT_PATH`，然后执行：

```bash
node scripts/check-campus-focus.mjs http://127.0.0.1:8080
```

该脚本会创建虚构账号、场馆、小组与预约，仅用于专用测试站点。更多场景见 [学习组队验证](docs/study.md#验证)。

## 部署与维护

项目支持 Linux 云服务器部署，使用 Nginx 提供 HTTPS，数据库、后端与 OCR 通过容器内网通信。推送到 `main` 后，GitHub Actions 构建并发布三类应用镜像，使用完整提交 SHA 标识版本。

服务器更新脚本会先备份数据库、保留旧镜像，再拉取新版本并切换容器，最后检查 HTTPS、健康接口、CSRF、OCR 和数据库迁移；失败时尝试恢复旧应用镜像。

首次部署、证书续期、低内存服务器的顺序拉取、后台执行、备份与恢复步骤见 **[部署与维护指南](docs/deployment.md)**。

## 演示范围与相关文档

当前自主注册适用于演示和小范围试用，尚未接入校园统一身份认证、短信或浏览器推送；注册账号不代表已验证学生身份。公开演示请使用虚构资料，OCR 结果须自行核对。

广东海洋大学湖光校区示例使用模拟座位编号、布局与设施，预约记录保存在本项目数据库，不对接学校实际预约系统。资料来源与示例范围见 [馆舍参考说明](docs/gdou-library.md)。

- [API 说明](docs/api.md)：接口、权限与错误处理。
- [学习组队](docs/study.md)：共同空闲、活动确认、座位方案与本地 OCR。
- [学习小组招募](docs/study-recruitment.md)：招募发布、申请审核与变更规则。
- [馆内交流](docs/venue-contact.md)：可联系读者、聊天邀请与座位图选人。
- [代码体检](docs/code-health.md)：构建体积与维护重点。
- [项目讲解与答辩准备](代码答辩准备.md)：核心模块、调用路径与演示思路。
