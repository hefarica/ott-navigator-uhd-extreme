#!/usr/bin/env python3
"""Deterministic preference extraction for the pinned official 1.7.6.1 APK.
The historical cg.k4/jc.a symbols do not occur in this artifact. Its actual
registry is yy3 and string helpers take int indexes. This tool interprets
only the required static DEX operations; it never loads/runs the APK or JNI.
"""
import argparse, collections, csv, datetime, hashlib, json, pathlib, re, struct, zipfile

REFERENCE_SHA = '407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570'
REGISTRY = 'Lyy3;'


def u16(b,p): return struct.unpack_from('<H',b,p)[0]
def u32(b,p): return struct.unpack_from('<I',b,p)[0]
def signed(n,bits): return n-(1<<bits) if n&(1<<(bits-1)) else n

def leb(b,p):
    n=0
    for i in range(5):
        c=b[p+i]; n|=(c&127)<<(i*7)
        if c<128:return n,p+i+1
    raise ValueError('Invalid DEX uleb128')


class Dex:
    def __init__(self,b,name):
        self.b=b; self.name=name
        if b[:4]!=b'dex\n':raise ValueError('Not a DEX file')
        self.strings=[]
        for i in range(u32(b,56)):
            p=u32(b,u32(b,60)+i*4);_,p=leb(b,p)
            raw=b[p:b.index(b'\0',p)].replace(b'\xc0\x80',b'\0')
            text=raw.decode('utf-8','surrogatepass')
            self.strings.append(text.encode('utf-16-le','surrogatepass').decode('utf-16-le','surrogatepass'))
        self.types=[self.strings[u32(b,u32(b,68)+i*4)] for i in range(u32(b,64))]
        self.protos=[]
        for i in range(u32(b,72)):
            p=u32(b,76)+i*12; q=u32(b,p+8)
            args=[] if not q else [self.types[u16(b,q+4+j*2)] for j in range(u32(b,q))]
            self.protos.append('('+''.join(args)+')'+self.types[u32(b,p+4)])
        self.fields=[]
        for i in range(u32(b,80)):
            p=u32(b,84)+i*8
            self.fields.append((self.types[u16(b,p)],self.strings[u32(b,p+4)],self.types[u16(b,p+2)]))
        self.methods=[]
        for i in range(u32(b,88)):
            p=u32(b,92)+i*8
            self.methods.append((self.types[u16(b,p)],self.strings[u32(b,p+4)],self.protos[u16(b,p+2)]))
        self.classes={}; self.definitions={}
        for i in range(u32(b,96)):
            p=u32(b,100)+i*32; cls=self.types[u32(b,p)]; q=u32(b,p+24)
            data={'fields':[], 'methods':[], 'super':self.types[u32(b,p+8)] if u32(b,p+8)!=0xffffffff else None}
            self.classes[cls]=data
            if not q:continue
            counts=[]
            for _ in range(4):n,q=leb(b,q);counts.append(n)
            for count in counts[:2]:
                idx=0
                for _ in range(count):
                    di,q=leb(b,q);flags,q=leb(b,q);idx+=di
                    data['fields'].append((self.fields[idx],flags))
            for count in counts[2:]:
                idx=0
                for _ in range(count):
                    di,q=leb(b,q);flags,q=leb(b,q);off,q=leb(b,q);idx+=di
                    ref=self.methods[idx]; data['methods'].append(ref)
                    if off:self.definitions[ref]=(off,flags)

    def code(self,ref):
        off,_=self.definitions[ref]
        size=u32(self.b,off+12)
        return u16(self.b,off),u16(self.b,off+2),list(struct.unpack_from('<'+'H'*size,self.b,off+16))


class JInt(int):
    pass


class Obj:
    def __init__(self,cls,args=None):self.cls=cls;self.args=args;self.data={}
    def __repr__(self):return self.cls+'('+repr(self.args)+')'


