import re, sys
s = open(sys.argv[1], encoding="utf-8").read()
m = re.search(r'text="' + re.escape(sys.argv[2]) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
print("" if not m else f"{(int(m[1]) + int(m[3])) // 2} {(int(m[2]) + int(m[4])) // 2}")
