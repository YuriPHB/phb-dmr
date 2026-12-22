# PHB DMR 1.0
Cliente DMR independente para rádios PoC Android (tela 160×128, Android 5.1/API 22), criado por **Yuri Gomes Junior (PU8PYJ)**, Parnaíba-PI. GitHub: https://github.com/YuriPHB — repositório: https://github.com/YuriPHB/phb-dmr. Versão **1.0** (versionCode 21), 21/12/2026. GPL-3.0-only. Não afiliado à BrandMeister; uso autorizado, não utilizar como comunicação crítica.

## Tela principal
Indicativo grande de quem transmite, ID, nome e TG; embaixo, modulação RX/TX em porcentagem com barrinhas e **contador de segundos da chamada** (ex.: `MOD RX ▮▮▮··· 58% 12s`). Recebendo = verde, transmitindo = vermelho, escutando = azul-ciano.

## Ferramentas incluídas
- `CONFIGURAR-PERFIL.bat` — configurar perfil (indicativo/ID/servidor/TG) via ADB, sem senha em comando.
- `INSTALAR-NO-RADIO.bat` / `05-INSTALAR-RADIO.bat` — instalar/atualizar mantendo dados.
- `REMOVER-VERSOES-ANTIGAS.bat`, `DESINSTALAR-DMR.bat`, `VERIFICAR-VERSAO-DMR.bat` — remover versões antigas/desinstalar com confirmação.
- `00-MENU.bat` e demais BATs numerados — verificar PC, testar core, compilar, diagnóstico.

## Atualização pelo GitHub
No app: **Ajustes > Atualizações GitHub**. O app consulta as releases deste repositório (`version.json` na raiz descreve a versão atual) e avisa quando há versão nova; a instalação automática exige APK assinado com a mesma chave e manifesto `dmr-update.json` + `dmr-update.sig` na release. Sem isso, baixe o APK da release/Drive e instale por cima (mantém perfil e configuração). Estrutura para updates/plugins: `version.json`, `updates/` e `plugins/` (ver `updates/README.md`).

## LAB 16 — candidata isolada
- [Integração, funções, limites e plano de homologação](docs/LAB16-INTEGRACAO.md).
- Corrige identificação RX por LC, salva RX desconhecido e atualiza identidade tardia; inclui histórico RX/TX, medidor dBFS, favoritos, chamada privada, troca TG, bloqueio TX, backup e consulta de atualizações.
- SMS: somente rascunhos locais; atualização instalável exige assinatura permanente e release verificada. A LAB 15 permanece preservada.
- 174 testes de motor passaram localmente; Android/NDK e rádio físico ainda precisam ser validados. Os registros abaixo descrevem a bancada LAB 15 e não comprovam a LAB 16.

## Estado real
- **API HTTPS:** a lista pública BrandMeister carregou no Hiroyasu físico (registro fotográfico: HTTPS OK ISRG, 1852 TGs). TLS 1.2/1.3 e CA válida; tentativa alternativa ISRG X1/X2 apenas em Android antigo, sem ignorar certificados.
- **LAN PCM:** houve comunicação entre dois rádios na bancada anterior. Modo automático Wi-Fi/AP preservado; em 21/12/2026 o operador testou três rádios se comunicando perfeitamente na LAN, com reconhecimento automático.
- **Sessão BM UDP:** experimental, sem garantia de aceitação pelo master. Usa Open DMR Terminal (ODTP/REWIND01), com confirmação somente após desafio, resposta SHA-256 e keepalive posterior; inscrição TG separada. A beta registra cada etapa, rejeição, timeout e perda de sessão, sem registrar senha ou prova criptográfica.
- **Voz BM:** implementada experimentalmente com codec de software AMBE+2, RX pelo alto-falante e TX por PTT explícito após autenticação e inscrição. Pacotes de 27 bytes (60 ms) em ODTP. Em 21/12/2026, o operador relatou retorno audível normal da própria voz no eco privado 724997 no Hiroyasu (TX/RX via master); 9990 não retornou nesse teste. O PTT lateral com tela apagada funcionou após ativar BM nativo. Comunicação com outra estação e demais cenários seguem pendentes; não existe RF DMR confirmado no equipamento PoC.

