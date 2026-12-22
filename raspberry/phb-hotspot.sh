#!/bin/bash
# PHB DMR - hotspot Wi-Fi no Raspberry Pi (NetworkManager / Raspberry Pi OS Bookworm+)
# Uso: sudo ./phb-hotspot.sh on "senha-do-hotspot" | off | status
# ATENCAO: ligar o hotspot derruba o Wi-Fi cliente do Pi (ele vira a rede).
# Radios/celular conectam no SSID PHB-DMR e falam na LAN sem internet/roteador.
set -e
CON="PHB-DMR-Hotspot"
case "${1:-status}" in
  on)
    PASS="${2:?Informe a senha: sudo ./phb-hotspot.sh on \"sua-senha\"}"
    [ ${#PASS} -ge 8 ] || { echo "Senha precisa de 8+ caracteres."; exit 1; }
    command -v nmcli >/dev/null || { echo "nmcli nao encontrado (precisa NetworkManager)."; exit 1; }
    nmcli connection delete "$CON" >/dev/null 2>&1 || true
    nmcli connection add type wifi ifname wlan0 con-name "$CON" autoconnect no \
      ssid "PHB-DMR" 802-11-wireless.mode ap 802-11-wireless.band bg \
      ipv4.method shared wifi-sec.key-mgmt wpa-psk wifi-sec.psk "$PASS"
    nmcli connection up "$CON"
    echo "Hotspot PHB-DMR ligado. Conecte radios/celular nele e abra o painel no IP do Pi."
    ;;
  off)
    nmcli connection down "$CON" >/dev/null 2>&1 || true
    echo "Hotspot desligado. Reconecte o Pi ao seu Wi-Fi (nmtui ou nmcli)."
    ;;
  status)
    nmcli -t -f NAME,DEVICE connection show --active | grep -F "$CON" \
      && echo "Hotspot LIGADO" || echo "Hotspot desligado"
    ;;
  *) echo "Uso: $0 on \"senha\" | off | status"; exit 1;;
esac
