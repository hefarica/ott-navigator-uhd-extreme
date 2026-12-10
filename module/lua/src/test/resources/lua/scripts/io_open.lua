-- malicious: direct file access through io
local f = io.open('/data/local/tmp/x', 'r')
if f then f:close() end
