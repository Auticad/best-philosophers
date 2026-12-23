"""Esporta i dati della dimostrazione da un'app in esecuzione: python scripts/esporta-demo.py [indirizzo] (chiede la password).
Escono solo contenuti del progetto: niente chat, appunti, schede salvate, modifiche personali o consumi."""
import getpass, http.cookiejar, json, os, pathlib, sys, urllib.parse, urllib.request

base = sys.argv[1] if len(sys.argv) > 1 else 'http://localhost:8095'
jar = http.cookiejar.CookieJar()
web = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def token():
    try:
        web.open(base + '/api/auth/me').read()
    except urllib.error.HTTPError:
        pass
    return next(c.value for c in jar if c.name == 'XSRF-TOKEN')


def get(path):
    return json.load(web.open(base + path))


password = os.environ.get('BP_PASSWORD') or getpass.getpass('Password di admin: ')
form = urllib.parse.urlencode({'username': 'admin', 'password': password}).encode()
web.open(urllib.request.Request(base + '/api/auth/login', form, {'X-XSRF-TOKEN': token()}))

people = get('/api/philosophers')
cards = {p['slug']: get('/api/philosophers/' + p['slug']) for p in people}
fallacies = get('/api/fallacies')
details = {f['slug']: get('/api/fallacies/' + f['slug']) for f in fallacies}
edited = [k for k, v in {**cards, **details}.items() if v['edited']]
if edited:
    sys.exit('Ripristina prima le voci modificate da te, o finirebbero online: ' + ', '.join(edited))

root = pathlib.Path(__file__).resolve().parent.parent
sources = {s['key']: s for d in [*cards.values(), *details.values()] for s in d['cited']}
import yaml  # noqa: E402  (pip install pyyaml)
for s in yaml.safe_load((root / 'backend/src/main/resources/content/fonti.yml').read_text('utf-8'))['sources']:
    sources.setdefault(s['key'], {**s, 'accessed': str(s['accessed'])})
quiz = [{'id': q['id'], 'area': q['area'], 'question': q['question'], 'options': q['options'],
         'outcome': {'right': q['options'][0], 'explanation': q['explanation'], 'link': q['link'], 'cited': [sources[k] for k in q['sources']]}}
        for q in yaml.safe_load((root / 'backend/src/main/resources/content/quiz.yml').read_text('utf-8'))['questions']]
exercises = [{'slug': s, 'name': d['philosopher']['name'], **{k: x[k] for k in ('title', 'situation', 'question')}}
             for i in range(3) for s, d in cards.items() for x in d['card']['exercises'][i:i + 1]]
out = root / 'frontend/demo/data.json'
out.parent.mkdir(exist_ok=True)
out.write_text(json.dumps({'philosophers': people, 'cards': cards, 'fallacies': fallacies, 'fallacyCards': details, 'exercises': exercises,
                           'quiz': quiz, 'map': get('/api/map')}, ensure_ascii=False, separators=(',', ':')), 'utf-8')
print(f'{out}: {out.stat().st_size // 1024} KB, {len(cards)} filosofi, {len(details)} fallacie, {len(quiz)} domande')
