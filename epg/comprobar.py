"""Consulta local de solo metadatos. No reproduce, sigue redirecciones ni guarda claves o listas."""
from pathlib import Path
from contextlib import closing
import argparse,datetime as dt,sys,os,struct,time,json,subprocess,tempfile,sqlite3,gzip,io,urllib.parse as url,importlib.util
here=Path(__file__).resolve().parent
def adapter():
    spec=importlib.util.spec_from_file_location('localepg',here/'epg_adapter.py')
    module=importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module
epg=adapter()
def ms(a):
    return (time.monotonic_ns()-a)//1000000
def readenv(file):
    config={}
    for line in file.read_text(encoding='utf-8-sig').splitlines():
        key,sep,val=line.partition('=')
        if sep and key.strip().startswith('OTT_XTREAM_'):
            config[key.strip().removeprefix('OTT_XTREAM_')]=val.strip().strip('"\'')
    if not all(config.get(k) for k in ('URL','USER','PASS')): raise epg.Failure('config')
    return config
def readmax(req,cap):
    buf=io.BufferedReader(epg.Bound(req,cap))
    if buf.peek(2)[:2]==b'\x1f\x8b':buf=gzip.GzipFile(fileobj=buf)
    data=buf.read(cap+1)
    if len(data)>cap:raise epg.Failure('too_large')
    return data
def fetch(c,path,**opts):
    if path not in ('get.php','player_api.php','xmltv.php'):raise epg.Failure('path')
    return epg.fetch(c['URL'].rstrip('/')+'/'+path+'?'+url.urlencode(dict(username=c['USER'],password=c['PASS'],**opts)))
def catalogue(c):
    with fetch(c,'player_api.php',action='get_live_streams') as stream:
        raw=json.loads(readmax(stream,96<<20))
    if not isinstance(raw,list):raise epg.Failure('no_catalog')
    rows={}
    for r in raw:
        if not isinstance(r,dict) or r.get('stream_type') not in ('live','created_live',None,''):continue
        try: key=int(r['stream_id'])
        except (KeyError,TypeError,ValueError):continue
        if 0<key<2**31:
            rows[key]=(str(r.get('epg_channel_id') or ''),str(r.get('name') or ''))
    if not rows:raise epg.Failure('no_catalog')
    return rows
def reader(folder,raw,rows,now,playlist=b''):
    b=io.BytesIO()
    b.write(struct.pack('>ii',len(rows),len(playlist)));b.write(playlist)
    for key,values in rows.items():
        b.write(struct.pack('>i',key))
        for value in values:
            v=value.encode('utf-8')[:65000]
            b.write(struct.pack('>i',len(v)));b.write(v)
    proc=subprocess.run(['java','-Xms16m','-Xmx128m','-cp',str(folder),
        'com.hfrc.ottnavigator.uhdextreme.epg.Cobertura924',str(raw),str(now)],input=b.getvalue(),capture_output=True,timeout=170)
    try: out=json.loads(proc.stdout)
    except Exception: raise epg.Failure('reader_exit')
    if proc.returncode:raise epg.Failure(out.get('error','reader_error'))
    return out
def compile_reader(folder):
    p=here.parent/'app/src/main/java/com/hfrc/ottnavigator/uhdextreme/epg'
    rc=subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(folder),str(here/'Cobertura924.java'),
        *[str(p/(n+'.java')) for n in ('EpgParser','GuidePolicy','EpgPlaylist')]],capture_output=True)
    if rc.returncode:raise epg.Failure('javac')
