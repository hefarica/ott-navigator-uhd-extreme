"""Manifest of the binary inputs and tests at each local integration commit."""
import subprocess,hashlib,csv,sys
from pathlib import Path
def git(*args):
    return subprocess.check_output(['git',*args])
def tree(commit):
    data=git('ls-tree','-rz',commit,'--','app/src','core/net/src','scripts/flujo924','scripts/voraz/src','epg')
    return {a.split(b'\t',1)[1].decode():a.split(b'\t',1)[0].split()[-1] for a in data.split(b'\0') if a}
def sha(b):
    return hashlib.sha256(b).hexdigest()
def main():
    base='278a63e655da292a84c5c009bfeca01503a7f15a'
    end=git('rev-parse',sys.argv[1]).decode().strip()
    commits=git('rev-list','--reverse',base+'..'+end).decode().splitlines()
    paths=[]
    before=tree(base)
    for c in commits:
        after=tree(c)
        stage=git('show','-s','--format=%s',c).decode().split(':')[0].strip()
        for p in sorted(set(before)|set(after)):
            if before.get(p)!=after.get(p):
                paths.append((stage,c,p,before.get(p),after.get(p)))
        before=after
    blobs=sorted({x for row in paths for x in row[3:] if x})
    proc=subprocess.Popen(['git','cat-file','--batch'],stdin=subprocess.PIPE,stdout=subprocess.PIPE)
    result={None:'-'}
    for x in blobs:
        proc.stdin.write(x+b'\n')
        proc.stdin.flush()
        kind=proc.stdout.readline().strip().split()
        if len(kind)!=3 or kind[:2]!=[x,b'blob']:raise ValueError('Git object')
        buf=proc.stdout.read(int(kind[2]))
        if len(buf)!=int(kind[2]) or proc.stdout.read(1)!=b'\n':raise ValueError('Git length')
        result[x]=sha(buf)
    proc.stdin.close()
    if proc.wait()!=0: raise ValueError("git")
    with Path('evidence/924/Cambios-924.tsv').open('w',encoding='utf-8-sig',newline='') as f:
        writer=csv.writer(f,delimiter='\t')
        writer.writerow(['Fase','Commit','Ruta','SHA-256 anterior en Git','SHA-256 nuevo en Git','Evidencia de pruebas'])
        writer.writerows((stage,c,p,result[x],result[y],stage+'.txt') for stage,c,p,x,y in paths)
    print('Git history',len(paths),'changes in',len({row[2] for row in paths}),'files')
if __name__=='__main__': main()
