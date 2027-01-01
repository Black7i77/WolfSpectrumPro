from pathlib import Path
import tempfile,math,wave,subprocess,sys
with tempfile.TemporaryDirectory() as tmp:
    for sr in (8000,44100,48000,96000):
        for width in (2,3):
            for ch in (1,2):
                with wave.open(f'{tmp}/{sr}-{width}-{ch}.wav','wb') as w:
                    w.setparams((ch,width,sr,0,'NONE','NONE'))
                    w.writeframes(b''.join(int(12000*math.sin(2*math.pi*1000*i/sr)).to_bytes(width,'little',signed=True)+bytes(width*(ch-1)) for i in range(4096)))
    Path(tmp,'bad.wav').write_bytes(b'not audio')
    Path(tmp,'bad2.wav').write_bytes(Path('assets/WolfFlex-21kHz.wav').read_bytes()[:51])
    subprocess.run(['java','-cp','check','labs.wolfflex.spectrum.Test'],check=True)
    subprocess.run(['java','-cp','check','labs.wolfflex.spectrum.Verify',*map(str,Path(tmp).glob('*.wav'))],check=True)
subprocess.run(['java','-cp','check','labs.wolfflex.spectrum.AuditTest'],check=True)