## Guias de operação e instalação
- **[Guia completo de funções da LAB 15](docs/GUIA-FUNCOES-LAB.md)** — navegação, BM, PTT nativo e convencional, eco, favoritos, histórico, LAN, apps, ajustes e diagnóstico.
- **[Instalação, atualização e remoção por ADB](docs/INSTALACAO-REMOCAO.md)** — passos Windows, comandos manuais, erros de assinatura, BATs e cuidados com o perfil.
- [Consultar versão](VERIFICAR-VERSAO-DMR.bat), [remover versões antigas](REMOVER-VERSOES-ANTIGAS.bat) (versionCode menor que 15; protege LAB 15 e superior), [desinstalar DMR deliberadamente](DESINSTALAR-DMR.bat). Os três BATs usam [DMR-MANUTENCAO.bat](DMR-MANUTENCAO.bat) na mesma pasta. Não executam remoção sem confirmação; a remoção perde dados. As versões usam o mesmo pacote Android, então atualizar é preferível.

## Instalação de bancada
Quando uma compilação beta for solicitada em GitHub Actions, extraia o artefato completo e execute INSTALAR-NO-RADIO.bat no Windows com um só rádio USB autorizado. O instalador não desinstala apps, não muda ROM/firmware nem seleciona launcher automaticamente; a remoção tem BAT separado e confirmação explícita. O APK é debug com a mesma applicationId; instale somente em dispositivo de teste após backup da configuração; se houver divergência de assinatura, não remova automaticamente a instalação anterior. Faça backup do perfil e use chave de assinatura consistente, quando disponível. A senha guardada no AndroidKeyStore pode ser perdida em uma desinstalação. 
Android mínimo 5.1/API 22, alvo de tela 160×128. MENU alterna abas; setas escolhem controles; OK confirma; Voltar retorna. O teclado é o IME nativo do firmware. 

## BrandMeister: diagnóstico de conexão
Rádio > Conta BrandMeister: insira indicativo, seu ID DMR de 7 dígitos, credencial Hotspot Security criada no SelfCare, master oficial e porta UDP ODTP. Padrão Brasil: 7242.master.brandmeister.network, UDP 54006, TG preferido 724. Confirme os dados do master e a disponibilidade de rede no rádio real. Não use a senha do site. Use um ID próprio autorizado e evite sessões simultâneas com o mesmo ID.
- DNS: se o host resolve.
- ODTP: apresenta o ID como terminal IP (serviço 0x21), sem perfil de hotspot/RF.
- Desafio: aguarda o desafio do master e responde com SHA-256 (desafio + senha), sem credencial em claro.
- Keepalive após autenticação: confirma sessão de controle; mantém sinal periódico e detecta perda.
- Inscrição no TG preferido separada. RX mostra ID/TG/indicativo/nome quando disponíveis e decodifica voz quando o master envia AMBE; TX inicia somente ao segurar PTT enquanto inscrito e sem RX ativo.
- Migração: portas Homebrew 62031/62030 passam para 54006; indicativo, ID, servidor, TG e senha já guardada para o mesmo ID/host são preservados. Se o AndroidKeyStore estiver indisponível, informe a senha novamente.
- O erro RPTC/MSTNAK anterior ocorreu após confirmação da senha e recusa do perfil de hotspot; o motivo exato não foi enviado no pacote. Esta beta não simula frequências, não usa Homebrew e não tenta contornar a política.
- Em Rádio > Conta BM > Ver diagnóstico BM, consulte ou copie os últimos 16 eventos. Em Ajustes > Diagnóstico, há status LAN/BM/API independentes. A barra superior da conta mostra o estado mesmo ao rolar. Desconectar encerra a sessão. A sessão usa serviço em primeiro plano e continua quando a tela sai de foco; desconecte manualmente pela conta ou notificação.
- **DIAGNOSTICAR-BM.bat** coleta propriedades não identificadoras, permissões declaradas e eventos filtrados do app, somente leitura. Execute logo após reproduzir o erro. Não envie senha, IMEI, número de série ou logs completos.
- O campo de senha é mascarado, pode ser exibido por opção explícita e apagado visualmente ao sair. Lembrar senha é opcional via AndroidKeyStore; se falhar, não há fallback em texto simples.

CONFIGURAR-PERFIL.bat permite confirmação local de uma proposta de perfil via ADB; não recebe senha em comando. A lista TG HTTPS é separada e não comprova login UDP; o TG escolhido no perfil é solicitado pela sessão ODTP. TG manual e cache permanecem disponíveis.

