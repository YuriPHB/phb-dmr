# Passo a passo — PHB DMR Celular

1. Baixe `PHB-DMR-celular-v1.2.apk` na release do GitHub.
2. Abra o arquivo; se pedir, permita "instalar desta fonte".
3. Abra o app e aceite **microfone** e **notificações**.
4. **Ajustes > Bateria / segundo plano:** deixe **sem restrições**
   (Xiaomi/HyperOS: isso mantém a escuta com tela desligada).
5. **Rede > Minha conta BrandMeister:** indicativo, ID DMR (7 dígitos),
   senha **Hotspot Security** do SelfCare (não a do site), TG 724.
6. Conecte e escute; segure o **PTT grande** para falar, solte para ouvir.
7. **LAN:** mesmo Wi-Fi dos rádios/Pi, ative LAN em todos, fale pelo PTT.
8. **Gravações:** ouça/apague as conversas gravadas (uso responsável).
9. Não abre/instala? Veja se baixou o APK **celular** (não o do rádio),
   baixe de novo e confira a assinatura com `ferramentas/verificar-apk.sh`.
   Instalação pelo PC: `ferramentas/INSTALAR-NO-CELULAR.bat` (adb/USB).
