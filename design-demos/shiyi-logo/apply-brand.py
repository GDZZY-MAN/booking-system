from pathlib import Path

root = Path(__file__).resolve().parents[2]
files = list((root / 'frontend/src').rglob('*.vue'))
files += [root / 'README.md', root / 'scripts/check-home-navigation.mjs']
for file in files:
    text = file.read_text(encoding='utf-8')
    if '有约' in text:
        file.write_text(text.replace('有约', '时宜'), encoding='utf-8', newline='')
        print(file.relative_to(root))
