"""Build the standard edition only. Local by default. Pass --fetch to populate a verified cache."""
from __future__ import annotations
import argparse, hashlib, json, os, re, shutil, struct, subprocess, sys, tempfile, urllib.request, zipfile
from pathlib import Path
from xml.etree import ElementTree as ET

HERE=Path(__file__).resolve().parent
LOCK=json.loads((HERE/'dependencies.lock.json').read_text('utf-8-sig'))
HOOKS=['index218.go','duo_evict.go','duo_grant_api.go','vfscache/duo_evict.go','vfscache/duo_grant_linux.go','vfscache/duo_grant_policy.go','vfscache/duo_linux.go']
def require(condition,reason):
    if not condition: raise ValueError(reason)
def digest(path):
    with path.open('rb') as f: return hashlib.file_digest(f,'sha256').hexdigest()
def run(*args,**kwargs):
    subprocess.run([str(a) for a in args],check=True,**kwargs)
def read(path):return path.read_text('utf-8-sig')
def write(path,text):
    path.parent.mkdir(exist_ok=True,parents=True)
    path.write_text(text,'utf-8',newline='\n')
def deps(cache,fetch):
    roles={}
    for row in LOCK:
        name=row['name']
        require(Path(name).name==name and row['url'].startswith(('https://repo.maven.apache.org/maven2/','https://proxy.golang.org/github.com/rclone/rclone/')),name)
        f=cache/name
        if not f.exists() and fetch:
            cache.mkdir(parents=True,exist_ok=True)
            print('fetch',name,flush=True)
            with tempfile.TemporaryDirectory(dir=cache) as td:
                temp=Path(td)/'download'
                with urllib.request.urlopen(row['url'],timeout=90) as response,temp.open('wb') as out:
                    require(response.url.startswith('https://'),'Insecure redirect')
                    shutil.copyfileobj(response,out)
                require(digest(temp)==row['sha256'],'Digest mismatch: '+name)
                temp.replace(f)
        require(f.is_file() and not f.is_symlink() and digest(f)==row['sha256'],'Missing or changed dependency: '+name)
        roles.setdefault(row['role'],[]).append(f)
    return roles
def once(s,a,b):
    require(s.count(a)==1,'Upstream source layout changed: '+a)
    return s.replace(a,b)
