#!/bin/bash
UA="Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
hd() { echo; echo "################ $1"; }
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
for k in keyword title; do
hd "safahat $k"; curl -sL -A "$UA" -H "Accept-Language: ar,en;q=0.8" --max-time 60 "https://www.safahat.org/search/$k/$(enc 'توفيق الحكيم')/" -o /tmp/s.html -w "%{http_code} %{size_download}\n"
python3 - <<'PY'
import re
h=open('/tmp/s.html',encoding='utf-8',errors='ignore').read()
ids=re.findall(r'contributors/(\d+)/',h); print('contributor ids',len(ids),ids[:5])
bids=re.findall(r'books/(\d+)/',h); print('book ids',len(bids),bids[:5])
for m in list(re.finditer(r'contributors/\d+/',h))[:2]: print(repr(h[m.start()-300:m.end()+200]))
print('script json?', len(re.findall(r'<script[^>]*>',h)), 'has __NEXT_DATA__', '__NEXT_DATA__' in h)
i=h.find('نتائج'); print(repr(h[i-200:i+400]) if i>0 else 'no نتائج')
PY
done
hd "golden"; curl -s -A "$UA" -H "Accept: application/json" --max-time 30 -o /dev/null -w "%{http_code} %{time_total}\n" "https://api.goldenshamela.com/api/guest/book?page=1"; curl -s -A "$UA" --max-time 30 -o /dev/null -w "site %{http_code} %{time_total}\n" "https://goldenshamela.com/"
