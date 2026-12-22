#!/usr/bin/env python3
# PHB DMR Raspberry Pi 1.1 LAB - LAN compativel com radio/celular
# Descoberta: YPD1 + porta audio, UDP 43791 broadcast
# Audio: YPL1 + tipo + seq, PCM 8kHz 16bit LE, UDP 43790
import socket, threading, time, sys, os, configparser, subprocess, signal
MAGIC_D=b'YPD1'; MAGIC=b'YPL1'; DISC=43791; AUDIO=43790
HELLO,ACK,AUD,END=1,2,3,4
cfg=configparser.ConfigParser(); cfg.read('/etc/phb-dmr-pi.conf')
CALL=cfg.get('estacao','indicativo',fallback='PU8PYJ')
GPIO_PIN=cfg.getint('ptt','gpio',fallback=17)
peers={}; lock=threading.Lock(); tx=False; seq=0; speaker=None
def local_ip():
    s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM)
    try: s.connect(('8.8.8.8',80)); return s.getsockname()[0]
    except: return '127.0.0.1'
    finally: s.close()
def frame(t,payload=b''):
    global seq; seq=(seq+1)&0xffff
    return MAGIC+bytes([t,(seq>>8)&255,seq&255])+payload
def discovery():
    s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); s.setsockopt(socket.SOL_SOCKET,socket.SO_BROADCAST,1); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('',DISC)); s.settimeout(1)
    pkt=MAGIC_D+bytes([(AUDIO>>8)&255,AUDIO&255]); last=0; me=local_ip()
    while True:
        if time.time()-last>1.8:
            for dest in ['255.255.255.255']+list(peers): 
                try: s.sendto(pkt,(dest,DISC))
                except: pass
            last=time.time()
        try:
            d,a=s.recvfrom(64)
            if len(d)==6 and d[:4]==MAGIC_D and a[0]!=me:
                with lock: peers[a[0]]=time.time()
        except socket.timeout: pass
        with lock:
            for ip in [k for k,v in peers.items() if time.time()-v>7.5]: del peers[ip]
def audio_rx():
    global speaker
    s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('',AUDIO))
    play=subprocess.Popen(['aplay','-q','-r','8000','-f','S16_LE','-c','1'],stdin=subprocess.PIPE)
    while True:
        d,a=s.recvfrom(1024)
        if len(d)<7 or d[:4]!=MAGIC: continue
        t=d[4]
        if t==HELLO:
            s.sendto(frame(ACK),(a[0],AUDIO)); continue
        if t==END: speaker=None; continue
        if t==AUD and not tx and (speaker is None or speaker==a[0]):
            speaker=a[0]
            try: play.stdin.write(d[7:]); play.stdin.flush()
            except: pass
def tx_loop():
    s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM)
    rec=subprocess.Popen(['arecord','-q','-r','8000','-f','S16_LE','-c','1'],stdout=subprocess.PIPE)
    while tx:
        chunk=rec.stdout.read(320)
        if not chunk: break
        with lock: targets=list(peers)
        for ip in targets: s.sendto(frame(AUD,chunk),(ip,AUDIO))
    rec.terminate()
    with lock: targets=list(peers)
    for ip in targets: s.sendto(frame(END),(ip,AUDIO))
def set_tx(on):
    global tx
    if on and not tx: tx=True; print(f'TX {CALL} pares={len(peers)}',flush=True); threading.Thread(target=tx_loop,daemon=True).start()
    elif not on and tx: tx=False; print('RX escutando',flush=True)
def gpio_loop():
    try:
        import RPi.GPIO as GPIO
    except ImportError:
        print('GPIO indisponivel, use tecla ESPACO/ENTER'); return
    GPIO.setmode(GPIO.BCM); GPIO.setup(GPIO_PIN,GPIO.IN,pull_up_down=GPIO.PUD_UP)
    while True: set_tx(GPIO.input(GPIO_PIN)==GPIO.LOW); time.sleep(0.05)
def key_loop():
    print('Segure ENTER para falar (alternar), Ctrl+C sai')
    while True:
        input(); set_tx(not tx)
if __name__=='__main__':
    print(f'PHB DMR Pi 1.1 LAB {CALL} LAN {local_ip()}')
    threading.Thread(target=discovery,daemon=True).start()
    threading.Thread(target=audio_rx,daemon=True).start()
    threading.Thread(target=gpio_loop,daemon=True).start()
    try: key_loop()
    except KeyboardInterrupt: pass
