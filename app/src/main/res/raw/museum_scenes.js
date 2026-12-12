// SPDX-License-Identifier: GPL-3.0-only
'use strict';

// Each panorama is drawn in a 600 × 480 frame. Keep landmarks near the
// inner thirds so that a square handheld can crop the outer edges.
function museumScene(id, step) {
  if (id === 'tour-07') return $('japan-scene').content.cloneNode(true);

  const sky = 'var(--sky)', sun = 'var(--sun)', mist = 'var(--horizon)';
  const far = 'var(--far)', town = 'var(--town)', ink = '#26213f', light = '#fff1cb';
  const jade = '#53cbbc', rose = '#f46f68', gold = '#ffc36b', ice = '#aff7f2';
  const hour = Math.min(5, Math.max(0, (Number(step) || 1) - 1));
  const repeat = (n, draw) => Array.from({length:n}, (_,i) => draw(i)).join('');
  const path = (d, fill) => `<path d="${d}" fill="${fill}"/>`;
  const line = (d, color, w=4) => `<path d="${d}" stroke="${color}" stroke-width="${w}" fill="none"/>`;
  const dot = (x,y,r,c) => `<circle cx="${x}" cy="${y}" r="${r}" fill="${c}"/>`;
  const box = (x,y,w,h,c,r=0) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${c}"/>`;
  const group = (art, transform='', opacity=1) => `<g transform="${transform}" opacity="${opacity}">${art}</g>`;
  const place = (x,y,art,scale=1,angle=0) => group(art,`translate(${x} ${y}) rotate(${angle}) scale(${scale})`);
  const star = (x,y,s,c=light) => place(x,y,path('M0-15Q1-1 11 0Q1 1 0 15Q-1 1-11 0Q-1-1 0-15',c),s);
  const stars = repeat(36,i => star(18+i*149%566,22+i*79%312,.24+(i%5)*.19));
  const rings = (x,y,n,c,size=23) => repeat(n,i =>
    `<circle cx="${x}" cy="${y}" r="${(i+1)*size}" stroke="${c}" stroke-width="3" fill="none"/>`);
  const clouds = group(repeat(8,i => box((i*157+hour*8)%580-50,63+i*47%162,68+i*43%136,5+i%3*3,light,6)),'',.61);
  const mountain = path('M0 290L100 184L160 229L280 139L365 226L466 141L600 269V480H0Z',far)
    +path('M0 235L125 273L209 238L350 292L526 191L600 241V480H0Z',town);
  const blocks = (base,color) => repeat(18,i => {
    const y = base - (i*41%109);
    return box(i*34,y,35,480-y,color) + group(box(i*34+3,y+5,28,480-y,'url(#lit)'),'',hour>=4?.72:.29);
  });
  const city = clouds+blocks(306,far)+blocks(385,town)+blocks(462,ink);
  const waves = repeat(5,i => path('M0 '+(263+i*39)+'q85-31 165 0t165 0t165 0t165 0v260H0Z',[far,town,ink,town,ink][i]));
  const grid = box(0,0,600,480,'url(#graph)');
  const wire = (x,y,c) => place(x,y,line('M0 0V94L-45 139V202',c,5)+dot(-45,206,10,c)+dot(-45,206,5,ink));
  const tower = place(457,103,line('M-35 219L0 0 35 219M-21 136L30 187H-30L21 136H-21L13 88H-13L6 45',ink,7)
    +rings(0,0,3,light,21)+dot(0,0,10,rose));
  const orbit = group(rings(414,141,6,ice,41),'',.38);
  const night = group(box(0,0,600,480,ink),'',.6)+stars;
  const burst = (x,y,c) => group(repeat(16,i => place(x,y,path('M0 0L-52-750H52Z',c),1,i*22.5)),'',.23);
  const note = line('M0 0V-58L44-66V-10',ink,9)+dot(-9,0,14,ink)+dot(35,-10,14,ink);
  const key = (x,y,c) => box(x,y,63,60,ink,12)+box(x,y,63,52,c,12)+box(x+12,y+9,30,5,light,2);
  const gem = path('M0-24L19 0 0 24-19 0Z',gold)+path('M0-24V24L-19 0Z',rose);
  const game = repeat(13,i => box(i*50,312-i%3*14,50,180,town)+box(i*50,312-i%3*14,50,12,jade));
  const trees = repeat(15,i=>place(i*43,403,path('M-34 0L0-107L34 0Z',ink),.7+i*37%10/12));
  const shelf = repeat(13,i=>box(50*i,305-i*31%62,44,205,[town,far,ink,rose][i%4],6)
      +box(50*i+6,319-i*31%62,32,5,light));
  const pane = box(0,0,600,480,'url(#dusk)')+group(stars,'',hour===5?.92:.22);
  const x = [424,402,328,230,171,439][hour], y = [166,109,79,124,186,105][hour];
  const skyDisc = dot(x,y,70,sun)+group(dot(x,y,95,sun),'',.18);

  // Only fixed illustration geometry goes into the SVG. The route ID
  // selects a drawing; device names and story text stay in the HTML reader.
  function landscape() {
    switch (id) {
      case 'tour-01': // A lit arcade in a pocket of the city
        return city+box(50,95,188,284,ink,16)+box(58,107,172,60,rose,9)
          +repeat(5,i=>star(81+i*32,138,1,light))+box(76,186,133,87,jade,6)
          +line('M112 315v-32',light,8)+dot(112,279,15,rose)+star(430,63,1.5,light);
      case 'tour-02': // Segmented LCD glass
        return group(box(0,0,600,480,'#9eae69'),'',.56)+group(grid,'',.33)
          +group(repeat(5,i=>place(48+i*113,88,repeat(3,j=>box(6,j*62,60,12,ink,6))
            +repeat(4,j=>box(j%2*60,9+Math.floor(j/2)*62,12,56,ink,6)),1,-7)),'',.38)
          +repeat(11,i=>box(i*59,333-i%3*18,49,13,town,6))+box(0,384,600,96,ink);
      case 'tour-03': return city+tower+line('M0 102Q122 179 298 101',ink,4)
          +repeat(4,i=>dot(95+i*23,132+i,6,ink));
      case 'tour-04': // Folded blueprint
        return group(box(0,0,600,480,'#175d86'),'',.72)+grid
          +line('M120 0V480M477 0V480M0 92H600M0 370H600M59 66H541L528 59M541 66L528 73',ice,2)
          +rings(465,121,3,light,21)+place(96,365,box(0,-21,362,42,gold)+repeat(36,i=>box(i*10,-21,2,i%5?10:23,ink)),1,-36);
      case 'tour-05':
        return group(repeat(6,i=>repeat(8,j=>key(84*j-40,76*i-4,[town,far,sky,far,ink][(i*3+j)%5]))),'rotate(-15 300 240)',.84)
          +group(path('M0 420L600 50V480H0Z',town),'',.27);
      case 'tour-06':
        return clouds+mountain+path('M0 480L303 235H324L600 480Z',ink)
          +path('M264 480L311 235H315L349 480Z',light)+repeat(5,i=>box(78+i*91,192-i*29,52,18+i*29,jade,7));
      case 'tour-08': // Seoul tower above the Han
        return clouds+mountain+place(451,37,box(-8,90,16,173,light)+box(-3,0,6,76,rose)
          +box(-25,61,50,45,ink,8)+box(-29,73,58,15,rose)+dot(0,0,5,light))
          +blocks(360,town)+box(0,360,600,120,far)+line('M0 373H600M0 409Q70 345 140 409T280 409T420 409T560 409',ink,8);
      case 'tour-09': // River lights and lanterns
        return clouds+blocks(315,far)+waves+line('M0 0Q288 112 600 0',ink)
          +repeat(5,i=>place(81+i*110,77+(2-Math.abs(i-2))*15,
            box(-4,19,8,49,gold)+box(-21,-40,42,80,ink,5)+box(-35,-32,70,64,rose,29)+box(-14,-32,28,64,gold,14)));
      case 'tour-10':
        return clouds+blocks(335,far)+repeat(9,i=>place(40+i*67,258-i*37%52,
          path('M-34 220V0L0-50 34 0V220Z',i%2?town:ink)+box(-23,0,46,130,'url(#lit)')))
          +place(453,108,box(-22,0,44,200,town)+path('M-30 0L0-88 30 0Z',ink)+dot(0,20,16,light)+line('M0 10V20H10',ink));
      case 'tour-11':
        return city+place(151,43,box(-21,98,42,208,town)+box(-13,57,26,73,town)+box(-4,0,8,100,town))
          +line('M-20 103Q289 337 620 90M139 3V390M459 0V410',rose,13)
          +repeat(13,i=>box(i*50,212-Math.pow(i-6,2)*3,4,140,rose))+box(0,302,600,22,rose);
      case 'tour-12':
        return city+repeat(10,i=>place(i*68-6,50,box(0,0,68,78,i%2?light:rose)+dot(34,78,34,i%2?light:rose)))
          +box(0,0,600,51,town)+box(0,380,600,100,ink);
      case 'tour-13':
        return path('M0 0H409L191 480H0Z',town)+burst(300,240,light)
          +place(142,111,box(-16,-52,32,104,ink,6)+box(-52,-16,104,32,ink,6))
          +dot(438,122,31,rose)+dot(494,75,29,jade)+star(392,61,1.4);
      case 'tour-14': // Stadium floodlights and running lanes
        return clouds+blocks(322,town)+repeat(2,i=>place(127+346*i,98,
          box(-6,0,12,210,ink)+box(-53,-32,106,64,ink,7)+repeat(8,j=>dot(j%4*24-36,j<4?-13:13,10,light)),1,i?10:-10))
          +path('M0 295H600V480H0Z',rose)+repeat(5,i=>line('M0 '+(322+i*38)+'L600 '+(294+i*19),light));
      case 'tour-15':
        return night+orbit+place(432,141,
          path('M0 38L-16 184 22 141Z',gold)+path('M-18 31L-50 65-31-5H31L50 65 18 31Z',rose)
          +path('M-19 40Q-43-36 0-89Q43-36 19 40Z',light)+dot(0,-13,17,ink)+dot(0,-13,12,jade),1,25)
          +repeat(8,i=>dot(i*86,396-i*17%64,71,far));
      case 'tour-16': // Opposing forces on a strategy board
        return grid+repeat(6,i=>repeat(9,j=>group(box(j*72,i*72,72,72,(i+j)%2?town:far),'',.55)))
          +repeat(2,i=>place(122+i*338,67,path('M-51 0V46L-29 66V178H-50V204H50V178H29V66L51 46V0H27V23H11V0H-11V23H-27V0Z',i?light:ink)))
          +path('M317 0L206 224H305L234 428L417 172H321L410 0Z',gold);
      case 'tour-17':
        return mountain+trees+place(423,104,path('M-95 0L81-34 9 33-5 68-24 23Z',light)
          +path('M-24 23L81-34-5 68Z',far)+path('M-8 21L81-34 5 35Z',ink))
          +line('M0 56Q124 71 86 144T193 184Q322 159 382 221',light,3);
      case 'tour-18': // Vinyl and a cassette
        return repeat(2,i=>place(65+i*376,107+i*35,dot(0,0,128,ink)+group(rings(0,0,12,far,10),'',.53)
          +dot(0,0,52,i?rose:jade)+dot(0,0,9,ink)))+place(42,295,box(0,0,305,177,town,12)
          +box(17,17,271,90,light,6)+dot(72,66,31,ink)+dot(236,66,31,ink),1,-9)+place(321,88,note,.77,14);
      case 'tour-19':
        return clouds+game+repeat(6,i=>place(36+i*100,72+i%2*65,gem,.83))
          +path('M384 159H400V143H416V127H464V143H480V159H496V175H480V207H464V175H416V207H400V175H384Z',ink)
          +box(418,144,10,12,ice)+box(452,144,10,12,ice);
      case 'tour-20':
        return grid+group(repeat(9,i=>repeat(12,j=>box(j*50,54*i,42,46,(i*7+j*3)%5<2?town:far,5))),'',.52)
          +repeat(6,i=>place(i*88+70,94,box(-24,-39,48,78,ink,8)+repeat(4,j=>box(j*9-17,28,5,9,gold))
            +box(-16,-28,32,31,light,3),.95,i*9-18))+stars;
      case 'tour-21': {
        const cube = path('M0-70L64-33 0 5-64-33Z',ice)+path('M0 5L64-33V42L0 80Z',town)
          +path('M0 5L-64-33V42L0 80Z',jade);
        return night+skyDisc+repeat(15,i=>line('M300 232L'+(i*104-420)+' 480',far,3))
          +repeat(8,i=>line('M0 '+(233+i*i*5)+'h600',far,3))
          +place(438,132,cube,1.1,16)+place(137,82,cube,.62,-10)+place(85,243,cube,.32);
      }
      case 'tour-22':
        return grid+repeat(3,i=>place(135+i*157,113+i%2*162,
          rings(0,0,3,light,28)+dot(0,0,51,ink)+box(-9,-78,18,78,light,8)
          +dot(0,-77,34,rose)+dot(-10,-88,8,light),1,i?32:-25));
      case 'tour-23':
        return group(repeat(27,i=>box(22*i,216-i*61%156,13,2*(i*61%156)+13,town,6)),'',.5)
          +repeat(5,i=>line('M0 '+(86+i*21)+'c203 130 390-139 600 0',light,3))
          +place(427,120,note,1.21,12)+place(110,151,note,.9,-13)+place(115,312,note,.64,17);
      case 'tour-24':
        return burst(320,191,light)+repeat(10,i=>place(300,201,
          box(-28,-179,56,82,ink,9)+box(-21,-170,42,48,i===hour?rose:ice,3)
          +dot(0,-110,6,light),1,i*36));
      case 'tour-25':
        return shelf+repeat(5,i=>place(37+i*125,69+(i%2)*54,box(-62,-40,124,80,light,4)
          +line('M-61 37L0-5 61 37M-61-37L0 8 61-37',town,4)+dot(0,7,10,rose),.91,i*7-10));
      case 'tour-26':
        return night+repeat(2,i=>place(141+i*314,136,rings(0,0,5,ice,34)+dot(0,0,44,ink)
          +line('M-14-16L17 13 0 27V-27L17-13 -14 16',ice,6)))+repeat(9,i=>dot(195+i*26,136,6,gold));
      case 'tour-27':
        return clouds+mountain+place(446,131,box(-60,28,120,150,ink)+box(-20,-45,40,138,ink)
          +path('M-32-44L0-109 32-44ZM-72 33L-49-18-26 33ZM26 33L49-18 72 33Z',rose)
          +box(-9,-26,18,31,gold,9)+box(-15,93,30,108,far,15))
          +trees+path('M0 480L462 260 220 427 392 480Z',gold);
      case 'tour-28':
        return city+place(441,137,dot(0,0,102,ink)+dot(0,0,93,light)
          +repeat(12,i=>place(0,0,box(-3,-86,6,16,town),1,i*30))
          +line('M0 0V-59',ink,9)+place(0,0,line('M0 0V-74',rose,6),1,30+hour*6)+dot(0,0,8,ink));
      case 'tour-29': {
        const heart = path('M0 29L-32-2C-53-32-9-48 0-22C9-48 53-32 32-2Z',rose);
        return group(burst(276,240,light),'',.76)+repeat(7,i=>place(48+85*i,98+i%3*48,heart,.48+i%2*.49,i*8-21))
          +repeat(10,i=>dot(68*i,396-i*29%64,72,light))+place(105,270,heart,.83,-17)+stars;
      }
      case 'tour-30':
        return night+group(city,'',.46)+repeat(13,i=>group(box(59*i%470,54+i*25,63+(i*79%162),6+i%3*4,i%2?jade:rose),'',.72))
          +place(439,104,line('M-53 44L-18 9M18-9L53-44',light,10)+path('M-50 10L-13-27 12-2-25 35Z',light),1,-14);
      case 'tour-31':
        return group(box(0,0,600,480,'#126958'),'',.82)+group(grid,'',.5)
          +line('M91 64V174H231ZM91 153H112V174M354 88H403M354 103H403M427 107L440 127 458 59H560',light,5)
          +path('M0 357H600V480H0Z',town)+box(61,341,105,16,light,4)+place(419,164,
            box(0,0,46,300,gold)+repeat(29,i=>box(0,10*i, i%5?9:24,2,ink)),1,17);
      case 'tour-32':
        return shelf+place(300,176,path('M0-62Q-81-151-232-96V136Q-85 95 0 154Q85 95 232 136V-96Q81-151 0-62Z',light)
          +line('M0-62V154',far,5)+repeat(7,i=>line('M-195 '+(i*24-61)+'q107-27 163 7m64 0q56-34 163-7',far,4))
          +path('M139-115H170V-5L155-21 139-5Z',rose),1,-7);
      case 'tour-33':
        return clouds+repeat(7,i=>place(43+87*i,73+i%3*41,
          [dot(0,0,37,jade),path('M0-44L44 33H-44Z',rose),box(-36,-36,72,72,gold,5)][i%3],1,13*i))
          +repeat(9,i=>key(68*i,340-i%2*58,[jade,rose,gold][i%3]));
      case 'tour-34':
        return group(box(0,0,600,480,'#165849'),'',.73)+grid+repeat(8,i=>wire(58+i*69,i%3*48-26,gold))
          +repeat(3,i=>place(105+i*190,130+i%2*125,repeat(8,j=>box(-64,-48+j*13,128,6,light))
            +box(-45,-59,90,114,ink,8)+dot(-29,-42,6,ice),1,14-i*16))+repeat(10,i=>wire(69*i,284,ice));
      case 'tour-35':
        return clouds+game+repeat(3,i=>place(80+i*174,165+i%2*87,box(-31,0,62,184,town)
          +path('M-86 0Q0-191 86 0Z',rose)+dot(0,-68,14,light)+dot(33,-26,12,light)+dot(-35,-21,16,light),.85+i*.15))
          +repeat(9,i=>star(i*68+22,49+i*83%195,1.5,light));
      case 'tour-36':
        return night+burst(391,182,ice)+repeat(6,i=>place(377,190,
          line('M-70-70H70V70H-70Z',i%2?gold:ice,5),.49+i*.49,12*i+hour*5))
          +place(104,142,gem,1.52,21)+place(453,84,gem,1.17,-15);
      default: return mountain+trees;
    }
  }

  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg');
  svg.setAttribute('class','skyline');
  svg.setAttribute('viewBox','0 0 600 480');
  svg.setAttribute('preserveAspectRatio','xMidYMid slice');
  svg.setAttribute('aria-hidden','true');
  svg.innerHTML = `<defs>
    <linearGradient id="dusk" x2="0" y2="1"><stop stop-color="${sky}"/><stop offset=".77" stop-color="${mist}"/></linearGradient>
    <pattern id="lit" width="14" height="17" patternUnits="userSpaceOnUse">${box(0,0,7,9,light)}</pattern>
    <pattern id="graph" width="30" height="30" patternUnits="userSpaceOnUse">${line('M0 30V0H30',ice,2)}</pattern>
    <pattern id="paper" width="5" height="5" patternUnits="userSpaceOnUse">${dot(2,2,.75,ink)}</pattern>
  </defs>` + pane + skyDisc + landscape() + group(box(0,0,600,480,'url(#paper)'),'',.22);
  return svg;
}
