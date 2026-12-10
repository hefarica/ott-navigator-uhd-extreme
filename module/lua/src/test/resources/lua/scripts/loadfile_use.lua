-- malicious: arbitrary code loading through loadfile
loadfile('/sdcard/evil.lua')()
