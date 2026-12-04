# 校园账号与场馆维护

学生和平台管理员使用独立账号。`/api/v1/reader/register` 创建学生账号，`/api/v1/admin/login` 使用部署前预置的管理员账号。管理员可以管理校园空间和账号。

删除有关联课表、预约或组队活动的学生时，系统保留业务记录并拒绝删除。需要暂时限制访问时，可以停用账号。停用会使旧登录失效，历史座位预约与学习活动仍保留。

`/api/v1/admin/venues/{id}/seats/layout` 原子保存现有座位位置、通道及设施的调整。场馆中存在未结束的预约时，不允许删除该空间。封面使用独立的图片格式与像素验证逻辑。

相应端到端检查见 `scripts/check-campus-focus.mjs`，账号和座位规则的数据库覆盖见 `AccountManagementTest` 和 `SeatReservationsTest`。
