#!/bin/bash
# جلب قاموس Ayaspell (حزمة hunspell-ar) ونتائج hunspell نفسه على كلمات من كتب حقيقية، لمقارنة مدقق مكتبتي به
set -x
sudo apt-get update -qq >/dev/null; sudo apt-get install -y -qq hunspell hunspell-ar >/dev/null
mkdir -p probe-out
ls -la /usr/share/hunspell/ | grep -i ar
cp -L /usr/share/hunspell/ar.aff /usr/share/hunspell/ar.dic probe-out/ || cp -L /usr/share/hunspell/ar_*.aff probe-out/ar.aff
dpkg -s hunspell-ar | head -12; ls /usr/share/doc/hunspell-ar/; cp /usr/share/doc/hunspell-ar/copyright probe-out/ 2>/dev/null
for id in 30197 96 13571 6157 1679 8473 12327 21622 23599 9783 1 2 3 4 5; do
  curl -s --max-time 60 "https://files.turath.io/books-v3/$id.json" -o "/tmp/b$id.json" -w "$id %{http_code} %{size_download}\n"
done
python3 - <<'PY'
import re,glob,collections
c=collections.Counter()
for f in glob.glob('/tmp/b*.json'):
    t=open(f,encoding='utf-8',errors='ignore').read()
    t=re.sub('[\u064B-\u0652\u0670\u0640]','',t)
    for w in re.findall('[\u0621-\u064A]+',t): c[w]+=1
ws=[w for w,n in c.most_common(60000)]
open('probe-out/words.txt','w',encoding='utf-8').write('\n'.join(ws)+'\n')
print('words',len(ws))
PY
cat > /tmp/acc.txt <<'W'
شيئًا
شيئا
شيئين
افعل
ممن
حبهما
أمامنا
ووضعت
ككل
صوره
لأنهي
لديبي
اذهب
اجلس
إني
آلي
طريقه
حجره
الكره
حدد
سلوكك
تتفهم
بينكما
حبيبي
الاسلام
هاذا
ذالك
مسئلة
الكتاا
بخران
يابني
لايزال
الأولماذا
W
hunspell -d ar -l < probe-out/words.txt > probe-out/unknown.txt; wc -l probe-out/unknown.txt
hunspell -d ar -a < /tmp/acc.txt > probe-out/acc.txt; cat probe-out/acc.txt
hunspell -d ar -a < <(head -3000 probe-out/unknown.txt) > probe-out/sugg.txt
head -c 3000 probe-out/ar.aff; grep -c "" probe-out/ar.dic; head -20 probe-out/ar.dic