## Comunicação local
Conecte os rádios ao mesmo Wi-Fi/AP. Em Rádio > LAN rádio a rádio > Ativar LAN automática em cada aparelho. Aguarde a quantidade de pares realmente online por HELLO/ACK e segure PTT. IP manual é modo de par único; para três ou mais aparelhos use automático. UDP 43791 para descoberta e 43790 para áudio por padrão. Rede local de confiança, sem autenticação/criptografia LAN nesta edição; sem retransmissão entre redes.
Preservado o protocolo PCM 8 kHz/16 bits e o mapeamento de teclas do firmware com aprendizado e opção PTT lateral. O modo LAN e a sessão BM são separados.

## Desenvolvimento e entrega
JDK 17, Gradle 8.7, Android SDK 35, Build Tools 34.0.0, NDK 27.2.12479018 e CMake 3.22.1. ABI armeabi-v7a e arm64-v8a. Codec e seus avisos são fornecidos em third_party/droidstar (ver NOTICE.md). 
- Teste sem gerar APK: gradle :core:selfTest :app:testDebugUnitTest
- Compilação SOMENTE depois de testes: gradle :app:assembleDebug
- CI automática em main executa testes. APK apenas por workflow_dispatch ou commit explicitamente marcado [build-beta], artefato de bancada com retenção de 7 dias. Sem publicação no Google Drive ou Releases.
- Veja [revisão técnica e critérios](docs/AUDITORIA-BETA.md) e [arquitetura](docs/ARQUITETURA.md). Histórico anterior permanece nos commits Git, não como pacotes ativos na pasta Drive.
- Use somente aparelhos e redes autorizados; não use a beta para emergência ou comunicação crítica.

Créditos: Yuri Gomes Junior — YuriPHB LAB. Projeto independente, não afiliado ao BrandMeister.

### Correção de continuidade da beta
- Sessão ODTP agora pertence a um serviço Android em primeiro plano com notificação e opção Desconectar. Sair da tela não encerra a sessão. O serviço usa bloqueio parcial de CPU enquanto ativo; pode consumir bateria. O Android/firmware ainda pode interromper o processo, e nesse caso é necessário conectar novamente; não há reinício oculto nem credencial em Intent.
- Falhas transitórias de transporte têm até seis tentativas consecutivas com espera de 10 a 120 segundos; recusa explícita do master, desafio inválido e desconexão voluntária encerram as tentativas. O trace continua limitado, sem senha.
- A tela LAB mostra o ID recebido nos metadados ODTP, TG/destino, indicativo e nome disponível na API RadioID (HTTPS, cache local persistente de até 128 IDs: 24 h para resposta positiva, 5 min para ausência/falha). Mesmo se o indicativo já veio do master, consulta o nome; falha mantém o ID numérico. Sem metadados de origem (entrada tardia), informa que não há ID no pacote, sem inventar número. A consulta envia somente o ID público, nunca credencial; sujeita à política de uso da RadioID. Metadados não comprovam áudio.
- Codec AMBE+2 e transporte de voz agora incluídos; transmissão convencional termina ao soltar PTT ou deixar a tela. O PTT nativo protegido no L809/API22 (opt-in) termina ao soltar, desconectar, falhar a captura ou após 60 segundos; teve acionamento com tela apagada confirmado por relato do operador no Hiroyasu após habilitar BM nativo; os demais testes físicos seguem necessários. O PTT desconectado é apenas teste de microfone.
- Homologação física: conectar; abrir outro app; apagar a tela por pelo menos um minuto; reabrir; desligar e religar Wi-Fi; verificar trace, RX e desconexão manual. A LAN PCM continua com seu ciclo de vida anterior.

### Teste no Hiroyasu
1. Instale o APK beta pelo BAT; conecte em Rádio > Conta BrandMeister.
2. Aguarde TG inscrito. Aumente volume de mídia. Peça que um colega autorizado fale no TG selecionado.
3. Confira indicação RX voz, indicativo e o áudio real. Se estiver silencioso, verifique se outro terminal no TG recebe voz.
4. No PTT, segure OK ou PTT físico reconhecido; fale, solte. Confirme com outro terminal. Em alguns firmwares, aprenda a tecla física em Ajustes > Aprender PTT. Para o L809/API22, ative Ajustes > BM nativo: NÃO > Ativar (deve mostrar SIM); o serviço aceita apenas broadcasts com permissão de remetente de assinatura da plataforma. Se indisponível, use a tecla convencional aprendida. LAN tem opção nativa separada, apenas na tela PTT.
5. MENU alterna abas; na página PTT, setas percorrem PTT e detalhes; OK confirma.


