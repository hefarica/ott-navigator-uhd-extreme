"""Intérprete mínimo de las dos rutinas de LiveFrameBudget. No emula Android ni hardware."""
from pathlib import Path
import re,csv
levels=['FIT','MOBILE','DETAIL']
def extract(src,name):
 text=re.search(r'^\.method [^\n]+ '+name+r'\(.*?^\.end method',src,re.S|re.M)[0]
 return [s for s in (l.strip().split('    #')[0] for l in text.splitlines()) if s and s[0]!='.']
def execute(code,obj,arg,msg=None,allocated=0):
 regs={'p0':obj,'p1':arg,'p2':msg,'p3':msg,'p4':allocated}
 pc=0
 while pc<len(code):
  line=code[pc];pc+=1
  if line.startswith((':','monitor-','check-cast','nop')):continue
  if line=='return-void':return
  if line.startswith('return '):return regs[line.split()[1]]
  op,part=line.split(' ',1);r=part.split(', ');z=r[0]
  if op.startswith('invoke-'):
   args=re.findall('[vp][0-9]+',part.split('}')[0]);vals=[regs[q] for q in (args[::2] if '(JJ)J' in part else args)]
   name=part.split('->')[1].split('(')[0]
   if name=='values':result=levels
   elif name=='ordinal':result=levels.index(vals[0])
   elif name=='coerceAtLeast':result=max(vals)
   elif name=='max':result=max(vals)
   elif name=='min':result=min(vals)
   elif name=='minOf':result=min(vals,key=levels.index)
   elif name=='<init>':pass
   elif name=='append':result=vals[0]+str(vals[1])
   elif name=='toString':result=vals[0]
   elif name=='move':
    obj['requested']=vals[1];execute(methods['move'],*vals)
   elif name=='invoke':obj['listener']=vals[1]
   else: raise ValueError(line)
  elif op.startswith('if-'):
   a=regs[z];b=0 if len(r)==2 else regs[r[1]]
   cond=op[3:].rstrip('z')
   check={'eq':lambda:a==b,'ne':lambda:a!=b,'lt':lambda:a<b,'ge':lambda:a>=b,'le':lambda:a<=b}[cond]
   if check():pc=code.index(r[-1])
  elif op.startswith('goto'):pc=code.index(z)
  elif op.startswith('iget'):regs[z]=obj[r[-1].split('->')[1].split(':')[0]]
  elif op.startswith('iput'):obj[r[-1].split('->')[1].split(':')[0]]=regs[z]
  elif op=='sget-object':regs[z]=r[-1].split('->')[1].split(':')[0]
  elif op=='new-instance':regs[z]=''
  elif op=='const-string':regs[z]=r[1].strip('"')
  elif op.startswith('const'):regs[z]=int(r[1],0)
  elif op in ('move','int-to-long'):regs[z]=regs[r[1]]
  elif op in ('add-int/2addr','add-long/2addr'):regs[z]+=regs[r[1]]
  elif op=='sub-long/2addr':regs[z]-=regs[r[1]]
  elif op=='cmp-long':regs[z]=(regs[r[1]]>regs[r[2]])-(regs[r[1]]<regs[r[2]])
  elif op.startswith('move-result'):regs[z]=result
  elif op=='sub-int/2addr':regs[z]-=regs[r[1]]
  elif op=='add-int/lit8':regs[z]=regs[r[1]]+int(r[2],0)
  elif op=='aget-object':regs[z]=regs[r[1]][regs[r[2]]]
  else:raise ValueError(line)
 raise ValueError('sin retorno')
with open('termica.csv','w',newline='') as f:
 writer=csv.writer(f);writer.writerow(['apk','estado','inicio','tope','solicitud','nivel_final','respeta_tope'])
 for a in ['90521']:
  path=next((Path('disasm')/a/'s4').rglob('LiveFrameBudget.smali'))
  assert re.findall('const-string [vp][0-9]+, "(FIT|MOBILE|DETAIL)"',path.with_name('LiveFrameBudget$Level.smali').read_text())[:3]==levels
  methods={name:extract(path.read_text(),name) for name in ['move','thermalStatus']}
  ok=0
  for t in range(7):
   for first in levels:
    obj=dict(thermal=-1,level=first,cap='DETAIL',changed=None,requested='-')
    execute(methods['thermalStatus'],obj,t)
    passed=levels.index(obj['level'])<=levels.index(obj['cap'])
    if t>=4:ok+=passed
    writer.writerow([a,t,first,obj['cap'],obj['requested'],obj['level'],int(passed)])
  print(a,'respeta tope en estados 4-6',ok,'/9')
