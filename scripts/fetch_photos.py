"""Fetch attributed, openly licensed sign photographs for the design prototype."""
import html
import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FILES = {
    'entrance': '입구 (1).jpg',
    'pharmacy': 'COVID19 South Korea pharmacy with sold out sign.jpg',
    'cafe': '2012-05-11 shop sign of Starbucks in Insadong.jpg',
    'shelter': 'Korean shelter sign.JPG',
    'street': 'Seoul signs.jpg',
    'library': 'Korea-Seoul-Namsan Public Library-01.jpg',
    'bicycle': '보성체육공원 자전거 보관소.jpg',
    'restaurants': '2012-05-11 shop buildings in Insadong.jpg',
}

def request(url):
    for attempt in range(5):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers={
                'User-Agent': 'KoreanSignSwipeDesign/0.1 (educational local prototype)'}), timeout=30)
        except urllib.error.HTTPError as error:
            if error.code not in (429, 503) or attempt == 4:
                raise
            time.sleep(3 * (attempt + 1))

def clean(value):
    return html.unescape(re.sub('<[^>]+>', '', value)).strip()

def main():
    target = ROOT / 'assets' / 'photos'
    target.mkdir(parents=True, exist_ok=True)
    credits_file = ROOT / 'assets' / 'photo-credits.json'
    previous = json.loads(credits_file.read_text(encoding='utf-8')) if credits_file.exists() else {}
    credits = {key: value for key, value in previous.items() if key in FILES}
    for key, filename in FILES.items():
        if key in credits and (target / (key + '.jpg')).exists():
            continue
        query = urllib.parse.urlencode(dict(action='query', format='json',
            prop='imageinfo', iiprop='url|extmetadata', iiurlwidth=1200,
            titles='File:' + filename))
        pages = json.load(request('https://commons.wikimedia.org/w/api.php?' + query))['query']['pages']
        info = next(iter(pages.values()))['imageinfo'][0]
        metadata = info['extmetadata']
        license_name = metadata.get('LicenseShortName', {}).get('value', '')
        if not any(allowed in license_name for allowed in ('CC BY', 'Public domain', 'CC0')):
            raise RuntimeError('Unsupported image license: ' + license_name)
        image_url = info.get('thumburl', info['url']).split('?')[0]
        photo_file = target / (key + '.jpg')
        if not photo_file.exists():
            try:
                payload = request(image_url).read()
            except Exception:
                payload = request(info['url'].split('?')[0]).read()
            photo_file.write_bytes(payload)
        credits[key] = dict(file='assets/photos/' + key + '.jpg', title=filename,
            author=clean(metadata['Artist']['value']), license=license_name,
            licenseUrl=metadata.get('LicenseUrl', {}).get('value', ''),
            source=info['descriptionurl'], original=info['url'].split('?')[0],
            modification='Display resize only; source photograph is not cropped or retouched.')
        (ROOT / 'assets' / 'photo-credits.json').write_text(json.dumps(credits, ensure_ascii=False, indent=2), encoding='utf-8')
        print(key, photo_file.stat().st_size, license_name, flush=True)
        time.sleep(2)

if __name__ == '__main__':
    main()
