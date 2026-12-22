# Guia completo de funções e operação — YuriPHB DMR LAB 15
**By YuriPHB · PU8PYJ · 21/12/2026 (BRT)**

Escopo: código da branch `lab/dmr-revisao-hiro-20261221`, APK beta-lab versionCode 15. Inventário baseado na leitura do MainActivity, BmService, NativePttProfile, AndroidManifest, documentação e scripts. Não representa homologação universal. A edição é um terminal IP de radioamador, não comprova transmissão RF pelo Hiroyasu.

## Primeiro uso
1. Instale conforme [instalação e remoção](INSTALACAO-REMOCAO.md).
2. Conecte Wi-Fi ou dados móveis. Na aba Rádio > Conta BrandMeister, informe seu indicativo e ID DMR de 7 dígitos autorizados, senha Hotspot Security (não senha do site), host oficial (Brasil: 7242.master.brandmeister.network), porta ODTP 54006 e TG preferido (724 inicialmente).
3. Salve o perfil ou selecione Conectar BM; aguarde autenticação e TG inscrito. Conceda permissão de microfone se solicitada. Para falar, mantenha PTT pressionado e solte para ouvir. Desconecte manualmente ao terminar.
4. Na tela pequena, MENU percorre abas (PTT, Rádio, Apps, Ajust); use setas para chegar ao controle, OK para selecionar, Voltar para retornar. Campos usam teclado Android nativo; o app não troca o launcher sozinho.

## PTT — atenção especial
| Modo | Caminho | Comportamento |
|---|---|---|
| Convencional | Ajustes > BM nativo: NÃO; tela PTT | Segurar na tela ou OK com foco em PTT; tecla física aprendida pode operar em primeiro plano. Sair da tela interrompe TX convencional. Desativar nativo reduz risco de acionamento no bolso com a tela apagada, mas não equivale a trava total de transmissão. |
| BM nativo | Ajustes > BM nativo: NÃO > Ativar > BM nativo: SIM | Perfil L809/API22, sessão ativa, TG inscrito, mic disponível, receptor protegido. PTT lateral pode transmitir com a tela apagada ou outro app aberto; solte para parar. O diagnóstico indica ATIVO quando o serviço está disponível. |
| Aprender tecla | Ajustes > Aprender PTT / Esquecer PTT aprendido | Mapeia scan da tecla física convencional; padrão scan 216. Desative BM nativo antes de aprender. |
| LAN nativo | Ajustes ou Rádio > LAN > PTT LAN nativo: SIM | Independente de BM. Somente LAN com a tela PTT em primeiro plano; não ativa TX de fundo. |

A integração nativa é opt-in e restrita: Android API 22, device L809 e permissão de remetente de assinatura do sistema (`android.permission.DEVICE_POWER`). Não conceda permissões especiais, não faça root nem simule broadcasts. A proteção de duplicidade/arbitragem, soltura, perda de sessão, erro do mic e limite de 60 s são implementados; validar fisicamente todos os cenários ainda é necessário. Um DOWN após UP é necessário após timeout. Sem conexão, PTT local é apenas teste de microfone quando LAN não está ativa.

### Teste de eco correto
- Rádio > Eco privado / Parrot > **724997 • Eco Brasil > Ativar**. Aguarde sessão inscrita e sem RX/TX.
- Fale uma frase curta, solte, aguarde a reprodução da sua voz. Em 21/12 o operador relatou áudio normal nesse destino; houve uma pausa antes da reprodução.
- A alternativa **9990 • Parrot** não retornou áudio no teste relatado. Não afirmar que está indisponível em todos os masters.
- Para sair: Rádio > Eco privado / Parrot > Voltar ao TG. Eco usa chamada privada, não o TG de grupo; não transmite automaticamente.
- Se falhar, veja Rádio > Conta BM > Ver diagnóstico BM. Pacotes TX/RX não provam áudio audível; compare contagens e terminador, aguarde retorno. Nunca divulgue senha ou logs brutos.

