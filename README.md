# 时宜 · 校园学习协同预约平台

时宜帮助同学找到共同空闲，约好学习时间，并按需一起预约图书馆、自习室或研讨间的座位。

三个主要入口为「找座位」「学习组队」「我的安排」。课表支持截图OCR草稿与手动录入，个人课程明细不公开。朋友组队优先展示，学习小组招募和自愿搭子匹配继续提供。

项目采用 Vue 3 / TypeScript、Java 21 / Spring Boot、PostgreSQL 和 Flyway。核心实现包括时间区间求交与扣除、成员确认版本、座位组合选择，以及整组预约的事务一致性。接口见 [API说明](docs/api.md)，演示与代码讲解见 [答辩准备](代码答辩准备.md)。

## 本地运行

「学习组队」支持：各自确认本周课表，按共同目标和空档匹配，双方同意后私聊，2–6人共同确认座位方案并整组提交。支持本地OCR课表截图识别及手动校对。使用与OCR部署见 [学习搭子说明](docs/study.md)。

安装 Docker 和 Docker Compose 2.24.4 或更高版本，把 `.env.example` 复制为 `.env`，将 `POSTGRES_PASSWORD` 换为随机强密码。项目名 `youyue` 已固定，支持中文目录。

```sh
docker compose up -d --build
docker compose ps
```

打开 `http://localhost:8080`，健康检查是 `http://localhost:8080/health`。如端口被占用，修改 `.env` 的 `WEB_PORT`。首次启动由 Flyway 创建表。

分开开发时，用 Java 21、Maven 3.9、Node 22 和 PostgreSQL 17。先准备一个本地数据库，账号需要在该库创建 `btree_gist` 扩展的权限。

Windows 上 Docker 未启动时，也可以通过 PostgreSQL 安装程序安装数据库。在 SQL Shell 以数据库管理员身份运行下面两条语句，再用同一个密码启动 Java。

```sql
CREATE ROLE shopbooking LOGIN PASSWORD '<你的开发库密码>';
CREATE DATABASE shopbooking OWNER shopbooking;
```

```powershell
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/shopbooking'
$env:DB_USER = 'shopbooking'
$env:DB_PASSWORD = '<你的开发库密码>'
mvn.cmd -f backend/pom.xml spring-boot:run
```

另开终端进入 `frontend` 后运行 `npm ci`、`npm run dev`，访问 Vite 打印的地址。若调整了 Java 的 `PORT`，在启动 Vite 前设置 `BOOKING_API_ORIGIN`，例如 `http://127.0.0.1:18080`。前端构建运行 `npm run build`，后端打包运行 `mvn -f backend/pom.xml package`。

Windows 本地预览也可以在项目目录运行 `powershell -File scripts/start-preview.ps1 -OpenBrowser`。脚本把前端作为独立后台进程启动，固定使用 `http://127.0.0.1:15173`，重复运行会复用已有预览，并检查后端连接。后端仍按上面的方式启动；预览日志在 `.local/preview-*.log`。电脑重启后需要重新启动本地服务。

手机局域网测试时，在同一 Wi-Fi 或手机热点下运行 `powershell -File scripts/start-preview.ps1 -Port 15174 -ListenAddress <电脑局域网IPv4>`，再用手机访问输出的网址。电脑更换网络后需按新地址重新启动。默认预览仍只监听本机；局域网模式只用于可信网络中的临时测试，正式部署使用 HTTPS。预约与消息的请求键兼容局域网 HTTP，保持安全随机生成和重复提交识别。

## 一次完整演示

1. 管理员在「校园空间管理」创建自习室，设置开放时间、每段预约时长和同排座位，然后开放预约。
2. 三名同学分别注册学生账号，在「我的课表」核对本周课程、私人安排和愿意参加活动的时间。
3. 发起人打开「学习组队 → 和朋友约时间」，创建一个60分钟学习活动，把邀请链接发给朋友。
4. 朋友申请加入，发起人同意。系统计算共同空闲，发起人选择与场馆时段一致的时间，全员独立确认。
5. 发起人查询座位方案，选择同排或附近座位。全员确认后，系统重新检查余位，在同一事务中整组提交。
6. 打开「我的安排」查看活动与自己的座位。个人取消座位不会取消同伴的座位或活动约定。

可演示的异常包括未确认课表、课程变化导致旧方案失效、方案过期，以及两个小组竞争同一组座位。确认期间不占座，最终余位不足时整组失败。

## 平台管理员

首页底部「平台管理」进入 `/admin`，独立登录地址 `/admin/login`。后端启动前设置 `PLATFORM_ADMIN_USERNAME` 和 `PLATFORM_ADMIN_PASSWORD` 创建管理员，重复启动不会覆盖既有密码。管理员管理校园空间、座位、开放时间、预约记录和学生账号。

## 图书馆与自习室座位预约

