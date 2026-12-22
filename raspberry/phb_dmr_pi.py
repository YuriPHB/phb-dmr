#!/usr/bin/env python3
# PHB DMR Raspberry Pi 1.3 LAB
# LAN compativel com radio/celular + painel web + gravador + ponte analogica VOX/COR + TUI
# Descoberta: YPD1 + porta audio, UDP 43791 broadcast
# Audio: YPL1 + tipo + seq, PCM 8kHz 16bit LE, UDP 43790
# Somente biblioteca padrao do Python 3. Sem segredos neste arquivo.
import base64, configparser, hashlib, hmac, html, json, math, os, re, shutil, wave
import socket, struct, subprocess, sys, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

MAGIC_D = b'YPD1'; MAGIC = b'YPL1'; DISC = 43791; AUDIO = 43790
HELLO, ACK, AUD, END = 1, 2, 3, 4
VERSION = '1.3-pi LAB'

cfg = configparser.ConfigParser()
cfg.read(['/etc/phb-dmr-pi.conf',
          os.path.join(os.path.dirname(os.path.abspath(__file__)), 'phb-dmr-pi.conf')])
def cget(sec, key, fallback=''):
    return cfg.get(sec, key, fallback=fallback)
def cbool(sec, key, fallback=False):
    v = cfg.get(sec, key, fallback=None)
    if v is None: return fallback
    return v.strip().lower() in ('sim', 's', 'yes', 'true', '1', 'on', 'ligado')
def cint(sec, key, fallback=0):
    return cfg.getint(sec, key, fallback=fallback)
def cfloat(sec, key, fallback=0.0):
    return cfg.getfloat(sec, key, fallback=fallback)

# Modo local: quem nao tem ID DMR usa apelido na rede local (sem BrandMeister).
MODO = cget('estacao', 'modo', 'local').strip().lower()  # local | radioamador
CALL = cget('estacao', 'indicativo', '').strip() or cget('estacao', 'apelido', 'Estacao PHB')
GPIO_PTT = cint('ptt', 'gpio', 17)
PANEL_PORT = cint('painel', 'porta', 8080)
PANEL_PASS = cget('painel', 'senha', '').strip()
PANEL_ON = cbool('painel', 'ativar', True)
USERS_FILE = cget('painel', 'arquivo_usuarios', '/var/lib/phb-dmr-pi/users.json')
SETUP_CODE_FILE = cget('painel', 'arquivo_codigo_instalacao', '/var/lib/phb-dmr-pi/setup-code.txt')
BRIDGE_ON_BOOT = cbool('ponte_analogica', 'ativar', False)
VOX_THRESHOLD = cfloat('ponte_analogica', 'vox_limiar_rms', 900)
VOX_HANG = cfloat('ponte_analogica', 'vox_tempo_ms', 700) / 1000.0
COR_GPIO = cint('ponte_analogica', 'gpio_cor', 27)
PTT_OUT_GPIO = cint('ponte_analogica', 'gpio_ptt_saida', 22)
TX_TIMEOUT = cint('estacao', 'tx_timeout_s', 60)
TUI_ON = cbool('estacao', 'tui', True)
REC_ON_BOOT = cbool('gravador', 'ativar', True)
REC_DIR = cget('gravador', 'pasta', '/var/lib/phb-dmr-pi/gravacoes')
REC_MAX = max(1, cint('gravador', 'maximo', 100))

peers = {}; lock = threading.RLock(); seq = 0
state = {'tx': False, 'tx_source': '', 'tx_since': 0, 'speaker': None,
         'rx_since': 0, 'bridge': BRIDGE_ON_BOOT, 'started': time.time(),
         'events': [], 'hotspot': None, 'hotspot_at': 0, 'rec_on': REC_ON_BOOT}
GPIO = None

def log(msg):
    line = time.strftime('%H:%M:%S') + ' ' + msg
    with lock:
        state['events'] = (state['events'] + [line])[-50:]
    print(line, flush=True)

# --- Gravador de conversas RX/TX (WAV 8 kHz mono, controlado pelo painel) ---
# Uso responsavel: grave so conversas suas/autorizadas, respeitando lei e privacidade.
rec_lock = threading.Lock()
rec_cur = {'kind': None, 'label': '', 'path': None, 'wav': None, 'bytes': 0, 'last': 0}

