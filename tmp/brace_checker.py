import sys

with open("app/src/main/java/com/example/ui/screens/TenantDetailAndEviction.kt") as f:
    code = f.read()

depth = 0
in_str = False
in_char = False
in_line_comment = False
in_block_comment = False
i = 0
n = len(code)
line_num = 1
line_depths = []

while i < n:
    c = code[i]
    if c == '\n':
        line_depths.append((line_num, depth))
        line_num += 1
        in_line_comment = False
        i += 1
        continue
    if in_line_comment:
        i += 1
        continue
    if in_block_comment:
        if c == '*' and i + 1 < n and code[i+1] == '/':
            in_block_comment = False
            i += 2
        else:
            i += 1
        continue
    if in_str:
        if c == '\\':
            i += 2
            continue
        elif c == '"':
            in_str = False
            i += 1
            continue
        else:
            i += 1
            continue
    if in_char:
        if c == '\\':
            i += 2
            continue
        elif c == "'":
            in_char = False
            i += 1
            continue
        else:
            i += 1
            continue
    if c == '/' and i + 1 < n and code[i+1] == '/':
        in_line_comment = True
        i += 2
        continue
    if c == '/' and i + 1 < n and code[i+1] == '*':
        in_block_comment = True
        i += 2
        continue
    if c == '"':
        in_str = True
        i += 1
        continue
    if c == "'":
        in_char = True
        i += 1
        continue
    if c == '{':
        depth += 1
    elif c == '}':
        depth -= 1
    i += 1

line_depths.append((line_num, depth))
print("Final depth at end of file:", depth)
lines = code.split('\n')
for ln, d in line_depths:
    if ln >= 1830 and ln <= 1860:
        print(f"Line {ln} (depth {d}): {lines[ln-1][:60]}")
    if ln >= 2695 and ln <= 2706:
        print(f"Line {ln} (depth {d}): {lines[ln-1][:60]}")
    if ln >= 2820:
        print(f"Line {ln} (depth {d}): {lines[ln-1][:60]}")