def check(args,folder,stats):
    stats['step']='compile'
    compile_reader(folder)
    raw=folder/'doc'
    now=int(time.time())
    stats.update(at_utc=dt.datetime.fromtimestamp(now,dt.timezone.utc).isoformat(),requested_hours=12)
    if args.prueba:
        stats['mode']='fixture'
        rows={1:('sports','1'),2:('','Canal Fútbol HD'),3:('','sin guía')}
        iso=lambda i:dt.datetime.fromtimestamp(now+i,dt.timezone.utc).strftime('%Y%m%d%H%M%S +0000')
        raw.write_bytes(gzip.compress(('<tv><channel id="sports"><display-name>Fútbol</display-name></channel><programme channel="sports" start="'+iso(-60)+'" stop="'+iso(60)+'"><title>Prueba</title></programme></tv>').encode()))
        dest=folder/'prueba.db'
    else:
        stats['step']='config'
        c=readenv(Path.home()/'.uhd/provider.env')
        base=url.urlsplit(c['URL'])
        if not base.hostname or base.username or base.password or base.query or base.fragment or base.path not in ('','/'):
            raise epg.Failure('invalid_url')
        if args.https_configurado:
            port=int(c.get('HTTPS_PORT','443'))
            if not 1<=port<=65535:raise epg.Failure('config')
            c['URL']='https://'+base.hostname+':'+str(port)
        elif base.scheme!='https' and not (base.scheme=='http' and args.http_autorizado):
            raise epg.Failure('tls_required')
        stats.update(mode='pc',tls=c['URL'].startswith('https:'))
        stats['step']='catalog'
        a=time.monotonic_ns()
        rows=catalogue(c)
        stats.update(catalog_ms=ms(a),streams=len(rows),with_panel_id=sum(bool(row[0]) for row in rows.values()))
        stats['step']='xmltv'
        a=time.monotonic_ns()
        with fetch(c,'xmltv.php') as response, raw.open('wb') as f:
            stats['validators']={k:bool(response.headers.get(k)) for k in ('ETag','Last-Modified','Cache-Control')}
            while chunk:=response.read(65536):
                if f.tell()+len(chunk)>epg.MAX_BYTES:raise epg.Failure('too_large')
                f.write(chunk)
        stats.update(download_ms=ms(a),wire_bytes=raw.stat().st_size)
        dest=Path.home()/'.uhd/epg924'/'guia.db'
    stats['step']='reader'
    result=reader(folder,raw,rows,now)
    stats['android_java_on_pc']=result
    if args.prueba:
        if result['covered_12h']!=2 or result['total']!=3:raise epg.Failure('invalid_fixture')
    elif result['unmapped'] and not result['meets_80_pct']:
        try:
            with fetch(c,'get.php',type='m3u_plus',output='ts') as stream:
                playlist=readmax(stream,epg.M3U_LIMIT)
            mapped=reader(folder,raw,rows,now,playlist)
            stats['prior_to_m3u']=result
            stats['android_java_on_pc']=mapped
            result=mapped
        except Exception as ex:
            stats['m3u_error']=epg.error_code(ex)
    stats['step']='sqlite'
    a=time.monotonic_ns()
    with raw.open('rb') as f:
        stats['sqlite']=epg.import_guide(f,dest,now=now)
    stats['sqlite_ms']=ms(a)
    with closing(sqlite3.connect(dest)) as con:
        stats['wal']=con.execute('pragma journal_mode').fetchone()[0]=='wal'
        stats['check']=con.execute('pragma quick_check').fetchone()[0]=='ok'
        stats['available_12h']=con.execute('SELECT count(*) FROM programmes WHERE start<? AND stop>?',(now+43200,now)).fetchone()[0]
        stats['xml_channels_with_data_12h']=con.execute('SELECT count(distinct channel) FROM programmes WHERE start<? AND stop>?',(now+43200,now)).fetchone()[0]
    stats.update(step='done',next_check_minutes=360 if result['covered_12h'] else 15)
def main():
    parser=argparse.ArgumentParser()
    modes=parser.add_mutually_exclusive_group()
    modes.add_argument('--http-autorizado',action='store_true')
    modes.add_argument('--https-configurado',action='store_true')
    modes.add_argument('--prueba',action='store_true')
    args=parser.parse_args()
    status={'mode':'fixture' if args.prueba else 'pc','step':'setup'}
    try:
        private=Path.home()/'.uhd/epg924' if not args.prueba else None
        if private:private.mkdir(mode=0o700,parents=True,exist_ok=True)
        with tempfile.TemporaryDirectory(dir=private) as folder:
            check(args,Path(folder),status)
    except Exception as ex:status['error']=epg.error_code(ex)
    print(json.dumps(status,ensure_ascii=True,sort_keys=True))
    return int('error' in status)
if __name__=='__main__':raise SystemExit(main())
