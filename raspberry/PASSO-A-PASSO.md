# Passo a passo — PHB DMR Raspberry Pi

1. Raspberry Pi OS atualizado, microfone/caixa USB ligados.
2. `git clone https://github.com/YuriPHB/phb-dmr.git && cd phb-dmr/raspberry`
3. `./instalar.sh` — anote o **código de instalação** que ele mostra.
4. Abra `http://IP-DO-PI:8080` no celular/PC da mesma rede e **crie seu
   cadastro** (código + usuário + senha). Depois entre com ele sempre.
5. Edite `/etc/phb-dmr-pi.conf`: modo local (apelido) ou radioamador
   (indicativo). `sudo systemctl restart phb-dmr-pi`.
6. LAN: rádios/celular no mesmo Wi-Fi com LAN ativa — devem aparecer como
   pares no painel. Fale pelo botão GPIO 17, painel ou terminal.
7. Sem roteador? `sudo phb-hotspot on "sua-senha"` e conecte todos na
   rede **PHB-DMR** (o Pi sai do Wi-Fi da casa enquanto isso).
8. Ponte analógica: monte conforme PONTE-ANALOGICA.md, ligue no painel,
   ajuste VOX/níveis com potência mínima e teste curto.
9. Gravador: no painel, ligue/desligue e ouça/baixe/apague as conversas
   RX/TX gravadas no Pi (uso responsável, só conversas autorizadas).
10. Problemas: `phb-diagnostico`, `journalctl -u phb-dmr-pi -f`,
   `ferramentas/atualizar.sh`, `ferramentas/backup-config.sh`.
