# Atualizações — PHB DMR

- `version.json` (raiz) descreve a versão atual publicada.
- O app consulta as releases do GitHub em Ajustes > Atualizações GitHub.
- Para instalação automática pelo app, a release precisa conter `PHB-DMR.apk`,
  `dmr-update.json` (schema 1: package, versionCode, minSdk, size, sha256, channel)
  e `dmr-update.sig` (assinatura SHA256withRSA do manifesto com a chave do APK instalado).
- Sem manifesto assinado, o usuário baixa o APK e instala por cima, mantendo o perfil.
