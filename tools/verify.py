import sqlite3,hashlib,zipfile,shutil,sys,os
from pathlib import Path
import pymupdf
p=Path('outputs/intMEDroid14/app/src/main/assets')
def digest(stream):return hashlib.file_digest(stream,'sha256').hexdigest()
with sqlite3.connect(p/'harrison.db') as db:
    assert db.execute('pragma integrity_check').fetchone()==('ok',)
    assert not db.execute("select sql from sqlite_master where sql like '%virtual table%'").fetchall()
    assert db.execute('select count(*) from passages').fetchone()==(126935,)
    for w in ['hyponatremia','heart','failure','thyroid','hypertension','pneumonia','diabetes','hypokalemia']:
        blob,df=db.execute('select posting,df from terms where word=?',(w,)).fetchone()
        ids=[];v=off=k=0
        for x in blob:
            v|=(x&127)<<off
            if x<128:k+=v;ids.append(k);v=off=0
            else:off+=7
        assert df==len(ids) and len(set(ids))==df
        for i in [ids[0],ids[-1]]:assert w in db.execute('select lower(body) from passages where docid=?',(i,)).fetchone()[0]
    a,b=db.execute("select start_id,end_id from headings where topic=? collate nocase and aspect=? collate nocase order by start_id limit 1",('hyponatremia','TREATMENT')).fetchone()
    rows=db.execute("select page,body from refs join passages on refs.id=passages.docid where docid between ? and ? order by docid",(a+1,b)).fetchall()
    with pymupdf.open(p/'harrison.pdf') as doc:
        assert rows[0][0]==393 and 'hyponatremia' in doc[392].get_text().lower()
print("Index, posting lists, original PDF page 393: OK")
if '--apk' in sys.argv:
    with zipfile.ZipFile('outputs/intMEDroid-14.0.apk') as z:
        for n in (f.name for f in p.iterdir() if f.is_file()):
            with z.open('assets/'+n) as f,(p/n).open('rb') as expected:assert digest(f)==digest(expected)
        with zipfile.ZipFile('work/v14-build/dex.zip') as dex:
            for n in dex.namelist():
                if n.endswith('.dex'):assert z.read(n)==dex.read(n)
    print('APK compiled code, book, model and index OK',os.stat('outputs/intMEDroid-14.0.apk').st_size)

