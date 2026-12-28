"""Junta os icones de ../arte na pagina.html e gera index.html (arquivo unico, para publicar)."""
import base64, glob, json, os
A = os.path.dirname(os.path.abspath(__file__)); ic = {os.path.basename(p)[:-4]: 'data:image/png;base64,' + base64.b64encode(open(p, 'rb').read()).decode() for p in sorted(glob.glob(A + '/../../art/*.png'))}
s = open(A + '/pagina.html', encoding='utf-8').read(); assert '/*ICONES*/{}' in s
open(A + '/index.html', 'w', encoding='utf-8').write(s.replace('/*ICONES*/{}', json.dumps(ic))); print(len(ic), 'icones')