def _rec_name(kind, label):
    safe = re.sub(r'[^A-Za-z0-9_-]+', '-', label).strip('-') or 'sem-id'
    return time.strftime('%Y%m%d-%H%M%S') + f'_{kind}_{safe}.wav'

def rec_list():
    try:
        names = [n for n in os.listdir(REC_DIR) if n.endswith('.wav')]
    except OSError:
        return []
    out = []
    for n in sorted(names, reverse=True):
        try:
            st = os.stat(os.path.join(REC_DIR, n))
            out.append({'nome': n, 'tamanho': st.st_size,
                        'data': time.strftime('%d/%m/%Y %H:%M:%S', time.localtime(st.st_mtime)),
                        'duracao_s': round(max(0, st.st_size - 44) / 16000.0, 1)})
        except OSError:
            pass
    return out

def _rec_prune():
    files = rec_list()
    for f in files[REC_MAX:]:
        try: os.remove(os.path.join(REC_DIR, f['nome']))
        except OSError: pass

def rec_start(kind, label):
    with lock: on = state['rec_on']
    if not on: return
    with rec_lock:
        if rec_cur['wav'] is not None: return
        try:
            os.makedirs(REC_DIR, exist_ok=True)
            path = os.path.join(REC_DIR, _rec_name(kind, label))
            w = wave.open(path, 'wb')
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(8000)
        except (OSError, wave.Error) as e:
            log(f'Gravador: nao consegui abrir arquivo ({e})'); return
        rec_cur.update(kind=kind, label=label, path=path, wav=w, bytes=0, last=time.time())

