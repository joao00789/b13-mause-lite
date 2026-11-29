# Sistema de mouse do B13 mause lite

Este documento registra o desenho do caminho de mouse reconstruído a partir da
análise estática do GG Mouse Pro 3.3.2 com ReaDroid. É uma reimplementação
independente: algoritmos e comportamentos observáveis, com código próprio.

## 1. Leitura crua

`PrivilegedInputService` roda no processo Shizuku e abre os nós `/dev/input/event*`.
Cada leitura decodifica um `struct input_event` em tripletas `(type, code, value)`
e acumula `REL_X`/`REL_Y`/`REL_WHEEL` até `SYN_REPORT`. Botões `272..276` viram
cliques. A thread de leitura roda em prioridade `-20` (`URGENT_DISPLAY`).

Os dispositivos são classificados como touch(1), mouse(2), teclado(4) e botão
lateral(8) a partir de `/proc/bus/input/devices`. Apenas mouse e teclado são
capturados — o touch nunca é grabado.

## 2. Ocultação do ponteiro Android

O mecanismo primário é `EVIOCGRAB` (`0x40044590`) no fd do dispositivo. Isso é
exclusividade no kernel: o framework Android deixa de receber aquele mouse como
ponteiro do sistema. O resultado é medido por dispositivo (`GRANTED`/`DENIED`/
`UNKNOWN`) e exibido no diagnóstico. `PointerIcon.TYPE_NULL` é apenas um fallback
visual na janela do cursor, nunca uma prova de que o ponteiro foi oculto.

O grab é ligado somente quando o alvo está em primeiro plano e liberado ao sair,
para que o mouse do Android continue normal fora do jogo.

## 3. Sensibilidade e curva

A configuração usa unidades `0..500`, convertidas por `/500f`. O padrão `320`
produz `0.64f`, multiplicado ao delta bruto antes de qualquer outra operação.

A curva aplicada ao eixo X é a forma observada no alvo:

```
norm   = |centro.x - cursor.x| / larguraDaTela
factor = 2 * (0.98 / (1 + 5.6 * norm^2) + 0.02)
dx    *= factor
```

Há um piso de `2%` para o ganho nunca zerar. `curve=false` desliga a curva;
`accel` controla quanto da curva é aplicada (`0` = linear, `1` = curva cheia).

## 4. Anti-jitter e acumulador

Deltas com `|dx|` e `|dy|` menores que `1e-4` são descartados antes de tocar no
acumulador. A posição do cursor é mantida em `Float`; a quantização para pixel
acontece apenas ao publicar o estado para a UI.

O cursor lógico é independente do dedo da câmera: o dedo fica preso a uma zona
de raio `0.22 * min(largura, altura)` e reinicia no centro ao chegar na borda,
enquanto a seta continua livre pela tela. O clique é injetado na ponta da seta.

## 5. Injeção

Todo evento (toque, tecla, mouse convertido) passa pelo mesmo wrapper, sempre com
flag `1`. Em SDKs com suporte, usa-se `injectInputEventToTarget(evento, 1, uid)`
para direcionar o toque ao UID do jogo; otherwise `injectInputEvent(evento, 1)`.

## 6. Foreground e geração

O estado de foreground é lido de `dumpsys activity activities`, procurando
`ResumedActivity`, `topResumedActivity` e `mFocusedApp`. Cada ciclo de ativação
tem uma geração: tarefas assíncronas carregam a geração atual e abortam se ela
mudou, evitando que um grab antigo reapareça depois de sair do alvo.

Um watchdog renova o grab se nenhum evento chegar em ~2,5 s e a varredura de
dispositivos roda periodicamente para lidar com hotplug.

## 7. Cursor na tela

`MapperService` cria uma janela pequena do tipo `TYPE_APPLICATION_OVERLAY` com
`FLAG_NOT_TOUCHABLE` e reposiciona via `WindowManager.updateViewLayout` a cada
16 ms enquanto o cursor está visível. Fora do alvo a janela é removida.

## Limites conhecidos

- String ofuscadas do alvo não foram descriptografadas; nada foi inventado no
  lugar delas.
- Validação em dispositivo real depende do usuário: o build e o badging foram
  verificados localmente.
