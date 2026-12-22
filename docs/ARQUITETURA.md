# Arquitetura — beta
- app: UI API22, tela 160×128, teclas físicas/IME, listas e telemetria, CredentialVault opcional AndroidKeyStore.
- core: Profile, Odtp, BmSession (controle UDP e metadados RX com confirmação e diagnóstico; Homebrew legado apenas em testes), BmTls (HTTPS com verificação), LanFrame, LanDiscoveryFrame e contrato Vocoder no core e ponte AMBE+2 JNI no app; nenhum DMRD enviado.
- LAN: LanDiscovery por broadcast/unicast, UDP 43791; LanLink PCM 8 kHz, UDP 43790, HELLO/ACK. Sem ligação a BM. Sem encriptação LAN nem retransmissão; usar rede confiável.
- API HTTPS: consulta lista pública, cache, TG preferido/manual. Independente da sessão UDP. A consulta HTTPS não inscreve TG; a sessão ODTP solicita a inscrição separadamente.
- BM: BmService mantém a sessão fora da Activity, com notificação, wake lock, reconexão limitada e parada explícita; RadioIdDirectory consulta indicativos públicos por ID com limite e cache. Status online somente após desafio/prova e keepalive confirmado; preserva último erro e histórico local limitado; zero senhas ou hashes em trace.
- Testes core em loopback e interface API22; aceitação master real e voz DMR pendentes, consultar AUDITORIA-BETA.md.


## LAB 15 — divisão do controle PTT e voz
- `MainActivity`: apresentação, navegação, configuração, teclado, teste mic e LAN PCM. Não codifica mais áudio DMR.
- `BmService`: sessão explícita, arbitragem PTT, notificação e métricas sem credencial. `BmMicrophone` possui AudioRecord/encoder e emite bursts AMBE. `BmAudio` possui decoder/AudioTrack, fila limitada e geração por chamada; saída 8/16 kHz.
- `NativePttProfile`: opt-in L809/API22, checa permissão de remetente do sistema com proteção de assinatura, falha fechada quando indisponível. Só serviço BM recebe/aciona TX nativo com tela apagada; receptor da Activity continua restrito à LAN em primeiro plano. Sem root/ROM.
- `PttControl`: fonte exclusiva, liberação da fonte certa, timeout exige novo DOWN após UP, falha bloqueia repetição. `BmSession` possui gate meio-duplex, janela de retorno privado após TX real e diagnósticos por evento.
- `RadioIdDirectory`, `ReceiveHistory`: dados locais limitados e descartáveis; consulta HTTPS restrita ao ID público. Sem áudio persistido, sem exposição de credencial.
- `CredentialVault`: AndroidKeyStore e ciphertext preservados, sem fallback em texto. Sem mudanças em protocolo LAN, configuração de rede ou chave de assinatura.
