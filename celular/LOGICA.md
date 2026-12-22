# Lógica — PHB DMR Celular

Mesmo esqueleto/motor da versão rádio (`../app`), corpo mobile ativado pelo
pacote `br.com.yuriphb.dmr.celular`. Nada de itens de rádio (L809/launcher).

- **BrandMeister:** sessão ODTP/UDP com indicativo + ID + senha Hotspot
  Security (SelfCare); voz AMBE+2; RX mostra indicativo/ID/nome/TG,
  modulação % e contador de segundos; TX só segurando o PTT, sem RX ativo.
- **LAN sem internet:** descoberta HELLO/ACK UDP 43791, voz PCM 8 kHz
  UDP 43790 direto para todos os pares — celular, rádios e Raspberry juntos.
- **Tela desligada:** serviço em primeiro plano com aviso fixo, wake lock,
  WifiLock e MulticastLock; escuta LAN/BM até desligar no app. Bateria
  "sem restrições" evita o HyperOS/Android fechar.
- **Gravador:** cada RX/TX (LAN/BM) vira WAV 8 kHz em
  `Android/data/br.com.yuriphb.dmr.celular/files/gravacoes`, máx. 100.
- **Assinatura:** APK assinado com a chave oficial do criador; atualização
  com a mesma chave instala por cima mantendo dados.
