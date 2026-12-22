#!/bin/bash
# Atualiza o PHB DMR Pi a partir do GitHub (mantem conf e cadastro do painel)
set -e
cd "$(dirname "$0")/.." && git pull && ./instalar.sh
echo "Atualizado. Cadastro do painel e /etc/phb-dmr-pi.conf foram mantidos."
