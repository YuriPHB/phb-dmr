# LAB 16 — integração de bancada (21/12/2026)

By YuriPHB · PU8PYJ · @yuriparnaiba · Android 5.1 / API 22
Ramo isolado: lab/dmr-lab16-integracao, base 3769041674d237a7c31381bbabd2b49b86508f00. A LAB 15 e a main ficam intactas. versionCode 16, mesmo pacote.

## Correção prioritária RX
A LAB 15 tocava AMBE sem necessariamente receber SuperHeader; o histórico descartava chamadas cujo ID era desconhecido. Agora VOICE_START LC é avaliado com endereçamento, tipo e paridade RS válidos, além do SuperHeader. O RX desconhecido recebe uma entrada própria; identidade tardia enriquece a entrada existente, sem reiniciar o áudio. Não atribuir identidade por suposição. A forma LC real recebida do master 7242 ainda deve ser verificada em bancada.

## Funções integradas
- Estado de escuta, RX e TX por texto e cor; indicativo, DMR ID e TG quando conhecidos; último RX, duração e nível PCM dBFS opcional (não RSSI/RF).
- Histórico por chamada RX/TX, inclusive desconhecida; 100 entradas por padrão, limite ajustável entre 20 e 200; limpeza, CSV manual, favoritos. Não grava áudio.
- Chamada privada explicitamente selecionada para ID confirmado; eco anterior preservado; troca TG mediante reconexão controlada, com inscrição confirmada.
- Bloqueio TX em tela/nativo, PTT físico e proteção de soltura preservados; bips locais opcionais; LAN continua independente de BM.
- Painel de estação e diagnóstico (perdas de sequência, duplicatas, contadores de cabeçalhos/ACK, RAM/PSS); tentativa limitada de recuperação do worker de áudio; retry após janela de estabilidade.
- Economia: medidor opcional calculado sobre PCM existente, sem nova thread contínua; interface menos frequente no modo econômico. Ganho real de consumo ainda não medido.
- Exportar/importar perfil JSON manual, sem credencial ou autorização de transmissão nativa. Guardar arquivos em local de confiança.
- Mensagens rápidas: somente rascunhos armazenados localmente; envio/recepção DMR e ACK não implementados nem simulados. Será preciso validar protocolo de dados no perfil ODTP e arbitragem sem comprometer voz.
- Atualizações em Ajustes: consulta manual de Releases públicos, escolha de LAB ou estável. Sem download ou instalação silenciosa. Build debug pode consultar mas não instalar.

## Distribuição por GitHub
O atualizador procura três assets oficiais de uma release: YuriPHB-DMR.apk, dmr-update.json, dmr-update.sig. O manifesto UTF-8 (schema 1) tem os campos package (br.com.yuriphb.dmr), versionCode (superior ao instalado), minSdk (compatível), size (bytes), sha256 (hex minúsculo de 64 caracteres), channel (lab ou stable). Assinatura destacada SHA256withRSA sobre os bytes exatos do manifesto com chave de distribuição legítima e persistente, correspondente ao certificado do APK instalado. Nunca colocar a chave privada no repo ou APK. Usa HTTPS com validação; limita tamanho e destinos; confere manifesto, hash, package, versão, certificado e ABIs; solicita confirmação do Android após desconexão BM/LAN. A versão Android 5.1 exige APK compatível com assinatura v1. O APK debug atual não tem continuidade de chave comprovada. Não foi gerada chave, release nem asset de produção nesta integração. Validar o instalador API22 e TLS GitHub antes de usar. Atualização de código instala novo APK sobre o anterior quando certificado/pacote correspondem, preservando dados; não é hot patch. Se incompatível, não desinstalar automaticamente: migração planejada e backup. BAT continua alternativa.

## Gate de testes
- Motor Java: 174 testes aprovados (156 anteriores + 18 novos), compilação Java 8 target em OpenJDK 21 disponível; inclui LC conhecido, desconhecido, tardio, inválido e mascarado; loopback LC, privado explícito, dBFS.
- Sintaxe Java: AST sem erros nos 25 arquivos da cópia parcial. Isso não substitui compilação Android/NDK, testes Android nem validação física.
- Candidata: CI deve compilar e testar Android/NDK; nenhum APK homologado nesta rodada.
- No Hiroyasu/UNIPRO Android 5.1: comparar LAB15/16; RX de duas estações reais, histórico, cor, ID/TG, áudio, entrada tardia; PTT físico com tela ligada/apagada, soltura e timeout; TX/RX, eco 724997, privado e inscrição TG; bloqueio TX; LAN 2/3 rádios; reinício/offline; memória, temperatura, consumo, atraso; atualização somente após assinatura persistente.
- Não usar beta para emergência. Não misturar outros motores. Não publicar estável sem homologação. Retorno ao código LAB15 pelo ramo preservado; rollback de APK exige compatibilidade de assinatura/versão ou migração autorizada e backup.

## Revisão de navegação
MENU seleciona a barra; setas direita/esquerda selecionam aba adjacente (inclusive partindo de um controle), OK abre; setas cima/baixo percorrem controles. Voltar nas telas filhas restaura a origem e o controle anterior: diagnóstico a partir de PTT/Rádio/Ajustes e TG a partir do diagnóstico retornam em ordem. Conta BM, TG e LAN têm Voltar explícito; ajustes de alternância não retornam ao início da lista. O teclado Android mantém suas próprias teclas durante edição. Cancelamento de aprendizado retorna a Ajustes. A soltura de OK que iniciou PTT é consumida como soltura, não como ativação de uma aba. A barra inferior e o medidor têm espaço dedicado na tela compacta.
Verificadas 62 rotas/retornos na JVM e 174 testes do motor; testes de interface/pixel e PTT/teclas do rádio real seguem pendentes.
