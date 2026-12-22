# PHB DMR Celular 1.2-celular (3ª versão)

Versão do PHB DMR para **celular Android comum** (tela grande, PTT na tela), criada por **Yuri Gomes Junior (PU8PYJ)**, Parnaíba-PI. Mesmo motor da versão rádio, corpo mobile.

**Download:** na [release](https://github.com/YuriPHB/phb-dmr/releases) escolha `PHB-DMR-celular-v1.2.apk` (celular) ou `PHB-DMR-radio-v1.0.apk` (rádio PoC). Os dois são assinados com a chave oficial do criador.

> **Projeto LAB / experimental, livre e grátis**, de radioamador para radioamador. Use por sua conta e risco, somente com seu indicativo e ID DMR autorizados, respeitando as leis e regras do radioamadorismo. O criador não se responsabiliza pelo uso indevido. Não use para comunicação crítica ou de emergência. Sem afiliação com a BrandMeister.

## O que ele faz no celular

- **BrandMeister:** TG 724 Brasil, 72427 Piauí, 268 Portugal e outros; mostra indicativo, ID, nome e TG de quem fala, modulação em % e contador de segundos
- **PTT grande na tela:** segure para falar, solte para escutar; verde recebendo, vermelho transmitindo
- **PTT LAN sem internet:** celular e rádios no mesmo Wi-Fi se encontram sozinhos e falam entre si
- **Tela desligada:** continua escutando LAN e BrandMeister em segundo plano, com aviso fixo, até você desligar no app
- **Gravador de conversas:** grava RX/TX (LAN e BrandMeister) em WAV no celular; ouvir e apagar em **Gravações**. Grave só conversas suas/autorizadas, respeitando lei e privacidade
- Abas **PTT / Rede / LAN / Ajustes**, histórico, favoritos e diagnóstico

## Como instalar

1. Baixe `PHB-DMR-celular-v1.2.apk` na release
2. Abra o arquivo e permita instalar desta fonte, se o Android pedir
3. Aceite **microfone** e **notificações** na primeira abertura
4. Em **Ajustes > Bateria / segundo plano**, deixe o app **sem restrições** (no Xiaomi/HyperOS isso evita o sistema fechar o app com a tela desligada)

## Como configurar

Em **Rede > Minha conta BrandMeister**, informe seu indicativo, seu ID DMR de 7 dígitos e a senha **Hotspot Security** criada no SelfCare da BrandMeister (não é a senha do site). Servidor Brasil já vem pronto; TG preferido, por exemplo, 724.

Para LAN sem internet: conecte celular e rádios no mesmo Wi-Fi e ative **LAN** em cada aparelho.

## Código-fonte

O motor é compartilhado com a versão rádio em [`../app`](../app); o comportamento celular é ativado pelo pacote `br.com.yuriphb.dmr.celular`. O manifesto desta versão está em [`AndroidManifest.xml`](AndroidManifest.xml) nesta pasta. Veja também [Como funciona](../docs/COMO-FUNCIONA.md).

## Contato

Yuri Gomes Junior (PU8PYJ) — WhatsApp: [+55 86 99935-9708](https://wa.me/5586999359708)

Licença GPL-3.0-only.

## Nesta pasta

- [LOGICA.md](LOGICA.md) — como o motor funciona
- [PASSO-A-PASSO.md](PASSO-A-PASSO.md) — instalar, configurar e usar
- `ferramentas/` — instalar via USB (adb) e verificar assinatura do APK