1. 从首页「平台管理」登录，在「校园空间管理」添加或选择场馆，分别维护每个图书馆、自习室和研讨间。场馆不再独立注册账号。旧 `/library-admin` 页面会重定向到平台管理，原场馆 OWNER 账号不能继续管理场馆。
2. 先保存开放时间和时段长度，再添加座位、楼层与设施，最后在「开放时间」勾选「开放读者预约」并保存。
3. 学生从「找座位」选择场馆，或通过管理员在「分享与二维码」中复制的场馆链接直接选座。
4. 预约时段开始后自动生效，无需签到。读者可在「我的安排」查看记录、开始前取消、时段内提前结束；到期自动释放座位。

选座页提供可点击的二维平面图，支持楼层切换、缩放和手机横向滚动。管理员编辑座位时可以指定楼层、行（1–20）和列（1–12）；同楼层不能重复占用一个位置，未填写坐标的历史座位自动排列。入口和窗边装饰为示意。

### 广东海洋大学湖光校区示例

学校 2023 年公开材料提到一楼学习大厅、二楼智慧服务空间和 2–7 楼阅读及研讨空间。由于未获得当前逐座平面图，本项目的两层 48 席示例使用模拟编号、位置和设施，页面附有资料来源与示例说明。资料记录见 [馆舍参考说明](docs/gdou-library.md)。

本地演示实例启动后，可设置专用演示管理员凭证，再执行初始化脚本。脚本只操作标识为 `gdou-huguang-demo` 的专用演示场所，重复运行补充缺少的示例座位并恢复演示营业时间。

```powershell
$env:GDOU_DEMO_USERNAME = '<专用演示管理员账号>'
$env:GDOU_DEMO_PASSWORD = '<至少8位的演示密码>'
node scripts/gdou-demo.mjs http://127.0.0.1:15173
```

打开 `/library/gdou-huguang-demo`，选择日期和时段，在楼层图点座位，再通过读者账号提交预约。演示数据保存在本项目数据库中。

默认规则是今天起七天内预约、每个读者同时一笔有效预约。无需签到，不设置迟到或爽约处罚。后台每分钟按预约时间更新状态，预约操作前也会校准状态；到期自动释放座位。修改营业时间或停用座位只影响新的预约。读者账户关联固定内部 ID，手机号验证后续可绑定到该身份并延续记录。当前自主注册适用于演示和小范围试用，一个人可以创建多个账号。

### 馆内交流

预约成功后即可进入「我的座位预约 → 馆内交流」，无需等待预约时段开始。默认显示「可联系读者」列表，可搜索昵称、座位或区域并直接邀请聊天；也可以切换「座位图选人」。两种入口共用选中对象，座位图会定位到所选读者的楼层。列表显示同馆尚未结束预约、允许新邀请的其他读者，包含未来日期；同一座位不同日期的预约人分别列出，并标注预约时间。座位图可按预约时段筛选，邀请绑定具体预约人。已屏蔽的对象不会显示为可联系。聊天仍需对方接受邀请。安静提醒仅在双方预约时段内开放。消息中心收到的提醒隐藏发送账号和来源座位，后台仍保存发送记录；提醒每 30 分钟合并一次。

读者在「消息与聊天」接受邀请后开始私聊，可设置昵称、关闭新邀请、撤回自己发出的待处理邀请、结束会话或屏蔽对方。「发起同馆聊天」按当前有效座位预约进入对应场馆，邀请页显示自己的预约场馆与时间；发出邀请后留在读者列表，可继续选择其他人。已邀请对象显示等待、进入聊天或查看记录，邀请和会话均显示场馆名称。没有有效预约时提示先预约；移除专门分享微信号的表单，普通消息及历史内容保留。待处理邀请会一直保留，预约结束后仍可由接收方决定是否接受；它不会因为长时间未操作而自动显示为拒绝。读者登录后，页面会显示新的聊天邀请，可直接接受、拒绝或打开消息页处理。已接受的会话绑定原来两位读者，座位换人后后续使用者无法读取。消息中心和浮动消息入口每 15 秒静音更新，网络中断时保留现有页面，恢复后可重试。短信或浏览器推送尚未接入。

预约并发和时间规则的 PostgreSQL 集成测试使用独立临时 schema，需要测试数据库允许创建 schema 和扩展。该测试会在结束后删除自己创建的 schema。PowerShell 中运行以下命令，数据库连接替换为你的专用测试库。

```powershell
$env:SEAT_TEST_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/shopbooking'
$env:SEAT_TEST_DB_USER = 'shopbooking'
$env:SEAT_TEST_DB_PASSWORD = '<测试数据库密码>'
mvn.cmd -f backend/pom.xml test
```

浏览器回归在专用测试站点运行，会创建虚构读者、小组、空间和预约。设置 `STUDY_TEST_ADMIN`、`STUDY_TEST_PASSWORD` 和可用的 `BOOKING_PLAYWRIGHT_PATH` 后执行：

