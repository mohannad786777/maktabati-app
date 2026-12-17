#!/bin/bash
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36"
hd() { echo; echo "################ $1"; }
get() { curl -sL -A "$UA" -H "Accept-Language: ar" --max-time 60 "$@"; }
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
hd "safahat keyword search html around contributors"; get "https://www.safahat.org/search/keyword/$(enc 'توفيق الحكيم')/" -o /tmp/s.html -w "%{http_code} %{size_download}\n"; grep -o -E '.{200}contributors.{200}' /tmp/s.html | head -3; grep -c "contributors" /tmp/s.html
hd "safahat result block"; python3 - <<'PY'
import re
h=open('/tmp/s.html',encoding='utf-8',errors='ignore').read()
i=h.find('/books/'); print(h[i-600:i+900])
PY
hd "safahat contributor page"; get "https://www.safahat.org/contributors/80628197/" -o /tmp/c.html -w "%{http_code} %{size_download}\n"; grep -o -E 'href="[^"]*books/[0-9]+/"' /tmp/c.html | sort -u | head -5; grep -o -E 'href="[^"]*books/[0-9]+/"' /tmp/c.html | sort -u | wc -l; grep -o -E '.{100}books/[0-9]+/.{150}' /tmp/c.html | head -2
hd "safahat book chapters"; B=$(grep -o -E 'books/[0-9]+/' /tmp/c.html | head -1); get "https://www.safahat.org/$B" -o /tmp/b.html -w "%{http_code} %{size_download}\n"; grep -o -E 'href="[^"]*'"$B"'[0-9]+/"[^>]*>' /tmp/b.html | head -5; grep -c "<article\|<main" /tmp/b.html
C=$(grep -o -E "$B[0-9]+/" /tmp/b.html | head -1); echo "chapter $C"; get "https://www.safahat.org/$C" -o /tmp/ch.html -w "%{http_code} %{size_download}\n"; grep -o -E "<(article|main)[^>]*>" /tmp/ch.html | head -3; python3 -c "
import re;h=open('/tmp/ch.html',encoding='utf-8',errors='ignore').read();m=re.search(r'(?is)<(article|main)[^>]*>(.*?)</\1>',h);t=re.sub(r'<[^>]+>',' ',m.group(2) if m else '');print(len(t), ' '.join(t.split())[:400])"
hd "golden api status"; for u in "https://api.goldenshamela.com/api/guest/book?page=1" "https://api.goldenshamela.com/api/guest/book/2504"; do get -H "Accept: application/json" -o /tmp/g.json -w "%{http_code} %{time_total}\n" "$u"; head -c 200 /tmp/g.json; echo; done
