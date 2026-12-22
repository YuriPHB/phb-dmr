# Auditoria da beta — 21/12/2026

## Evidência da bancada e comparação
| Componente | Evidência anterior | Decisão para DMR |
|---|---|---|
| UNIPRO ZX L809/RX03 | MSM8909 ARMv7 32 bits, Android 5.1.1 API22, kernel 3.10.49, cerca de 394 MiB RAM visível, 160×128, PTT scan 216 / SOS 138; SELinux enforcing, ADB sem root | Mantém Java leve/API22, sem firmware, sem NDK nem ROM. Não atribuir o mesmo chipset ao Hiroyasu sem coleta ADB. |
| Mesh PTT Rádio | PCM 16-bit, AudioRecord/AudioTrack, UDP Wi-Fi/AP, PTT por scan e broadcast; código e relatos físicos | LAN atual preservada. IPv4 por padrão, sem introduzir retransmissão antes do teste com três rádios. |
| PTT Rede Local | WSS/PCM, serviço com notificação, WakeLock, status explícito e ID do falante | Reaproveitar ideia de estado explícito e trace; serviço foreground e identidade LAN permanecem tarefas separadas. PCM/WSS não substituem ODTP/AMBE. |
| Hiroyasu | foto mostrou 1852 TGs e HTTPS OK (ISRG) | TLS corrigido nesse aparelho, não prova UDP DMR. Confirmar placa/ABI/SDK via ADB sem root. |

Fontes internas:
- https://github.com/YuriPHB/mesh-ptt-lab/blob/main/tools/radio-diagnostics/FICHA_TECNICA_RADIO_L809_RX03.md
- https://github.com/YuriPHB/mesh-ptt-lab/blob/radio/1.0.2-oficial/docs/RADIO-L809-2026-12-07.md
- https://github.com/YuriPHB/ptt-rede-local/blob/main/app/src/main/java/io/yuriphb/ptt/rede/RadioService.java

## Permissões
INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE e RECORD_AUDIO já estão declaradas. INTERNET é permissão normal, não deve exigir root/diálogo no Android 5.1. AUDIO exige autorização em Android 6+; a sessão de controle UDP não depende de microfone. As permissões dos projetos antigos para GPS, Bluetooth, notificações e serviço em primeiro plano não resolvem a autenticação ODTP. WAKE_LOCK/foreground service só se justificam quando implementarmos continuidade de tela apagada/segundo plano. Não ampliar privilégios, não usar APIs privadas do chip, não acionar FOTA ou SOS. A permissão concedida e a identidade real do Hiroyasu serão verificadas pelo BAT de bancada.
## Mudanças de controle e diagnóstico
- Estado online só após desafio, SHA-256 e keepalive posterior da sessão ODTP. DNS IPv4 preferencial e fallback IPv6 apenas se não houver IPv4; não promete alcance UDP.
- ODTP tem fases de desafio, autenticação, keepalive e inscrição TG, com timeout e falhas explícitas. Keepalive prematuro não autentica; quadros malformados são descartados.
- Estado de erro retido após término da thread; trace limitado a 16 eventos persistidos; exportação voluntária filtrada. Sem senha, hash, salt, ID DMR nem bytes do servidor nos eventos.
- Perfil/senha ausentes ou inválidos recebem mensagem; autorização explícita permanece necessária. Mudança de aba interna não cancela silenciosamente preparação; mudança para LAN ou saída do app encerra/cancela.
- A foto real mostra RPTC/MSTNAK depois de ACK da senha. O código anterior produzia esse texto apenas nessa fase. Não foi retornado motivo adicional. ODTP substitui Homebrew sem emular RF, com UDP 54006 e migração de perfil; jamais inventa frequências.
- Implementação Java independente derivada do formato REWIND01 e comportamento observável nas referências públicas: https://github.com/redfast00/brandmeister-dmr-opendmr/blob/master/rewind.go ; https://github.com/redfast00/brandmeister-dmr-opendmr/blob/master/sendpacket.go ; https://github.com/hujiko/brandmeister-smsbot/tree/main/odmrtp ; https://bm262.de/dmr-programme-fuer-handy-und-pc-wilde-links/ . Não se inclui código externo ou vocoder; teste com master real ainda necessário.
- Nenhum pacote DMR de voz ou SMS é enviado.

## Critérios de aceitação (não confundidos com testes unitários)
1. Confirmar placa, API, ABI, data/hora e permissões no Hiroyasu. Sem alterar o rádio.
2. API BM: lista válida e cache offline. Evidência fotográfica anterior positiva.
3. Master oficial: obter trace de pelo menos uma tentativa real com Hotspot Security correta do titular (sem enviar senha); verificar se falha em DNS, desafio, autenticação, keepalive ou inscrição TG. Se recusado, consultar operador da rede sobre clientes IP autorizados; não tentar contornar política.
4. LAN: dois, depois três rádios na mesma Wi-Fi/AP, modo automático, cada um deve ouvir os outros. Se só o gateway aparecer, medir isolamento/broadcast do AP antes de implementar relay.
5. Voz real: codec AMBE+2 autorizado, teste de qualidade/desempenho em ARMv7 e construção de quadros DMR/ODTP; RX/TX e TG reais só quando essa integração estiver testada e permitida. Se não houver vocoder viável no equipamento, avaliar gateway próprio autorizado em separado. O chipset PoC/PCM não prova vocoder DMR.
6. Serviço foreground, reconexão controlada, nomes/IDs de pares LAN e indicação de RX são tarefas posteriores, não alegadas como prontas.
7. Somente depois dos testes físicos anunciar versão numerada; manter beta única em desenvolvimento.
