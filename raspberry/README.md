# PHB DMR Raspberry Pi v1.2 — LAB (2ª versão)

Estação fixa PHB DMR para **Raspberry Pi** (placa grande e **Pi Zero / Zero 2 W**), Raspberry Pi OS. Mesmo motor LAN do rádio e do celular: os aparelhos se encontram sozinhos e falam entre si na rede local, **sem internet**.

> **Projeto LAB / experimental, livre e grátis**, de radioamador para radioamador. Use com indicativo/ID autorizados onde a lei exige, respeitando as leis. Sem responsabilidade pelo uso. Não use para comunicação crítica.

## O que funciona

- **PTT LAN compatível** com PHB DMR rádio v1.0 e celular: descoberta HELLO/ACK (UDP 43791), voz PCM 8 kHz direto para todos os pares (UDP 43790)
- **Rede local sem ID DMR:** modo `local` com apelido da estação — para LAN/hotspot de quem não tem cadastro DMR (sem BrandMeister nesse modo)
- **Painel web local** (`http://IP-DO-PI:8080`, no primeiro acesso você cria seu cadastro com o código de instalação): pares LAN (com tempo desde o último sinal), TX/RX com duração, histórico, botão PTT, ponte analógica, gravador, estado do hotspot e tempo ligado. Só rede local — **não exponha na internet**
- **Gravador de conversas no painel:** grava cada transmissão **RX e TX** em WAV 8 kHz no Pi (`/var/lib/phb-dmr-pi/gravacoes`, nome com data/hora/tipo/origem, máximo 100, antigas saem sozinhas); pelo painel liga/desliga, **ouve, baixa e apaga** (uma ou todas). Uso responsável: só conversas suas/autorizadas, respeitando lei e privacidade
- **Hotspot Wi-Fi:** `sudo phb-hotspot on "sua-senha"` cria a rede **PHB-DMR** no Pi (NetworkManager); rádios/celular conectam nela e falam sem roteador/internet. ⚠️ Derruba o Wi-Fi cliente do Pi enquanto ligado
- **Ponte analógica / repetidora local:** rádio analógico comum ligado ao Pi por áudio + VOX ou COR (GPIO 27) e PTT de saída (GPIO 22) — ver [PONTE-ANALOGICA.md](PONTE-ANALOGICA.md), com ligação, isolação e avisos de lei
- **Visual no terminal (TUI):** azul-marinho/ciano, RX verde, TX vermelho, pares e histórico; ESPAÇO = PTT, B = ponte, G = gravador, Q = sair
- **PTT por botão físico** GPIO 17, microfone/caixa USB via ALSA, inicia no boot (systemd), timeout de TX

## BrandMeister

Caminho **LAN primeiro**. Cliente BrandMeister (ODTP + vocoder AMBE+2) no Pi é passo futuro documentado — não prometa TG no Pi até testar em hardware.

## Instalar

```bash
git clone https://github.com/YuriPHB/phb-dmr.git
cd phb-dmr/raspberry
./instalar.sh            # mostra o codigo de instalacao; nao apaga conf/cadastro
sudo nano /etc/phb-dmr-pi.conf
sudo systemctl restart phb-dmr-pi
```

Teste de áudio: `arecord -d 3 teste.wav && aplay teste.wav`; volumes com `alsamixer`.
Terminal visual: pare o serviço (`sudo systemctl stop phb-dmr-pi`) e rode `phb-dmr-pi`.

## Segurança

- Painel exige o cadastro criado no primeiro acesso (senha só como hash); faça o cadastro logo após instalar
- LAN/hotspot sem criptografia do áudio nesta edição: rede de confiança, senha forte no hotspot
- Ponte analógica: só com licença/autorização para a faixa, identificação da estação e hardware isolado — detalhes no PONTE-ANALOGICA.md

## Limites honestos

- **Não testado ainda no hardware do Yuri** — homologação é no Pi dele (painel, hotspot, VOX/COR, níveis de áudio)
- Pi Zero original roda o LAN leve; BrandMeister futuro pede Zero 2 W ou maior

Contato: Yuri Gomes Junior (PU8PYJ) — WhatsApp +55 86 99935-9708

## Nesta pasta

- [LOGICA.md](LOGICA.md) — motor, painel, hotspot e ponte
- [PASSO-A-PASSO.md](PASSO-A-PASSO.md) — do clone ao primeiro QSO
- [PONTE-ANALOGICA.md](PONTE-ANALOGICA.md) — rádio analógico/repetidora local
- `ferramentas/` — diagnóstico, atualizar e backup da configuração
