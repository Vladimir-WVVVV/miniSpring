"""Read-only frozen code / Git-state / original-material audit for final delivery."""
from pathlib import Path
import argparse, hashlib, json, subprocess, zipfile

ROOT=Path(__file__).resolve().parents[2]
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest().upper()
def read(p):return p.read_text(encoding='utf-8-sig')
def main():
    ap=argparse.ArgumentParser();ap.add_argument('--baseline',type=Path,required=True);ap.add_argument('--out',type=Path,required=True)
    args=ap.parse_args();baseline=args.baseline;out=args.out;out.mkdir(parents=True,exist_ok=True)
    expected={r['path']:r['sha256'] for r in json.loads(read(baseline/'frozen-before.json'))}
    current={p.relative_to(ROOT).as_posix():sha(p) for p in ROOT.rglob('*') if p.is_file() and not(set(p.relative_to(ROOT).parts)&{'.git','target','.verification'}) and (p.suffix=='.java' or p.name=='pom.xml')}
    if expected!=current:raise RuntimeError('Frozen Java/POM files differ')
    for r in json.loads(read(baseline/'original-materials.json')):
        if sha(ROOT/'docs'/r['path'])!=r['sha256']:raise RuntimeError('Original material changed: '+r['path'])
    def git(*argv):return subprocess.check_output(['git',*argv],cwd=ROOT).decode('utf-8').splitlines()
    for file,argv in [('index-before.txt',['ls-files','--stage']),('stash-before.txt',['stash','list','--format=%gd %H %s']),('head-before.txt',['rev-parse','HEAD'])]:
        if git(*argv)!=read(baseline/file).splitlines():raise RuntimeError('Git state changed: '+file)
    if git('branch','--show-current')!=['fix/final-integration']:raise RuntimeError('Branch changed')
    archive=out/'MiniSpring 源代码.zip'
    if archive.exists():
        with zipfile.ZipFile(archive) as z:
            for name,digest in current.items():
                if hashlib.sha256(z.read(name)).hexdigest().upper()!=digest:raise RuntimeError('ZIP frozen source differs: '+name)
    result=dict(files=len(current),production_java=sum('/src/main/' in p for p in current),test_java=sum('/src/test/' in p for p in current),poms=sum(p.endswith('pom.xml') for p in current),java_pom_unchanged=True,original_materials_unchanged=True,index_unchanged=True,stash_unchanged=True,head_branch_unchanged=True)
    (out/'freeze-result.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(result,ensure_ascii=False))
if __name__=='__main__':main()
