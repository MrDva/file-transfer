import re
with open(r'D:\project\file-transfer\scripts\_make_html.py', 'rb') as f:
    src = f.read().decode('utf-8')
for m in re.finditer(r'"""', src):
    pos = m.start()
    line_no = src.count(chr(10), 0, pos) + 1
    print('triple-quote at byte', pos, 'line', line_no)
