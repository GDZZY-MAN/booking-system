# 校园平台流程与布局调整

- 首页学习搭子改为浅色横向入口；手机保留四宫格。
- `POST /api/v1/auth/register` 支持仅提交 username、password，创建未公开的店铺草稿并登录。原完整注册请求继续兼容。新账号跳转店铺资料页，未完成资料的账号再次登录会继续进入该页。
- 店铺返回 `setupComplete`。保存资料时支持 slug；首次保存后固定预约链接。旧店铺默认已完成资料。未完成资料不能提交入驻。
- `DELETE /api/v1/admin/accounts/{role}/{username}` 请求体为 `{ "confirmation": "完整用户名" }`。保留操作审计，禁止删除当前管理员、最后一名可用管理员和仍有关联店铺的商家。学生账号存在预约、课表或其他外键关联时返回 ACCOUNT_HAS_RECORDS，保留账号与业务记录，可改用停用功能。此版本不自动匿名化或级联删除关联记录。
- 通道作为 `library_seat.aisle` 持久化，始终不开放预约，保留原座位 ID 和历史；可恢复为座位。
- `PUT /api/v1/admin/venues/{id}/seats/layout` 原子保存 1–240 个已有位置的设施与通道修改，携带前一版本的标记以检测冲突。新增批量布局支持 aisle 字段。通道转换或位置移动遇到未结束预约时拒绝，原预约保留。
- 原有单座编辑继续提供座号、区域及位置修改。现有布局和新增预览分开保存，错误时保留待保存修改，可撤销。

数据库迁移：V19，仅增加带默认值的字段，旧数据继续有效。

验证：前端构建；AccountManagementTest、SeatReservationsTest（19 项，独立测试 schema）；`node scripts/check-product-fixes.mjs`（模拟接口，不写真实数据）；首页导航回归。
