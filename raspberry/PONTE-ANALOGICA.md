# Ponte analógica / repetidora local — PHB DMR Pi (LAB)

Liga um **rádio analógico comum** (VHF/UHF, HT ou móvel) à rede LAN do PHB DMR:
quem fala no analógico é ouvido nos rádios PoC/celular, e vice-versa.
Também serve para criar uma **rede analógica local via LAN**: rádios comuns em
pontos diferentes, cada um com um Pi, conversando pela rede — **sem ID DMR**
(modo local), só com apelido na estação.

> ⚠️ **Lei e responsabilidade:** transmitir em faixa de radioamador exige
> licença/indicativo de quem opera; retransmissão automática pode ter regras
> próprias na Anatel. Use somente onde você é autorizado, identifique a
> estação, respeite potência/faixa e nunca retransmita rede pública
> (BrandMeister etc.) para o analógico sem autorização. Projeto LAB, sem
> responsabilidade pelo uso, não é comunicação crítica.

## Como funciona (código)

- **Analógico → LAN:** áudio do rádio entra no microfone USB do Pi.
  - **VOX:** o programa mede o nível (RMS); acima do limiar, transmite para
    os pares LAN e segura pelo tempo de hang configurado.
  - **COR (recomendado):** sinal de squelch do rádio ligado ao GPIO 27
    (ativo em nível baixo) — mais confiável que VOX, sem cortar o início.
- **LAN → analógico:** ao receber voz LAN, o Pi aciona o **PTT de saída**
  (GPIO 22) e toca o áudio na saída ligada à entrada de microfone do rádio.
- Meia-duplex com arbitragem (um fala por vez), timeout de TX configurável
  (padrão 60 s) e liga/desliga pelo painel web, tecla B no terminal ou conf.

## Ligação (hardware que você monta/testa)

```
Rádio analógico                     Raspberry Pi
 saída de áudio/fone  --[isolador]--> entrada mic USB (arecord)
 entrada de mic       <--[atenuador]-- saída de áudio (aplay)
 PTT (fecha p/ GND)   <--[transistor/optoacoplador]-- GPIO 22
 COR/SQL (se houver)  --[optoacoplador]--> GPIO 27
 GND comum com isolação de áudio (transformador 1:1) p/ evitar loop de terra
```

- Use **isolador de áudio** e atenuador (divisor resistivo) dos dois lados;
  ajuste níveis com `alsamixer` e o limiar VOX no conf — áudio estourado
  ou baixo demais é o defeito nº 1.
- **Nunca ligue GPIO direto no PTT** de rádio que puxa corrente/tensão
  maior: transistor ou optoacoplador, conferindo polaridade com multímetro.
- Comece com potência mínima, antena/carga adequada e teste local curto.

## Configurar

Em `/etc/phb-dmr-pi.conf`, seção `[ponte_analogica]`: `ativar = sim`,
`vox_limiar_rms`, `vox_tempo_ms`, `gpio_cor`, `gpio_ptt_saida`.
Ou ligue/desligue na hora pelo painel web (botão Ponte analógica).

## Limites honestos

- Não testado no hardware do Yuri ainda — homologação é com o rádio dele.
- VOX pode cortar a primeira sílaba e disparar com ruído; COR resolve.
- Sem criptografia/autenticação na LAN: rede local de confiança.
- BrandMeister no Pi continua passo futuro (vocoder AMBE+2 ARM).
