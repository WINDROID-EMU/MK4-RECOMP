# Mortal Kombat 4 Recomp — Android App

Código do aplicativo Android (`arm64-v8a`) para **Mortal Kombat 4 Recomp (PSXRecomp)**.

## Capturas de Tela

### Tela Título (20:9 + RetroAchievements + Opções)
![Tela Título](docs/screenshots/title_screen.jpg)

### Gameplay em Tela Cheia 20:9 + Controles Virtuais + FPS
![Gameplay](docs/screenshots/gameplay_touch.jpg)

## Recursos
- **Recompilação estática (`arm64-v8a`):** `libMMK4RECOMP.so` + `OpenBIOS` + `SDL3` (OpenGL ES 3.0).
- **Tela cheia 20:9 imersiva:** orientação `sensorLandscape` travada, sem barra de notificações ou botões de navegação.
- **Tela título interativa:** música tema em loop, efeitos sonoros personalizados, conquistas com login e sincronização do **RetroAchievements** e **verificação automática de atualizações** via GitHub Releases.
- **Controles virtuais MK4:** D-Pad 4 direções + `HP`, `HK`, `LP`, `LK`, `BLK`, `RUN`, `WPN`, `COIN`, `START` com editor em grade (opacidade, tamanho e posição).

## Estrutura
- `apk/` — Manifesto, fontes Java (`LauncherActivity`, `MK4Activity`, `ApkFileProvider`, `SDL3`), ícones adaptativos, tela título HTML5/WebView, áudio e assets de runtime (`game.toml`, `openbios.bin`, `mods/`).
- `jniLibs/arm64-v8a/libMMK4RECOMP.so` — Biblioteca nativa recompilada para `arm64-v8a`.
- `build_apk.sh` — Script de compilação e assinatura do APK usando `aapt2`, `javac`, `d8`, `zipalign` e `apksigner`.
- `.github/workflows/build-release.yml` — Workflow do GitHub Actions para compilar, validar, fazer upload do artefato e publicar automaticamente a Release.

## Compilação local
```bash
chmod +x build_apk.sh
./build_apk.sh
```
