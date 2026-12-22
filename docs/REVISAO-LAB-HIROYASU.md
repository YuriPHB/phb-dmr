# Revisão técnica LAB 15 — YuriPHB DMR
**21/12/2026 · By YuriPHB · PU8PYJ**

## Baseline e escopo
Base `b36c1e3aef94f881762cbd582270e02c4688371b` (build nº 20 aprovado, teste em rádio: eco sem retorno relatado, causa não determinada). Main `bf9b0f32268464c2b47950ba2d468c5983246b90` preservada. Não reproduz interface de outro aplicativo; design original de rádio compacto. A variante LAB tem validação física parcial pelo operador, sem homologação completa e não é destinada a serviço crítico.

| Revisão | Achado / decisão |
|---|---|
| Tela 160×128 | Cabeçalho e barra reduzidos; PTT sem scroll inicial, estados com rótulo e cor, controles com foco âmbar; detalhes/histórico em menus. |
| Cores | Grafite #0C1218, painel #1B2A31, menta #61E1C7, vermelho TX #B02834, âmbar #FFCF5C, verde RX #81E59D. Contraste calculado (sRGB, pares de texto/fundo): menta/pronto 7,18:1; claro/TX 6,14:1; texto secundário/fundo 10,64:1; verde/pronto 7,47:1; âmbar/painel 10,08:1. Sem avaliação visual sistemática no rádio físico nesta revisão. |
| PTT | A Activity antiga possuía o mic e parava TX no onPause. Serviço agora controla voz BM. No L809/API22, opção explícita BM nativo, permissão de assinatura da plataforma obrigatória; evento convencional alternativo. Nenhum app externo pode acionar via broadcast sem a permissão exigida. Não se presume que qualquer firmware tenha essa integração. |
| Ciclo de vida | Serviço/CPU wake lock e sessão explícita preservados; 60 s, encerramento de mic, perda de TG/sessão, erro e release encerram TX; sem auto-TX, sem reinício com senha, sem modificação do firmware. Android moderno usa tipo FGS microfone apenas durante ativação autorizada da UI. |
| Eco | Mantidas chamadas privadas 9990/724997. Contagem de bursts realmente enviados e aceitos; terminador e janela de RX. Não rejeitar origem própria se e somente se for resposta privada destinada ao próprio ID na janela pós-eco. Master pode não suportar ODTP/eco; diagnóstico não é prova de reprodução audível. |
| Áudio | Fila bounded por geração, descarte de tráfego antigo, fallback saída 8/16 kHz; captura BM separada com fallback 8/16 kHz. Não mexer no codec AMBE nem em PCM LAN sem medição física. |
| Identidade | Superheader ODTP (não Homebrew), RadioID HTTPS com cache persistente e fallback numérico; histórico local de 50, favoritos 724/72427/268. Sem exportação automática de contatos. |
| Segurança | Sem credencial em log/Intent, TLS verificado, caixa de senha protegida, token de callback por contato, sem TX por broadcast irrestrito. O rádio com firmware customizado exige novo teste de proteção. |
| Organização | Sobre com nome, indicativo, Instagram, datas; APK com versionCode 15, beta-lab. Instalador verifica versão e não desinstala automaticamente. Main, builds existentes e projeto LAN/mesh independentes. |

## Critérios de homologação (um aparelho de cada vez; veja resultados parciais no adendo)
1. Backup do perfil e assinatura; instalar LAB, conferir versãoCode 15; abrir tela 160×128 e validar setas/MENU/OK sem toque (PTT visível).
2. Conectar BM; aguardar inscrição TG. Confirmar ID/callsign/nome, RX, histórico (sem duplicatas), favoritos e troca TG após reconectar.
3. Ativar BM nativo em Ajustes no L809/API22; verificar disponibilidade protegida. Pressionar lateral 3 s, soltar; confirmar TX efetivo e recepção por outra estação autorizada. Repetir com tela apagada e outro app aberto, a primeira pressão deve acionar. Se não funcionar, desabilitar modo e usar PTT convencional; coletar log filtrado.
4. Repetir soltura, DOWN duplicado, timeout de 60 s (novo UP/DOWN obrigatório), perda de Wi-Fi, permissão mic negada e desconexão pela notificação. Nenhuma transmissão travada/inesperada.
5. Eco privado 724997 e 9990; teste curto após permissão do mic: contagem TX/terminador, aguardar 15 s, verificar tipo de retorno e som real. Se TX>0 e RX=0, investigar master/roteamento; se RX>0 e sem som, investigar decoder/saída. Não confundir com transmissão de grupo.
6. Tela apagada 1/5/15 min, reconexão e bateria/temperatura; comparar com versão anterior antes de promover.
7. LAN: dois e três rádios, áudio PCM, PTT e navegação. Nenhuma alteração de protocolo ou retransmissão.
8. Android moderno: permissão de microfone, serviço iniciado da UI, saída de tela encerra PTT convencional; não habilitar PTT OEM em outros aparelhos.

## Pendências explícitas
- Compatibilidade de eco/áudio e PTT com tela apagada parcialmente verificada pelo operador no Hiroyasu (ver adendo). Ainda pendem outros masters, tempos prolongados, outro app aberto, interoperação, segurança, fluxo de configuração e renderização sistemática.
- O uso de `DEVICE_POWER` não exige conceder essa permissão ao aplicativo; a verificação é de quem envia o broadcast. Não contornar a proteção caso o perfil não funcione.
- TG favorito muda preferência para próxima sessão; troca dinâmica, chamadas privadas gerais, operação simultânea LAN/BM, firmware adicional e reutilização de assinatura/keystore de distribuição são evoluções separadas, sem promessa.
- Não adicionar senha, ID do operador, IMEI, número de série ou logs brutos a issue/repositório. O diagnóstico filtrado é local; revisar antes de compartilhar.
- Referência Android: https://developer.android.com/develop/background-work/services/fgs/service-types ; manual Eco Brasil https://www.ham-dmr.com.br/knowledge-base/como-faco-o-teste-de-eco-via-dmr-br/ .

## Adendo — teste físico relatado em 21/12/2026
| Cenário | Resultado |
|---|---|
| Eco privado 9990 | Sem retorno de áudio no teste. |
| Eco privado 724997 | Operador ouviu a própria voz normalmente após pausa: evidência prática de TX/RX por eco, não de RF nem de comunicação entre duas estações. |
| PTT lateral BM com opção não habilitada | Não acionou no teste inicial. |
| Ajustes > BM nativo: SIM, tela apagada | Operador confirmou acionamento PTT. Ainda testar soltura sistemática, timeout, outro app aberto, duplicidade e reconexões. |

Fonte: relato do operador nesta data, não logs instrumentados ou verificação independente. Nenhum APK/codec/core alterado na rodada documental. Guias: [funções](GUIA-FUNCOES-LAB.md), [instalação e BATs](INSTALACAO-REMOCAO.md).
