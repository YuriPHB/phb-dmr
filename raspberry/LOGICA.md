# Lógica — PHB DMR Raspberry Pi

Python 3 só com biblioteca padrão, um arquivo (`phb_dmr_pi.py`), mesmo
protocolo LAN do rádio/celular — por isso todos se encontram e falam juntos.

- **Descoberta:** broadcast UDP 43791 (`YPD1`+porta) a cada ~1,8 s; pares
  somem após 7,5 s sem sinal. **Voz:** PCM 8 kHz/16 bits UDP 43790
  (`YPL1`+tipo+sequência) direto para cada par — sem servidor, sem internet.
- **Modos:** `local` (apelido, sem ID DMR, só LAN/hotspot) ou `radioamador`
  (indicativo). BrandMeister no Pi é passo futuro (AMBE+2 ARM).
- **Painel web:** HTTP local com cadastro criado no primeiro acesso
  (código de instalação do `instalar.sh`); senha só como hash PBKDF2 em
  `/var/lib/phb-dmr-pi/users.json` (600). Nunca exponha na internet.
- **Gravador:** cada RX (LAN/ponte) e TX vira WAV 8 kHz mono em
  `/var/lib/phb-dmr-pi/gravacoes` (data_hora_RX/TX_origem, máx. 100,
  trechos <0,5 s descartados, RX sem pacote por 2,5 s fecha o arquivo).
  Painel: ligar/desligar, listar, ouvir (`<audio>`), baixar e apagar —
  tudo atrás do cadastro do painel, nome de arquivo saneado (sem sair da pasta).
- **Painel (melhorias):** pares com segundos desde o último sinal, duração
  TX/RX, estado do gravador/arquivos e tempo ligado, atualização a cada 1,5 s.
- **Hotspot:** `phb-hotspot.sh` via NetworkManager cria o AP `PHB-DMR`
  (manual, derruba o Wi-Fi cliente do Pi).
- **Ponte analógica:** VOX por RMS+hang ou COR GPIO 27 (analógico→LAN);
  PTT de saída GPIO 22 (LAN→analógico); arbitragem meia-duplex e timeout
  de TX. Ligação/lei em PONTE-ANALOGICA.md.
- **TUI:** terminal colorido (curses) com estado, pares e histórico.
- **Serviço:** systemd no boot; áudio ALSA (`arecord`/`aplay`).