class Extractor:
    def __init__(self,apk,sdk=33,cpu=4):
        self.sdk=sdk;self.cpu=cpu
        with zipfile.ZipFile(apk) as z:
            self.dex=[Dex(z.read(n),n) for n in z.namelist() if re.fullmatch(r'classes(?:\d+)?\.dex',n)]
            self.string_index=z.read('assets/strings_index.dat')
            if len(self.string_index)!=256:raise ValueError('Invalid strings_index.dat length')
        self.classes={c:d for d in self.dex for c in d.classes}
        self.methods={m:d for d in self.dex for m in d.definitions}
        self.statics={('Ljava/lang/Boolean;','TRUE','Ljava/lang/Boolean;'):True,('Ljava/lang/Boolean;','FALSE','Ljava/lang/Boolean;'):False}
        self.statics[('Lv64;','b','[B')]=list(self.string_index)
        self.statics[('Landroid/os/Build$VERSION;','SDK_INT','I')]=sdk
        self.expected_enum_fields=sum(bool(flags&0x4000) for _,flags in self.classes[REGISTRY].classes[REGISTRY]['fields'])
        self.initialized=set(); self.initializing=set();self.rows=[];self.helper_calls=set();self.formula_checks=0;self.helper_parameters={}

    def initialize(self,cls):
        if cls in self.initialized or cls in self.initializing:return
        self.initializing.add(cls)
        ref=(cls,'<clinit>','()V')
        if ref in self.methods:self.run(ref,[])
        self.initializing.remove(cls);self.initialized.add(cls)

    def invoke(self,ref,args):
        cls,name,proto=ref
        if cls=='Ljava/lang/Runtime;' and name=='availableProcessors':return self.cpu
        if cls=='Lz03;' and name=='getId' and proto=='()Ljava/lang/String;':
            d=self.methods[ref];_,_,code=d.code(ref)
            field=('Lz03;','b','Ljava/lang/String;')
            if len(code)!=3 or code[0]!=0x1054 or code[2]!=0x0011 or d.fields[code[1]]!=field:raise ValueError('Action getter changed')
            ctor=('Lz03;','<init>','(Ljava/lang/String;ILjava/lang/String;Ljava/util/List;Lyq1;I)V')
            count,ins,cc=d.code(ctor)
            if cc[0x17]!=0x475b or d.fields[cc[0x18]]!=field or count-ins!=4:raise ValueError('Action ID constructor changed')
            value=args[0].args[2]
            if not isinstance(value,str):raise ValueError('Action ID is not resolved')
            return value
        if cls=='Ljava/lang/Integer;' and name=='valueOf':return JInt(args[0])
        if cls=='Ljava/lang/Boolean;' and name=='valueOf':
            if not isinstance(args[0],(bool,int)):raise ValueError('Unresolved boolean input')
            return bool(args[0])
        if cls=='Ljava/lang/String;' and name=='<init>' and proto=='([C)V':
            args[0].data['value']=''.join(chr(c&0xffff) for c in args[1]);return None
        if cls==REGISTRY and name=='<init>':
            self.construct(args);return None
        if name=='<init>':
            if isinstance(args[0],Obj):args[0].args=list(args[1:])
            return None
        if name=='a' and proto=='(I)Ljava/lang/String;':
            self.helper_calls.add((cls,args[0]));self.initialize(cls)
            value=self.run(ref,args)
            data=self.statics[(cls,'a','[C')];offsets=self.statics[(cls,'b','[I')];lengths=self.statics[(cls,'c','[I')];key=self.statics[(cls,'d','[B')]
            index=args[0]
            _,_,code=self.methods[ref].code(ref)
            if code[0x15]&255!=0xdc:raise ValueError('Unrecognized string helper index shape')
            period=signed(code[0x16]>>8,8)
            if period!=len(key):raise ValueError('Key length/period mismatch')
            mask_indexes=list(range(period));pc=0x1b
            while code[pc]&255!=0x71:
                op=code[pc]&255
                if 0xd0<=op<=0xd7:kind=op-0xd0;literal=signed(code[pc+1],16)
                elif 0xd8<=op<=0xe2:kind=op-0xd8;literal=signed(code[pc+1]>>8,8)
                else:raise ValueError('Unrecognized helper offset operation '+hex(op))
                mask_indexes=[(self.binop(kind,literal,v) if kind==1 else self.binop(kind,v,literal))&255 for v in mask_indexes];pc+=2
            if self.methods[ref].methods[code[pc+1]]!=('Lv64;','d','(I)I'):raise ValueError('Unexpected mask provider')
            self.helper_parameters[cls]={'period':period,'mask_indexes':mask_indexes}
            direct=''.join(chr((data[offsets[index]+j] ^ (key[j%period]&255) ^ self.string_index[mask_indexes[j%period]])&0xffff) for j in range(lengths[index]))
            if value!=direct:raise ValueError('Formula cross-check failed: '+repr((cls,index)))
            self.formula_checks+=1
            return value
        if cls=='Lv64;':
            self.initialize(cls);return self.run(ref,args)
        # Other initializers create callback/metadata objects after the enum.
        # They are preserved as expressions, never called in the host runtime.
        return Obj('CALL:'+cls+'.'+name+proto,list(args))

    def construct(self,args):
        obj,name,ordinal,key,string,integer,boolean,provider,mask=args
        string,integer,boolean,provider=[None if type(v) is int and v==0 else v for v in (string,integer,boolean,provider)]
        if mask&2:string=None
        if mask&4:integer=None
        if mask&8:boolean=None
        if mask&32:provider=None
        if boolean is not None:
            if not isinstance(boolean,bool):raise ValueError('Unresolved Boolean default')
            kind='BOOLEAN';default=boolean
        elif integer is not None:kind='INTEGER';default=int(integer)
        elif string is not None:kind='STRING';default=string
        else:kind='NO_DECLARADO';default=None
        obj.data.update(enum_name=name,ordinal=ordinal,key=key,default=default,type=kind,provider=repr(provider) if provider is not None else '',constructor_mask=mask)

    def run(self,ref,args,max_steps=200000):
        d=self.methods.get(ref)
        if not d:raise ValueError('Missing method '+repr(ref))
        count,ins,c=d.code(ref);r=[None]*count
        r[count-ins:]=args
        pc=0;result=None;steps=0
        while pc<len(c):
            steps+=1
            if steps>max_steps:raise ValueError('Execution limit '+repr(ref))
            w=c[pc];op=w&255;a=w>>8;lo=(w>>8)&15;hi=w>>12
            nxt=pc+1
            if op==0x00:
                if a:raise ValueError('Reached payload')
            elif op in (0x01,0x04,0x07):r[lo]=r[hi]
            elif op in (0x02,0x05,0x08):r[a]=r[c[pc+1]];nxt=pc+2
            elif op in (0x03,0x06,0x09):r[c[pc+1]]=r[c[pc+2]];nxt=pc+3
            elif op in (0x0a,0x0b,0x0c):r[a]=result
            elif op==0x0e:return None
            elif op in (0x0f,0x10,0x11):
                v=r[a]
                return v.data['value'] if isinstance(v,Obj) and v.cls=='Ljava/lang/String;' else v
            elif op==0x12:r[lo]=signed(hi,4)
            elif op in (0x13,0x16):r[a]=signed(c[pc+1],16);nxt=pc+2
            elif op in (0x14,0x17):r[a]=signed(c[pc+1]|c[pc+2]<<16,32);nxt=pc+3
            elif op==0x15:r[a]=signed(c[pc+1]<<16,32);nxt=pc+2
            elif op==0x18:r[a]=signed(sum(c[pc+i+1]<<(16*i) for i in range(4)),64);nxt=pc+5
            elif op in (0x1a,0x1b):
                idx=c[pc+1] if op==0x1a else c[pc+1]|c[pc+2]<<16
                r[a]=d.strings[idx];nxt=pc+(2 if op==0x1a else 3)
            elif op==0x1c:r[a]=Obj('CLASS',d.types[c[pc+1]]);nxt=pc+2
            elif op==0x1f:nxt=pc+2
            elif op==0x21:r[lo]=len(r[hi])
            elif op==0x22:r[a]=Obj(d.types[c[pc+1]]);nxt=pc+2
            elif op==0x23:r[lo]=[0]*r[hi];nxt=pc+2
            elif op in (0x24,0x25):
                if op==0x24:regs=[c[pc+2]&15,(c[pc+2]>>4)&15,(c[pc+2]>>8)&15,c[pc+2]>>12,lo][:hi]
                else:regs=list(range(c[pc+2],c[pc+2]+a))
                result=[r[x] for x in regs];nxt=pc+3
            elif op==0x26:
                q=pc+signed(c[pc+1]|c[pc+2]<<16,32)
                assert c[q]==0x300
                width=c[q+1];size=c[q+2]|c[q+3]<<16
                raw=struct.pack('<'+'H'*(len(c)-q-4),*c[q+4:])
                values=[int.from_bytes(raw[i*width:(i+1)*width],'little') for i in range(size)]
                if len(r[a])!=size:raise ValueError('Array payload size mismatch')
                r[a][:]=values;nxt=pc+3
            elif op in (0x28,0x29,0x2a):
                off=signed(a,8) if op==0x28 else signed(c[pc+1],16) if op==0x29 else signed(c[pc+1]|c[pc+2]<<16,32)
                nxt=pc+off
            elif 0x32<=op<=0x37:
                x,y=r[lo],r[hi]
                if isinstance(x,Obj) or isinstance(y,Obj):raise ValueError('Unresolved branch '+repr(ref))
                cond=[lambda:x==y,lambda:x!=y,lambda:x<y,lambda:x>=y,lambda:x>y,lambda:x<=y][op-0x32]()
                nxt=pc+signed(c[pc+1],16) if cond else pc+2
            elif 0x38<=op<=0x3d:
                x=r[a] or 0
                if isinstance(x,Obj):raise ValueError('Unresolved zero branch '+repr(ref))
                cond=[lambda:x==0,lambda:x!=0,lambda:x<0,lambda:x>=0,lambda:x>0,lambda:x<=0][op-0x38]()
                nxt=pc+signed(c[pc+1],16) if cond else pc+2
            elif 0x44<=op<=0x4a:
                v=r[c[pc+1]&255][r[c[pc+1]>>8]]
                if op==0x48:v=signed(v&255,8)
                r[a]=v;nxt=pc+2
            elif 0x4b<=op<=0x51:
                r[c[pc+1]&255][r[c[pc+1]>>8]]=r[a];nxt=pc+2
            elif 0x60<=op<=0x66:
                f=d.fields[c[pc+1]];self.initialize(f[0]);r[a]=self.statics.get(f,Obj('FIELD',f));nxt=pc+2
            elif 0x67<=op<=0x6d:
                f=d.fields[c[pc+1]];self.statics[f]=r[a];nxt=pc+2
                if f[0]==REGISTRY and f[2]==REGISTRY:
                    if not isinstance(r[a],Obj) or not r[a].data:raise ValueError('Unresolved registry field '+repr(f))
                    self.rows.append({'field':f[0]+'.'+f[1],**r[a].data,'dex':d.name,'pc':f'0x{pc:04x}'})
                    if len(self.rows)==self.expected_enum_fields:return None
            elif op in (0x6e,0x6f,0x70,0x71,0x72,0x74,0x75,0x76,0x77,0x78):
                if op<=0x72:regs=[c[pc+2]&15,(c[pc+2]>>4)&15,(c[pc+2]>>8)&15,c[pc+2]>>12,lo][:hi]
                else:regs=list(range(c[pc+2],c[pc+2]+a))
                result=self.invoke(d.methods[c[pc+1]],[r[x] for x in regs]);nxt=pc+3
            elif op==0x8d:r[lo]=signed(r[hi]&255,8)
            elif op==0x8e:r[lo]=r[hi]&0xffff
            elif 0x90<=op<=0x9a:
                x,y=r[c[pc+1]&255],r[c[pc+1]>>8];r[a]=self.binop(op-0x90,x,y);nxt=pc+2
            elif 0xb0<=op<=0xba:r[lo]=self.binop(op-0xb0,r[lo],r[hi])
            elif 0xd0<=op<=0xd7:
                r[lo]=self.binop(op-0xd0,signed(c[pc+1],16),r[hi]) if op==0xd1 else self.binop(op-0xd0,r[hi],signed(c[pc+1],16));nxt=pc+2
            elif 0xd8<=op<=0xe2:
                r[a]=self.binop(op-0xd8,signed(c[pc+1]>>8,8),r[c[pc+1]&255]) if op==0xd9 else self.binop(op-0xd8,r[c[pc+1]&255],signed(c[pc+1]>>8,8));nxt=pc+2
            else:raise ValueError(f'Unsupported opcode 0x{op:02x} at {ref} +0x{pc:x}')
            pc=nxt
        raise ValueError('No return '+repr(ref))

    @staticmethod
    def binop(op,x,y):
        if op==0:z=x+y
        elif op==1:z=x-y
        elif op==2:z=x*y
        elif op==3:z=int(x/y)
        elif op==4:z=x-int(x/y)*y
        elif op==5:z=x&y
        elif op==6:z=x|y
        elif op==7:z=x^y
        elif op==8:z=x<<(y&31)
        elif op==9:z=x>>(y&31)
        elif op==10:z=(x&0xffffffff)>>(y&31)
        else:raise ValueError('Unknown binary op')
        return signed(z&0xffffffff,32)


