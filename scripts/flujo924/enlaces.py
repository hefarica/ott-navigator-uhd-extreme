"""Comprobación estática de Cristal 90524 y de la referencia 90523.

Python 3.10+. No instala, ejecuta ni extrae archivos del APK. No necesita red.
Las ramas se analizan sin excepciones ni código nativo. La prueba no sustituye
la comprobación criptográfica con apksigner ni la reproducción en un equipo.
"""
from __future__ import annotations
import argparse
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from functools import lru_cache
from hashlib import sha1,sha256
import json
from pathlib import Path
import re
import struct
import sys
import zipfile
import zlib

BASE_SHA="576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd"
BASE_NAME="Cristal-923-APE-90523-Lab.apk"
DEX_NAMES=["classes.dex"]+[f"classes{i}.dex" for i in range(2,8)]
H="Lcom/hfrc/ottnavigator/uhdextreme/"
P=H+"playback/"
S=H+"module/shaders/"
V="Lcristal/voraz/"
K="Lcristal/krystal/"
WIRE=V+"Wire;"
GL="Landroid/opengl/GLES20;->glDrawArrays(III)V"
SUBMIT=K+"Render;->submit("+K+"Render;I"+S+"ContourPass;Z)Z"
BASE_HOOKS={
    H+"ui/LabActivity;": ("menu",),
    P+"ContourLab;": ("init","reset","report","sample"),
    P+"PlaybackShaderController;": ("single",),
}
IGNORE=re.compile(r"META-INF/(?:MANIFEST[.]MF|[^/]+[.](?:SF|RSA|DSA|EC))",re.I)

def require(value,message):
    if not value:
        raise ValueError(message)

def sha(b):
    return sha256(b).hexdigest()

def u16(b,o):
    return struct.unpack_from("<H",b,o)[0]

def u32(b,o):
    return struct.unpack_from("<I",b,o)[0]

def leb(b,p):
    result=0
    for shift in range(0,35,7):
        c=b[p]
        p+=1
        result |= (c&127)<<shift
        if c<128:
            return result,p
    raise ValueError("ULEB128 inválido")

def signed(value,bits):
    return value-(1<<bits) if value & (1<<(bits-1)) else value

def width(units,p):
    op=units[p]&255
    if op==0:
        if units[p]==0x100:
            return 4+2*units[p+1]
        if units[p]==0x200:
            return 2+4*units[p+1]
        if units[p]==0x300:
            return 4+(units[p+1]*(units[p+2]+(units[p+3]<<16))+1)//2
        require(units[p]==0,"Carga útil DEX desconocida")
        return 1
    if op in (1,4,7,0x1d,0x1e,0x21,0x27,0x28) or 0x0a<=op<=0x12 or 0x7b<=op<=0x8f or 0xb0<=op<=0xcf:
        return 1
    if op in (2,5,8,0x13,0x15,0x16,0x19,0x1a,0x1c,0x1f,0x20,0x22,0x23,0x29,0xfe,0xff) or 0x2d<=op<=0x3d or 0x44<=op<=0x6d or 0x90<=op<=0xaf or 0xd0<=op<=0xe2:
        return 2
    if op in (3,6,9,0x14,0x17,0x1b,0x24,0x25,0x26,0x2a,0x2b,0x2c,0xfc,0xfd) or 0x6e<=op<=0x72 or 0x74<=op<=0x78:
        return 3
    if op in (0xfa,0xfb):
        return 4
    if op==0x18:
        return 5
    raise ValueError("Código de operación DEX inesperado "+hex(op))

