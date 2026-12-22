# Beta — registro de desenvolvimento
- Correção TLS física confirmada no Hiroyasu (HTTPS ISRG OK).
- Diagnóstico BM por fase e história local sem credenciais, estado online apenas confirmado, saída/cancelamento explícitos.
- Modo LAN e protocolo PCM preservados, sem voz DMR e sem homologação física da sessão.
- Nome único beta, CI testes por padrão; APK de bancada somente solicitado, sem Drive.
Histórico detalhado permanece nos commits Git anteriores.

## beta — continuidade de sessão
- Serviço BM independente da Activity, notificação e desligamento voluntário, wake lock parcial, retry transitório limitado com backoff; sem retry após recusa.
- Exibe metadados RX e indicativo por consulta pública RadioID (HTTPS, fallback ID).
- versionCode interno 13; edição continua beta. Voz BM/AMBE+2 e homologação física ainda pendentes.

## beta-lab (versionCode 15) — 21/12/2026
- UI grafite/menta, estados TX/RX/espera, PTT compacto, About com créditos e datas.
- Microfone DMR no BmService, integração nativa protegida L809 opt-in, controle de posse/soltura/timeout, sem alterações de firmware.
- Diagnóstico de pacotes enviados/recebidos e janela de eco privado; RX com fila por geração e fallback 16 kHz.
- Scripts/documentação alinhados; build e homologação física desta candidata devem ser registrados.

### Registro de bancada e documentação — 21/12/2026
- Relato do operador: Echo privado 724997 reproduz a própria voz; 9990 sem retorno; PTT lateral com tela apagada aciona após ativar BM nativo.
- Guia de todas as telas e opções, instalação/atualização por ADB, cautelas de assinatura e remoção; BATs separados com alvo fixo e proteção da LAB 15+ no modo versões antigas.
- Sem alteração Android/core/codec, sem build novo. Scripts novos aguardam teste físico em Windows; comunicação entre estações e testes restantes ainda pendentes.
