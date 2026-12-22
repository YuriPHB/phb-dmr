# PHB DMR Raspberry Pi 1.1 — LAB

Estação fixa PHB DMR para **Raspberry Pi** (placa grande e **Pi Zero / Zero 2 W**), Raspberry Pi OS. Mesmo motor LAN do rádio e do celular: os aparelhos se encontram sozinhos e falam entre si na rede local, **sem internet**.

> **Projeto LAB / experimental, livre e grátis**, de radioamador para radioamador. Use com indicativo/ID autorizados, respeitando as leis. Sem responsabilidade pelo uso. Não use para comunicação crítica.

## O que funciona nesta versão

- **PTT LAN compatível** com PHB DMR rádio v1.0 e celular: descoberta automática HELLO/ACK (UDP 43791), voz PCM 8 kHz direto para todos os pares (UDP 43790) — Pi, rádios e celular na mesma rede conversam juntos
- **PTT por botão físico** no GPIO 17 (botão entre pino 17 e GND) ou tecla ENTER no terminal
- **Microfone e caixa USB** (ou saída de áudio da placa) via ALSA
- **Inicia sozinho no boot** (serviço systemd), ideal para estação fixa 24h

## BrandMeister

Nesta 1.1 o caminho é **LAN primeiro**. O cliente BrandMeister (ODTP + vocoder AMBE+2) no Pi é o próximo passo documentado: exige o vocoder AMBE+2 compilado para ARM e a sessão ODTP com indicativo, ID e senha Hotspot Security do SelfCare — não prometa TG no Pi até essa etapa ser testada em hardware.

## Instalar

```bash
git clone https://github.com/YuriPHB/phb-dmr.git
cd phb-dmr/raspberry
./instalar.sh
sudo nano /etc/phb-dmr-pi.conf   # seu indicativo e pino GPIO
sudo systemctl restart phb-dmr-pi
```

Teste de áudio: `arecord -d 3 teste.wav && aplay teste.wav`. Ajuste volumes com `alsamixer`.

## Limites honestos

- **Não testado ainda no hardware do Yuri** — primeira homologação é no Pi dele
- LAN só na mesma rede local, sem criptografia/autenticação nesta edição: rede de confiança
- Pi Zero original (ARMv6) roda o LAN leve; BrandMeister futuro pede Zero 2 W ou placa maior
- Sem tela: logs com `journalctl -u phb-dmr-pi -f`

Contato: Yuri Gomes Junior (PU8PYJ) — WhatsApp +55 86 99935-9708