@dataclass
class Body:
    units:tuple
    calls:dict=field(default_factory=dict)
    fields:dict=field(default_factory=dict)
    strings:set=field(default_factory=set)
    offsets:set=field(default_factory=set)

    def sites(self,signature):
        return [p for p,s in self.calls.items() if s.startswith(signature)]

    def step(self,p):
        u=self.units
        op=u[p]&255
        plus=lambda i:signed(u[i]+(u[i+1]<<16),32)
        fall=p+width(u,p)
        if 14<=op<=17 or op==0x27:
            return ()
        if op==0x28:
            return (p+signed(u[p]>>8,8),)
        if op==0x29:
            return (p+signed(u[p+1],16),)
        if op==0x2a:
            return (p+plus(p+1),)
        if 0x32<=op<=0x3d:
            return (fall,p+signed(u[p+1],16))
        if op in (0x2b,0x2c):
            table=p+plus(p+1)
            count=u[table+1]
            start=table+(4 if op==0x2b else 2+count*2)
            return (fall,)+tuple(p+plus(start+i*2) for i in range(count))
        return (fall,)

    def reachable(self,start):
        seen=set()
        work=[start]
        while work:
            p=work.pop()
            if p in seen:
                continue
            require(p in self.offsets, "Salto fuera de la función")
            seen.add(p)
            work.extend(self.step(p))
        return seen

    def branch(self,at):
        p=at+width(self.units,at)
        require(self.units[p]&255==10,"Falta move-result tras Render.submit")
        q=p+1
        op=self.units[q]&255
        require(op in (0x38,0x39) and self.units[p]>>8==self.units[q]>>8,
                "El resultado de Render.submit no decide directamente la rama")
        fall,jump=self.step(q)
        return (jump,fall) if op==0x39 else (fall,jump)

@dataclass
class Analysis:
    location:dict=field(default_factory=dict)
    methods:dict=field(default_factory=dict)
    fields:dict=field(default_factory=dict)
    calls:dict=field(default_factory=dict)
    wire:Counter=field(default_factory=Counter)
    entries:dict=field(default_factory=dict)
    changed:set=field(default_factory=set)
    def body(self,owner,name):
        candidates=[body for key,body in self.calls.items() if key.startswith(owner+"->"+name+"(")]
        require(len(candidates)==1,"Función ausente o ambigua "+owner+"->"+name)
        return candidates[0]

def parse_dex(data,dexname,db):
    d=data
    require(d[:4]==b"dex\n" and u32(d,32)==len(d) and u32(d,40)==0x12345678,"Cabecera "+dexname)
    require(sha1(d[32:]).digest()==d[12:32] and zlib.adler32(d[12:])==u32(d,8),"Integridad "+dexname)
    def table(offset,step,cap=65536):
        n,base=struct.unpack_from("<II",d,offset)
        require(n<=cap and base+n*step<=len(d),"Tabla DEX fuera del archivo")
        return range(base,base+n*step,step)
    ids=table(56,4,1000000)
    @lru_cache(maxsize=200000)
    def string(i):
        p=leb(d,u32(d,ids[i]))[1]
        return d[p:d.index(0,p)].decode("utf8","replace")
    types=[string(u32(d,p)) for p in table(64,4)]
    def signature(p):
        start=u32(d,p+8)
        args=[types[u16(d,start+4+2*i)] for i in range(u32(d,start))] if start else []
        return "("+"".join(args)+")"+types[u32(d,p+4)]
    protos=[signature(p) for p in table(72,12)]
    def symbol(p,field):
        owner,idx,name=struct.unpack_from("<HHI",d,p)
        return types[owner]+"->"+string(name)+(":"+types[idx] if field else protos[idx])
    methods=[symbol(p,False) for p in table(88,8)]
    fields=[symbol(p,True) for p in table(80,8)]
    def instructions(code):
        size=u32(d,code+12)
        require(size*2+code+16<=len(d),"Función fuera del DEX")
        u=struct.unpack_from(f"<{size}H",d,code+16)
        body=Body(u)
        p=0
        while p<size:
            body.offsets.add(p)
            op=u[p]&255
            if 0x6e<=op<=0x72 or 0x74<=op<=0x78 or op in (0xfa,0xfb):
                body.calls[p]=methods[u[p+1]]
            elif 0x52<=op<=0x6d:
                body.fields[p]=fields[u[p+1]]
            elif op in (0x1a,0x1b):
                idx=u[p+1]+((u[p+2]<<16) if op==0x1b else 0)
                body.strings.add(string(idx))
            p+=width(u,p)
        require(p==size,"Ancho DEX incorrecto")
        return body
    for base in table(96,32):
        owner=types[u32(d,base)]
        require(owner not in db.location,"Clase duplicada "+owner)
        db.location[owner]=dexname
        pos=u32(d,base+24)
        if not pos or not owner.startswith((H,"Lcristal/","Lcom/hfrc/ottnavigator/lab/")):
            continue
        counts=[]
        for _ in range(4):
            count,pos=leb(d,pos)
            counts.append(count)
        for n,count in enumerate(counts):
            idx=0
            for _ in range(count):
                delta,pos=leb(d,pos)
                idx+=delta
                flags,pos=leb(d,pos)
                if n<2:
                    key=fields[idx]
                    require(key not in db.fields and key.startswith(owner+"->"),"Campo duplicado o incorrecto")
                    db.fields[key]=flags
                    continue
                code,pos=leb(d,pos)
                key=methods[idx]
                require(key not in db.methods and key.startswith(owner+"->"),"Método duplicado o incorrecto")
                db.methods[key]=flags
                if code:
                    body=instructions(code)
                    db.calls[key]=body
                    for ref in body.calls.values():
                        if ref.startswith(WIRE+"->") and not owner.startswith(V):
                            db.wire[key,ref]+=1
    string.cache_clear()