def native(root,b,d,fetch):
    src=b/'github.com/rclone/rclone@v1.76.0'
    with zipfile.ZipFile(d['go'][0]) as z:
        for n in z.namelist():
            require(n.startswith('github.com/rclone/rclone@v1.76.0/') and '..' not in n.split('/') and '\\' not in n,n)
        z.extractall(b, members=[n for n in z.namelist() if 'testdata' not in n.split('/')])
    def patch(name,changes):
        path=src/name
        text=read(path)
        for before,after in changes:text=once(text,before,after)
        write(path,text)
    patch('cmd/mount2/mount.go',[
        ('mountOpts = &fuse.MountOptions{','mountOpts = &fuse.MountOptions{ DirectMountStrict:true, DirectMountFlags:15,'),
        ('opts = append(opts, "ro")','// DirectMountFlags already contains RDONLY, NOSUID, NODEV and NOEXEC.')])
    route=root/'go/route217'
    for name in ('connpool.go','duo_endpoint.go','duo_switch_test.go'):
        write(src/'backend/smb'/name,read(route/name))
    write(src/'vfs/duo_route217.go',read(route/'vfs.go'))
    write(src/'vfs/vfscache/duo_route217.go',read(route/'cache.go'))
    # Retain a cache lease from the first handle acquisition until the matching close.
    patch('vfs/read_write.go',[
        ('// cached file item','// cached file item\n duoRelease func()'),
        ('item := d.vfs.cache.Item(f.CachePath())','cachePath := f.CachePath()\n release := duoPin(d.vfs.cache,cachePath)\n defer func(){ if err!=nil && release!=nil { release() } }()\n item := d.vfs.cache.Item(cachePath)'),
        ('item:  item,','item:  item,\n duoRelease: release,'),
        ('fh.closed = true','fh.closed = true\n if fh.duoRelease!=nil {defer fh.duoRelease()}')])
    write(src/'backend/smb/vpn204.go',read(root/'go/vpn204.go'))
    for name in HOOKS:write(src/'vfs'/name,read(root/'go/hooks208'/name))
    write(src/'wanma_mount.go',read(root/'go/mount.go'))
    env=dict(os.environ,GOENV='off',GOWORK='off',GOFLAGS='',GOTOOLCHAIN='local',CGO_ENABLED='0',
        GOPROXY='https://proxy.golang.org' if fetch else 'off',GOSUMDB='sum.golang.org' if fetch else 'off',
        GOPRIVATE='',GONOPROXY='none',GONOSUMDB='none',GOMAXPROCS='4',GOTELEMETRY='off')
    # Read the SMB server GUID that the pinned dependency already negotiates.
    # Overlay a temporary copy. Never edit the Go module cache.
    module='github.com/cloudsoda/go-smb2'
    run('go','mod','download',module,cwd=src,env=env)
    moddir=Path(subprocess.check_output(['go','list','-mod=readonly','-m','-f','{{.Dir}}',module],cwd=src,env=env,text=True).strip())
    original=moddir/'conn.go'
    data=once(read(original),'// copy(conn.serverGuid[:], r.ServerGuid())','copy(conn.serverGuid[:], r.ServerGuid())')
    data=once(data,'// serverGuid        [16]byte','serverGuid        [16]byte')
    shutil.copytree(moddir,src/'wanma_smb',copy_function=shutil.copyfile)
    patched=src/'wanma_smb/conn.go'
    write(patched,data+'\nfunc (c *Session) DuoServerID35() [16]byte {return c.s.conn.serverGuid}\n')
    run('go','mod','edit','-replace='+module+'=./wanma_smb',cwd=src,env=env)
    # An optional local replacement enables relinking the LGPL dependency.
    local=os.environ.get('WANMA_SDDL_DIR')
    if local:
        folder=Path(local).resolve()
        require('module github.com/cloudsoda/sddl' in read(folder/'go.mod'),'Invalid SDDL module')
        run('go','mod','edit','-replace=github.com/cloudsoda/sddl='+folder.as_posix(),cwd=src,env=env)
    for target,arch,abi in [('android','arm64','arm64-v8a'),('linux','amd64','x86_64')]:
        dest=b/'lib'/abi/'libydmount.so'
        dest.parent.mkdir(parents=True,exist_ok=True)
        env.update(GOOS=target,GOARCH=arch)
        print('build',target,arch,flush=True)
        run('go','build','-tags','duo_evict','-p','4','-mod=readonly','-trimpath','-buildvcs=false','-ldflags','-s -w','-o',dest,'wanma_mount.go',cwd=src,env=env)
        print(abi,digest(dest),flush=True)
def dexclasses(path):
    data=path.read_bytes()
    def u(offset):return struct.unpack_from('<I',data,offset)[0]
    def typ(n):
        off=u(u(60)+4*u(u(68)+4*n))
        while data[off]&128:off+=1
        return data[off+1:data.index(b'\0',off+1)]
    return {typ(u(u(100)+32*i)) for i in range(u(96))}
RULES="""-keep class com.dsh.nascache.ShareList204 { public static *** read(...); }
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
-keepattributes Signature,InnerClasses,EnclosingMethod
-dontwarn **
"""
def d8(bt,sdk,path,jars,rules=None,libs=()):
    path.mkdir(parents=True,exist_ok=True)
    kind='R8' if rules else 'D8'
    flags=['--pg-conf',rules] if rules else []
    run('java','-Xmx1500m','-XX:ActiveProcessorCount=3','-cp',bt/'lib/d8.jar','com.android.tools.r8.'+kind,'--release' if rules else '--debug','--min-api','26','--lib',sdk,*[x for jar in libs for x in ('--lib',jar)],*flags,'--output',path,*jars)
    require(list(path.glob('*.dex'))==[path/'classes.dex'],'Unexpected additional DEX')
    out=path/'classes.dex'
    print(path.name,len(dexclasses(out)),digest(out),flush=True)
    return out