```sh
node scripts/check-campus-focus.mjs http://127.0.0.1:8080
```

## 代码体检与背景

全站使用同一个背景组件，首页展示完整云雾，目录页面弱化显示，预约详情和工作台使用静态背景。手机、减少动态效果和省流量模式使用静态背景；云雾渲染代码按需下载，不再额外引入 React 或 Tailwind。

在 `frontend` 中先执行 `npm run build`，再执行 `npm run size` 可查看代码规模、全部路由产物与 gzip 估算。详细对比、维护重点和答辩模块说明见 [代码体检记录](docs/code-health.md)。

## 模块和调用路径

- `account` 管理学生与管理员身份、会话及账号状态。`library` 管理校园空间、座位预约与生命周期。`study` 管理课表、共同空闲、组队和多人确认。`social` 管理邀请、私聊与安静提醒。
- `StudyGroup.vue` 提交成员确认，`StudyGroups` 在事务中检查成员、确认版本、时间和座位余量。最终写入所有人的座位预约，数据库排他约束阻止重叠占用。
- 商家服务预约、员工排班、现场排队及商家入驻已从当前应用移除。历史Flyway迁移和数据保留，供已有数据库继续升级。底层 `shop` 表沿用历史名称，新建资源统一为 `CAMPUS`。

## 上线、备份与恢复

### Linux 云服务器与 HTTPS

1. 将源码传到服务器，安装 Docker Engine 和 Compose。准备固定公网 IP 或可用域名，允许 Web 端口 80、443。保持数据库和 Java 端口仅在容器网络内。使用中国内地节点前，按服务商说明完成适用的备案流程。
2. 将 `.env` 的 `PUBLIC_HOST` 设为证书对应的 IP 或域名。无域名时，用 Certbot 5.4 或更高版本申请 IP 证书。先在宿主机腾出 80 端口，创建续期使用的 webroot，再申请证书。使用域名时将 `--ip-address <PUBLIC_HOST>` 换为 `-d <PUBLIC_HOST>`。

   ```sh
   sudo mkdir -p /var/www/youyue-acme
   sudo certbot certonly --standalone --preferred-profile shortlived --ip-address <PUBLIC_HOST>
   docker compose -f compose.yml -f compose.https.yml up -d --build
   ```

3. 配置 Certbot 使用 webroot 续期并重载 Nginx。把路径替换成服务器上的绝对路径。检查 Certbot 安装提供的定时任务已启用。

   ```sh
   sudo certbot reconfigure --cert-name <PUBLIC_HOST> --webroot -w /var/www/youyue-acme \
     --deploy-hook 'docker compose --project-directory /opt/youyue -f /opt/youyue/compose.yml -f /opt/youyue/compose.https.yml exec -T web nginx -s reload'
   sudo certbot renew --dry-run --run-deploy-hooks
   ```

4. 用手机流量检查 `https://<PUBLIC_HOST>/health`、学生登录、场馆链接和组队预约。公网演示使用虚构账号与课表。把网站地址和可访问的 GitHub 仓库地址提交给熊文睿。

### 更新已运行的服务器

推送到 GitHub `main` 后，`.github/workflows/publish-images.yml` 会在 GitHub Actions 云端构建并发布后端、网页和 OCR 镜像，标签使用完整提交 SHA。首次构建后，在仓库的 **Packages** 中将三个 `booking-system-*` 容器包设为 **Public**，服务器才能匿名拉取。等三个构建任务全部成功后，在服务器项目目录运行：

```sh
git fetch origin main
sudo bash scripts/deploy-server.sh /home/admin/booking-system <完整提交SHA>
```

升级脚本先备份数据库并保留旧应用镜像，然后拉取对应 SHA 的预构建镜像、切换服务并检查健康状态。失败时会尝试恢复旧应用镜像；数据库备份不会被自动覆盖。

若用本机加穿透，使用基础 Compose 并在 `.env` 设置 `COOKIE_SECURE=true`。让穿透服务将稳定 HTTPS 地址指向回环地址的 Web 端口，保持电脑在线，验收后再提供地址。Vite 开发服务用于本地开发。

### 备份与恢复

```sh
sh scripts/backup.sh
sh scripts/verify-backup.sh backups/<文件名>.dump
```

在服务器计划任务中每天执行备份脚本，并通过受控渠道复制到独立存储。脚本将备份恢复到同一数据库服务下一个独立临时数据库，核对座位预约、学习小组和冲突约束，再清理临时库。核对实际预约数量及近期记录后再恢复生产数据，恢复到新库并验证后切换连接。

检查健康端点和 `docker compose logs backend` 中的请求编号，定位数据库断开或请求失败。升级前备份并保留旧镜像。部署后运行核心预约流程，重启容器后再次验证已有预约和链接。
