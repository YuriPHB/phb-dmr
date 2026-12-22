# Instalação, atualização e remoção — Windows / ADB
**YuriPHB DMR beta LAB 15 · 21/12/2026**

## Antes de começar
- Baixe e extraia o ZIP completo do [build LAB #21](https://github.com/YuriPHB/yuriphb-dmr/actions/runs/50915163456/artifacts/17486919131) enquanto disponível (retenção prevista até 28/12/2026, requer login quando solicitado). O APK chama-se `YuriPHB-DMR-beta-debug.apk`. O artefato anterior não contém os novos BATs de manutenção: baixe-os desta branch e mantenha os três atalhos e `DMR-MANUTENCAO.bat` juntos numa pasta.
- Windows com Android SDK Platform-Tools (ADB); use o cabo USB de dados, ative depuração USB e autorize o computador no rádio. Conecte apenas um aparelho. Não precisa root.
- Mínimo Android 5.1/API22. Confirme versão, modelo e ABI. O projeto usa o pacote exato `br.com.yuriphb.dmr`; as versões antigas e o LAB compartilham esse identificador (versionCodes verificados 9, 10, 14 e 15). Não há dois apps DMR independentes instaláveis lado a lado com esse mesmo pacote.
- Antes de remover, anote manualmente indicativo, ID, master, porta, TG, favoritos e opções do PTT, sem divulgar senha. Guarde APK funcional e sua assinatura para eventual reinstalação. A configuração/credencial AndroidKeyStore, histórico e cache podem ser perdidos na desinstalação. O manifesto desabilita backup Android automático; não prometa exportação integral ou recuperação de segredo.

## Procedimento recomendado — atualização que preserva dados
1. Extraia o ZIP e execute `INSTALAR-NO-RADIO.bat` com APK ao lado. O BAT detecta ADB e API, pede confirmação, usa instalação com substituição, verifica beta-lab e abre.
2. Se a assinatura for compatível e a versão permitir, a atualização normal mantém dados. Se falhar com assinatura diferente (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) ou downgrade, não exclua automaticamente: faça as verificações abaixo antes de decidir.
3. Abra e configure seguindo [guia de funções](GUIA-FUNCOES-LAB.md). Quando o LAB está funcionando, não o remova só para eliminar uma versão antiga: ela já foi substituída no mesmo pacote.

## BATs separados de manutenção
| Arquivo | O que faz |
|---|---|
| [VERIFICAR-VERSAO-DMR.bat](../VERIFICAR-VERSAO-DMR.bat) | Consulta presença, versionName e versionCode, sem remover ou alterar dados. |
| [REMOVER-VERSOES-ANTIGAS.bat](../REMOVER-VERSOES-ANTIGAS.bat) | Remove **apenas** o pacote DMR quando versionCode é numérico e menor que 15; bloqueia LAB 15 e versões posteriores. Pede confirmação após alertar perda de dados. |
| [DESINSTALAR-DMR.bat](../DESINSTALAR-DMR.bat) | Remoção completa e deliberada da versão instalada, inclusive LAB, com duas confirmações. Use somente se realmente quiser apagar a instalação e dados. |
| [DMR-MANUTENCAO.bat](../DMR-MANUTENCAO.bat) | Auxiliar compartilhado: mantenha junto dos três BATs. Exige modo explícito; sem parâmetros não altera nada. |

Os BATs exigem um único dispositivo autorizado, fixam o alvo por serial, consultam a versão instalada e repetem a verificação antes de desinstalar. Usam somente `adb uninstall br.com.yuriphb.dmr`, checam Success e presença final. Não tocam em firmware, ROM, launcher, arquivos do sistema, outras aplicações PTT ou configuração de rede. Se DMR for o launcher padrão, selecione antes o launcher original em Ajustes > Escolher launcher. Desconecte BM e encerre transmissão antes de remover.

## Comandos manuais no CMD
Execute na pasta do APK ou com ADB no PATH. Com um único rádio autorizado:
```bat
adb devices
adb shell getprop ro.build.version.sdk
adb shell pm list packages br.com.yuriphb.dmr
adb shell dumpsys package br.com.yuriphb.dmr | findstr /i "versionName versionCode"
adb install -r YuriPHB-DMR-beta-debug.apk
adb shell am start -W -n br.com.yuriphb.dmr/.MainActivity
```
Se houver erro de assinatura/downgrade, prefira manter a instalação ou recuperar uma compilação assinada com a chave anterior. **Somente após decidir pela remoção, registrar o perfil e desconectar o DMR**, use:
```bat
adb uninstall br.com.yuriphb.dmr
adb shell pm list packages br.com.yuriphb.dmr
adb install YuriPHB-DMR-beta-debug.apk
adb shell am start -W -n br.com.yuriphb.dmr/.MainActivity
```
Na consulta após remover, a linha exata `package:br.com.yuriphb.dmr` deve desaparecer. Não use `pm clear`, `adb root`, `adb uninstall -k`, wildcard, nem desinstalação em massa como solução de assinatura. Não compartilhe saída de `adb devices` (identificador local do dispositivo).

## Outros BATs existentes
- `CONFIGURAR-PERFIL.bat`: proposta local ADB (requer ADB no PATH), confirme no rádio; senha é digitada somente no app.
- `DIAGNOSTICAR-BM.bat`: diagnóstico filtrado, revise antes de compartilhar.
- `00-MENU.bat` e 01–06: ferramentas da pasta de código-fonte (JDK/Gradle/SDK, testes, compilação, diagnóstico, instalação do APK local, abertura). Não confunda com o instalador do ZIP.

## Validação e retorno
Scripts novos revisados estaticamente; ainda precisam de execução real em Windows/ADB, preferencialmente primeiro na consulta. Teste a remoção somente em rádio de bancada com versão antiga e perfil recuperável. O LAB 15 que funcionou com 724997 e PTT de tela apagada não precisa ser desinstalado. Sem APK novo nesta atualização; não trocar assinatura nem publicar release.
