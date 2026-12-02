# 六套主题界面改造

按用户选定的四主题图书馆首页方案实施，并保留已确认新增的暖白紫与夜景紫。页面使用当前品牌「时宜」及原有功能文案。

## 页面结构

首页保留五项导航和左文案、右图书馆场景，去掉重复快捷入口、假座位示意以及重复说明区。找座位、约服务、我的安排共用一行，学习搭子使用横卡；手机调整为短卡并保留底部主导航。学习搭子使用浅底入口和文字工具操作，我的安排突出日期与时间，预约摘要采用普通卡片。

深色正文不再兼作所有按钮底色。提交操作使用独立的 `--action-bg` / `--action-fg`，并列入口和选中态使用 `--action-soft-bg` / `--action-soft-fg`，辅助操作保留文字或细描边。黄油黄采用黄色操作底与石墨灰文字。预约规则、状态、登录要求及无需签到的规则不变。

当前首页和欢迎页已改为阅读室内部背景，素材路径、生成提示词与融合检查见 [场景融合说明](scene-fusion.md)。

## 首轮素材与生成方式（已替换）

使用内置 **imagegen**，未使用 API/CLI 回退。最终接入文件为：

- `frontend/public/images/library-scene-day.webp`
- `frontend/public/images/library-scene-night.webp`

两张原始 PNG 均在 Codex 生成目录中，最终 WebP 已保存到项目内。仅做 WebP 编码压缩，未用代码绘制、修图或替换画面。图片无文字、编号、气泡或实时余座指示；真实内容和交互由页面渲染。夜景沿用同一构图和尺寸，避免切换时页面跳动。

日间素材最终提示词：

> Generate a standalone production WEBSITE HERO ILLUSTRATION asset, not a webpage or screenshot. Use the TOP daylight library scene in the reference for the subject and composition ONLY. All webpage text, layout, navigation, cards and theme labels must be absent. One photorealistic restrained 3D architectural cutaway of a bright campus library: broad windows with green trees visible through glass, pale oak desks and cream chairs, a rear bookshelf, a modest flat ceiling and thin floor. Six desks, clean natural materials, believable warm-neutral daylight. One SMALL friendly white robot with a purple face screen stands at the lower-right edge, about one-sixth the room height. Camera matches reference, natural architectural perspective with full room visible. Trim empty margins, entire cutaway fits within canvas. Wide landscape about 1536x1024, scene occupies 95% width. TRUE TRANSPARENT background outside the building silhouette and floor, preserve alpha around edges, not white backdrop. Subtle contact shadows only, no large fuzzy drop shadow. Avoid giant podium or floating stacked layers. Absolutely NO text, glyphs, signs, speech bubbles, seat IDs, number labels, printed book titles, UI overlays, availability dots or arrows. No banners, no entire webpage, no watermark. Neutral cream/wood materials rather than yellow tint. This asset must blend into both light and dark hero backgrounds without a white rectangular matte.

夜景素材最终提示词：

> Edit this standalone library cutaway website hero asset into its NIGHT-LIGHTING companion. Preserve EXACT geometry, camera, object locations, desks, cream chairs, bookshelf, plant, small white/purple robot, room silhouette, crop and transparent edges. Change only illumination: outside the windows is a calm blue evening with trees visible, subtle warm interior ceiling lights, natural wood and cream materials stay recognizable, slightly cooler shadows. No violet neon, glowing perimeter, heavy dark vignette or dramatic stage. Robot remains small at lower-right with the same face and pose. Keep the true alpha transparency outside the building silhouette and floor, no colored or white matte, no background rectangle. Entire scene fits within canvas exactly like source. No words, letters, numbers, labels, speech bubbles, signs, logos, UI or floating cards. Output the complete original-sized asset with the same composition and transparent background, useful for a charcoal-purple website hero.

## 兼容与验证

沿用 `campus-booking.theme`，默认 `purple`，增加 `warm-purple`、`night-purple`。原四个存储值有效，无效值回到原版深紫，存储不可用时仍可临时切换。公开预约页和店铺编辑器的配色优先级见 [主题说明](themes.md)。没有后端接口或数据库变更。

浏览器检查通过模拟 API 驱动真实 Vue 页面，验证主题切换、输入和选座保留、菜单焦点、手机导航、对比度和预约操作。交付截图位于 `output/theme-switching/`，其中检查场馆、读者及预约均为界面夹具数据。
