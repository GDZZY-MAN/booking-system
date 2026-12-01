# 流光预约视觉移植

已将确认的流光方案应用到真实 Vue 前端。首页使用层叠玻璃卡和内联 SVG 吉祥物，任务页使用纸白底、近黑正文和语义状态色。文案以查看、选择、提交、取消等实际操作为主。

主要改动：

- `frontend/src/style.css`：设计变量、状态色和兼容别名。
- `frontend/src/lumen.css`：全站组件、首页、目录、选座、日程、工作台、移动端的视觉层。
- `frontend/src/main.ts`：保留原路由与导航钩子，使用统一视觉层替代两套旧主题的样式导入。
- `frontend/src/components/Brand.vue` 与 `components/ui/`：品牌、图标、吉祥物、玻璃卡、真实预约周视图。
- `pages/Home.vue`、`Welcome.vue`：首页与欢迎页；保留原入口、查询参数和云朵转场。
- `pages/Libraries.vue`、`Services.vue`、`LibraryReserve.vue`、`components/SeatMap.vue`：样式接入与文案调整，业务脚本不变。
- `pages/Reader.vue`：保留卡片操作，新增只读周视图，可定位现有预约详情。
- `pages/workspace/Overview.vue`：从当前返回订单计算服务中、完成、取消等展示指标。
- `components/ServiceDesk.vue`：正在服务的原有条目视觉高亮，接口与动作不变。
- `scripts/check-lumen-ui.mjs`：在浏览器拦截 API，用内存夹具验证真实 Vue 组件；不写入真实数据。

验证：

- `npm --prefix frontend run build`：TypeScript 与 Vite 生产构建通过。
- `npm --prefix frontend run size`：依赖仍为 3 个运行依赖、5 个开发依赖；没有引入新 UI 框架。
- `node scripts/check-home-navigation.mjs http://127.0.0.1:15173`：欢迎页、历史记录、四入口、登录返回、导航拒绝与错误、连续点击、五项固定底栏、320–430px、横屏、大字号、深链接、减少动态效果、禁用存储通过。
- `node scripts/check-lumen-ui.mjs http://127.0.0.1:15173`：1440/390/320px 的目录搜索、选座、座位提交、服务提交、预约取消、周视图聚焦、登录返回，以及商家叫号与结束服务通过；浏览器脚本错误为 0。提交结果来自模拟接口，未执行真实预约写入。
- 首页额外检查 900px、768px 均无横向溢出。
- 空间列表、服务列表、选座、座位图、服务预约、工作台、排队接待共七份原业务脚本逐字比对保持不变。

查看入口：http://127.0.0.1:15173/ 。首次打开仍进入原欢迎流程。

截图位于 `output/ui-lumen-live/`。`home-*.png` 是真实首页截图；`fixture-*.png` 使用浏览器测试夹具，仅供验证布局。预览稿中的场馆、空位、评分、营业统计没有搬入真实页面。
