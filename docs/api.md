# 校园学习协同预约API

统一前缀 `/api/v1`，响应JSON。修改请求先读取 `/auth/csrf`，使用返回的headerName和token发送CSRF头。身份从服务端会话获取。

## 身份

- `GET /auth/csrf` 获取CSRF令牌。
- `GET /auth/me` 获取当前身份，角色为READER或ADMIN。
- `POST /auth/reader/register` 与 `/auth/reader/login` 使用username、password。
- `POST /auth/admin/login` 管理员登录，`POST /auth/logout` 注销。

## 座位与空间

- `GET /public/libraries` 公开空间目录。
- `/public/libraries/{slug}` 下的详情、日期时段及座位查询见 `LibraryController`。
- `POST /reader/libraries/{slug}/reservations` 创建座位预约，`/reader/reservations` 提供本人记录、取消和提前结束，见 `LibraryController`。
- `/admin/venues` 提供空间创建、回收站、资料、展示信息、封面、座位、批量布局、开放时间和预约管理，见 `PlatformController`。

## 课表与组队

- `GET /reader/study/profile?week=YYYY-MM-DD` 获取指定周资料，`PUT /reader/study/profile` 保存本人确认资料。
- `POST /reader/study/recognize` 处理截图，实际上传参数见 `StudyController` 与 `TimetableOcr`。
- `GET /reader/study/candidates` 查找自愿匹配的候选人，`POST /reader/study/invitations` 发送需对方同意的邀请。
- `/reader/groups` 创建和列出小组，支持链接申请、审核、成员退出、活动设置、提议与确认时间。
- `/reader/groups/{id}/plans` 查询座位组合，`/select` 选择方案，`/confirm` 按版本确认。
- `GET /reader/study/arrangements` 返回本人小组活动。
- `/reader/study/recruitments` 提供学习小组招募，见 `RecruitmentController`。

字段与状态以 `StudyController`、`StudyGroups` 的record为准。确认请求携带版本，创建请求使用requestKey。时间采用带偏移的ISO 8601，业务日期按Asia/Shanghai计算。

## 消息与账号管理

`/reader/social` 提供邀请、会话、消息、屏蔽与安静提醒，见 `SocialController`。`/admin/accounts` 提供学生和管理员搜索、启停、密码重置与有关联保护的删除，见 `AccountController`。

商家注册、商家和员工工作台、服务预约、排队与商家审核接口已移除。保留的Flyway历史表不构成当前API。