def rec_write(kind, chunk):
    with rec_lock:
        if rec_cur['wav'] is None or rec_cur['kind'] != kind: return
        try:
            rec_cur['wav'].writeframes(chunk[:len(chunk) // 2 * 2])
            rec_cur['bytes'] += len(chunk); rec_cur['last'] = time.time()
        except (OSError, wave.Error):
            pass

def rec_stop(kind=None):
    with rec_lock:
        if rec_cur['wav'] is None or (kind and rec_cur['kind'] != kind): return
        path, nbytes, k = rec_cur['path'], rec_cur['bytes'], rec_cur['kind']
        try: rec_cur['wav'].close()
        except Exception: pass
        rec_cur.update(kind=None, label='', path=None, wav=None, bytes=0, last=0)
    if nbytes < 8000:  # menos de ~0,5 s: descarta clique/ruido
        try: os.remove(path)
        except OSError: pass
        return
    log(f'Gravacao {k} salva: {os.path.basename(path)} ({nbytes // 16000}s)')
    _rec_prune()

def rec_watchdog():
    while True:
        time.sleep(1)
        with rec_lock:
            kind, last = rec_cur['kind'], rec_cur['last']
        if kind == 'RX' and time.time() - last > 2.5:
            with lock: state['speaker'] = None
            set_ptt_out(False); rec_stop('RX')

def local_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(('8.8.8.8', 80)); return s.getsockname()[0]
    except OSError:
        return '127.0.0.1'
    finally:
        s.close()

def frame(t, payload=b''):
    global seq
    with lock:
        seq = (seq + 1) & 0xffff; n = seq
    return MAGIC + bytes([t, (n >> 8) & 255, n & 255]) + payload

def rms(chunk):
    if len(chunk) < 2: return 0.0
    n = len(chunk) // 2
    vals = struct.unpack('<%dh' % n, chunk[:n * 2])
    return math.sqrt(sum(v * v for v in vals) / n)

def send_audio(chunk):
    rec_write('TX', chunk)
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    with lock: targets = list(peers)
    pkt = frame(AUD, chunk)
    for ip in targets:
        try: s.sendto(pkt, (ip, AUDIO))
        except OSError: pass
    s.close()

def send_end():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    with lock: targets = list(peers)
    for ip in targets:
        try: s.sendto(frame(END), (ip, AUDIO))
        except OSError: pass
    s.close()

def set_ptt_out(on):
    if GPIO:
        try: GPIO.output(PTT_OUT_GPIO, GPIO.HIGH if on else GPIO.LOW)
        except Exception: pass

def set_tx(on, source='manual'):
    started = stopped = False
    with lock:
        if on and not state['tx'] and state['speaker'] is None:
            state.update(tx=True, tx_source=source, tx_since=time.time()); started = True
        elif not on and state['tx'] and state['tx_source'] == source:
            state.update(tx=False, tx_source=''); stopped = True
    if started:
        with lock: n = len(peers)
        log(f'TX {CALL} ({source}) pares={n}'); rec_start('TX', CALL)
    elif stopped:
        log('RX escutando'); rec_stop('TX')
        threading.Thread(target=send_end, daemon=True).start()

def discovery():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(('', DISC)); s.settimeout(1)
    pkt = MAGIC_D + bytes([(AUDIO >> 8) & 255, AUDIO & 255]); last = 0
    while True:
        me = local_ip()
        if time.time() - last > 1.8:
            with lock: dests = ['255.255.255.255'] + list(peers)
            for dest in dests:
                try: s.sendto(pkt, (dest, DISC))
                except OSError: pass
            last = time.time()
        try:
            d, a = s.recvfrom(64)
            if len(d) == 6 and d[:4] == MAGIC_D and a[0] != me:
                with lock:
                    if a[0] not in peers: log(f'Par LAN entrou: {a[0]}')
                    peers[a[0]] = time.time()
        except socket.timeout:
            pass
        except OSError:
            time.sleep(1)
        with lock:
            for ip in [k for k, v in peers.items() if time.time() - v > 7.5]:
                del peers[ip]; log(f'Par LAN saiu: {ip}')

def audio_rx():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(('', AUDIO))
    play = None
    if shutil.which('aplay'):
        play = subprocess.Popen(['aplay', '-q', '-r', '8000', '-f', 'S16_LE', '-c', '1'],
                                stdin=subprocess.PIPE)
    while True:
        try: d, a = s.recvfrom(2048)
        except OSError: time.sleep(1); continue
        if len(d) < 7 or d[:4] != MAGIC: continue
        t = d[4]
        if t == HELLO:
            try: s.sendto(frame(ACK), (a[0], AUDIO))
            except OSError: pass
            continue
        if t == END:
            with lock: state['speaker'] = None
            set_ptt_out(False); rec_stop('RX'); continue
        if t == AUD:
            with lock:
                if state['tx'] or (state['speaker'] not in (None, a[0])): continue
                if state['speaker'] is None:
                    state['speaker'] = a[0]; state['rx_since'] = time.time()
                    rec_start('RX', a[0])
                    log(f'RX de {a[0]}' + (' -> radio analogico (PTT saida)' if state['bridge'] else ''))
                    bridge = state['bridge']
                else:
                    bridge = state['bridge']
            rec_write('RX', d[7:])
            if bridge: set_ptt_out(True)  # LAN -> radio analogico
            if play and play.stdin:
                try: play.stdin.write(d[7:]); play.stdin.flush()
                except (BrokenPipeError, OSError): play = None

def mic_loop():
    """Captura unica: TX manual/COR direto; ponte analogica por VOX (RMS+hang)."""
    if not shutil.which('arecord'):
        log('arecord nao encontrado: TX local/VOX indisponivel (RX e painel seguem)')
        return
    rec = subprocess.Popen(['arecord', '-q', '-r', '8000', '-f', 'S16_LE', '-c', '1'],
                           stdout=subprocess.PIPE)
    vox_until = 0
    while True:
        chunk = rec.stdout.read(320)  # 20 ms
        if not chunk:
            time.sleep(1); return
        with lock:
            tx, src, bridge, speaker = state['tx'], state['tx_source'], state['bridge'], state['speaker']
            since = state['tx_since']
        if tx and time.time() - since > TX_TIMEOUT:
            log(f'TX cortado por timeout de {TX_TIMEOUT}s'); set_tx(False, src); continue
        if tx and src in ('manual', 'cor', 'painel'):
            send_audio(chunk); continue
        if bridge and speaker is None:
            if rms(chunk) >= VOX_THRESHOLD:
                vox_until = time.time() + VOX_HANG
                if not tx: set_tx(True, 'vox')
            if tx and src == 'vox':
                if time.time() <= vox_until: send_audio(chunk)
                else: set_tx(False, 'vox')

def gpio_loop():
    global GPIO
    try:
        import RPi.GPIO as G
    except ImportError:
        log('GPIO indisponivel (fora do Pi?): PTT fisico/COR/PTT-saida desligados')
        return
    GPIO = G
    G.setmode(G.BCM)
    G.setup(GPIO_PTT, G.IN, pull_up_down=G.PUD_UP)
    G.setup(COR_GPIO, G.IN, pull_up_down=G.PUD_UP)
    G.setup(PTT_OUT_GPIO, G.OUT, initial=G.LOW)
    while True:
        set_tx(G.input(GPIO_PTT) == G.LOW, 'manual')
        with lock: bridge = state['bridge']
        if bridge: set_tx(G.input(COR_GPIO) == G.LOW, 'cor')
        time.sleep(0.05)

def hotspot_status():
    with lock:
        if time.time() - state['hotspot_at'] < 5: return state['hotspot']
    on = None
    if shutil.which('nmcli'):
        try:
            out = subprocess.run(['nmcli', '-t', '-f', 'NAME', 'connection', 'show', '--active'],
                                 capture_output=True, text=True, timeout=3).stdout
            on = 'PHB-DMR-Hotspot' in out
        except Exception:
            on = None
    with lock:
        state['hotspot'] = on; state['hotspot_at'] = time.time()
    return on

def status():
    hs = hotspot_status()  # fora do lock: hotspot_status tambem usa lock
    with lock:
        now = time.time()
        return {'versao': VERSION, 'estacao': CALL, 'modo': MODO, 'ip': local_ip(),
                'pares': sorted(peers),
                'pares_detalhe': [{'ip': ip, 'visto_ha_s': round(now - peers[ip], 1)} for ip in sorted(peers)],
                'tx': state['tx'], 'tx_fonte': state['tx_source'],
                'tx_ha_s': int(now - state['tx_since']) if state['tx'] else 0,
                'rx_de': state['speaker'],
                'rx_ha_s': int(now - state['rx_since']) if state['speaker'] else 0,
                'ponte_analogica': state['bridge'], 'gravador': state['rec_on'],
                'gravando': rec_cur['kind'], 'gravacoes': len(rec_list()),
                'hotspot': hs, 'eventos': state['events'][-15:],
                'uptime_s': int(now - state['started'])}

# --- Cadastro do painel (primeiro acesso) ---
# Senha guardada so como hash PBKDF2 com salt; nunca em texto puro, nunca no repo.
def load_users():
    try:
        with open(USERS_FILE) as f: return json.load(f)
    except Exception:
        return {}
def save_user(user, password):
    salt = os.urandom(16)
    dk = hashlib.pbkdf2_hmac('sha256', password.encode(), salt, 200_000)
    users = load_users()
    users[user] = {'salt': salt.hex(), 'hash': dk.hex(), 'iter': 200_000}
    os.makedirs(os.path.dirname(USERS_FILE) or '.', exist_ok=True)
    tmp = USERS_FILE + '.tmp'
    with open(tmp, 'w') as f: json.dump(users, f)
    os.chmod(tmp, 0o600); os.replace(tmp, USERS_FILE)
def check_user(user, password):
    rec = load_users().get(user)
    if not rec: return False
    dk = hashlib.pbkdf2_hmac('sha256', password.encode(), bytes.fromhex(rec['salt']), rec['iter'])
    return hmac.compare_digest(dk.hex(), rec['hash'])
def setup_code():
    try:
        with open(SETUP_CODE_FILE) as f: return f.read().strip()
    except Exception:
        return ''
SETUP_HTML = """<!doctype html><html lang=pt-BR><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1"><title>PHB DMR Pi - primeiro acesso</title>
<style>body{background:#071426;color:#e8f6ff;font-family:system-ui;padding:20px}
.card{background:#0d2138;border:1px solid #164e63;border-radius:16px;padding:16px;max-width:480px}
input{display:block;width:100%;box-sizing:border-box;margin:8px 0;padding:14px;border-radius:10px;border:1px solid #164e63;background:#071426;color:#fff}
button{background:#0891b2;color:#fff;border:0;border-radius:12px;padding:16px 22px;font-size:18px}</style></head>
<body><h1 style="color:#22d3ee">PHB DMR Pi - primeiro acesso</h1><div class=card>
<p>Crie seu <b>cadastro de controle do painel</b>: usuario e senha que voce vai usar sempre.</p>
<form method=post action=/setup>
<input name=codigo placeholder="Codigo de instalacao (mostrado no instalar.sh)" autocomplete=off>
<input name=usuario placeholder="Usuario (ex.: yuri)" autocomplete=username required>
<input name=senha type=password placeholder="Senha (8+ caracteres)" autocomplete=new-password required>
<input name=senha2 type=password placeholder="Repita a senha" autocomplete=new-password required>
<button>Criar cadastro e entrar</button></form>
<p>Faca isso logo apos instalar, na sua rede local. Depois o cadastro fecha.</p>
</div></body></html>"""


PANEL_HTML = """<!doctype html><html lang=pt-BR><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1">
<title>PHB DMR Pi</title><style>
body{background:#071426;color:#e8f6ff;font-family:system-ui;margin:0;padding:20px}
h1{color:#22d3ee}.card{background:#0d2138;border:1px solid #164e63;border-radius:16px;padding:16px;margin:12px 0}
button{background:#0891b2;color:#fff;border:0;border-radius:12px;padding:16px 22px;font-size:18px;margin:4px}
.tx{background:#dc2626}.rx{background:#16a34a}pre{white-space:pre-wrap;color:#a5f3fc}
</style></head><body><h1>PHB DMR Raspberry Pi</h1>
<div class=card id=s>Carregando...</div>
<div class=card><button id=ptt onclick="post('/api/ptt')">PTT (alternar)</button>
<button onclick="post('/api/ponte')">Ponte analogica on/off</button>
<button id=rec onclick="post('/api/gravador')">Gravador on/off</button></div>
<div class=card><b>Gravacoes das conversas</b>
<p style="color:#7dd3fc">Grava RX/TX em WAV no Pi. Uso responsavel: so conversas suas/autorizadas, respeitando lei e privacidade.</p>
<div id=g>Carregando...</div>
<button onclick="if(confirm('Apagar TODAS as gravacoes?'))post('/api/gravacoes/apagar-todas')">Apagar todas</button></div>
<div class=card><b>Historico</b><pre id=e></pre></div>
<script>
async function post(u,b){await fetch(u,{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:b||''});tick();recs()}
function esc(s){return s.replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
async function recs(){let d=await(await fetch('/api/gravacoes')).json();
document.getElementById('g').innerHTML=d.length?d.map(f=>'<div style="margin:10px 0"><b>'+esc(f.nome)+'</b><br>'+f.data+' - '+f.duracao_s+'s - '+Math.round(f.tamanho/1024)+' KB<br><audio controls preload=none src="/gravacoes/'+encodeURIComponent(f.nome)+'"></audio> <a style="color:#22d3ee" href="/gravacoes/'+encodeURIComponent(f.nome)+'?baixar=1">Baixar</a> <button onclick="if(confirm(\'Apagar esta gravacao?\'))post(\'/api/gravacoes/apagar\',\'nome=\'+encodeURIComponent(\''+f.nome+'\'))">Apagar</button></div>').join(''):'Nenhuma gravacao ainda.'}
recs();setInterval(recs,10000)
async function tick(){let d=await(await fetch('/api/status')).json();
document.getElementById('s').innerHTML='<b>'+esc(d.estacao)+'</b> ('+d.modo+') - '+esc(d.versao)+'<br>IP '+d.ip+' - ligado ha '+Math.floor(d.uptime_s/60)+' min'+
'<br>Pares LAN: '+(d.pares_detalhe.length?d.pares_detalhe.map(x=>x.ip+' ('+x.visto_ha_s+'s)').join(', '):'nenhum')+
'<br>Estado: '+(d.tx?'TX '+d.tx_fonte+' ha '+d.tx_ha_s+'s':(d.rx_de?'RX de '+d.rx_de+' ha '+d.rx_ha_s+'s':'escutando'))+
'<br>Ponte analogica: '+(d.ponte_analogica?'LIGADA':'desligada')+
'<br>Gravador: '+(d.gravador?'LIGADO':'desligado')+(d.gravando?' - gravando '+d.gravando:'')+' - '+d.gravacoes+' arquivo(s)'+
'<br>Hotspot PHB-DMR: '+(d.hotspot===null?'desconhecido':d.hotspot?'LIGADO':'desligado');
document.getElementById('rec').className=d.gravador?'rx':'';
document.getElementById('ptt').className=d.tx?'tx':'rx';
document.getElementById('e').textContent=d.eventos.join('\\n')}
tick();setInterval(tick,1500)</script></body></html>"""

class Panel(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def auth_ok(self):
        h = self.headers.get('Authorization', '')
        if not h.startswith('Basic '): return False
        try:
            user, _, pw = base64.b64decode(h[6:]).decode().partition(':')
        except Exception:
            return False
        if check_user(user, pw): return True
        # compatibilidade: senha antiga do conf (usuario phbdmr), se definida
        return bool(PANEL_PASS) and hmac.compare_digest(user, 'phbdmr') and hmac.compare_digest(pw, PANEL_PASS)
    def deny(self):
        self.send_response(401)
        self.send_header('WWW-Authenticate', 'Basic realm="PHB DMR Pi"')
        self.end_headers(); self.wfile.write(b'Senha do painel necessaria (usuario: phbdmr)')
    def send(self, code, body, ctype='application/json'):
        b = body.encode() if isinstance(body, str) else body
        self.send_response(code); self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(b))); self.end_headers()
        self.wfile.write(b)
    def do_GET(self):
        if not load_users() and not PANEL_PASS:
            return self.send(200, SETUP_HTML, 'text/html; charset=utf-8')
        if not self.auth_ok(): return self.deny()
        path = urlparse(self.path).path
        if path == '/': self.send(200, PANEL_HTML, 'text/html; charset=utf-8')
        elif path == '/api/status': self.send(200, json.dumps(status(), ensure_ascii=False))
        elif path == '/api/gravacoes': self.send(200, json.dumps(rec_list(), ensure_ascii=False))
        elif path.startswith('/gravacoes/'):
            name = os.path.basename(unquote(path[len('/gravacoes/'):]))
            full = os.path.join(REC_DIR, name)
            if not name.endswith('.wav') or not os.path.isfile(full):
                return self.send(404, '{"erro":"gravacao nao encontrada"}')
            with open(full, 'rb') as f: data = f.read()
            self.send_response(200); self.send_header('Content-Type', 'audio/wav')
            self.send_header('Content-Length', str(len(data)))
            if 'baixar=1' in self.path:
                self.send_header('Content-Disposition', f'attachment; filename="{name}"')
            self.end_headers(); self.wfile.write(data)
        else: self.send(404, '{"erro":"nao encontrado"}')
    def do_POST(self):
        path0 = urlparse(self.path).path
        if path0 == '/setup':
            if load_users() or PANEL_PASS:
                return self.send(403, 'Cadastro ja criado.', 'text/plain; charset=utf-8')
            body = self.rfile.read(int(self.headers.get('Content-Length', 0))).decode()
            form = {k: v[0] for k, v in parse_qs(body).items()}
            code = setup_code()
            if code and not hmac.compare_digest(form.get('codigo', ''), code):
                return self.send(403, 'Codigo de instalacao errado. Veja a saida do instalar.sh.', 'text/plain; charset=utf-8')
            user = form.get('usuario', '').strip()
            pw, pw2 = form.get('senha', ''), form.get('senha2', '')
            if not user or len(pw) < 8 or pw != pw2:
                return self.send(400, 'Usuario obrigatorio e senha 8+ caracteres, repetida igual. Volte e tente de novo.', 'text/plain; charset=utf-8')
            try:
                save_user(user, pw)
            except OSError as e:
                return self.send(500, f'Nao consegui salvar o cadastro: {e}', 'text/plain; charset=utf-8')
            try: os.remove(SETUP_CODE_FILE)
            except OSError: pass
            log(f'Cadastro do painel criado para usuario {user}')
            return self.send(200, 'Cadastro criado! Recarregue a pagina e entre com seu usuario e senha.', 'text/plain; charset=utf-8')
        if not self.auth_ok(): return self.deny()
        path = urlparse(self.path).path
        if path == '/api/ptt':
            with lock: on = state['tx']
            set_tx(not on, 'painel')
        elif path == '/api/ponte':
            with lock:
                state['bridge'] = not state['bridge']; on = state['bridge']
            if not on: set_ptt_out(False); set_tx(False, 'vox'); set_tx(False, 'cor')
            log('Ponte analogica ' + ('LIGADA' if on else 'desligada') + ' pelo painel')
        elif path == '/api/gravador':
            with lock:
                state['rec_on'] = not state['rec_on']; on = state['rec_on']
            if not on: rec_stop()
            log('Gravador ' + ('LIGADO' if on else 'desligado') + ' pelo painel')
        elif path in ('/api/gravacoes/apagar', '/api/gravacoes/apagar-todas'):
            if path.endswith('apagar-todas'):
                names = [f['nome'] for f in rec_list()]
            else:
                body = self.rfile.read(int(self.headers.get('Content-Length', 0))).decode()
                names = [os.path.basename(parse_qs(body).get('nome', [''])[0])]
            apagadas = 0
            for name in names:
                if name.endswith('.wav'):
                    try: os.remove(os.path.join(REC_DIR, name)); apagadas += 1
                    except OSError: pass
            log(f'Gravacoes apagadas pelo painel: {apagadas}')
        else:
            return self.send(404, '{"erro":"nao encontrado"}')
        self.send(200, json.dumps(status(), ensure_ascii=False))

def panel_loop():
    if not PANEL_ON:
        log('Painel web desligado no conf')
        return
    if PANEL_PASS in ('phbdmr', '1234', 'senha'):
        log('AVISO: senha do painel fraca/padrao - troque em /etc/phb-dmr-pi.conf')
    srv = ThreadingHTTPServer(('0.0.0.0', PANEL_PORT), Panel)
    log(f'Painel web: http://{local_ip()}:{PANEL_PORT} (primeiro acesso cria cadastro; so rede local)')
    srv.serve_forever()

def tui():
    """Visual proprio no terminal (curses): azul-marinho/ciano, RX verde, TX vermelho."""
    import curses
    def run(win):
        curses.curs_set(0); win.nodelay(True); win.timeout(300)
        curses.start_color(); curses.use_default_colors()
        curses.init_pair(1, curses.COLOR_CYAN, -1)
        curses.init_pair(2, curses.COLOR_GREEN, -1)
        curses.init_pair(3, curses.COLOR_RED, -1)
        curses.init_pair(4, curses.COLOR_YELLOW, -1)
        while True:
            st = status(); win.erase()
            win.addstr(0, 0, f'  PHB DMR Raspberry Pi {VERSION}  ', curses.color_pair(1) | curses.A_BOLD)
            win.addstr(2, 2, f"Estacao: {st['estacao']}  modo: {st['modo']}  IP: {st['ip']}")
            if st['tx']:
                win.addstr(4, 2, f"  TX  ({st['tx_fonte']})  ", curses.color_pair(3) | curses.A_BOLD | curses.A_REVERSE)
            elif st['rx_de']:
                win.addstr(4, 2, f"  RX  de {st['rx_de']}  ", curses.color_pair(2) | curses.A_BOLD | curses.A_REVERSE)
            else:
                win.addstr(4, 2, '  ESCUTANDO  ', curses.color_pair(1) | curses.A_BOLD)
            win.addstr(6, 2, 'Pares LAN: ' + (', '.join(st['pares']) or 'nenhum ainda'))
            win.addstr(8, 2, 'Gravador: ' + ('LIGADO' if st['gravador'] else 'desligado') +
                       (f" gravando {st['gravando']}" if st['gravando'] else '') +
                       f"  arquivos: {st['gravacoes']}")
            win.addstr(7, 2, 'Ponte analogica: ' + ('LIGADA' if st['ponte_analogica'] else 'desligada') +
                       '   Hotspot: ' + ('ligado' if st['hotspot'] else 'desligado/desconhecido'))
            win.addstr(9, 2, 'Historico:', curses.color_pair(4))
            for i, ev in enumerate(st['eventos'][-8:]):
                try: win.addstr(10 + i, 4, ev[:90])
                except curses.error: pass
            win.addstr(19, 2, '[ESPACO] PTT   [B] ponte   [G] gravador   [Q] sair', curses.color_pair(1))
            win.refresh()
            k = win.getch()
            if k in (ord('q'), ord('Q')): break
            if k == ord(' '):
                with lock: on = state['tx']
                set_tx(not on, 'manual')
            if k in (ord('b'), ord('B')):
                with lock: state['bridge'] = not state['bridge']
            if k in (ord('g'), ord('G')):
                with lock: state['rec_on'] = not state['rec_on']; on = state['rec_on']
                if not on: rec_stop()
    curses.wrapper(run)

if __name__ == '__main__':
    log(f'PHB DMR Pi {VERSION} {CALL} modo={MODO} LAN {local_ip()}')
    if MODO == 'local':
        log('Modo rede local sem ID DMR: so LAN/hotspot, sem BrandMeister')
    for fn in (discovery, audio_rx, mic_loop, gpio_loop, panel_loop, rec_watchdog):
        threading.Thread(target=fn, daemon=True).start()
    try:
        if TUI_ON and sys.stdout.isatty():
            tui()
        else:
            while True: time.sleep(3600)
    except KeyboardInterrupt:
        pass
    finally:
        set_ptt_out(False)
