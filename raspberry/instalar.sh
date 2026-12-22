#!/bin/bash
set -e
sudo apt update && sudo apt install -y python3 alsa-utils python3-rpi.gpio || sudo apt install -y python3 alsa-utils
sudo install -m755 phb_dmr_pi.py /usr/local/bin/phb-dmr-pi
sudo install -m755 phb-hotspot.sh /usr/local/bin/phb-hotspot
if [ ! -f /etc/phb-dmr-pi.conf ]; then
  sudo install -m644 phb-dmr-pi.conf /etc/phb-dmr-pi.conf
  SENHA=$(head -c 9 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 12)
  sudo sed -i "s/^senha =.*/senha = $SENHA/" /etc/phb-dmr-pi.conf
  echo "Senha do painel web (usuario phbdmr): $SENHA  <- guarde e troque se quiser"
else
  echo "Mantendo /etc/phb-dmr-pi.conf existente (confira as secoes novas no modelo)."
fi
sudo install -m644 phb-dmr-pi.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now phb-dmr-pi
echo "Instalado. Painel: http://IP-DO-PI:8080  Terminal visual: phb-dmr-pi (pare o servico antes)"
echo "Hotspot: sudo phb-hotspot on \"sua-senha\"  (derruba o Wi-Fi cliente do Pi)"