def javac(folder,cp,files):
    folder.mkdir(parents=True,exist_ok=True)
    run('javac','-J-XX:ActiveProcessorCount=3','-proc:none','--release','8','-encoding','UTF-8','-cp',os.pathsep.join(map(str,cp)),'-d',folder,*files)
def library_dex(root,b,d,bt,sdk):
    jars=d['base']
    main=d8(bt,sdk,b/'library',jars)
    rpc=b/'rpc-classes'
    javac(rpc,[*jars,*d['rpc']],[root/'java/ShareList204.java'])
    rules=b/'rpc.pro'
    write(rules,RULES)
    shares=d8(bt,sdk,b/'shares',[rpc/'com/dsh/nascache/ShareList204.class',*d['rpc']],rules,jars)
    require(b'Lcom/dsh/nascache/ShareList204;' in dexclasses(shares),'missing share enumeration')
    require(not dexclasses(shares)&dexclasses(main),'duplicate library types')
    return main,shares

JAVA_NAMES="""CleanupList ConsoleArt Dialog211 DirectReadGate DisplayPair100 Downloads203 Entry204 Evict31 Exports GameFile208 Hub
LegacyRemoval LibraryDelta LocalCache MainActivity Maintenance Mounted MountProvider NasProvider NetShare Panels
Partial32 Path204 Plan200 Portable208 Motion217 Route217 Second200 Selection Setup200 StreamCache Style206 Transfer Tunnel200 UiSound Upper204""".split()
ICONS="""carousel clock cloud download folder game grid heart library link list manage media pad paint refresh screen search sort""".split()
BASE_NOTICES=['Apache-2.0.txt','bc-java.txt','mbassador.txt','slf4j.txt']
def checked(root,name):
    f=root/name
    require(f.is_file() and not f.is_symlink(), 'Missing or linked file: '+name)
    if isinstance(root,Path):require(f.resolve().is_relative_to(root.resolve()),'Source outside project')
    return f
def assets(root,b,d):
    assets=b/'assets'
    notices=assets/'licenses'
    notices.mkdir(parents=True,exist_ok=True)
    for path in ['LICENSE','THIRD_PARTY.md','notices/GPL-3.0.txt','notices/GO-THIRD-PARTY-NOTICES.txt','notices/module-notices.tsv']:
        shutil.copyfile(checked(root,path),notices/Path(path).name)
    for name in BASE_NOTICES:
        shutil.copyfile(checked(root,'assets/licenses/'+name),notices/name)
    with zipfile.ZipFile(d['go'][0]) as z:
        (notices/'rclone.txt').write_bytes(z.read('github.com/rclone/rclone@v1.76.0/COPYING'))
    with zipfile.ZipFile(d['notice'][0]) as z:
        original=z.read('com/rapid7/client/dcerpc/mssrvs/ServerService.java')
        require(b'*/' in original,'Missing RPC notice')
        (notices/'rpc-bsd.txt').write_bytes(original.split(b'*/',1)[0]+b'*/\n')
    for file in d['rpc']:
        with zipfile.ZipFile(file) as z:
            for n in z.namelist():
                if n.lower().startswith(('meta-inf/license','meta-inf/notice')):
                    (notices/(file.stem+'-'+Path(n).name+'.txt')).write_bytes(z.read(n))
    template=read(checked(root,'assets/nas.template'))
    require(template.startswith('#!/system/bin/sh\n') and '@APK@' in template and '@PROFILE@' in template,'invalid template')
    write(assets/'nas.template',template)
    for icon in ['mark',*['ic_'+x for x in ICONS]]:
        n='res/drawable/'+icon+'.xml'
        write(b/n,read(checked(root,n)))
