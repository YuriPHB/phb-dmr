# PHB DMR — multiversões

O **PHB DMR é um projeto multiversões**: o mesmo motor de comunicação em **três versões**, para cada aparelho. Criado por **Yuri Gomes Junior (PU8PYJ)**, de Parnaíba-PI, para ajudar radioamadores. **Ordem das versões:** 1ª rádio, 2ª Raspberry Pi, 3ª celular — sem muitas versões soltas; as melhorias entram dentro da versão de cada aparelho. Todas falam entre si na rede local (PTT LAN, sem internet) e, onde há BrandMeister, nos talkgroups DMR.

**Download — escolha a sua versão:** https://github.com/YuriPHB/phb-dmr/releases

| Versão | Para quem | O que tem |
|---|---|---|
| 📻 **1ª versão — Rádio v1.0** | Rádio PoC Android (UNIPRO L809/RX03, Hiroyasu), tela 160×128 | BrandMeister (TG 724 e outros), indicativo/ID de quem fala, modulação em %, PTT físico que acorda a tela, PTT LAN, histórico, chamada privada |
| 🍓 **2ª versão — Raspberry Pi v1.2 LAB** | Raspberry Pi (placa grande e Pi Zero), estação fixa | PTT LAN com rádios/celular, **painel web** com cadastro/senha, **hotspot Wi-Fi** próprio, **ponte analógica/repetidora local**, **gravador pelo painel**, rede local para quem não tem ID DMR, botão PTT no GPIO, inicia no boot |
| 📱 **3ª versão — Celular 1.2-celular** | Celular Android comum, tela grande | Tudo do rádio adaptado ao celular: PTT grande na tela, gravador de conversas, escuta com tela desligada, perfil guiado |

Cada versão tem sua pasta com guia, lógica e passo a passo:

- 📻 Rádio: este README + [Como funciona](docs/COMO-FUNCIONA.md) — APK `PHB-DMR-radio-v1.0.apk` na release. Quem tem a versão antiga (chave de teste) desinstala antes: a assinatura oficial mudou.
- 🍓 Raspberry Pi v1.2 LAB: [raspberry/README.md](raspberry/README.md) — instalação, painel, hotspot, ponte analógica e gravador.
- 📱 Celular 1.2-celular: [celular/README.md](celular/README.md) — APK `PHB-DMR-celular-v1.2.apk` na release.

> **Projeto LAB / experimental.** Use por sua conta e risco, somente com seu indicativo e ID DMR autorizados e respeitando as leis e regras do radioamadorismo. O criador não se responsabiliza pelo uso indevido. Não use para comunicação crítica ou de emergência. Projeto independente, sem afiliação com a BrandMeister.

## Para qual rádio

- **UNIPRO L809 / RX03** e rádios PoC Android semelhantes (ex.: Hiroyasu)
- Android 5.1 ou superior (API 22)
- Tela pequena 160×128, navegação por MENU, setas, OK e Voltar
- PTT físico lateral do rádio

## O que ele faz

- **BrandMeister:** conversa nos talkgroups (TG 724 Brasil, 72427 Piauí, 268 Portugal e outros)
- **Quem está falando:** mostra indicativo, ID, nome e TG de quem transmite
- **Modulação:** barrinhas e porcentagem do áudio, com contador de segundos da chamada
- **Cores na tela:** verde recebendo, vermelho transmitindo, azul escutando
- **PTT LAN:** rádios na mesma rede local (Wi-Fi) se encontram sozinhos e falam entre si — **funciona sem internet**, só com a rede local
- **Ativador do PTT:** pode habilitar/desabilitar no próprio aplicativo; também serve para **acordar a tela** quando ela apaga — é só apertar o PTT
- **Chamada privada** para um ID específico
- **Histórico** de quem falou (RX/TX)
- **Favoritos** de canais/TG
- **Diagnóstico** de conexão e configurações do rádio
- **Atualização pelo GitHub:** o app avisa quando sai versão nova

## Ferramentas incluídas

Arquivos `.bat` para Windows, na pasta do projeto e na release:

- `INSTALAR-PHB-DMR-v1.0.bat` — instala/atualiza o aplicativo no rádio pelo USB, mantendo perfil e configuração
- `CONFIGURAR-PERFIL.bat` — ajuda a configurar indicativo, ID, servidor e TG
- `REMOVER-VERSOES-ANTIGAS.bat` — remove versões antigas do aplicativo
- `DESINSTALAR-DMR.bat` — desinstala com confirmação
- `VERIFICAR-VERSAO-DMR.bat` — mostra a versão instalada

## Como instalar

1. Baixe o APK e o instalador na [release v1.0](https://github.com/YuriPHB/phb-dmr/releases/tag/v1.0)
2. Deixe os dois na mesma pasta no Windows
3. Conecte o rádio no USB, desbloqueie e aceite a depuração USB
4. Execute o instalador e aguarde abrir o aplicativo

## Como configurar

Em **Rádio > Conta BrandMeister**, informe:

- Seu indicativo de radioamador
- Seu ID DMR (7 dígitos, do RadioID)
- Senha de Hotspot Security criada no SelfCare da BrandMeister (não é a senha do site)
- Servidor Brasil e TG preferido (ex.: 724)

Para falar entre rádios sem internet: conecte todos no mesmo Wi-Fi e ative **Rádio > LAN rádio a rádio** em cada aparelho.

## Área técnica

Quer entender a lógica e o motor do aplicativo — como os rádios se encontram no LAN, como a voz viaja, BrandMeister e o PTT que acorda a tela? Veja [Como funciona](docs/COMO-FUNCIONA.md).

## Contato

Yuri Gomes Junior (PU8PYJ) — WhatsApp: [+55 86 99935-9708](https://wa.me/5586999359708)

GitHub: https://github.com/YuriPHB

## Licença

GPL-3.0-only. Créditos: Yuri Gomes Junior — YuriPHB LAB.
