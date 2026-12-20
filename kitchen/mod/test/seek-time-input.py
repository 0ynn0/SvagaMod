"""Check the built APK's native time-input fix.

Run dexdump -d on classes*.dex, then:
  python3 kitchen/mod/test/seek-time-input.py classes*.txt
The unpatched APK must fail: Go reads the NumberPicker before committing typed text.
"""
import re
import sys
from collections import deque

picker = "Landroid/widget/NumberPicker;"
dialog = "Ltv/twitch/android/shared/player/overlay/seekable/SeekToDialogFragment;"
checked = 0
for path in sys.argv[1:]:
    previous = deque(maxlen=2)
    with open(path, errors="replace") as source:
        for line in source:
            instruction = re.search(r"\|[0-9a-f]+: (.*?)(?: //.*)?$", line)
            if not instruction:
                continue
            code = instruction[1]
            read = re.fullmatch(r"invoke-virtual \{(v\d+)\}, " + re.escape(picker) + r"\.getValue:\(\)I", code)
            if read and any(dialog in item and picker in item for item in previous):
                reg = read[1]
                assert len(previous) == 2 and previous[-2].startswith("iget-object " + reg + ","), (path, code, previous)
                assert dialog in previous[-2] and picker in previous[-2], (path, previous)
                assert previous[-1] == f"invoke-virtual/range {{{reg}}}, {picker}.clearFocus:()V", (path, previous)
                checked += 1
            previous.append(code)
assert checked == 3, f"expected hour, minute and second input commits, found {checked}"
print("Typed seek time: all three NumberPickers commit before Go reads them")
