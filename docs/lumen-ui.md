# 当前界面检查方式

项目当前界面测试使用 `scripts/check-campus-focus.mjs`。在专用测试站点运行，可覆盖首页的三个入口、商家旧路径不可访问、学生和管理员身份、三人共同确认、整组座位预约、个人取消及手机布局。

截图保存在本地 `.local/campus-focus/`。脚本会写入虚构账号、测试场馆和预约，因此只应运行在可清理的隔离测试数据库中。

日程时间轴的纯前端回归为 `node scripts/test-schedule.mjs`，布局纯函数检查为 `node scripts/test-timeline.mjs`。生产构建使用 `cd frontend; npm run build`。