def apk(root,b,d,bt,sdk,dexes,output):
    manifest=checked(root,'AndroidManifest.xml')
    doc=ET.parse(manifest).getroot()
    require(doc.get('package')=='com.dsh.nascache.portable','Unexpected application ID')
    version=int(doc.attrib['{http://schemas.android.com/apk/res/android}versionCode'])
    require('android.net.VpnService' not in read(manifest) and ':native111' not in read(manifest),'Standard edition required')
    files=[checked(root,'java/'+name+'.java') for name in JAVA_NAMES]
    require(re.search(r'NATIVE\s*=\s*false',read(checked(root,'java/Tunnel200.java'))),'Standard bridge required')
    assets(root,b,d)
    generated=b/'gen';generated.mkdir(exist_ok=True)
    libs=[b/'lib'/abi/'libydmount.so' for abi in ('arm64-v8a','x86_64')]
    write(generated/'Tools200.java','package com.dsh.nascache; final class Tools200 {static final int VERSION='+str(version)+';static final String A="'+digest(libs[0])+'",X="'+digest(libs[1])+'";}\n')
    ext='.exe' if os.name=='nt' else ''
    raw=b/'unsigned.apk'
    run(bt/('aapt'+ext),'package','-f','-M',manifest,'-S',b/'res','-A',b/'assets','-I',sdk,'-J',generated,'-F',raw)
    javac(b/'app-classes',[sdk,*d['base'],b/'rpc-classes'],[*files,*sorted(generated.rglob('*.java'))])
    run('jar','cf',b/'application.jar','-C',b/'app-classes','com/dsh')
    app=d8(bt,sdk,b/'app-dex',[b/'application.jar'])
    seen=set()
    with zipfile.ZipFile(raw,'a',compression=zipfile.ZIP_DEFLATED) as z:
        for i,dex in enumerate([app,*dexes],1):
            types=dexclasses(dex)
            require(not types&seen,'duplicate DEX class')
            seen.update(types)
            z.write(dex,'classes'+('' if i==1 else str(i))+'.dex')
        for f in libs:z.write(f,f.relative_to(b).as_posix())
        require(not any(n.endswith(('.p12','.db','.keystore','.class','.jar','.sh')) for n in z.namelist()),'unexpected APK content')
    aligned=b/'aligned.apk'
    run(bt/('zipalign'+ext),'-f','4',raw,aligned)
    run(bt/('zipalign'+ext),'-c','4',aligned)
    output.parent.mkdir(exist_ok=True,parents=True)
    with output.open('xb') as out,aligned.open('rb') as source:shutil.copyfileobj(source,out)
    print('unsigned',output.name,digest(output),len(seen),'distinct classes')
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root',type=Path,default=HERE)
    parser.add_argument('--sdk',type=Path,default=os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME'))
    parser.add_argument('--cache',type=Path)
    parser.add_argument('--fetch',action='store_true',help='allow verified upstream downloads')
    parser.add_argument('--output',type=Path)
    args=parser.parse_args()
    require(args.sdk is not None,'Set ANDROID_HOME or --sdk')
    sdk=args.sdk.resolve()/'platforms/android-36/android.jar'
    bt=args.sdk.resolve()/'build-tools/36.0.0'
    require(sdk.is_file() and (bt/'lib/d8.jar').is_file(),'Install Android API 36 and Build Tools 36.0.0')
    root=args.root.resolve()
    output=(args.output or root/'out/standard-unsigned.apk').resolve()
    require(not output.exists(),'Output already exists. Specify a new --output')
    cache=(args.cache or root/'.build-cache').resolve()
    cache.mkdir(parents=True,exist_ok=True)
    deps_local=deps(cache,args.fetch)
    with tempfile.TemporaryDirectory(dir=cache) as work:
        temp=Path(work)
        native(root,temp,deps_local,args.fetch)
        libraries=library_dex(root,temp,deps_local,bt,sdk)
        apk(root,temp,deps_local,bt,sdk,libraries,output)
if __name__=='__main__':main()
