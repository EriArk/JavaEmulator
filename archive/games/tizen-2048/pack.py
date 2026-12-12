# SPDX-License-Identifier: MIT
"""Package the MIT example from a local checkout of TizenTeam/tizen2048."""
import sys
from pathlib import Path
import re
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'microkit'))
from packaged import zipped
root = Path(sys.argv[1])
page = (root / 'index.html').read_text()
page = re.sub(r'^.*(?:apple-touch|favicon|_polyfill).*$', '', page, flags=re.M)
# Use installed fonts, omit vendor graphics, keep the full board visible on small screens.
page = page.replace('</body>', '''<script>
function fit(){
  var el=document.querySelector('.container');
  el.style.transformOrigin='top center';
  el.style.transform='scale('+Math.min(1,(innerHeight-12)/el.offsetHeight,innerWidth/el.offsetWidth)+')';
}
addEventListener('resize',fit);fit();
</script></body>''')
style = (root/'style/main.css').read_text().replace('@import url(fonts/clear-sans.css);','')
style += '\nbody{margin:4px 0;padding:0;overflow:hidden}\n'
xml = re.sub(r'<icon [^>]+/>','',(root/'config.xml').read_text()).replace('landscape','portrait')
xml = xml.replace('<name>2048</name>', '<name>2048 (Tizen)</name>')
files = {'LICENSE': (root/'LICENSE.txt').read_bytes(), 'config.xml':xml.encode(),
         'index.html':page.encode(), 'style/main.css':style.encode()}
for name in re.findall(r'<script src="(js/[^"]+)"',page):
    files[name] = (root/name).read_bytes()
Path(__file__).with_name('Tizen2048.wgt').write_bytes(zipped(files))
