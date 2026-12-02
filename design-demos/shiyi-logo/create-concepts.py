from pathlib import Path
import json

out = Path(__file__).resolve().parent
concepts = [
    ('a', '合时', '四片弧面围合，在中心留出交会的空间。', '<path d="M116 32V112H36C36 67.82 71.82 32 116 32Z M36 136H116V216C71.82 216 36 180.18 36 136Z M140 32C184.18 32 220 67.82 220 112H140V32Z M140 136H220C220 180.18 184.18 216 140 216V136Z"/>'),
    ('b', '时隙', '圆环中的一道切口，为恰好的时刻留出位置。', '<path d="M128 32A96 96 0 1 0 224 128H184A56 56 0 1 1 128 72V32Z"/><path d="M154 32H224V102H184V72H154V32Z"/>'),
    ('c', '宜窗', '把「宜」的屋檐与日光，收进一扇简洁的窗。', '<path d="M112 24H144V48H200C217.67 48 232 62.33 232 80V104H192V88H64V104H24V80C24 62.33 38.33 48 56 48H112V24Z"/><path fill-rule="evenodd" d="M56 116H200V224H56V116Z M92 144V160H164V144H92Z M92 180V196H164V180H92Z"/>'),
]

for key, name, note, shapes in concepts:
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" role="img" aria-labelledby="title"><title id="title">时宜 — {name}概念</title><g fill="#17191c">{shapes}</g></svg>'
    (out / f'{key}-symbol.svg').write_text(svg, encoding='utf-8')

cards = []
for key, name, note, shapes in concepts:
    art = f'<svg viewBox="0 0 256 256" aria-hidden="true"><g fill="currentColor">{shapes}</g></svg>'
    sizes = ''.join(f'<div>{art}<span>{size} px</span></div>' for size in [])
    sizes = ''.join(f'<div><span class="sized" style="width:{size}px;height:{size}px">{art}</span><small>{size} px</small></div>' for size in [64,32,16])
    cards.append(f'''<article><div class="label"><span>{key.upper()} / {name}</span>{'<b>推荐方向</b>' if key == 'b' else ''}</div>
    <div class="hero">{art}</div><div class="lockup">{art}<span>时宜</span></div><p>{note}</p>
    <div class="reverse">{art}<span>时宜</span></div><div class="sizes">{sizes}</div>
    <div class="nav"><div>{art}<strong>时宜</strong></div><span>找座位</span><span>约服务</span></div></article>''')

html = '''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>时宜 · 标识方向</title>
<style>*{box-sizing:border-box}body{margin:0;background:#f2f3f4;color:#17191c;font-family:'Microsoft YaHei UI','PingFang SC',sans-serif}main{max-width:1460px;margin:auto;padding:46px 44px 28px}header{display:flex;justify-content:space-between;align-items:end;margin-bottom:30px}h1{font-size:32px;font-weight:500;letter-spacing:3px;margin:0 0 10px}header p{font-size:14px;color:#656970;margin:0}header aside{font-size:13px;color:#656970}.grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:22px}article{background:white;border:1px solid #dddfe2;padding:24px 26px 18px}.label{display:flex;justify-content:space-between;align-items:center;font-size:15px}.label b{font-size:12px;font-weight:400;color:#50545a;border-bottom:1px solid #74787d;padding:3px 0}.hero{height:252px;display:grid;place-items:center}.hero svg{width:176px;height:176px}.lockup{display:flex;justify-content:center;align-items:center;gap:14px;height:66px}.lockup svg{width:43px;height:43px}.lockup span{font-size:31px;font-weight:600;letter-spacing:4px}article p{font-size:13px;line-height:1.8;color:#656970;min-height:46px;margin:22px 0 18px}.reverse{height:98px;background:#17191c;color:white;display:flex;justify-content:center;align-items:center;gap:12px}.reverse svg{width:35px;height:35px}.reverse span{font-size:24px;letter-spacing:3px;font-weight:500}.sizes{display:flex;justify-content:center;gap:36px;align-items:end;height:125px;padding-bottom:14px}.sizes>div{display:flex;flex-direction:column;align-items:center;gap:10px}.sized{display:block}.sized svg{display:block;width:100%;height:100%}.sizes small{font-size:11px;color:#656970}.nav{border-top:1px solid #e9eaec;display:flex;align-items:center;gap:20px;height:64px;margin-top:12px}.nav>div{display:flex;align-items:center;gap:8px;margin-right:auto}.nav svg{width:26px;height:26px}.nav strong{font-size:18px;font-weight:600;letter-spacing:1px}.nav>span{font-size:12px;color:#656970}footer{font-size:12px;color:#656970;display:flex;justify-content:space-between;margin-top:22px;line-height:1.8}a{color:inherit}@media(max-width:850px){main{padding:26px 18px}.grid{grid-template-columns:1fr}header{display:block}header aside{margin-top:16px}footer{display:block}.hero{height:220px}}
</style><main><header><div><h1>时宜</h1><p>恰好的时间，恰好的安排。</p></div><aside>标识探索 / 黑白概念稿</aside></header><div class="grid">''' + ''.join(cards) + '''</div><footer><span>先看轮廓，再定颜色。图形均为独立矢量绘制。<br>字样为排版示意；选定方向后再精修字形与间距。</span><span>对比：独立标识 / 中文组合 / 反白 / 小尺寸 / 导航栏</span></footer></main></html>'''
(out / 'preview.html').write_text(html, encoding='utf-8')
(out / 'brief.md').write_text('''# 时宜标识探索

用户选名原话：「就时宜吧，按这个设计商标」。视觉要求：简约、高级、参考成熟品牌、不要 AI 感。采用 kaankiziltug/logo-design-skill，替代此前的 huashu-design 流程。

产品：校园空间、服务预约、学习搭子与日程。品牌不局限座位或美甲。载体以网站导航栏、移动端和 favicon 为先。现有通用图标不构成需保留的视觉资产。

探索过的概念：相向弧面、断开的圆环、宜字之窗、日晷长影、双 Y 字母、交叠座位、书页折角、对话引号、时字印章、双叶。排除双 Y（字母不能准确代表时宜）、座位与书页（过度限制业务）、日晷细线（小尺寸弱）、时字印章（信息太密）。构建前三个方向。

A 合时：模块化抽象标识；B 时隙：圆形与切口，兼具时间与留空的联想；C 宜窗：中文字形提炼。先以黑白比较，暂不制作成套品牌资产或替换线上组件。中文采用系统字体作为概念排版示意，未作为最终字标输出。

几何：256 方形画布。A 使用半径 80 的四个四分之一圆、24 的中缝；B 外圆半径 96、内圆半径 56，分离右上转角，缝隙 26；C 为屋檐和两个负形横槽。所有图形为闭合填充轮廓，无阴影、渐变、位图和字体依赖。
''', encoding='utf-8')
print('Created three SVG concepts and preview.html')
