from termica import extract, execute, csv, Path
import json,hashlib
details=json.load(open('integridad.json'));codes=[]
with open('reserva.csv','w',newline='') as f:
 writer=csv.writer(f);writer.writerow(['apk','perfil','estado_inicial','fase','tope_alcanzado','reserva_ms','acepta'])
 for a,detail in details.items():
  assert detail['resume']==[3000] and detail['startup']==[1500]
  raw=next((Path('disasm')/a/'s4').rglob('LiveReserve.smali')).read_text()
  code=extract(raw,'ready');codes.append(code)
  assert code==codes[0]
  print(a,'LiveReserve.ready',hashlib.sha256('\n'.join(code).encode()).hexdigest()[:14])
  for profile,target in detail['reserve'].items():
   for case,returning,reb,prior,phase,bound in [
       ('inicio',0,0,0,'START',1500),('retorno',1,0,0,'RECOVER',3000),
       ('retorno-memoria',1,0,0,'MEMORY',3000),('primera-pausa',0,1,0,'RECOVER',3000),
       ('segunda-pausa',0,1,1,'RECOVER',3800)]:
    for cap in [0,1]:
     for ms in [0,1,350,465,491,1499,1500,2999,3000,3799,3800,5000]:
      obj=dict(returning=returning,rebuffers=prior,inRebuffer=0,phase=phase,startMs=1500,resumeMs=3000,target=target*1000,byteLimit=1000000)
      decision=execute(code,obj,ms,reb,1000000 if cap else 999999)
      assert decision==int(ms>=bound or (cap and ms>0 and (not returning or phase=='MEMORY'))),(a,profile,case,cap,ms,decision)
      writer.writerow([a,profile,case,phase,cap,ms,decision])
print('PASS 1440 decisiones aisladas con estado controlado. No reproduce la frecuencia de estos estados en el reproductor.')
