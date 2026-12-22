#!/bin/bash
set -e
sudo apt update && sudo apt install -y python3 alsa-utils python3-rpi.gpio || sudo apt install -y python3 alsa-utils
sudo install -m755 phb_dmr_pi.py /usr/local/bin/phb-dmr-pi
sudo install -m755 phb-hotspot.sh /usr/local/bin/phb-hotspot
sudo install -m755 ferramentas/diagnostico.sh /usr/local/bin/phb-diagnostico
if [ ! -f /etc/phb-dmr-pi.conf ]; then
  sudo install -m644 phb-dmr-pi.conf /etc/phb-dmr-pi.conf
else
  echo "Mantendo /etc/phb-dmr-pi.conf existente (confira as secoes novas no modelo)."
fi
sudo mkdir -p /var/lib/phb-dmr-pi && sudo chown pi:pi /var/lib/phb-dmr-pi && sudo chmod 700 /var/lib/phb-dmr-pi
if [ ! -f /var/lib/phb-dmr-pi/users.json ]; then
  CODIGO=$(head -c 9 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 10)
  echo "$CODIGO" | sudo tee /var/lib/phb-dmr-pi/setup-code.txt >/dev/null
  sudo chown pi:pi /var/lib/phb-dmr-pi/setup-code.txt && sudo chmod 600 /var/lib/phb-dmr-pi/setup-code.txt
  echo "PRIMEIRO ACESSO ao painel: abra http://IP-DO-PI:8080 e crie seu cadastro."
  echo "Codigo de instalacao: $CODIGO  <- use na tela de cadastro (some depois)"
fi
sudo install -m644 phb-dmr-pi.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now phb-dmr-pi
echo "Instalado. Painel: http://IP-DO-PI:8080  Terminal visual: phb-dmr-pi (pare o servico antes)"
echo "Hotspot: sudo phb-hotspot on \"sua-senha\"  (derruba o Wi-Fi cliente do Pi)"
