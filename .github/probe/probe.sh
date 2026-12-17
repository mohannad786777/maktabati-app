#!/bin/bash
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36"
hd() { echo; echo "################ $1"; }
get() { curl -sL -A "$UA" -H "Accept-Language: ar" --max-time 60 "$@"; }
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
hd "safahat search form"; get "https://www.safahat.org/search/" | grep -i -E "<form|<input|<select|<option|action=" | head -40
for k in keyword title author; do hd "safahat /search/$k/ توفيق الحكيم"; get "https://www.safahat.org/search/$k/$(enc 'توفيق الحكيم')/" | grep -o -E 'href="[^"]*(books|contributors)/[0-9]+/"[^>]*>[^<]{0,80}' | head -12; done
hd "safahat search query-string variants"; for u in "https://www.safahat.org/search/?q=$(enc 'الحرية')" "https://www.safahat.org/search/?keyword=$(enc 'عصفور من الشرق')" "https://www.safahat.org/search/keyword/$(enc 'عصفور من الشرق')/"; do echo "-- $u"; get "$u" | grep -o -E 'href="[^"]*books/[0-9]+/"[^>]*>[^<]{0,80}' | head -6; done
hd "safahat keyword deep phrase (inside content only)"; get "https://www.safahat.org/search/keyword/$(enc 'يا ابن آدم')/" | grep -o -E 'href="[^"]*books/[0-9]+/"[^>]*>[^<]{0,80}' | head -8
hd "safahat result block html sample"; get "https://www.safahat.org/search/keyword/$(enc 'الحرية')/" | sed -n '/books\/[0-9]*\//,+12p' | head -60
hd "safahat book page chapters"; get "https://www.safahat.org/books/52817495/" | grep -o -E 'href="[^"]*books/52817495/[0-9]+/"[^>]*>[^<]{0,60}' | head -10
hd "safahat contributors search"; get "https://www.safahat.org/contributors/?q=$(enc 'توفيق الحكيم')" | grep -o -E 'href="[^"]*contributors/[0-9]+/"[^>]*>[^<]{0,60}' | head -8
hd "eshia search"; for q in "علوم السياسة" "الإمامة"; do echo "-- $q"; get -o /tmp/e.html -w "%{http_code}\n" "https://ar.lib.eshia.ir/search?query=$(enc "$q")&page=1"; grep -c "highlight=" /tmp/e.html; grep -o -E '<a [^>]*highlight=[^>]*>[^<]{0,120}' /tmp/e.html | head -3; done
hd "aljam3 n/a"; echo
hd "golden booklink example"; for id in 100 5000 20000 30000 33000; do get -H "Accept: application/json" "https://api.goldenshamela.com/api/guest/book/$id" | python3 -c "
import sys,json
try:
  d=json.load(sys.stdin)['data'];print($id, d.get('bookname','')[:40], 'file=',str(d.get('fileurl'))[:90], 'link=',str(d.get('booklink'))[:120], 'dl=',d.get('isdownloadable'), 'desc=', (d.get('bookdsecription') or '')[-160:].replace('\n',' '))
except Exception as e: print($id,'ERR',e)"; done
hd "golden count with link vs file (pages 1,50,200,1000)"; for p in 1 50 200 1000 2000; do get -H "Accept: application/json" "https://api.goldenshamela.com/api/guest/book?page=$p" | python3 -c "
import sys,json;d=json.load(sys.stdin);m=d.get('meta',{});print('page',$p,'total',m.get('total'),[b.get('bookid') for b in d['data']][:5])"; done
hd "golden search endpoints guesses"; for u in "guest/search?q=$(enc 'الصلاة')" "guest/book/search?q=$(enc 'الصلاة')" "guest/content?q=$(enc 'الصلاة')"; do echo "-- $u"; get -H "Accept: application/json" -o /tmp/g.txt -w "%{http_code}\n" "https://api.goldenshamela.com/api/$u"; head -c 300 /tmp/g.txt; echo; done
hd "turath authors count"; get "https://files.turath.io/data-v3.json" -o /tmp/td.json -w "%{http_code} %{size_download}\n"; python3 -c "
import json;d=json.load(open('/tmp/td.json'));print('books',len(d['books']),'authors',len(d['authors']));print([a['name'] for a in d['authors'].values() if 'الحكيم' in a['name']][:10])"
