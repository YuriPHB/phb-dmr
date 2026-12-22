# Orientação de continuidade — By YuriPHB

- Antes de modificar o projeto, leia `RETOMADA.md`, README e os documentos indicados; confira o commit/branch real e as alterações locais. Não trabalhar com suposições de chats anteriores.
- Preserve a última versão funcional, dados, configuração, assinatura e compatibilidade. Desenvolva novas funções em branch LAB/candidata isolada; não una motores de projetos distintos sem decisão explícita.
- Não remover branches, versões, releases, artefatos ou backups sem autorização e inventário; não mudar visibilidade, configurações financeiras, credenciais ou infraestrutura como efeito colateral.
- Diferencie planejado, implementado em fonte, compilado, teste automatizado local/CI, relato do operador e homologação física. Não declare sucesso sem evidência no commit/ambiente testado; skips e bloqueios devem aparecer.
- Antes de concluir uma rodada, atualize `RETOMADA.md` com data, objetivo, branch/commit de base, artefato, testes/ambiente, pendências, rollback e um próximo passo concreto. Mantenha referências a relatórios anteriores; não registre segredos.
- GitHub Actions: somente disparar builds/reexecuções quando disponíveis e autorizados, respeitando limites e custo. Em revisão somente documental use mensagem `[skip ci]`; não alterar workflows para esconder falhas.
- Segurança, autorização e manuais específicos do projeto prevalecem. Não utilize versões experimentais para comunicação crítica nem declare compatibilidade universal.