def main():
    ap=argparse.ArgumentParser();ap.add_argument('apk',type=pathlib.Path)
    ap.add_argument('--output',required=True,type=pathlib.Path);ap.add_argument('--receipt',required=True,type=pathlib.Path)
    a=ap.parse_args();sha=hashlib.sha256(a.apk.read_bytes()).hexdigest()
    if sha!=REFERENCE_SHA:raise SystemExit('Refusing unpinned APK: '+sha)
    x=Extractor(a.apk)
    if any(c in x.classes for c in ('Lcg/k4;','Ljc/a;')):raise ValueError('Unexpected historical symbols in pinned artifact')
    x.initialize(REGISTRY)
    rows=sorted(x.rows,key=lambda r:r['ordinal'])
    enum_fields=[f for f,flags in x.classes[REGISTRY].classes[REGISTRY]['fields'] if flags&0x4000]
    assert len(rows)==len(enum_fields)
    assert [r['ordinal'] for r in rows]==list(range(len(rows)))
    assert len({r['field'] for r in rows})==len(rows)
    assert all(isinstance(r['key'],str) and r['key'] for r in rows)
    cases={}
    for sdk,cpu in [(21,4),(21,8),(33,4),(33,8)]:
        x.sdk=sdk;x.cpu=cpu;x.statics[('Landroid/os/Build$VERSION;','SDK_INT','I')]=sdk
        x.rows=[];x.initialized.discard(REGISTRY);x.initialize(REGISTRY)
        ordered=sorted(x.rows,key=lambda r:r['ordinal'])
        assert [(r['field'],r['key'],r['type']) for r in ordered]==[(r['field'],r['key'],r['type']) for r in rows]
        cases[(sdk,cpu)]=ordered
    def normal(v):return {'expression':repr(v)} if isinstance(v,Obj) else v
    fields=['field','key','default','type','storage_read_type','enum_name','ordinal','dynamic_default','default_scope','classification','reason','dex','pc','constructor_mask']
    out=[]
    for r in rows:
        pos=r['ordinal'];values={(sdk,cpu):normal(rs[pos]['default']) for (sdk,cpu),rs in cases.items()}
        value=normal(r['default']);scope='STATIC'
        if any(v!=value for v in values.values()):
            if values[(21,4)]==values[(21,8)] and values[(33,4)]==values[(33,8)]:
                value={'if':'SDK_INT < 26','then':values[(21,4)],'else':values[(33,4)]}
            elif values[(21,4)]==values[(33,4)] and values[(21,8)]==values[(33,8)]:
                value={'if':'availableProcessors() < 8','then':values[(21,4)],'else':values[(21,8)]}
            else:raise ValueError('Unexpected environment-dependent default')
            scope='CONDITIONAL'
        elif isinstance(r['default'],Obj):scope='DYNAMIC_EXPRESSION'
        if r['provider']:
            value={'dynamic_callback':r['provider'],'constructor_value':value}
            scope='DYNAMIC_CALLBACK'
        out.append({'field':r['field'],'key':r['key'],'default':json.dumps(value,ensure_ascii=False),'type':r['type'],'storage_read_type':'STRING_NULLABLE','enum_name':r['enum_name'],'ordinal':r['ordinal'],'dynamic_default':r['provider'],'default_scope':scope,'classification':'PENDIENTE_RECONCILIACION_XML','reason':'Preferencia estática; asignación a control visible requiere evidencia XML de la misma sesión.','dex':r['dex'],'pc':r['pc'],'constructor_mask':r['constructor_mask']})
    a.output.parent.mkdir(parents=True,exist_ok=True)
    with a.output.open('w',encoding='utf-8',newline='') as f:
        w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n');w.writeheader();w.writerows(out)
    receipt={'created_at_utc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'script_sha256':hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(),'apk_sha256':sha,'registry':REGISTRY,'strings_index_sha256':hashlib.sha256(x.string_index).hexdigest(),'historical_symbols_present':False,'expected_count_historical':275,'actual_keys':len(rows),'unique_keys':len({r['key'] for r in rows}),'string_helper_calls':len(x.helper_calls),'types':dict(collections.Counter(r['type'] for r in rows)),'dynamic_callbacks':sum(bool(r['provider']) for r in rows),'default_scopes':dict(collections.Counter(r['default_scope'] for r in out)),'formula_crosschecks':x.formula_checks,'helper_period_counts':dict(collections.Counter(p['period'] for p in x.helper_parameters.values())),'output_sha256':hashlib.sha256(a.output.read_bytes()).hexdigest(),'controls_count':None}
    a.receipt.parent.mkdir(parents=True,exist_ok=True);a.receipt.write_text(json.dumps(receipt,indent=2)+'\n',encoding='utf-8')
    evidence=[]
    refs=[(REGISTRY,'<clinit>','()V'),(REGISTRY,'D','()Ljava/lang/String;'),(REGISTRY,'F','()Ljava/lang/String;'),('Lv64;','d','(I)I'),('La21;','a','(I)Ljava/lang/String;'),('Lz01;','a','(I)Ljava/lang/String;'),('Lz03;','getId','()Ljava/lang/String;')]
    for ref in refs:
        d=x.methods[ref];count,ins,code=d.code(ref);off,_=d.definitions[ref]
        evidence.append({'method':list(ref),'dex':d.name,'code_offset':off,'code_units':len(code),'registers':count,'ins':ins,'code_sha256':hashlib.sha256(struct.pack('<'+'H'*len(code),*code)).hexdigest()})
    (a.receipt.parent/'key-methods.json').write_text(json.dumps({'apk_sha256':sha,'methods':evidence,'helpers':x.helper_parameters},indent=2)+'\n',encoding='utf-8')
    print(json.dumps(receipt))
    print('NO_DECLARADO',json.dumps([r['key'] for r in out if r['type']=='NO_DECLARADO']))
    print('CONDITIONAL',json.dumps([(r['key'],r['default']) for r in out if r['default_scope']=='CONDITIONAL']))


if __name__=='__main__':main()
