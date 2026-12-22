# PHB DMR — como funciona (área técnica)

Explicação simples da lógica e do motor do PHB DMR, para radioamadores e curiosos entenderem o que acontece por dentro do aplicativo. Sem bastidores de desenvolvimento: só o funcionamento.

> **Projeto LAB / experimental, livre e gratuito**, de radioamador para radioamador. Use somente com seu indicativo e ID DMR autorizados, respeitando as leis e regras do radioamadorismo. O criador não se responsabiliza pelo uso indevido. Não use para comunicação crítica ou de emergência.

O PHB DMR tem **dois caminhos de voz separados**: a rede **BrandMeister** (pela internet) e o **PTT LAN** (rádio a rádio na rede local, sem internet). Um não depende do outro.

---

## 1. PTT LAN — rádios falando entre si, sem internet

É a função para quando não há rede/internet, ou para falar só com quem está por perto, na mesma rede Wi-Fi.

### Como os rádios se encontram (descoberta)

1. Com a LAN automática ativada, cada rádio manda periodicamente um aviso **HELLO** para toda a rede local (broadcast UDP, porta **43791**). É como gritar: “estou aqui, meu IP é este”.
2. Quem recebe responde **ACK** direto para quem chamou (unicast), também na porta 43791.
3. Com as respostas, cada rádio monta e mantém uma **lista de pares online** (IP de cada rádio que respondeu). Quem some da rede deixa de responder e sai da lista.

Ninguém precisa digitar IP: o encontro é automático. (Existe modo de IP manual, mas ele serve para um par único; para vários rádios, use o automático.)

### Como a voz viaja

1. Você aperta o PTT e fala. O microfone captura a voz em **PCM 8 kHz / 16 bits** — o mesmo padrão de telefonia, leve e suficiente para voz.
2. O aplicativo envia esse áudio **direto para cada rádio da lista de pares**, por UDP na porta **43790**. Não passa por servidor, não passa pela internet: é rádio falando com rádio.
3. Cada rádio que recebe toca o áudio no alto-falante e mostra quem está falando.

### Por que funciona com três ou mais rádios

Porque não é uma ligação de um para um: é uma **lista**. Quem transmite manda a voz para todos os pares da lista ao mesmo tempo. Dois, três, quatro rádios no mesmo Wi-Fi — todos se enxergam pela descoberta HELLO/ACK e todos ouvem quem aperta o PTT. Foi assim no teste do operador, com três rádios se comunicando e se reconhecendo automaticamente.

### Limites do LAN

- Todos precisam estar na **mesma rede local** (mesmo Wi-Fi/AP, mesma sub-rede). Não há retransmissão entre redes.
- Nesta edição **não há criptografia nem autenticação** no LAN: use em rede local de confiança.
- Se o roteador isolar os aparelhos (isolamento de clientes/AP), os rádios não se enxergam — é limitação da rede, não do aplicativo.

---

## 2. BrandMeister — DMR pela internet

É o caminho para falar nos talkgroups (ex.: TG 724 Brasil, 72427 Piauí, 268 Portugal) com radioamadores do mundo todo.

### A sessão (ODTP)

O aplicativo abre uma sessão com o servidor (master) da BrandMeister usando o protocolo **ODTP** por UDP (porta padrão **54006**; master Brasil padrão: `7242.master.brandmeister.network`). A sessão passa por desafio e autenticação com seu **indicativo, ID DMR e senha Hotspot Security** (criada no SelfCare — não é a senha do site), mantém sinais de vida (keepalive) e faz a **inscrição no TG** escolhido. Sem sessão autenticada e TG inscrito, não há transmissão.

### A voz (AMBE+2)

A voz DMR usa o vocoder **AMBE+2**: ao transmitir, sua voz é codificada em pacotes pequenos (27 bytes, 60 ms de voz cada) e enviada ao master, que distribui para quem está no TG. Ao receber, o aplicativo decodifica e toca no alto-falante. É o mesmo padrão de voz do DMR, por isso um rádio PoC com este aplicativo conversa com repetidoras e hotspots DMR no mesmo TG.

### Quem está falando (identificação RX)

Junto com a voz, a rede manda a **identificação de quem transmite** (cabeçalho da chamada). O aplicativo lê o **ID DMR** de origem, consulta o indicativo e o nome correspondentes (base RadioID, com cache no aparelho) e mostra na tela: **indicativo grande, ID, nome, TG, modulação em % e contador de segundos**. Se a identificação chega um instante depois do áudio, a tela e o histórico são atualizados sem cortar a conversa. O DMR não mostra “quem está online no canal” — só quem transmite e o histórico de quem falou.

---

## 3. PTT físico e tela

- O **botão PTT lateral** do rádio comanda a transmissão: apertou, transmite; soltou, para (com limite de segurança de 60 segundos).
- O **ativador do PTT** pode ser **habilitado ou desabilitado no próprio aplicativo**. Habilitado, ele também serve para **acordar a tela** quando ela apaga: é só apertar o PTT que a tela volta — e, com a sessão ativa, a transmissão pode começar mesmo com a tela apagada.
- Desabilitado, evita acionamento acidental (por exemplo, no bolso). Não é uma trava total de transmissão: o PTT na tela continua disponível.
- Cores ajudam na tela pequena 160×128: **verde recebendo, vermelho transmitindo, azul escutando**.

---

## 4. Resumo do motor

| Parte | Como funciona |
|---|---|
| Descoberta LAN | HELLO/ACK por broadcast/unicast UDP 43791; lista de pares online |
| Voz LAN | PCM 8 kHz/16 bits, UDP 43790, direto para cada par da lista |
| Sessão BrandMeister | ODTP por UDP 54006, autenticação Hotspot Security, inscrição no TG |
| Voz BrandMeister | AMBE+2, pacotes de 27 bytes / 60 ms |
| Identificação RX | ID do cabeçalho da chamada + indicativo/nome via RadioID com cache |
| PTT | Botão físico lateral, ativador habilitável no app, acorda a tela |

## Limites honestos (LAB)

- Projeto experimental de bancada, feito e testado principalmente no **UNIPRO L809/RX03 (Hiroyasu PoC Android 5.1, tela 160×128)**; outros aparelhos/firmwares podem se comportar diferente.
- LAN sem criptografia/autenticação nesta edição; use rede de confiança.
- Depende da rede: Wi-Fi fraco, roteador com isolamento ou master indisponível afetam o funcionamento.
- Use somente com indicativo/ID próprios e autorizados, dentro da legislação do radioamadorismo. Sem responsabilidade do criador pelo uso.

---

Criador: **Yuri Gomes Junior (PU8PYJ)**, Parnaíba-PI — WhatsApp: [+55 86 99935-9708](https://wa.me/5586999359708) · Download: https://github.com/YuriPHB/phb-dmr/releases/tag/v1.0