def read(path):
    db=Analysis()
    with zipfile.ZipFile(path) as z:
        names=z.namelist()
        require(len(names)==len(set(names)) and len(names)<100000,"ZIP duplicado o fuera de rango")
        require(sorted(n for n in names if re.fullmatch(r"classes[0-9]*[.]dex",n))==sorted(DEX_NAMES),"Se esperaban exactamente siete DEX")
        require(sum(i.file_size for i in z.infolist())<=512*1024*1024,"APK fuera de rango")
        for item in z.infolist():
            n=item.filename
            if IGNORE.fullmatch(n):
                continue
            data=z.read(item)
            db.entries[n]=sha(data)
            if n in DEX_NAMES:
                parse_dex(data,n,db)
            if item.compress_type==zipfile.ZIP_STORED:
                z.fp.seek(item.header_offset+26)
                a,b=struct.unpack("<HH",z.fp.read(4))
                require((item.header_offset+30+a+b)%(16384 if n.endswith(".so") else 4)==0,"Entrada ZIP desalineada "+n)
    return db


def check_apk(path):
    db=read(path)
    lab="Lcom/hfrc/ottnavigator/lab/"
    guide=H+"epg/"
    ui=H+"ui/"
    net=H+"net/"
    ingest=H+"ingest/"
    queries=[
        (P,"Flujo","prepare"),(lab,"Arranque","init"),(lab,"LabBoot","signed"),
        (P,"LabStore","refresh4"),(P,"Lectura4","read"),(P,"Lectura4","active"),
        (P,"Flujo","beforeFrame"),(lab,"OutputClocks","state"),(lab,"AudioSync","sample"),
        (P,"PlaybackController","adjustAudio"),(lab,"AvTrace","offer"),
        (lab,"ZapSession","request"),(lab,"ZapSession","first"),(P,"Flujo","zapLinear"),
        (guide,"EpgRepository","connect"),(net,"XtreamClient","xmltvUrl"),
        (guide,"EpgDownload","fetch"),(guide,"EpgParser","parse"),(guide,"GuideDb","replace"),
        (guide,"EpgRepository","guideFor"),(guide,"EpgRepository","checkDue"),
        (guide,"GuidePolicy","due"),(guide,"GuidePolicy","next"),
        (guide,"EpgRepository","refresh"),(guide,"EpgRepository","replay"),
        (ui,"ChannelNavigator","filter"),(ui,"ChannelNavigator","position"),
        (ui,"Motores924","open"),(ui,"Ajustes924","block"),(ui,"Ajustes924","titles"),
        (ui,"Confirmar924","ask"),(ui,"Confirmar924","reset"),
        ("Landroid/view/","Surface","setFrameRate"),(P,"CaptionRenderer924","<init>"),
        (lab,"Presentation924","begin")]
    missing=[]
    calls=defaultdict(list)
    for caller,body in db.calls.items():
        for pc,to in body.calls.items():
            calls[to.split("(",1)[0]].append(caller.split("(",1)[0]+" @"+str(pc))
    print("Static references only; offsets in DEX code units. No playback measured.")
    print("file="+sha(path.read_bytes()),"dex="+str(len(DEX_NAMES)),"classes="+str(len(db.location)))
    for key in DEX_NAMES:print(key,db.entries[key])
    for prefix,cls,method in queries:
        target=prefix+cls+';->'+method
        hits=calls.get(target,[])
        print((cls+"."+method).ljust(35),len(hits),*hits[:3])
        if not hits:missing.append(target)
    print("missing="+str(missing))
    return not missing
if __name__=='__main__':
    sys.exit(0 if check_apk(Path(sys.argv[1])) else 1)

