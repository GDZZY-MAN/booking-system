# 首屏场景融合修正

首页和欢迎页以用户确认的暖白日景、深紫夜景预览为准，使用阅读室内部画面作为背景。页面文字、按钮和导航仍为真实组件。

## 当前素材

使用内置 **imagegen** 生成，未使用 API/CLI 回退。最终素材已编码为 WebP 并保存到项目：

- `frontend/public/images/reading-room-day.webp`，1536×1024，187864 字节。
- `frontend/public/images/reading-room-night.webp`，1536×1024，165182 字节。

二者共用构图，没有外部屋顶、外墙、模型底座和网页文字。图片本身不预绘渐隐，组件以 CSS mask 与各主题背景衔接。原版深紫及夜景紫选择夜景，其余四套选择日景。旧版 cutaway 素材不再由页面引用。

日景最终提示词：

> Produce ONLY the interior photograph/illustration used as the HERO BACKGROUND in the reference, no website. Reproduce the reference reading-room scene and camera closely: big windows and green trees on the left, rear bookcase on the right, pale oak study desks and cream chairs, soft natural daylight, tiny white robot with purple face near the far-right floor. The camera is INSIDE the room looking diagonally toward the window and bookshelf. This is an immersive full-bleed interior, never a freestanding model. All furniture, floor and ceiling are naturally cut by the rectangular image edges. NO exterior roof, NO outer walls, NO room silhouette, NO cutaway, NO floor slab or pedestal. Image fills every pixel, no white margin, no alpha, no vignette, no pre-painted edge fading. Neutral white interior, natural wood, realistic diffuse daylight. Preserve enough quiet left-side window/wall area for later CSS overlay. Absolutely no text, navigation, cards, buttons, signs, arrows, seat numbers, status dots, bubbles, printed book titles, or UI. Do not include the webpage from the reference. Wide landscape 1536x1024. This is a production background asset to be blended in CSS, not an entire generated webpage.

夜景最终提示词：

> Create the NIGHT lighting companion of this exact reading-room hero background asset. Preserve precisely all camera framing, room geometry, windows, bookcase, furniture positions, cream chairs, plant, tiny robot and every silhouette. Change only lighting: blue evening outside windows with visible trees/campus, gentle warm-neutral ceiling lights indoors, no harsh yellow/orange wash, realistic natural materials, quiet medium-dark exposure with visible desk detail. Same full-bleed interior, NO external roof, building outline, floor slab or cutaway. No webpage, text, numbers, signs, status markers, UI, speech bubbles, logos, borders or edge fading. No transparent margins or matte. Same 1536x1024 landscape dimensions and crop, fill every pixel; background blending is done later in CSS. Do not add any objects or change composition.

## 布局与兼容

`LibraryScene` 读取主题的 `heroTone`，以装饰层放在首屏背景中，禁止捕获点击。左右图文不再使用完整模型容器；图片延伸到右侧边缘，左、下边缘渐隐。手机按文案与操作、阅读室局部的顺序排布。欢迎页取消旧的整屏主区域最小高度，主题控件适配首屏底色。首次访问欢迎、直接进入、六主题存储、云转场及登录返回行为继续沿用。

## 验证

```text
npm --prefix frontend run build
node scripts/check-theme-switching.mjs
node scripts/check-home-navigation.mjs
node scripts/check-scene-fusion.cjs
```

场景检查使用隔离浏览器和只读模拟接口，在 320、390、1024、1440、1920px 下检查六主题的首页与欢迎页，共输出 60 张真实浏览器截图到 `output/scene-fusion/`。验证明暗映射、横向溢出、手机操作顺序、欢迎页上方留白和主操作点击区域；结果保存在 `checks.json`。其他主题与导航回归沿用原有脚本。