## Inventário das telas e funções existentes
| Área | Funções e localização |
|---|---|
| PTT | Tela principal; estado LAN/BM, rede/bateria, indicador mic %, TX/RX, mídia recebida, fluxo de eco e identificação conforme metadados; botão de detalhes. |
| Rádio > Conta BrandMeister | Indicativo/ID; senha mascarada, mostrar/ocultar, lembrar opcional no AndroidKeyStore, salvar perfil, teste DNS, conexão/diagnóstico/desconexão, servidor/porta/TG; migração da porta legada 62031/62030 para 54006. |
| Rádio > Canais / TG | Atualizar lista HTTPS, pesquisar número/nome, navegar páginas, TG manual, lista oficial web, data/hora, eco; cache local. Seleção salva a preferência, não muda a sessão ativa: desconecte/reconecte. |
| TGs favoritos | Padrões 724 Brasil, 72427 Piauí, 268 Portugal; adicionar TG selecionado, selecionar ou remover; até 32. |
| Últimos contatos RX | Até 50 contatos de bursts com origem; ID, indicativo/nome quando disponíveis, horário/destino; detalhe e limpeza local mediante confirmação. Não grava áudio. RadioID usa ID público, HTTPS, cache limitado (até 128 IDs, positivo 24 h, negativo 5 min), fallback numérico; não inventa origem. |
| Rádio > Wi-Fi / Dados móveis | Atalhos para configurações Android nativas; disponibilidade depende do firmware. |
| Rádio > LAN rádio a rádio | Ativar automática, Wi-Fi/AP, Buscar rádios, IP manual IPv4/porta, ativar/desligar, PTT LAN nativo, voltar ao PTT. Descoberta HELLO/ACK UDP 43791 e PCM UDP 43790 padrão (8 kHz/16 bits). Mesma sub-rede confiável, sem internet, sem criptografia/autenticação LAN nem retransmissão; BM e LAN são modos separados. IP manual para um par. |
| Apps | Lista de aplicativos iniciáveis do rádio, abre configurações Android; não instala ou remove apps. |
| Ajustes | BM nativo, teclado Android, Wi-Fi, Bluetooth (atalho do sistema, não transporte DMR/LAN), Ajustes Android, escolher launcher via sistema, PTT LAN nativo, aprender/esquecer PTT, diagnóstico, Sobre/considerações (autoria, PU8PYJ, @yuriparnaiba, datas/licença/GitHub). |
| Diagnóstico | Modelo, Android/API, tela/ABI, scan PTT, disponibilidade nativa, rede/IP, estados LAN/BM/API e cache; teclas, data/hora, API BM e diagnóstico BM. O BAT DIAGNOSTICAR-BM coleta dados filtrados somente leitura. |
| Serviço BM | Sessão ODTP em primeiro plano com notificação e opção Desconectar, wake lock parcial, retry transitório limitado (até seis consecutivos com backoff); sem retry por recusa explícita, sem autoconectar oculto. RX/TX AMBE+2 por serviço, saída/captura 8/16 kHz quando necessário; não gravar voz. |

## Estado de validação
| Item | Evidência / estado |
|---|---|
| Echo 724997, TX/RX da própria voz | OK relatado pelo operador no Hiroyasu em 21/12/2026. |
| Echo 9990 | Sem retorno no teste relatado. |
| PTT lateral BM com tela apagada | OK relatado pelo operador após habilitar BM nativo em 21/12/2026. O teste inicial sem habilitar não acionou. |
| API HTTPS e LAN entre dois rádios | Evidência anterior de bancada; não retestados na LAB 15 nesta rodada. |
| CI LAB 15 | Build #21 bem-sucedido, ver [RETOMADA](../RETOMADA.md); CoreTest local 156/156 conforme registro anterior. |
| Demais funções acima | Existentes em fonte, não todas retestadas em hardware nesta rodada. |
| Pendente | Comunicação com outra estação, TG/favoritos/identidade/histórico, limpeza, PTT após 1/5/15 min, outro app aberto, soltura/timeout/duplicidade, reconexão, Wi-Fi/4G, áudio, bateria, LAN 2/3 rádios, interface/teclas, Android moderno. Ver [matriz técnica](REVISAO-LAB-HIROYASU.md). |

Não use a beta para comunicação crítica. Evite sessões simultâneas com o mesmo ID DMR e respeite as regras do master.
