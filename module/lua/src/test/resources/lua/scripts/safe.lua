-- safe script: no forbidden globals and no privileged command
local function on_pause(name, value)
    mp.osd_message('paused=' .. tostring(value))
end
mp.observe_property('pause', 'bool', on_pause)
