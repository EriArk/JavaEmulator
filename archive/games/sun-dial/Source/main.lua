-- SPDX-License-Identifier: MIT
-- SunDial. Match three bearings with a shrinking tolerance, then start a new chart.
local pd, g = playdate, playdate.graphics
local bearing, target, level, misses = 0, 60, 1, 0
local tip = "Turn the crank"
local function ray(degrees, radius)
    local rad = math.rad(degrees-90)
    return 120+math.cos(rad)*radius,120+math.sin(rad)*radius
end
function pd.update()
    bearing=(bearing+pd.getCrankChange())%360
    local window=18-level*4
    if pd.buttonJustPressed(pd.kButtonA) then
        if level==4 then
            level,misses,tip=1,0,"New chart"
            target=(target+67)%360
        elseif math.abs((bearing-target+180)%360-180)<=window then
            level=level+1
            target=(target+129+level*26)%360
            tip=level==4 and "Chart complete" or "On course!"
        else
            misses=misses+1
            tip="Try again"
        end
    end
    g.clear(g.kColorWhite)
    g.setColor(g.kColorBlack)
    for i=0,59 do
        local x,y=ray(i*6,107)
        local u,v=ray(i*6,i%5==0 and 93 or 102)
        g.drawLine(x,y,u,v)
    end
    for i=-window,window do
        local x,y=ray(target+i,88)
        g.fillRect(x-2,y-2,5,5)
    end
    local x,y=ray(bearing,80)
    g.drawLine(120,120,x,y)
    g.fillRect(x-3,y-3,7,7)
    g.fillRect(116,116,9,9)
    g.drawText("SUN DIAL",246,28)
    g.drawLine(246,53,380,53)
    g.drawText("Marks    "..(level-1).."/3",246,67)
    g.drawText("Misses   "..misses,246,94)
    g.drawText(tip,246,143)
    g.drawText(level==4 and "A   /   Replay" or "A   /   Confirm",246,179)
end
