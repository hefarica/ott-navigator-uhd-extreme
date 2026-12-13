-- No libraries or host functions. All inputs and the single decision are numeric.
-- 0 steady, 1 fill, 2 burst, 3 prepare, 4 renew a genuinely stalled connection.
local reserve, target, loss, kbps, minimum, silent, floor, restored, horizon, last, slow, loading = ...
local percent = reserve * 100 / target
local declining = loss > 300
local projected = reserve - loss * horizon / 1000
local low_rate = kbps * 100 < minimum * 80
if loading == 1 and declining and slow >= 3 and percent < floor
    and (silent >= 2000 or (low_rate and slow >= 6 and projected < 0)) then
    return 4
end
if loading == 1 and declining and (silent >= 1050 or (low_rate and slow >= 2))
    and (projected < target * floor / 100 or percent < 45) then
    return 3
end
if percent < floor or (declining and (low_rate or silent >= 900))
    or (last >= 2 and percent < restored) then
    return 2
end
if reserve < target - 400 or (last == 1 and reserve < target) then
    return 1
end
return 0
