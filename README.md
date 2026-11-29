# B13 mause lite

Mapeador de mouse para Android com Shizuku. Interface própria em duas abas
(`App alvo` e `Configurações`), fundo preto e acentos vermelho/vinho.

## O que o app faz

- Lê o mouse fisicamente em `/dev/input/event*` como eventos evdev brutos.
- Usa `EVIOCGRAB` no mouse/teclado enquanto o app alvo está em primeiro plano,
  para que o ponteiro do Android não apareça duplicado dentro do jogo.
- Converte os deltas do mouse em toques sintéticos injetados com flag de
  prioridade `1`, opcionalmente direcionados ao UID do alvo.
- Mantém um cursor próprio em janela overlay, com posição lógica separada do
  dedo usado para controlar a câmera.
- Fora do app alvo, libera o grab e remove qualquer indicador.

## Sistema de mouse

O pipeline foi reconstruído a partir de comportamento observável e documentado
em [`docs/SISTEMA_MOUSE.md`](docs/SISTEMA_MOUSE.md). Nenhum bytecode, nome de
classe, ícone, logo ou recurso do APK analisado foi copiado.

Resumo do caminho:

```
evdev (/dev/input) -> EVIOCGRAB -> tripletas (type, code, value)
    -> sensibilidade (unidade/500) -> curva quadratica com piso
    -> anti-jitter (1e-4) -> acumulador do cursor
    -> toque sintetico (flag 1) + janela do cursor via updateViewLayout
```

## Configurações

- PNG próprio para a seta; sem PNG, o app usa um vetorial interno.
- Tamanho da seta e ponto de clique (hotspot X/Y).
- Sensibilidade X/Y em unidades `0..500` (`320` = `0.64`, padrão do alvo).
- Força da curva de aceleração, curva on/off e reinício da câmera na borda.

## Build local

```bash
./build-local.sh
```

Requer JDK 21, Android SDK 35, build-tools 35.0.0 e Gradle 8.9 nos caminhos
configurados em `build-local.sh`. O APK fica em
`app/build/outputs/apk/debug/app-debug.apk`.

## Uso

1. Instale o APK e abra o app.
2. Abra o Shizuku e conceda permissão ao B13 mause lite.
3. Em `App alvo`, escolha o jogo e toque em `Iniciar mapeamento`.
4. Em `Configurações`, ajuste ponteiro, sensibilidade e curva.

O diagnóstico na aba `App alvo` mostra o estado do foreground, os dispositivos
classificados, se o `EVIOCGRAB` foi concedido e quantos eventos foram injetados.
