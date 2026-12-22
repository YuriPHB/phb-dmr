#!/bin/bash
# Backup da configuracao (SEM senha em texto puro: cadastro e so hash)
set -e
DEST="${1:-$HOME/phb-dmr-pi-backup-$(date +%Y%m%d-%H%M).tar.gz}"
sudo tar -czf "$DEST" /etc/phb-dmr-pi.conf /var/lib/phb-dmr-pi/users.json 2>/dev/null || sudo tar -czf "$DEST" /etc/phb-dmr-pi.conf
echo "Backup em $DEST - guarde em lugar seguro."
