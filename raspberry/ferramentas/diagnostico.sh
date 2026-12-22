#!/bin/bash
# Diagnostico rapido PHB DMR Pi
echo "== Servico =="; systemctl status phb-dmr-pi --no-pager -l | head -15
echo "== IP =="; hostname -I
echo "== Audio =="; arecord -l 2>/dev/null; aplay -l 2>/dev/null | head
echo "== Hotspot =="; phb-hotspot status 2>/dev/null || nmcli -t connection show --active
echo "== Logs =="; journalctl -u phb-dmr-pi -n 20 --no-pager
