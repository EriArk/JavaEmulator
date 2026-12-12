-- SPDX-License-Identifier: MIT
-- TideLock. Turn the crank to wind the anchor up and down.
local pd, g = playdate, playdate.graphics
local depth, reef, gap, points = 96, 320, 83, 0
local active, last = false, 0
local function line(x,y,x2,y2)
    g.drawLine(x,y,x2,y2)
end
function pd.update()
    local now = pd.getCurrentTimeMilliseconds()
    local elapsed = math.min(70,now-last)
    last = now
    if not active and pd.buttonJustPressed(pd.kButtonA) then
        depth,reef,gap,points,active = 96,350,83,0,true
    end
    local turn = pd.getCrankChange()
    depth = math.max(55, math.min(228, depth + turn * 0.55))
    if active then
        reef = reef - elapsed * math.min(0.24,0.098+points*0.009)
        if reef < 82 and reef > 40 and (depth<gap+10 or depth>gap+54) then active=false end
        if reef < -25 then
            points = points+1
            reef = 400
            gap = 53 + (points*71)%102
        end
    end
    g.clear(g.kColorWhite)
    g.setColor(g.kColorBlack)
    g.drawText("TIDE LOCK    /    "..points.." gates",14,5)
    for i=0,20 do
        line(i*20,40,i*20+10,37)
        line(i*20+10,37,i*20+20,40)
    end
    g.fillRect(45,29,46,8)
    g.fillRect(60,21,18,8)
    line(69,38,69,depth+5)
    line(64,depth-5,74,depth-5)
    line(59,depth,69,depth+8)
    line(69,depth+8,79,depth)
    for i=1,18 do
        local x=(i*73+math.floor(reef/3))%400
        local y=56+(i*67)%178
        g.drawRect(x,y,3,3)
    end
    g.fillRect(reef,40,18,gap-40)
    g.fillRect(reef,gap+64,18,240-gap-64)
    g.fillRect(reef-3,gap-5,24,5)
    g.fillRect(reef-3,gap+64,24,5)
    if not active then
        g.setColor(g.kColorWhite)
        g.fillRect(96,100,215,61)
        g.setColor(g.kColorBlack)
        g.drawRect(96,100,215,61)
        g.drawText("Crank to raise or lower",108,108)
        g.drawText("A   /   Sail",108,132)
    end
end
