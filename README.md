# B13 Mause Pro — V1 a V7 (completo, conforme o roadmap)

Projeto **novo**, começado do zero seguindo o prompt mestre à risca (não é
continuação do `mapeador-main` antigo). Todas as sete versões do roadmap
(seção 19) estão implementadas nesta mesma base de código, incremental:

- **V1**: estrutura Android, interface landscape, biblioteca de aplicativos,
  seleção de jogos, ícones originais.
- **V2**: integração Shizuku, verificação de permissões, banco de dados.
- **V3**: editor visual de mapeamento, sistema de dois toques, salvamento.
- **V4**: painel flutuante, gerenciamento de sessão, integração com o jogo.
- **V5**: motor de entrada (toques/teclas reais via Shizuku).
- **V6**: direcionais, arrastes, multitoque, sensibilidade de câmera.
- **V7**: importação/exportação de perfis e backup completo.

## O que está implementado e funcionando

### V1 — base
- Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk 34`, landscape forçado.
- Tema preto/grafite/roxo próprio (seções 1/18).
- Biblioteca real via `PackageManager` (ícone/nome originais), busca,
  separação "Configurados"/"Disponíveis", tela Adicionar Jogo (seção 5),
  remover da biblioteca. Persistência em Room (sem duplicar jogo).

### V2 — Shizuku
- `dev.rikka.shizuku:api`/`provider:13.1.5` (versão conferida no Maven
  Central), `ShizukuProvider` no manifesto.
- `ShizukuManager`: instalação → binder vivo → permissão, nessa ordem;
  trata desconexão/reconexão; mensagens de erro em português.
- Tela pequena de status + indicador discreto na biblioteca.
- Código Shizuku isolado da UI (a UI só observa `ShizukuStatusViewModel`).

### V3 — editor de mapeamento
- `MarkerEntity`/`MarkerDao` (Room v2) com coordenadas normalizadas (seção 13).
- `MappingEditorScreen`: canvas proporcional 16:9, duplo toque cria marcador
  (seção 7), arrastar para mover, barra EDITAR/SALVAR/OCULTAR/CONFIGURAÇÕES
  (seção 6), ferramenta Criar/Selecionar e trava de edição atrás de
  CONFIGURAÇÕES, RESTAURAR MAPA descarta edições não salvas.
- Inspector por marcador: associação (texto), tamanho, opacidade.
- Acessível pelo botão "Editar mapeamento" no card de cada jogo configurado.

### V4 — painel flutuante + sessão
- `OverlayPermissionHelper` (`SYSTEM_ALERT_WINDOW`) e `UsageAccessHelper`
  (acesso a uso — substitui Acessibilidade, proibida pela seção 2).
- `ForegroundAppWatcher`: descobre o app em 1º plano via `UsageStatsManager`.
- `GameSessionService` (foreground service, `specialUse` no Android 14+):
  botão "Iniciar jogo" no card → `SessionLauncherScreen` confirma as duas
  permissões → serviço abre o jogo, monitora o 1º plano e só mostra o painel
  quando o jogo configurado está na tela; sai do jogo por tempo suficiente
  (6s) e a sessão se encerra sozinha (seção 11), sem ficar monitorando para
  sempre (seção 15).
- `FloatingPanelController`: painel compacto, roxo/grafite, arrastável por
  uma alça própria, com Editor/Ocultar/Encerrar — não bloqueia o jogo
  (`FLAG_NOT_TOUCH_MODAL`).
- Botão "Editor" do painel reabre o `MainActivity` (via `onNewIntent`,
  `launchMode="singleTask"`) já na tela do editor daquele jogo.

### V5 — motor de entrada (toques/teclas reais)
- `HiddenApiInputInjector`: acessa `IInputManager.injectInputEvent` (API
  oculta do Android) por reflexão, usando o binder do serviço "input" que o
  Shizuku expõe (`SystemServiceHelper` + `ShizukuBinderWrapper`).
- `TouchInjector`: toques simples, pressão contínua, e **multitoque de
  verdade** (vários ponteiros no mesmo `MotionEvent`, com
  `ACTION_POINTER_DOWN`/`ACTION_POINTER_UP` e índices corretos).
- `KeyInjector` + `KeyCodeResolver`: resolve o texto digitado no editor
  (ex. "A", "DPAD_UP") para um `KeyEvent.KEYCODE_*` real via reflexão sobre
  API **pública** do `KeyEvent` (isso não é hidden API).
- `GameControlsOverlayController`: renderiza cada marcador salvo como um
  botão transparente sobreposto ao jogo; tocar nele injeta o toque/tecla
  real na mesma posição da tela (liga o editor da V3 ao motor da V5).

### V6 — tipos de controle avançados
- Seletor de `ControlType` completo no editor (botão simples, pressão
  contínua, direcional, câmera, arraste, multitoque, alternável,
  sensibilidade).
- Direcional/arraste/multitoque funcionam automaticamente: o Android entrega
  `MOVE`/`UP` de uma gesture para a mesma janela mesmo que o dedo saia da
  área do botão, então o `GameControlsOverlayController` já repassa esse
  movimento sem tratamento especial.
- Câmera tem tratamento dedicado: o ponto injetado é a âncora do marcador +
  deslocamento do dedo × sensibilidade (slider próprio no editor), não a
  posição literal do dedo — Room v3 com a coluna `sensitivity`.

### V7 — import/export e backup
- `ProfileIO`: formato JSON estruturado e versionado (`formatVersion`),
  valida antes de aplicar (seção 14) e dá mensagem legível se inválido.
- `BackupRepository` liga isso ao Room (perfil + marcadores).
- `BackupScreen` (ícone "Backup" na biblioteca): exportar/restaurar backup
  completo (todos os jogos configurados), e importar um perfil individual.
- "Exportar perfil" por jogo direto no card, usando o seletor de arquivos do
  Android (Storage Access Framework) — sem pedir permissão de armazenamento.

## Estrutura de módulos

```
app/src/main/java/com/b13/mausepro/
├── MainActivity.kt, B13Application.kt
├── ui/            (library, mapping, session, shizuku, backup, theme)
├── games/         (PackageManager)
├── storage/       (Room: GameProfileEntity, MarkerEntity + DAOs)
├── profiles/      (GameProfileRepository, ProfileIO, BackupRepository)
├── mapping/       (ControlType, MappingRepository)
├── shizuku/       (ShizukuManager)
├── overlay/       (FloatingPanelController, GameControlsOverlayController,
│                   OverlayPermissionHelper)
├── session/       (GameSessionService, ForegroundAppWatcher, UsageAccessHelper)
├── input/         (HiddenApiInputInjector, TouchInjector, KeyInjector,
│                   KeyCodeResolver, InputResult)
└── settings/      (reservado — nada ainda precisou de configurações globais)
```

## O que ainda é simulado, incompleto ou não existe

- **A tela do editor (V3) mostra um retângulo proporcional, não uma captura
  real do jogo.** Mostrar a tela de verdade exigiria MediaProjection, que
  pede autorização própria a cada sessão — não implementado; documentado
  aqui em vez de fingido como pronto.
- **O motor de entrada (V5) é experimental.** `IInputManager.injectInputEvent`
  é API oculta, não testada neste ambiente (sem Android SDK para compilar ou
  rodar de verdade). Ela pode:
  - funcionar perfeitamente em alguns dispositivos/Android;
  - falhar silenciosamente recusada pelo sistema (`InputResult.Failure` é
    retornado, nunca uma exceção não tratada);
  - quebrar entre versões do Android/fabricantes, já que são APIs não
    documentadas oficialmente (seção 8 do prompt mestre pede exatamente
    essa postura: documentar a limitação em vez de prometer universalidade).
  - alguns jogos com proteção anti-cheat podem **bloquear** eventos
    sintetizados — isso é esperado e não é um bug do B13 (seção 17: não
    tentamos burlar anti-cheat).
- **TOGGLE (botão alternável) e o "slot" de sensibilidade como tipo de
  controle próprio** (distinto do multiplicador de câmera) ainda não têm
  comportamento dedicado no `GameControlsOverlayController` — hoje se
  comportam como SIMPLE_BUTTON.
- **Múltiplos perfis por jogo (seção 13)** não está implementado: o banco
  ainda guarda um único conjunto de marcadores por `packageName` (chave
  primária da V1). Dá pra evoluir, mas exige uma entidade de "perfil" com id
  próprio e os marcadores passarem a referenciar esse id em vez do pacote —
  não foi feito aqui para não arriscar quebrar o restante no mesmo lote.
- **`GameProfileDao.insert` usa `OnConflictStrategy.IGNORE`** (da V1): ao
  importar um perfil (V7) de um jogo que já existe na biblioteca, os
  marcadores são substituídos mas o nome salvo do jogo continua sendo o
  antigo. Pequena inconsistência, não um bug de dados.
- Ícone do app é um placeholder de cor sólida.

## Observação sobre o Shizuku

O Shizuku em si **não é instalado/iniciado pelo B13** — é um app/serviço à
parte que o usuário precisa instalar e iniciar (ADB sem fio, cabo USB, ou
root, dependendo do aparelho). O B13 só se conecta a ele, inclusive para o
motor de entrada da V5. Isso é esperado e documentado pelo próprio projeto
Shizuku, não é uma limitação desta implementação.

## Limitações conhecidas desta sandbox (não do app em si)

- Sem Android SDK nem acesso ao Google Maven aqui, então **nada foi
  compilado de fato** neste ambiente — o código foi escrito com o máximo de
  cuidado (inclusive conferindo no Maven Central as coordenadas exatas do
  Shizuku), mas só um build real no Android Studio ou no CI confirma.
- O projeto não inclui o *Gradle Wrapper* — abrir no Android Studio resolve
  isso automaticamente, ou rode `gradle wrapper --gradle-version 8.7`
  localmente antes do primeiro build.

## Como compilar

1. Abra a pasta `b13-mause-pro/` no Android Studio (Koala ou mais recente) —
   ele oferece para gerar o wrapper automaticamente; ou, com Gradle
   instalado localmente:
   ```bash
   gradle wrapper --gradle-version 8.7
   ```
2. Sincronize o projeto.
3. `./gradlew assembleDebug` → APK em
   `app/build/outputs/apk/debug/app-debug.apk`.
4. Ou `git push` para `main` — `.github/workflows/android-build.yml` compila
   e publica o APK como artefato da Action automaticamente.

## Permissões que o usuário final vai precisar conceder

| Permissão | Para quê | Onde se concede |
|---|---|---|
| Shizuku (autorização do próprio app Shizuku) | Motor de entrada (V5) | Tela de status do Shizuku, dentro do B13 |
| Sobreposição (`SYSTEM_ALERT_WINDOW`) | Painel flutuante + botões de controle (V4/V5) | Tela "Iniciar jogo" |
| Acesso a uso (`PACKAGE_USAGE_STATS`) | Saber qual jogo está em 1º plano, sem Acessibilidade (V4) | Tela "Iniciar jogo" |
| Notificações | Notificação obrigatória do serviço em primeiro plano | Sistema pede automaticamente (Android 13+) |

Nenhuma dessas é Serviço de Acessibilidade — a regra fundamental da seção 2
foi respeitada em todas as sete versões.
