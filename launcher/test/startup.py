"""Exercise the packaged fixed operation in a temporary directory, with no ADB or devices."""
import hashlib, os, shutil, subprocess, tempfile, zipfile
from pathlib import Path
root=Path(__file__).resolve().parents[1]
script=(root/'build/assets/iniciar.sh').read_text()
jar=(root/'build/assets/volume.jar').read_bytes()
assert hashlib.sha256(jar).hexdigest() in script
assert len(script.encode())<3500
assert 'setsam' not in script and 'reboot' not in script
def run(expected, *, mode='stopped', file='good', boot='1', fw='V8-0016T01-LF1V048', pref='1', stop=False):
    with tempfile.TemporaryDirectory() as tmp:
        d=Path(tmp).resolve()
        tmp=str(d)
        stage=d/'cec-optical-volume.jar'
        if file=='good':stage.write_bytes(jar)
        if file=='other':stage.write_bytes(b'unrecognized')
        if file=='link':stage.symlink_to(root/'build/assets/volume.jar')
        if stop:(d/'cec-optical-volume.stop').touch()
        with zipfile.ZipFile(d/'base.apk','w') as z:z.writestr('assets/volume.jar',jar)
        def stub(name,body):
            p=d/name;p.write_text('#!/bin/sh\n'+body+'\n');p.chmod(0o700)
        stub('getprop','''case "$1" in
          ro.product.name) echo G15_4K_GB;;
          ro.product.device) echo G15;;
          ro.build.version.sdk) echo 34;;
          ro.software.version_id) echo "$FW";;
          sys.boot_completed) echo "$BOOT";;
        esac''')
        stub('app_process','''if [ "$3" = request-tv ]; then echo "requested" >>calls; echo "$MODE"; exit 0; fi
        [ "$3" = state ] || exit 3
        if [ "$MODE" = broken ]; then exit 1; fi
        if [ "$MODE" = running ] || { [ -e start ] && [ "$MODE" != fails ]; }; then echo "v=10 awake=true running=true"; else echo "v=10 awake=true running=false"; fi''')
        stub('pm','echo "package:$PWD/base.apk"')
        stub('cmd','echo "system_audio_control = $PREF"')
        stub('nohup','echo start >>start')
        stub('sleep','for i in 1 2 3 4 5 6 7 8 9 10; do [ -s start ] && break; /bin/sleep 0.1; done')
        if not shutil.which('sha256sum'):stub('sha256sum','shasum -a 256 "$1"')
        test=script.replace('/data/local/tmp/',tmp+'/').replace('/data/app/*/base.apk',tmp+'/base.apk')
        assert '/data/local/tmp/' not in test
        env=dict(os.environ,PATH=tmp+':'+os.environ['PATH'],MODE=mode,FW=fw,BOOT=boot,PREF=pref)
        p=subprocess.run(['/bin/sh','-c',test],cwd=tmp,env=env,text=True,capture_output=True,timeout=5)
        assert p.returncode==0 and p.stdout.strip()=='SONY3_'+expected,(p.stdout,p.stderr,expected)
        if 'request-tv' in script:
            assert (d/'calls').exists()==(mode in ('WAIT','REQUESTED','REJECT'))
            if (d/'calls').exists(): assert (d/'calls').read_text()=='requested\n'
        else: assert not (d/'calls').exists()
        if expected=='STARTED' or mode=='fails':
            assert (d/'start').read_text()=='start\n'
            assert stage.read_bytes()==jar
        else: assert not (d/'start').exists()
        if file=='other':assert stage.read_bytes()==b'unrecognized'
        if file=='link':assert stage.is_symlink()
run('ALREADY',mode='running')
run('STARTED')
run('STARTED',file='missing')
run('BUILD',fw='new')
run('FILE',file='other')
run('FILE',file='link')
run('STOP',stop=True)
run('STOP',file='missing',stop=True)
run('SETTING',pref='0')
run('WAIT',pref='?')
run('WAIT',mode='fails')
run('WAIT',mode='broken')
run('WAIT',boot='0')
print("13 cenários do script passaram com TCL simulada.")
script=(root/'build/assets/voltar.sh').read_text()
assert hashlib.sha256(jar).hexdigest() in script
assert len(script.encode())<3500
assert not any(w in script for w in ('setsam','reboot','input keyevent','nohup','Bridge start','settings put'))
run('REQUESTED',mode='REQUESTED')
run('WAIT',mode='WAIT')
run('WAIT',mode='REJECT')
run('FILE',file='missing')
run('FILE',file='other')
run('FILE',file='link')
run('STOP',stop=True)
run('WAIT',boot='0')
run('BUILD',fw='new')
print("9 cenários do botão Voltar para TV passaram com TCL simulada.")
