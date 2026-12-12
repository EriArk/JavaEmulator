# SPDX-License-Identifier: MIT
"""Palm IPK, Firefox OS, Tizen WGT and BlackBerry WebWorks packages."""
import json
from packaged import ROOT, zipped, ipk

for slug, target in [('cloud-sort', 'ipk'), ('harbour-hop', 'ipk'), ('bloom-loop', 'zip'),
                     ('ice-rink', 'zip'), ('comet-line', 'wgt'), ('night-vault', 'bar'), ('pixel-weave', 'bar')]:
    folder = ROOT / slug
    title = slug.title().replace('-', '')
    identity = 'art.abysstail.games.' + slug.replace('-', '')
    files = {'game.js': (folder / 'game.js').read_bytes(), 'LICENSE': (folder / 'LICENSE').read_bytes(),
             'index.html': (ROOT / 'microkit' / 'pocket.html').read_text().replace('@TITLE@', title).encode()}
    if target == 'ipk':
        files['appinfo.json'] = json.dumps(dict(id=identity, title=title, type='web', version='1.0.0',
                                               main='index.html', vendor='AbyssME contributors')).encode()
        package = ipk(files, identity)
    else:
        if target == 'zip':
            files['manifest.webapp'] = json.dumps(dict(name=title, launch_path='/index.html', version='1.0.0',
                                                      developer=dict(name='AbyssME contributors'))).encode()
        else:
            app = f'<tizen:application id="AbysGame01.{title}" package="AbysGame01" required_version="2.3"/>' if target == 'wgt' else ''
            files['config.xml'] = f'''<widget xmlns="http://www.w3.org/ns/widgets" xmlns:tizen="http://tizen.org/ns/widgets"
 id="https://abysstail.art/{slug}" version="1.0.0">{app}<name>{title}</name><content src="index.html"/></widget>'''.encode()
        if target == 'bar':
            files = {'native/' + k: v for k, v in files.items()}
            files['META-INF/MANIFEST.MF'] = f'''Manifest-Version: 1.0
Package-Name: {identity}
Package-Version: 1.0.0.0

Application-Name: {title}
Application-Version: 1.0.0.0
Application-Requires-System: BlackBerry 10/10.0.0.0

Entry-Point-Type: Qnx/WebKit
Entry-Point-Name: {title}
Entry-Point-Orientation: auto

'''.replace('\n', '\r\n').encode()
        package = zipped(files)
    (folder / (title + '.' + target)).write_bytes(package)
