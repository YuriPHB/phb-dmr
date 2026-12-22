#!/bin/bash
set -e
sudo apt update && sudo apt install -y python3 alsa-utils python3-rpi.gpio || sudo apt install -y python3 alsa-utils
sudo install -m755 phb_dmr_pi.py /usr/local/bin/phb-dmr-pi
sudo install -m644 phb-dmr-pi.conf /etc/phb-dmr-pi.conf
sudo install -m644 phb-dmr-pi.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now phb-dmr-pi
echo "Instalado. Edite /etc/phb-dmr-pi.conf e reinicie: sudo systemctl restart phb-dmr-pi"
