#!/bin/bash
# فحص ثبات مصادر البحث والاستيراد في «مكتبتي»: بحث بكلمة وبمؤلف وفتح صفحة لكل مصدر (بلا أرشيف الإنترنت)
UA="Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
t() { local name="$1"; shift; local out; out=$(curl -sL -A "$UA" --max-time 40 -o /tmp/r.bin -w "%{http_code} %{size_download} %{time_total}" "$@"); echo "== $name: $out"; }
cnt() { python3 -c "import re,sys;h=open('/tmp/r.bin',encoding='utf-8',errors='ignore').read();print('   matches',len(re.findall(sys.argv[1],h)))" "$1"; }
for i in 1 2 3; do
echo "######## round $i"
t "turath catalog" "https://files.turath.io/data-v3.json"; cnt '"id"'
t "turath book" "https://files.turath.io/books-v3/30197.json"; cnt '"text"'
t "turath content search" "https://api.turath.io/search?q=$(enc 'طلب العلم')&ver=3"; cnt '"book_id"'
t "turath page" "https://api.turath.io/page?book_id=30197&pg=10&ver=3"; cnt 'text'
t "shamela content search" -X POST -d "term=$(enc 'طلب العلم')&page=1" "https://shamela.ws/ajax/search"; cnt 'srch-result'
t "shamela category page" "https://shamela.ws/category/1"; cnt '/book/[0-9]+'
t "shamela author page" "https://shamela.ws/author/593"; cnt '/book/[0-9]+'
t "golden books by name" -H "Accept: application/json" "https://api.goldenshamela.com/api/guest/book?page=1&filter%5Bbookname%5D=$(enc 'الرسالة')"; cnt '"bookid"'
t "golden by author" -H "Accept: application/json" "https://api.goldenshamela.com/api/guest/book?page=1&filter%5Bauthor.authorname%5D=$(enc 'ابن تيمية')"; cnt '"bookid"'
t "ketab books" -H "Accept: application/json" "https://backend.ketabonline.com/api/v2/books?q=$(enc 'الرسالة')&page=1"; cnt '"id"'
t "ketab authors" -H "Accept: application/json" "https://backend.ketabonline.com/api/v2/authors?q=$(enc 'ابن تيمية')&page=1"; cnt '"id"'
t "ketab content search?" -H "Accept: application/json" "https://backend.ketabonline.com/api/v2/search?q=$(enc 'طلب العلم')&page=1"; head -c 300 /tmp/r.bin; echo
t "aljam3 home" "https://aljam3.com/ar/"
t "safahat title" "https://www.safahat.org/search/title/$(enc 'الأيام')/"; cnt '/books/[0-9]+'
t "safahat keyword(author)" "https://www.safahat.org/search/keyword/$(enc 'طه حسين')/"; cnt '/contributors/[0-9]+'
t "hindawi epub" -I "https://downloads.hindawi.org/books/73029507.epub"
t "eshia search" "https://ar.lib.eshia.ir/search?query=$(enc 'طلب العلم')"; cnt 'highlight='
t "eshia authors" "https://ar.lib.eshia.ir/authors"; cnt 'href'
t "ablibrary home" "https://ablibrary.net/"; grep -oiE 'action="[^"]*"|/api/[a-zA-Z0-9/_-]+|search[a-zA-Z0-9/?=_-]*' /tmp/r.bin | sort -u | head -15
t "ablibrary search" "https://ablibrary.net/search?q=$(enc 'طلب العلم')"; head -c 300 /tmp/r.bin | tr '\n' ' '; echo
t "google site hindawi" "https://www.google.com/search?q=site%3Ahindawi.org%2Fbooks+%22$(enc 'طلب العلم')%22"; cnt 'hindawi.org/books/[0-9]+'
t "moheet mcp" -X POST -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"t","version":"1"}}}' "https://mcp.moheet-ablibrary.net/mcp/moheet"; head -c 300 /tmp/r.bin; echo
sleep 20
done