### LAB — identificação, contatos, favoritos e eco (2026-12-21)
- Rádio > Últimos contatos RX: últimos 50 contatos com ID, indicativo/nome disponíveis, data/hora e destino, gravados localmente a partir de bursts de voz com metadados de origem; sem gravação de áudio, com limpeza manual. O nome completo pode ser visto no detalhe se truncar na tela 160×128.
- Rádio > Canais / TG > TGs favoritos: 724 Brasil, 72427 Piauí, 268 Portugal de início; até 32 favoritos, inclusões/remoções locais. Seleção salva o TG para a próxima conexão; desconecte e reconecte para mudar o grupo ativo.
- Rádio > Eco privado / Parrot: selecione 9990 ou 724997 (Brasil), confirme e pressione PTT manualmente. O modo usa chamada privada (ODTP kind 5 e LC FLCO 3), mantendo a inscrição TG; não há transmissão automática. O menu permite voltar ao TG normal. No teste físico relatado em 21/12, 724997 reproduziu a própria voz normalmente; 9990 não retornou. Outros masters permanecem não verificados. Não use os números de eco em chamada de grupo.
- PTT lateral: a revisão LAB substitui o receptor BM na Activity pelo receptor protegido do serviço, com seleção nativa explícita e deduplicação. RX/conexão em segundo plano preservados. TX convencional para ao sair da tela; TX nativo autorizado depende de UP/60s/perda de sessão. LAN não migrou.
- Referências: [mapa TGs Brasil, CRB](https://crb.org.br/wordpress/wp-content/uploads/2025/08/Boletim-08.2025a.pdf#page=4), [Eco Brasil](https://www.ham-dmr.com.br/knowledge-base/como-faco-o-teste-de-eco-via-dmr-br/), [RadioID API](https://radioid.net/api/). Sem espelhamento público do histórico ou base RadioID.
- Esta revisão é candidata LAB, não release final. Ver RETOMADA, [auditoria da revisão](docs/REVISAO-LAB-HIROYASU.md) e resultados de CI para testes e pendências.


### Revisão da interface e operação LAB
- Tela principal compacta: fundo grafite, verde-menta para prontidão, verde RX, vermelho TX, âmbar para espera/foco; status por texto e cor, barra de navegação fixa, PTT grande, cabeçalho reduzido para 160×128.
- Ajustes > Sobre / considerações: autoria, indicativo PU8PYJ, Instagram @yuriparnaiba, data do repositório e da revisão. Nenhum indicativo/ID de operador é pré-configurado; cada radioamador usa sua própria credencial.
- Em Ajustes > BM nativo (L809/API22) ative somente após confirmar o perfil, conecte ao BM, teste DOWN/UP com tela ligada, depois apagada. O acionamento com tela apagada foi relatado como funcional após ativar essa opção. Desativá-la evita o acionamento BM nativo em segundo plano, mas não constitui trava geral do PTT convencional. A integração não modifica o firmware, launcher, permissões privilegiadas ou apps do fabricante. Se não estiver disponível, use Aprender PTT e modo convencional. Android moderno usa PTT convencional com tela visível e permissão de microfone.
- Se o eco não retornar: abra Rádio > Conta BM > Ver diagnóstico BM. Verifique pacotes TX, terminador, RX e mensagem de retorno em até 15 s. Contagem TX prova envio UDP local, não aceitação pelo master; retorno RX prova pacotes recebidos, não áudio audível. O modo privado aceita retorno endereçado ao próprio terminal (inclusive origem própria somente na janela de eco após uma TX privada real).
- Não teste as duas edições simultaneamente com o mesmo ID DMR. Nenhuma versão estável foi substituída no Git. Use somente sua estação/cadastro autorizado e uma sessão por ID.


## Contato

Yuri Gomes Junior (PU8PYJ) — WhatsApp: [+55 86 99935-9708](https://wa.me/5586999359708)
